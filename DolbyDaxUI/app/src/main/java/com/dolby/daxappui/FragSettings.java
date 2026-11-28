package com.dolby.daxappui;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Switch;
import android.widget.TextView;

public class FragSettings extends Fragment {
    private TextView mThemeSystem;
    private TextView mThemeLight;
    private TextView mThemeDark;
    private TextView mThemePurple;
    private TextView mThemeOcean;
    private TextView mThemeEmerald;
    private TextView mThemeAmber;
    private TextView mThemeCrimson;
    private TextView mThemeMonochrome;
    private TextView mEqSplineCurve;
    private TextView mEqPillSliders;
    private TextView mEqCapsuleBars;
    private Switch mHideLauncherSwitch;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.frag_settings, container, false);

        this.mThemeSystem = root.findViewById(R.id.themeModeSystem);
        this.mThemeLight = root.findViewById(R.id.themeModeLight);
        this.mThemeDark = root.findViewById(R.id.themeModeDark);

        if (this.mThemeSystem != null) {
            this.mThemeSystem.setOnClickListener(v -> selectAppearanceMode(DAXApplication.APPEARANCE_SYSTEM));
        }
        if (this.mThemeLight != null) {
            this.mThemeLight.setOnClickListener(v -> selectAppearanceMode(DAXApplication.APPEARANCE_LIGHT));
        }
        if (this.mThemeDark != null) {
            this.mThemeDark.setOnClickListener(v -> selectAppearanceMode(DAXApplication.APPEARANCE_DARK));
        }

        this.mThemePurple = root.findViewById(R.id.themeColorPurple);
        this.mThemeOcean = root.findViewById(R.id.themeColorOcean);
        this.mThemeEmerald = root.findViewById(R.id.themeColorEmerald);
        this.mThemeAmber = root.findViewById(R.id.themeColorAmber);
        this.mThemeCrimson = root.findViewById(R.id.themeColorCrimson);
        this.mThemeMonochrome = root.findViewById(R.id.themeColorMonochrome);

        if (this.mThemePurple != null) {
            this.mThemePurple.setOnClickListener(v -> selectThemeColor(DAXApplication.THEME_COLOR_PURPLE));
        }
        if (this.mThemeOcean != null) {
            this.mThemeOcean.setOnClickListener(v -> selectThemeColor(DAXApplication.THEME_COLOR_OCEAN));
        }
        if (this.mThemeEmerald != null) {
            this.mThemeEmerald.setOnClickListener(v -> selectThemeColor(DAXApplication.THEME_COLOR_EMERALD));
        }
        if (this.mThemeAmber != null) {
            this.mThemeAmber.setOnClickListener(v -> selectThemeColor(DAXApplication.THEME_COLOR_AMBER));
        }
        if (this.mThemeCrimson != null) {
            this.mThemeCrimson.setOnClickListener(v -> selectThemeColor(DAXApplication.THEME_COLOR_CRIMSON));
        }
        if (this.mThemeMonochrome != null) {
            this.mThemeMonochrome.setOnClickListener(v -> selectThemeColor(DAXApplication.THEME_COLOR_MONOCHROME));
        }

        this.mEqSplineCurve = root.findViewById(R.id.eqStyleSplineCurve);
        this.mEqPillSliders = root.findViewById(R.id.eqStylePillSliders);
        this.mEqCapsuleBars = root.findViewById(R.id.eqStyleCapsuleBars);

        if (this.mEqSplineCurve != null) {
            this.mEqSplineCurve.setOnClickListener(v -> selectEqStyle(DAXApplication.EQ_STYLE_SPLINE_CURVE));
        }
        if (this.mEqPillSliders != null) {
            this.mEqPillSliders.setOnClickListener(v -> selectEqStyle(DAXApplication.EQ_STYLE_PILL_SLIDERS));
        }
        if (this.mEqCapsuleBars != null) {
            this.mEqCapsuleBars.setOnClickListener(v -> selectEqStyle(DAXApplication.EQ_STYLE_CAPSULE_BARS));
        }

        View hideLauncherCard = root.findViewById(R.id.settingsHideLauncherCard);
        this.mHideLauncherSwitch = root.findViewById(R.id.settingsHideLauncherSwitch);
        if (hideLauncherCard != null && this.mHideLauncherSwitch != null) {
            hideLauncherCard.setOnClickListener(v -> this.mHideLauncherSwitch.toggle());
        }

        View exploreRow = root.findViewById(R.id.settingsExploreRow);
        String productVersion = DAXApplication.getInstance().getProductVersion();
        boolean isDs1 = productVersion != null && productVersion.startsWith("DS1");
        if (isDs1) {
            if (exploreRow != null) {
                exploreRow.setVisibility(View.GONE);
            }
        } else if (exploreRow != null) {
            exploreRow.setOnClickListener(v -> {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).openExploreDolby();
                }
            });
        }

        View resetRow = root.findViewById(R.id.settingsResetRow);
        if (resetRow != null) {
            resetRow.setOnClickListener(v -> {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).showResetConfirmationDialog();
                }
            });
        }

        syncState();
        return root;
    }

    @Override
    public void onResume() {
        super.onResume();
        syncState();
    }

    private void syncState() {
        Context ctx = getContext();
        if (ctx == null) {
            return;
        }
        int savedMode = ctx.getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, Context.MODE_PRIVATE)
                .getInt(DAXApplication.APPEARANCE_MODE, DAXApplication.APPEARANCE_DARK);
        updateThemeChips(ctx, savedMode);

        int savedThemeColor = ctx.getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, Context.MODE_PRIVATE)
                .getInt(DAXApplication.APPEARANCE_THEME_COLOR, DAXApplication.THEME_COLOR_MONOCHROME);
        updateThemeColorChips(ctx, savedThemeColor);

        int savedEqStyle = normalizeEqStyle(ctx.getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, Context.MODE_PRIVATE)
                .getInt(DAXApplication.APPEARANCE_EQ_STYLE, DAXApplication.DEFAULT_EQ_STYLE));
        updateEqStyleChips(ctx, savedEqStyle);

        if (this.mHideLauncherSwitch != null) {
            final ComponentName aliasComponent = new ComponentName(ctx, "com.dolby.daxappui.MainActivityLauncherAlias");
            int enabledState = ctx.getPackageManager().getComponentEnabledSetting(aliasComponent);
            this.mHideLauncherSwitch.setOnCheckedChangeListener(null);
            this.mHideLauncherSwitch.setChecked(enabledState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED);
            this.mHideLauncherSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
                int newState = isChecked
                        ? PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                        : PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
                ctx.getPackageManager().setComponentEnabledSetting(aliasComponent, newState, PackageManager.DONT_KILL_APP);
            });
        }
    }

    private void updateThemeChips(Context ctx, int mode) {
        updateChip(ctx, this.mThemeSystem, mode == DAXApplication.APPEARANCE_SYSTEM);
        updateChip(ctx, this.mThemeLight, mode == DAXApplication.APPEARANCE_LIGHT);
        updateChip(ctx, this.mThemeDark, mode == DAXApplication.APPEARANCE_DARK);
    }

    private void updateThemeColorChips(Context ctx, int themeColor) {
        updateChip(ctx, this.mThemePurple, themeColor == DAXApplication.THEME_COLOR_PURPLE);
        updateChip(ctx, this.mThemeOcean, themeColor == DAXApplication.THEME_COLOR_OCEAN);
        updateChip(ctx, this.mThemeEmerald, themeColor == DAXApplication.THEME_COLOR_EMERALD);
        updateChip(ctx, this.mThemeAmber, themeColor == DAXApplication.THEME_COLOR_AMBER);
        updateChip(ctx, this.mThemeCrimson, themeColor == DAXApplication.THEME_COLOR_CRIMSON);
        updateChip(ctx, this.mThemeMonochrome, themeColor == DAXApplication.THEME_COLOR_MONOCHROME);
    }

    private void updateChip(Context ctx, TextView chip, boolean selected) {
        if (chip == null) {
            return;
        }
        chip.setSelected(selected);
        float density = ctx.getResources().getDisplayMetrics().density;
        float radiusPx = 10.0f * density;
        int strokePx = Math.max(1, Math.round(density));

        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.RECTANGLE);
        shape.setCornerRadius(radiusPx);

        if (selected) {
            int fillColor = DAXApplication.resolveSelectedContainerColor(ctx, 0xFF333333, 0xFFD2D2D2);
            shape.setColor(fillColor);
            chip.setTextColor(DAXApplication.resolveThemeColor(ctx, R.attr.m3OnPrimaryContainer, R.color.m3OnPrimaryContainer));
        } else {
            shape.setColor(Color.TRANSPARENT);
            int outlineColor = DAXApplication.resolveThemeColor(ctx, R.attr.m3OutlineVariant, R.color.m3OutlineVariant);
            shape.setStroke(strokePx, outlineColor);
            chip.setTextColor(DAXApplication.resolveThemeColor(ctx, R.attr.m3OnSurfaceVariant, R.color.m3OnSurfaceVariant));
        }

        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setCornerRadius(radiusPx);
        mask.setColor(Color.WHITE);

        int rippleColor = DAXApplication.resolveThemeColor(ctx, android.R.attr.colorControlHighlight, R.color.m3OutlineVariant);
        chip.setBackground(new RippleDrawable(ColorStateList.valueOf(rippleColor), shape, mask));
    }

    private void selectAppearanceMode(int mode) {
        Context ctx = getContext();
        if (ctx == null) {
            return;
        }
        int currentMode = ctx.getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, Context.MODE_PRIVATE)
                .getInt(DAXApplication.APPEARANCE_MODE, DAXApplication.APPEARANCE_DARK);
        if (currentMode == mode) {
            return;
        }
        ctx.getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, Context.MODE_PRIVATE)
                .edit()
                .putInt(DAXApplication.APPEARANCE_MODE, mode)
                .apply();
        updateThemeChips(ctx, mode);
        if (getActivity() != null) {
            DAXApplication.applyAppearanceMode(getActivity(), mode);
            getActivity().recreate();
        }
    }

    private void selectThemeColor(int themeColor) {
        Context ctx = getContext();
        if (ctx == null) {
            return;
        }
        int currentColor = ctx.getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, Context.MODE_PRIVATE)
                .getInt(DAXApplication.APPEARANCE_THEME_COLOR, DAXApplication.THEME_COLOR_MONOCHROME);
        if (currentColor == themeColor) {
            return;
        }
        ctx.getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, Context.MODE_PRIVATE)
                .edit()
                .putInt(DAXApplication.APPEARANCE_THEME_COLOR, themeColor)
                .apply();
        updateThemeColorChips(ctx, themeColor);
        if (getActivity() != null) {
            getActivity().recreate();
        }
    }

    private static int normalizeEqStyle(int eqStyle) {
        if (eqStyle == DAXApplication.EQ_STYLE_SPLINE_CURVE
                || eqStyle == DAXApplication.EQ_STYLE_PILL_SLIDERS
                || eqStyle == DAXApplication.EQ_STYLE_CAPSULE_BARS) {
            return eqStyle;
        }
        return DAXApplication.DEFAULT_EQ_STYLE;
    }

    private void updateEqStyleChips(Context ctx, int eqStyle) {
        int normalized = normalizeEqStyle(eqStyle);
        updateChip(ctx, this.mEqSplineCurve, normalized == DAXApplication.EQ_STYLE_SPLINE_CURVE);
        updateChip(ctx, this.mEqPillSliders, normalized == DAXApplication.EQ_STYLE_PILL_SLIDERS);
        updateChip(ctx, this.mEqCapsuleBars, normalized == DAXApplication.EQ_STYLE_CAPSULE_BARS);
    }

    private void selectEqStyle(int eqStyle) {
        Context ctx = getContext();
        if (ctx == null) {
            return;
        }
        int currentStyle = normalizeEqStyle(ctx.getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, Context.MODE_PRIVATE)
                .getInt(DAXApplication.APPEARANCE_EQ_STYLE, DAXApplication.DEFAULT_EQ_STYLE));
        if (currentStyle == eqStyle) {
            return;
        }
        ctx.getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, Context.MODE_PRIVATE)
                .edit()
                .putInt(DAXApplication.APPEARANCE_EQ_STYLE, eqStyle)
                .apply();
        updateEqStyleChips(ctx, eqStyle);
    }
}
