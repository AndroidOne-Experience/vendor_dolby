package com.dolby.daxservice;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Log;
import com.dolby.dax.DolbyAudioEffect;
import com.dolby.dax.SpatialAudioProfile;
import org.json.JSONArray;
import org.json.JSONException;

/** Device-protected, per-user copies of the settings exposed by the DAX UI. */
final class DaxSettings {
    private static final int SCHEMA_VERSION = 2;
    private static final int VIRTUALIZER_HEADPHONE = 101;
    private static final int VIRTUALIZER_SPEAKER = 102;
    private static final int VOLUME_LEVELER_ENABLE = 103;
    private static final int IEQ_PRESET = 104;
    private static final int DIALOG_ENHANCEMENT_ENABLE = 105;
    private static final int GEQ_ENABLE = 106;
    private static final int DIALOG_ENHANCEMENT_AMOUNT = 108;
    private static final int GEQ_BAND_GAINS = 110;
    private static final int[] PARAMETERS = {
            VIRTUALIZER_HEADPHONE, VIRTUALIZER_SPEAKER, VOLUME_LEVELER_ENABLE,
            IEQ_PRESET, DIALOG_ENHANCEMENT_ENABLE, GEQ_ENABLE,
            DIALOG_ENHANCEMENT_AMOUNT, GEQ_BAND_GAINS
    };
    private static final String KEY_ACTIVE_ROUTE = "active_route";
    private static final String KEY_LAST_NON_SPATIAL_BT = "last_non_spatial_bt_profile";
    private final Context storage;

    DaxSettings(Context context) { storage = context.createDeviceProtectedStorageContext(); }

    private SharedPreferences prefs(int user) {
        return storage.getSharedPreferences("dax_user_" + user, Context.MODE_PRIVATE);
    }

    private static String routeKey(int route) {
        return "route_profile_" + route;
    }

    void remove(int user) { storage.deleteSharedPreferences("dax_user_" + user); }

    boolean hasSavedProfile(int user) { return prefs(user).contains("profile"); }

    void initializeSelection(DolbyAudioEffect effect, int user, int profile, int route) {
        boolean power = profile == SpatialAudioProfile.ID || effect.getDsOn();
        int initialForRoute = SpatialAudioProfile.isProfileAllowedForRoute(profile, route) ? profile : 0;
        // Save the intended selection before applying it so a backend retry restores
        // the same first-run choice rather than the native engine's initial profile.
        SharedPreferences.Editor editor = prefs(user).edit()
                .putInt("profile", initialForRoute)
                .putBoolean("power", power)
                .putInt("last_non_spatial_profile", 0)
                .putInt(KEY_LAST_NON_SPATIAL_BT, 0)
                .putInt(KEY_ACTIVE_ROUTE, route)
                .putInt(routeKey(SpatialAudioProfile.ROUTE_SPEAKER), 0)
                .putInt(routeKey(SpatialAudioProfile.ROUTE_WIRED), 0)
                .putInt(routeKey(SpatialAudioProfile.ROUTE_BLUETOOTH), 0);
        editor.putInt(routeKey(route), initialForRoute).apply();
        if (power != effect.getDsOn()) effect.setDsOn(power);
        if (effect.getProfile() != initialForRoute) effect.setProfile(initialForRoute);
    }

    /** Returns true when native state was captured and must not be replayed. */
    boolean initialize(DolbyAudioEffect effect, int user, int currentRoute) {
        SharedPreferences defaults = prefs(-1);
        if (defaults.getInt("schema_version", 0) == SCHEMA_VERSION) {
            // Extend existing defaults without discarding the user's four Dolby profiles.
            if (SpatialAudioProfile.isSupported() && effect.getNumOfProfiles() > SpatialAudioProfile.ID
                    && !defaults.contains(key(SpatialAudioProfile.ID, GEQ_BAND_GAINS))) {
                SharedPreferences.Editor editor = defaults.edit();
                snapshotProfile(effect, editor, SpatialAudioProfile.ID);
                editor.apply();
            }
            return false;
        }

        // Version 1 persisted parameters the OEM service never restored. Discard that
        // state and establish a clean baseline without writing anything back to SWDAP.
        SharedPreferences.Editor defaultEditor = defaults.edit().clear();
        snapshot(effect, defaultEditor, currentRoute);
        defaultEditor.putInt("schema_version", SCHEMA_VERSION).apply();

        SharedPreferences.Editor userEditor = prefs(user).edit().clear();
        snapshot(effect, userEditor, currentRoute);
        userEditor.apply();
        return true;
    }

