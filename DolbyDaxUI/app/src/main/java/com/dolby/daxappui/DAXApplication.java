package com.dolby.daxappui;

import com.dolby.dax.SpatialAudioProfile;

import android.app.Application;
import android.app.UiModeManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.support.v4.content.ContextCompat;
import android.support.v7.app.AppCompatDelegate;
import android.util.TypedValue;

public class DAXApplication extends Application {
    public static final String APPEARANCE_PREFERENCES = "appearance_preferences";
    public static final String APPEARANCE_MODE = "appearance_mode";
    public static final int APPEARANCE_DARK = 0;
    public static final int APPEARANCE_LIGHT = 1;
    public static final int APPEARANCE_SYSTEM = 2;
    public static final String APPEARANCE_THEME_COLOR = "appearance_theme_color";
    public static final int THEME_COLOR_PURPLE = 0;
    public static final int THEME_COLOR_OCEAN = 1;
    public static final int THEME_COLOR_EMERALD = 2;
    public static final int THEME_COLOR_AMBER = 3;
    public static final int THEME_COLOR_CRIMSON = 4;
    public static final int THEME_COLOR_MONOCHROME = 5;
    public static final String APPEARANCE_EQ_STYLE = "appearance_eq_style";
    public static final String APPEARANCE_SHOW_EQ_VALUES = "appearance_show_eq_values";
    public static final int EQ_STYLE_SPLINE_CURVE = 1;
    public static final int EQ_STYLE_PILL_SLIDERS = 2;
    public static final int EQ_STYLE_CAPSULE_BARS = 3;
    public static final int DEFAULT_EQ_STYLE = EQ_STYLE_SPLINE_CURVE;
    static DAXApplication mDAXApplication;

    public DAXApplication() {
        mDAXApplication = this;
    }

    public static DAXApplication getInstance() {
        return mDAXApplication;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        com.dolby.daxservice.DaxServiceStarter.start(this);
        if (Application.getProcessName().endsWith(":daxservice")) return;
        android.os.UserManager users = getSystemService(android.os.UserManager.class);
        if (users != null && !users.isUserUnlocked()) return;
        applyAppearanceMode(this, getSharedPreferences(APPEARANCE_PREFERENCES, MODE_PRIVATE)
                .getInt(APPEARANCE_MODE, APPEARANCE_DARK));
    }

    public static int getThemeOverlayResId(int themeColor) {
        switch (themeColor) {
            case THEME_COLOR_PURPLE:
                return R.style.ThemeOverlay_Dolby_Purple;
            case THEME_COLOR_OCEAN:
                return R.style.ThemeOverlay_Dolby_Ocean;
            case THEME_COLOR_EMERALD:
                return R.style.ThemeOverlay_Dolby_Emerald;
            case THEME_COLOR_AMBER:
                return R.style.ThemeOverlay_Dolby_Amber;
            case THEME_COLOR_CRIMSON:
                return R.style.ThemeOverlay_Dolby_Crimson;
            case THEME_COLOR_MONOCHROME:
            default:
                return R.style.ThemeOverlay_Dolby_Monochrome;
        }
    }

    public static int resolveThemeColor(Context context, int attrResId, int fallbackColorResId) {
        if (context != null) {
            TypedValue typedValue = new TypedValue();
            if (context.getTheme().resolveAttribute(attrResId, typedValue, true)) {
                if (typedValue.type >= TypedValue.TYPE_FIRST_COLOR_INT
                        && typedValue.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                    return typedValue.data;
                }
                if (typedValue.resourceId != 0) {
                    return ContextCompat.getColor(context, typedValue.resourceId);
                }
            }
            return ContextCompat.getColor(context, fallbackColorResId);
        }
        return 0;
    }

    public static boolean isDarkSurface(Context context) {
        int surface = resolveThemeColor(context, R.attr.m3Surface, R.color.m3Surface);
        double luma = (0.299 * android.graphics.Color.red(surface))
                + (0.587 * android.graphics.Color.green(surface))
                + (0.114 * android.graphics.Color.blue(surface));
        return luma < 128.0;
    }

    public static int resolveSelectedContainerColor(Context context, int darkMonochromeColor, int lightMonochromeColor) {
        int savedThemeColor = context.getSharedPreferences(APPEARANCE_PREFERENCES, MODE_PRIVATE)
                .getInt(APPEARANCE_THEME_COLOR, THEME_COLOR_MONOCHROME);
        if (savedThemeColor == THEME_COLOR_MONOCHROME) {
            return isDarkSurface(context) ? darkMonochromeColor : lightMonochromeColor;
        }
        return resolveThemeColor(context, R.attr.m3PrimaryContainer, R.color.m3PrimaryContainer);
    }

    public static void applyAppearanceMode(Context context, int mode) {
        if (mode == APPEARANCE_LIGHT) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        } else if (mode == APPEARANCE_SYSTEM) {
            AppCompatDelegate.setDefaultNightMode(systemUsesDarkTheme(context)
                    ? AppCompatDelegate.MODE_NIGHT_YES
                    : AppCompatDelegate.MODE_NIGHT_NO);
        } else {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        }
    }

    public static boolean systemUsesDarkTheme(Context context) {
        UiModeManager uiModeManager = (UiModeManager) context.getSystemService(Context.UI_MODE_SERVICE);
        return uiModeManager != null && uiModeManager.getNightMode() == UiModeManager.MODE_NIGHT_YES;
    }

    public String getProductVersion() {
        try {
            return getPackageManager().getPackageInfo("com.dolby.daxappui", 16384).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            e.printStackTrace();
            return null;
        }
    }

    public String[] getProfileNames() {
        if (SpatialAudioProfile.isSupported()) {
            return new String[]{getString(R.string.spatial_audio), getString(R.string.dynamic), getString(R.string.movie), getString(R.string.music), getString(R.string.custom)};
        }
        return new String[]{getString(R.string.dynamic), getString(R.string.movie), getString(R.string.music), getString(R.string.custom)};
    }

    public static float getIeqViewWidth(Context context) {
        Resources resources = context.getResources();
        int windowWidth = Math.round(resources.getConfiguration().screenWidthDp
                * resources.getDisplayMetrics().density);
        int spacing = resources.getDimensionPixelOffset(R.dimen.ieq_margin_start)
                + resources.getDimensionPixelOffset(R.dimen.ieq_margin_end)
                + resources.getDimensionPixelOffset(R.dimen.ieq_horizontal_spacing_normal) * 2
                + resources.getDimensionPixelOffset(R.dimen.ieq_horizontal_spacing_off) * 3;
        return Math.max(0, windowWidth - spacing) / 4.0f;
    }
}
