package com.dolby.daxservice;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.IHwBinder;
import android.util.Log;
import com.dolby.dax.DolbyAudioEffect;
import com.dolby.dax.SpatialAudioProfile;
import android.media.Spatializer;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import java.util.ArrayList;
import java.util.List;
import vendor.dolby.hardware.dms.V2_0.IDms;
import vendor.dolby.hardware.dms.V2_0.IDmsCallbacks;

/** DAX backend hosted by the UI APK; the ROM supplies the native DMS implementation. */
public final class DaxService extends Service {
    private static final String TAG = "DaxService";
    public static final String PERMISSION = "com.dolby.permission.DOLBY_UPDATE_BROADCAST";
    public static final String ACTION_PROFILE_SELECTED = "com.dolby.daxservice.ACTION_PROFILE_SELECTED";
    public static final String ACTION_RESET_PROFILES = "com.dolby.daxservice.ACTION_RESET_PROFILES";
    public static final String EXTRA_PROFILE = "profile";
    public static final String EXTRA_ROUTE = "route";
    private HandlerThread thread;
    private Handler handler;
    private AudioServerWatchDog watchdog;
    private DaxSettings settings;
    private IDms dms;
    private IDmsCallbacks callbacks;
    private IHwBinder.DeathRecipient deathRecipient;
    private DolbyAudioEffect effect;
    private Spatializer spatializer;
    private AudioManager deviceAudioManager;
    private boolean bluetoothAudioConnected;
    private int activeMediaRoute = SpatialAudioProfile.ROUTE_SPEAKER;
    private final AudioDeviceCallback audioDeviceCallback = new AudioDeviceCallback() {
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] devices) {
            onAudioDevicesChanged();
        }
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] devices) {
            onAudioDevicesChanged();
        }
    };
    private final AudioManager.AudioPlaybackCallback audioPlaybackCallback =
            new AudioManager.AudioPlaybackCallback() {
        @Override public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs) {
            if (!stopped && effect != null) {
                handler.post(routeCheckTask);
            }
        }
    };
    private final Spatializer.OnSpatializerStateChangedListener spatialListener =
            new Spatializer.OnSpatializerStateChangedListener() {
        @Override public void onSpatializerEnabledChanged(Spatializer source, boolean enabled) {
            if (source != spatializer) return;
            handler.removeCallbacks(spatialDisabledTask);
            handler.removeCallbacks(spatialSyncTask);
            if (enabled) {
                syncSpatialProfile();
                scheduleSpatialSyncRetry();
            } else {
                // Let output-device removal settle before deciding this was a user switch-off.
                handler.postDelayed(spatialDisabledTask, 250);
            }
        }
        @Override public void onSpatializerAvailableChanged(Spatializer source, boolean available) {
            if (source == spatializer && available) {
                syncSpatialProfile();
                scheduleSpatialSyncRetry();
            }
        }
    };
    private int user;
    private volatile int generation;
    private volatile boolean restoring;
    private volatile boolean stopped;
    private boolean systemReceiverRegistered;
    private boolean reloadReceiverRegistered;
    private final Runnable connectTask = this::connect;
    private final Runnable spatialDisabledTask = () -> syncSpatialProfile(true);
    private final Runnable spatialSyncTask = () -> syncSpatialProfile(false);
    private final Runnable routeCheckTask = this::checkAudioRouteTransition;

    public static void notifyProfileSelected(Context context, int profile, int route) {
        if (context == null) return;
        try {
            context.startService(new Intent(context, DaxService.class)
                    .setAction(ACTION_PROFILE_SELECTED)
                    .putExtra(EXTRA_PROFILE, profile)
                    .putExtra(EXTRA_ROUTE, route));
        } catch (RuntimeException e) {
            Log.w(TAG, "Unable to notify profile selection", e);
        }
    }

    public static void notifyResetAllProfiles(Context context) {
        if (context == null) return;
        try {
            context.startService(new Intent(context, DaxService.class)
                    .setAction(ACTION_RESET_PROFILES));
        } catch (RuntimeException e) {
            Log.w(TAG, "Unable to notify profile reset", e);
        }
    }

    private final BroadcastReceiver systemReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (stopped) return;
            String action = intent.getAction();
            if ("android.intent.action.USER_SWITCHED".equals(action)) {
                int nextUser = intent.getIntExtra("android.intent.extra.user_handle", -1);
                if (nextUser < 0 || nextUser == user) return;
                saveCurrent();
                generation++;
                user = nextUser;
                reconnect();
            } else if ("android.intent.action.USER_REMOVED".equals(action)) {
                int removed = intent.getIntExtra("android.intent.extra.user_handle", -1);
                if (removed >= 0 && removed != user) settings.remove(removed);
            } else if (Intent.ACTION_SHUTDOWN.equals(action)) {
                saveCurrent();
                stopped = true;
                cleanup();
            }
        }
    };

    private final BroadcastReceiver reloadReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!stopped) reconnect();
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        thread = new HandlerThread("DolbyDaxBackend");
        thread.start();
        handler = new Handler(thread.getLooper());
        settings = new DaxSettings(this);
        IntentFilter filter = new IntentFilter();
        filter.addAction("android.intent.action.USER_SWITCHED");
        filter.addAction("android.intent.action.USER_REMOVED");
        filter.addAction(Intent.ACTION_SHUTDOWN);
        PlatformUsers.registerSystemReceiver(this, systemReceiver, filter, handler);
        systemReceiverRegistered = true;
        IntentFilter reloadFilter = new IntentFilter("com.dolby.intent.ACTION_RELOAD_TUNING");
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(reloadReceiver, reloadFilter, PERMISSION, handler, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(reloadReceiver, reloadFilter, PERMISSION, handler);
        }
        reloadReceiverRegistered = true;
        handler.post(() -> {
            watchdog = new AudioServerWatchDog(handler, () -> {
                reconnect();
                PlatformUsers.sendToUser(this, new Intent("audio_server_restarted"), user);
            });
            watchdog.start();
            connect();
        });
    }

    private void connect() {
        if (stopped) return;
        handler.removeCallbacks(connectTask);
        disconnect();
        final int connection = ++generation;
        try {
            user = PlatformUsers.currentUser();
            dms = IDms.getService();
            if (dms == null) throw new IllegalStateException("DMS is not ready");
            deathRecipient = cookie -> handler.post(() -> {
                if (!stopped && connection == generation) reconnect();
            });
            if (!dms.linkToDeath(deathRecipient, connection)) {
                throw new IllegalStateException("Cannot watch DMS binder");
            }
            effect = new DolbyAudioEffect(-1, 0);
            int currentRoute = SpatialAudioProfile.getActiveMediaRoute(this);
            // Restore with temporary control; the UI keeps its normal priority afterwards.
            restoring = true;
            DolbyAudioEffect control = null;
            try {
                control = new DolbyAudioEffect(1, 0);
                if (!control.hasControl()) throw new IllegalStateException("Cannot restore Dolby settings");
                boolean firstStart = !settings.hasSavedProfile(user);
                int initialProfile = 0;
                // The OEM service only captures native defaults on first run. Replaying
                // every queried value while SWDAP is coming up can crash the vendor HAL.
                boolean capturedNativeDefaults = settings.initialize(control, user, currentRoute);
                if (firstStart) settings.initializeSelection(control, user, initialProfile, currentRoute);
                else if (!capturedNativeDefaults) settings.restore(control, user, currentRoute);
            } finally {
                if (control != null) control.release();
                restoring = false;
            }
            callbacks = new IDmsCallbacks.Stub() {
                @Override public void onDapParamUpdate(ArrayList<Byte> params) {
                    if (stopped || restoring || params == null || params.size() < 8) return;
                    byte[] data = new byte[params.size()];
                    for (int i = 0; i < data.length; i++) {
                        if (params.get(i) == null) return;
                        data[i] = params.get(i);
                    }
                    DapUpdate update = DapUpdate.decode(data);
                    if (update != null) handler.post(() -> {
                        if (!stopped && connection == generation) onUpdate(update);
                    });
                }
            };
            dms.registerClient(callbacks, 0, callbacks.hashCode());
            activeMediaRoute = currentRoute;
            bluetoothAudioConnected = SpatialAudioProfile.isBluetoothAudioConnected(this);
            settings.saveSelection(effect, user, activeMediaRoute);
            deviceAudioManager = getSystemService(AudioManager.class);
            if (deviceAudioManager != null) {
                deviceAudioManager.registerAudioDeviceCallback(audioDeviceCallback, handler);
                deviceAudioManager.registerAudioPlaybackCallback(audioPlaybackCallback, handler);
            }
            if (SpatialAudioProfile.isSupported()) {
                spatializer = SpatialAudioProfile.getSpatializer(this);
                spatializer.addOnSpatializerStateChangedListener(handler::post, spatialListener);
                if (activeMediaRoute != SpatialAudioProfile.ROUTE_BLUETOOTH
                        && effect.getProfile() == SpatialAudioProfile.ID) {
                    switchToRouteProfile(activeMediaRoute);
                } else if (activeMediaRoute == SpatialAudioProfile.ROUTE_BLUETOOTH
                        && effect.getDsOn()
                        && SpatialAudioProfile.isEnabledForActiveBluetoothDevice(this)) {
                    syncSpatialProfile();
                } else {
                    applySpatialProfile();
                }
            }
            // Initial synchronization after restoration and after every reconnection.
            sendUpdate("profile_change", effect.getProfile());
            sendUpdate("ds_state_change", effect.getDsOn() ? 1 : 0);
            Log.i(TAG, "Dolby backend connected for user " + user + " route=" + activeMediaRoute);
        } catch (Exception | LinkageError e) {
            Log.w(TAG, "Dolby backend not ready; retrying in one second", e);
            disconnect();
            handler.postDelayed(connectTask, 1000);
        }
    }

    private void onUpdate(DapUpdate update) {
        if (effect == null) return;
        try {
            if (!"ds_state_change".equals(update.event)
                    && (!SpatialAudioProfile.isVisible(update.value)
                    || update.value >= effect.getNumOfProfiles())) return;
            if ("profile_change".equals(update.event)) {
                if (effect.getProfile() != update.value) return;
                if (update.value == SpatialAudioProfile.ID
                        && activeMediaRoute != SpatialAudioProfile.ROUTE_BLUETOOTH) {
                    switchToRouteProfile(activeMediaRoute);
                    return;
                }
                // Profile commands already apply their spatial state at the source.
                // A delayed HAL echo is a notification, not another user command:
                // replaying it can undo a newer change made in Bluetooth Settings.
            }
            if ("ds_state_change".equals(update.event)) {
                boolean powered = effect.getDsOn();
                if (powered != (update.value > 0)) return;
                handler.removeCallbacks(spatialDisabledTask);
                if (!powered) {
                    handler.removeCallbacks(spatialSyncTask);
                }
                SpatialAudioProfile.applyDolbyPower(this, effect);
            }
            settings.save(effect, user, update, activeMediaRoute);
            sendUpdate(update.event, update.value);
        } catch (RuntimeException e) {
            Log.w(TAG, "Cannot process Dolby parameter update", e);
            reconnect();
        }
    }

    private void onAudioDevicesChanged() {
        if (stopped || effect == null) return;
        checkAudioRouteTransition();
        handler.removeCallbacks(routeCheckTask);
        handler.postDelayed(routeCheckTask, 200);
    }

    private void checkAudioRouteTransition() {
        if (stopped || effect == null) return;
        boolean connected = SpatialAudioProfile.isBluetoothAudioConnected(this);
        int newRoute = SpatialAudioProfile.getActiveMediaRoute(this);
        int oldRoute = activeMediaRoute;
        boolean routeChanged = newRoute != oldRoute;
        boolean btChanged = connected != bluetoothAudioConnected;
        bluetoothAudioConnected = connected;
        if (routeChanged) {
            handler.removeCallbacks(spatialDisabledTask);
            handler.removeCallbacks(spatialSyncTask);
            try {
                int currentProfile = effect.getProfile();
                settings.saveRouteProfile(user, oldRoute, currentProfile);
            } catch (RuntimeException e) {
                Log.w(TAG, "Cannot save outgoing route profile for route " + oldRoute, e);
            }
            activeMediaRoute = newRoute;
            switchToRouteProfile(newRoute);
            return;
        }
        try {
            if (newRoute != SpatialAudioProfile.ROUTE_BLUETOOTH
                    && effect.getProfile() == SpatialAudioProfile.ID) {
                switchToRouteProfile(newRoute);
                return;
            }
            if (newRoute == SpatialAudioProfile.ROUTE_BLUETOOTH
                    && SpatialAudioProfile.isSupported()
                    && effect.getDsOn()
                    && effect.getProfile() != SpatialAudioProfile.ID
                    && SpatialAudioProfile.isEnabledForActiveBluetoothDevice(this)) {
                syncSpatialProfile();
                return;
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Cannot query profile on audio route change", e);
        }
        if (btChanged) {
            applySpatialProfile();
        }
    }

    private void switchToRouteProfile(int route) {
        if (stopped || effect == null) return;
        try {
            int target = settings.getProfileForRoute(user, route, effect.getNumOfProfiles());
            if (route == SpatialAudioProfile.ROUTE_BLUETOOTH
                    && target != SpatialAudioProfile.ID
                    && effect.getDsOn()
                    && SpatialAudioProfile.isEnabledForActiveBluetoothDevice(this)) {
                target = SpatialAudioProfile.ID;
            }
            int current = effect.getProfile();
            if (current != target) {
                DolbyAudioEffect control = new DolbyAudioEffect(1, 0);
                try {
                    if (!control.hasControl()) {
                        Log.w(TAG, "Cannot switch to route " + route + " profile: Dolby control unavailable");
                        return;
                    }
                    control.setProfile(target);
                    if (control.getDsOn()) {
                        SpatialAudioProfile.apply(this, target, true);
                    } else {
                        SpatialAudioProfile.applyDolbyPower(this, control);
                    }
                    settings.saveSelection(control, user, route);
                    sendUpdate("profile_change", target);
                } finally {
                    control.release();
                }
            } else {
                applySpatialProfile();
                settings.saveSelection(effect, user, route);
                sendUpdate("profile_change", target);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Cannot switch to route " + route + " profile", e);
        }
    }

    private void applySpatialProfile() {
        if (stopped || effect == null || spatializer == null) return;
        try {
            if (effect.getDsOn()) SpatialAudioProfile.apply(this, effect.getProfile(), true);
            else SpatialAudioProfile.applyDolbyPower(this, effect);
        } catch (RuntimeException e) {
            Log.w(TAG, "Cannot apply Spatial Audio connection state", e);
        }
    }

    private void scheduleSpatialSyncRetry() {
        if (stopped || effect == null || spatializer == null) return;
        try {
            if (spatializer.isEnabled()
                    && (!effect.getDsOn() || effect.getProfile() != SpatialAudioProfile.ID)) {
                handler.removeCallbacks(spatialSyncTask);
                handler.postDelayed(spatialSyncTask, 250);
            }
        } catch (RuntimeException ignored) {}
    }

    private void syncSpatialProfile() {
        syncSpatialProfile(false);
    }

    private void syncSpatialProfile(boolean restoreOnDisable) {
        if (stopped || effect == null || spatializer == null) return;
        try {
            if (!SpatialAudioProfile.isBluetoothMediaRouteActive(this)) {
                if (effect.getProfile() == SpatialAudioProfile.ID) {
                    switchToRouteProfile(SpatialAudioProfile.getActiveMediaRoute(this));
                } else if (spatializer.isEnabled()) {
                    applySpatialProfile();
                }
                return;
            }
            boolean enabled = spatializer.isEnabled();
            // A speaker/wired route may be spatialized while an idle BT device is
            // connected. That must not select the Bluetooth-only Dolby profile.
            if (enabled && !SpatialAudioProfile.isEnabledForActiveBluetoothDevice(this)) return;
            int current = effect.getProfile();
            // Route loss (including a temporary call route) is not a user switch-off.
            if (!enabled && (!effect.getDsOn() || !restoreOnDisable || !spatializer.isAvailable()
                    || current != SpatialAudioProfile.ID)) return;
            int target = enabled ? SpatialAudioProfile.ID
                    : settings.lastNonSpatialProfile(user, effect.getNumOfProfiles());
            if (activeMediaRoute != SpatialAudioProfile.ROUTE_BLUETOOTH) {
                settings.saveRouteProfile(user, activeMediaRoute, current);
                activeMediaRoute = SpatialAudioProfile.ROUTE_BLUETOOTH;
            }
            if (current == target && (!enabled || effect.getDsOn())) {
                settings.saveSelection(effect, user, SpatialAudioProfile.ROUTE_BLUETOOTH);
                return;
            }
            // The observer handle has low priority; take control only for this transition.
            DolbyAudioEffect control = new DolbyAudioEffect(1, 0);
            try {
                if (!control.hasControl()) {
                    Log.w(TAG, "Cannot synchronize Spatial Audio: Dolby control unavailable");
                    return;
                }
                // Capture the source profile before a system-originated transition.
                settings.saveSelection(control, user, SpatialAudioProfile.ROUTE_BLUETOOTH);
                if (enabled && !control.getDsOn()) control.setDsOn(true);
                if (control.getProfile() != target) {
                    control.setProfile(target);
                }
                if ((enabled && !control.getDsOn()) || control.getProfile() != target) {
                    Log.w(TAG, "Dolby did not accept the system Spatial Audio selection");
                    return;
                }
                if (!enabled) {
                    SpatialAudioProfile.apply(this, target, control.getDsOn());
                }
                // Do not rely on the vendor HAL echoing writes to its callback client.
                settings.saveSelection(control, user, SpatialAudioProfile.ROUTE_BLUETOOTH);
                sendUpdate("ds_state_change", control.getDsOn() ? 1 : 0);
                sendUpdate("profile_change", target);
            } finally {
                control.release();
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Cannot synchronize Spatial Audio profile", e);
        }
    }

    private void sendUpdate(String event, int value) {
        PlatformUsers.sendToUser(this, new Intent(DapUpdate.ACTION)
                .putExtra(DapUpdate.EVENT, event).putExtra(DapUpdate.VALUE, value), user);
    }

    private void reconnect() {
        generation++;
        disconnect();
        handler.removeCallbacks(connectTask);
        if (!stopped) handler.postDelayed(connectTask, 1000);
    }

    private void saveCurrent() {
        if (effect == null) return;
        try { settings.saveAll(effect, user, activeMediaRoute); }
        catch (RuntimeException e) { Log.w(TAG, "Cannot snapshot Dolby settings", e); }
    }

    private void disconnect() {
        handler.removeCallbacks(spatialDisabledTask);
        handler.removeCallbacks(spatialSyncTask);
        handler.removeCallbacks(routeCheckTask);
        if (deviceAudioManager != null) {
            deviceAudioManager.unregisterAudioDeviceCallback(audioDeviceCallback);
            deviceAudioManager.unregisterAudioPlaybackCallback(audioPlaybackCallback);
            deviceAudioManager = null;
        }
        if (spatializer != null) {
            try { spatializer.removeOnSpatializerStateChangedListener(spatialListener); }
            catch (RuntimeException e) { Log.d(TAG, "Spatializer listener already disconnected"); }
            spatializer = null;
        }
        if (dms != null) {
            try {
                if (callbacks != null) dms.unregisterClient(callbacks, 0, callbacks.hashCode());
            } catch (Exception e) { Log.d(TAG, "DMS callback already disconnected"); }
            try {
                if (deathRecipient != null) dms.unlinkToDeath(deathRecipient);
            } catch (Exception e) { Log.d(TAG, "DMS death recipient already disconnected"); }
        }
        callbacks = null;
        deathRecipient = null;
        dms = null;
        if (effect != null) {
            try { effect.release(); }
            catch (RuntimeException e) { Log.d(TAG, "Dolby effect already released"); }
            effect = null;
        }
    }

    private void cleanup() {
        generation++;
        if (watchdog != null) watchdog.stop();
        handler.removeCallbacksAndMessages(null);
        disconnect();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && handler != null) {
            String action = intent.getAction();
            if (ACTION_PROFILE_SELECTED.equals(action)) {
                final int profile = intent.getIntExtra(EXTRA_PROFILE, -1);
                final int route = intent.getIntExtra(EXTRA_ROUTE, -1);
                handler.post(() -> {
                    if (stopped || !SpatialAudioProfile.isProfileAllowedForRoute(profile, route)) return;
                    settings.saveRouteProfile(user, route, profile);
                    if (route == activeMediaRoute) {
                        settings.saveActiveRoute(user, route);
                    }
                });
            } else if (ACTION_RESET_PROFILES.equals(action)) {
                handler.post(() -> {
                    if (stopped) return;
                    int route = SpatialAudioProfile.getActiveMediaRoute(this);
                    activeMediaRoute = route;
                    settings.resetRouteProfiles(user, route);
                    if (effect != null) {
                        applySpatialProfile();
                    }
                });
            }
        }
        return START_STICKY;
    }
    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        stopped = true;
        if (systemReceiverRegistered) unregisterReceiver(systemReceiver);
        if (reloadReceiverRegistered) unregisterReceiver(reloadReceiver);
        handler.post(() -> {
            saveCurrent();
            cleanup();
            thread.quitSafely();
        });
        super.onDestroy();
    }
}