    private void snapshot(DolbyAudioEffect effect, SharedPreferences.Editor editor, int route) {
        editor.putBoolean("power", effect.getDsOn());
        putProfile(editor, effect.getProfile(), route);
        for (int profile = 0; profile < Math.min(SpatialAudioProfile.count(), effect.getNumOfProfiles()); profile++) {
            snapshotProfile(effect, editor, profile);
        }
    }

    private void snapshotProfile(DolbyAudioEffect effect, SharedPreferences.Editor editor, int profile) {
        for (int param : PARAMETERS) {
            if (!isPersistedForProfile(profile, param)) continue;
            if (param == VIRTUALIZER_SPEAKER && effect.isMonoSpeaker()) continue;
            try {
                int[] values = effect.getDapParameter(profile, param);
                if (param == GEQ_ENABLE && values.length > 0 && values[0] == 0) {
                    values[0] = 1;
                }
                JSONArray array = new JSONArray();
                for (int value : values) array.put(value);
                editor.putString(key(profile, param), array.toString());
            } catch (RuntimeException e) {
                if (param == GEQ_BAND_GAINS) throw e;
                Log.d("DaxService", "Cannot read profile " + profile + " parameter " + param);
            }
        }
    }

    void save(DolbyAudioEffect effect, int user, DapUpdate update, int route) {
        SharedPreferences.Editor editor = prefs(user).edit();
        if ("ds_state_change".equals(update.event)) {
            editor.putBoolean("power", update.value > 0);
        } else if ("profile_change".equals(update.event)) {
            if (update.value < 0 || update.value >= Math.min(SpatialAudioProfile.count(), effect.getNumOfProfiles())) return;
            putProfile(editor, update.value, route);
        } else {
            if (update.value < 0 || update.value >= Math.min(SpatialAudioProfile.count(), effect.getNumOfProfiles())) return;
            // Read the actual post-reset values, not guessed defaults.
            snapshotProfile(effect, editor, update.value);
        }
        editor.apply();
    }

    void saveSelection(DolbyAudioEffect effect, int user, int route) {
        SharedPreferences.Editor editor = prefs(user).edit();
        editor.putBoolean("power", effect.getDsOn());
        putProfile(editor, effect.getProfile(), route);
        editor.apply();
    }

    void saveRouteProfile(int user, int route, int profile) {
        if (!SpatialAudioProfile.isProfileAllowedForRoute(profile, route)) {
            return;
        }
        SharedPreferences.Editor editor = prefs(user).edit().putInt(routeKey(route), profile);
        if (route == SpatialAudioProfile.ROUTE_BLUETOOTH && profile < SpatialAudioProfile.ID) {
            editor.putInt(KEY_LAST_NON_SPATIAL_BT, profile);
        }
        editor.apply();
    }

    int getProfileForRoute(int user, int route, int profileCount) {
        int profile = prefs(user).getInt(routeKey(route), 0);
        if (profile >= 0 && profile < profileCount
                && SpatialAudioProfile.isProfileAllowedForRoute(profile, route)) {
            return profile;
        }
        return 0;
    }

    int getSavedRoute(int user, int fallbackRoute) {
        return prefs(user).getInt(KEY_ACTIVE_ROUTE, fallbackRoute);
    }

    void saveActiveRoute(int user, int route) {
        prefs(user).edit().putInt(KEY_ACTIVE_ROUTE, route).apply();
    }

    void resetRouteProfiles(int user, int currentRoute) {
        prefs(user).edit()
                .putInt("profile", 0)
                .putInt("last_non_spatial_profile", 0)
                .putInt(KEY_LAST_NON_SPATIAL_BT, 0)
                .putInt(KEY_ACTIVE_ROUTE, currentRoute)
                .putInt(routeKey(SpatialAudioProfile.ROUTE_SPEAKER), 0)
                .putInt(routeKey(SpatialAudioProfile.ROUTE_WIRED), 0)
                .putInt(routeKey(SpatialAudioProfile.ROUTE_BLUETOOTH), 0)
                .apply();
    }

    private static void putProfile(SharedPreferences.Editor editor, int profile, int route) {
        editor.putInt("profile", profile);
        editor.putInt(KEY_ACTIVE_ROUTE, route);
        if (profile >= 0 && profile < SpatialAudioProfile.ID) {
            editor.putInt("last_non_spatial_profile", profile);
            if (route == SpatialAudioProfile.ROUTE_BLUETOOTH) {
                editor.putInt(KEY_LAST_NON_SPATIAL_BT, profile);
            }
        }
        if (SpatialAudioProfile.isProfileAllowedForRoute(profile, route)) {
            editor.putInt(routeKey(route), profile);
        }
    }

    int lastNonSpatialProfile(int user, int profileCount) {
        SharedPreferences saved = prefs(user);
        int profile = saved.getInt(KEY_LAST_NON_SPATIAL_BT, 0);
        return profile >= 0 && profile < Math.min(SpatialAudioProfile.ID, profileCount)
                ? profile : 0;
    }

    void saveAll(DolbyAudioEffect effect, int user, int route) {
        SharedPreferences.Editor editor = prefs(user).edit();
        snapshot(effect, editor, route);
        editor.apply();
    }

    void restore(DolbyAudioEffect effect, int user, int currentRoute) {
        SharedPreferences saved = prefs(user);
        SharedPreferences defaults = prefs(-1);
        if (defaults.getInt("schema_version", 0) != SCHEMA_VERSION) return;
        // Match the OEM service's proven ordering and parameter subset. In particular,
        // do not replay virtualizer/leveler/enable parameters discovered by readback.
        effect.setDsOn(saved.getBoolean("power", defaults.getBoolean("power", true)));
        int count = Math.min(SpatialAudioProfile.count(), effect.getNumOfProfiles());
        for (int profile = 0; profile < count; profile++) {
            for (int param : PARAMETERS) {
                if (!isPersistedForProfile(profile, param)) continue;
                if (param == VIRTUALIZER_SPEAKER && effect.isMonoSpeaker()) continue;
                String key = key(profile, param);
                String encoded = saved.getString(key, defaults.getString(key, null));
                if (encoded == null) {
                    if (param == GEQ_ENABLE) {
                        try {
                            effect.setDapParameter(profile, GEQ_ENABLE, new int[]{1});
                        } catch (RuntimeException e) {
                            Log.w("DaxService", "Cannot enable GEQ for profile " + profile, e);
                        }
                    }
                    continue;
                }
                try {
                    JSONArray array = new JSONArray(encoded);
                    int length = param == GEQ_BAND_GAINS ? 20 : 1;
                    if (array.length() != length) continue;
                    int[] values = new int[length];
                    for (int i = 0; i < length; i++) values[i] = array.getInt(i);
                    if (param == GEQ_ENABLE && values[0] == 0) {
                        values[0] = 1;
                    }
                    effect.setDapParameter(profile, param, values);
                } catch (JSONException | RuntimeException e) {
                    Log.w("DaxService", "Cannot restore " + key, e);
                }
            }
        }
        // The decompiled OEM service lets SWDAP finish applying profile parameters
        // before selecting the active profile.
        SystemClock.sleep(300);
        int savedRoute = getSavedRoute(user, currentRoute);
        int savedProfile = saved.getInt("profile", defaults.getInt("profile", 0));
        if (savedRoute != currentRoute) {
            saveRouteProfile(user, savedRoute, savedProfile);
        }
        int profile = getProfileForRoute(user, currentRoute, count);
        if (savedRoute == currentRoute
                && !saved.contains(routeKey(currentRoute))
                && savedProfile >= 0
                && savedProfile < count
                && SpatialAudioProfile.isProfileAllowedForRoute(savedProfile, currentRoute)) {
            profile = savedProfile;
        }
        if (profile >= 0 && profile < count) {
            effect.setProfile(profile);
            saved.edit()
                    .putInt("profile", profile)
                    .putInt(KEY_ACTIVE_ROUTE, currentRoute)
                    .putInt(routeKey(currentRoute), profile)
                    .apply();
        }
    }

    private static boolean isPersistedForProfile(int profile, int param) {
        if (param == GEQ_BAND_GAINS
                || param == GEQ_ENABLE
                || param == VOLUME_LEVELER_ENABLE
                || param == VIRTUALIZER_SPEAKER
                || param == VIRTUALIZER_HEADPHONE) {
            return true;
        }
        if (param == DIALOG_ENHANCEMENT_ENABLE || param == DIALOG_ENHANCEMENT_AMOUNT) {
            return profile == 1 || profile == 3;
        }
        return param == IEQ_PRESET && (profile == 2 || profile == 3 || profile == SpatialAudioProfile.ID);
    }

    private static String key(int profile, int param) { return "profile_" + profile + "_" + param; }
}
