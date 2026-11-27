package com.dolby.daxappui;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.PorterDuff;
import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.util.Log;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import com.dolby.dax.DolbyAudioEffect;
import com.dolby.dax.SpatialAudioProfile;

public class FragPower extends Fragment implements View.OnClickListener {
    private View mRootContainer;
    private View mPowerButton;
    private ImageView mPowerIcon;
    private TextView mPowerLabel;
    private Context mContext;
    private IDsFragObserver mFObserver = null;

    @Override // android.support.v4.app.Fragment
    public void onAttach(Context context) {
        super.onAttach(context);
        try {
            this.mFObserver = (IDsFragObserver) context;
            this.mContext = context;
        } catch (ClassCastException unused) {
            throw new ClassCastException(context + " must implement IDsFragObserver");
        }
    }

    @Override // android.support.v4.app.Fragment
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
    }

    @Override // android.support.v4.app.Fragment, android.content.ComponentCallbacks
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (this.mPowerButton != null) {
            this.mPowerButton.setLayoutDirection(configuration.getLayoutDirection());
        }
        applyAdaptiveSizing(configuration);
    }

    @Override // android.support.v4.app.Fragment
    public View onCreateView(LayoutInflater layoutInflater, ViewGroup viewGroup, Bundle bundle) {
        View inflate = layoutInflater.inflate(R.layout.fragpower, viewGroup, false);
        this.mRootContainer = inflate;
        this.mPowerButton = inflate.findViewById(R.id.powerButtonOn);
        this.mPowerIcon = inflate.findViewById(R.id.powerButtonIcon);
        this.mPowerLabel = inflate.findViewById(R.id.powerButtonLabel);
        if (this.mPowerButton != null) {
            this.mPowerButton.setOnClickListener(this);
            this.mPowerButton.setSoundEffectsEnabled(false);
        }
        applyAdaptiveSizing(getResources().getConfiguration());
        boolean enabled = true;
        IDsFragObserver iDsFragObserver = this.mFObserver;
        DolbyAudioEffect dolbyAudioEffect = iDsFragObserver == null ? null : iDsFragObserver.getDolbyAudioEffect();
        if (dolbyAudioEffect != null) {
            try {
                enabled = dolbyAudioEffect.getDsOn();
            } catch (Exception e) {
                Log.e("FragPower", "onCreateView(): Error getting DsOn", e);
            }
        } else {
            Log.e("FragPower", "onCreateView(): Dolby audio effect is null!");
        }
        updatePowerUI(enabled);
        return inflate;
    }

    public void applyAdaptiveSizing(Configuration configuration) {
        Context ctx = this.mContext != null ? this.mContext : getContext();
        if (ctx == null || this.mPowerButton == null) {
            return;
        }
        Configuration cfg = configuration != null ? configuration : ctx.getResources().getConfiguration();
        boolean inMultiWindow = (ctx instanceof Activity) && ((Activity) ctx).isInMultiWindowMode();
        boolean ultraCompact = cfg.screenHeightDp > 0 && cfg.screenHeightDp < 340;
        boolean compact = ultraCompact || inMultiWindow || (cfg.screenHeightDp > 0 && cfg.screenHeightDp < 560);
        applyAdaptiveSizing(compact, ultraCompact);
    }

    public void applyAdaptiveSizing(boolean compact, boolean ultraCompact) {
        Context ctx = this.mContext != null ? this.mContext : getContext();
        if (ctx == null || this.mPowerButton == null) {
            return;
        }
        float density = ctx.getResources().getDisplayMetrics().density;
        int wrapperPad = Math.round((compact ? 2 : 6) * density);
        if (this.mRootContainer != null) {
            this.mRootContainer.setPadding(wrapperPad, wrapperPad, wrapperPad, wrapperPad);
        }

        int heightDp = ultraCompact ? 36 : (compact ? 40 : 56);
        int minWidthDp = ultraCompact ? 116 : (compact ? 128 : 164);
        int padStartDp = ultraCompact ? 14 : (compact ? 16 : 24);
        int padEndDp = ultraCompact ? 16 : (compact ? 18 : 26);

        ViewGroup.LayoutParams btnLp = this.mPowerButton.getLayoutParams();
        if (btnLp != null) {
            int targetHeight = Math.round(heightDp * density);
            if (btnLp.height != targetHeight) {
                btnLp.height = targetHeight;
                this.mPowerButton.setLayoutParams(btnLp);
            }
        }
        this.mPowerButton.setMinimumWidth(Math.round(minWidthDp * density));
        this.mPowerButton.setPaddingRelative(
                Math.round(padStartDp * density), 0,
                Math.round(padEndDp * density), 0);
        this.mPowerButton.setElevation(0.0f);

        if (this.mPowerIcon != null) {
            int iconSize = Math.round((ultraCompact ? 16 : (compact ? 18 : 22)) * density);
            ViewGroup.LayoutParams iconLp = this.mPowerIcon.getLayoutParams();
            if (iconLp != null && (iconLp.width != iconSize || iconLp.height != iconSize)) {
                iconLp.width = iconSize;
                iconLp.height = iconSize;
                this.mPowerIcon.setLayoutParams(iconLp);
            }
        }

        if (this.mPowerLabel != null) {
            float textSp = ultraCompact ? 13f : (compact ? 13.5f : 15f);
            this.mPowerLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
            ViewGroup.LayoutParams labelLp = this.mPowerLabel.getLayoutParams();
            if (labelLp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) labelLp;
                int marginStart = Math.round((ultraCompact ? 6 : (compact ? 7 : 10)) * density);
                if (mlp.getMarginStart() != marginStart) {
                    mlp.setMarginStart(marginStart);
                    this.mPowerLabel.setLayoutParams(mlp);
                }
            }
        }
    }

    public void updatePowerUI(boolean enabled) {
        Context ctx = this.mContext != null ? this.mContext : getContext();
        if (this.mPowerButton == null || ctx == null) {
            return;
        }
        this.mPowerButton.setSelected(enabled);
        int fgColor = enabled
                ? DAXApplication.resolveThemeColor(ctx, R.attr.m3OnPrimary, R.color.m3OnPrimary)
                : DAXApplication.resolveThemeColor(ctx, R.attr.m3OnSurfaceVariant, R.color.m3OnSurfaceVariant);
        if (this.mPowerIcon != null) {
            this.mPowerIcon.setColorFilter(fgColor, PorterDuff.Mode.SRC_IN);
        }
        if (this.mPowerLabel != null) {
            this.mPowerLabel.setText(enabled ? R.string.dolby_power_on_label : R.string.dolby_power_off_label);
            this.mPowerLabel.setTextColor(fgColor);
        }
    }

    @Override // android.view.View.OnClickListener
    public void onClick(View view) {
        if (view != this.mPowerButton && view.getId() != R.id.powerButtonOn) {
            return;
        }
        togglePower();
    }

    public void togglePower() {
        IDsFragObserver iDsFragObserver = this.mFObserver;
        DolbyAudioEffect dolbyAudioEffect = iDsFragObserver == null ? null : iDsFragObserver.getDolbyAudioEffect();
        if (dolbyAudioEffect == null) {
            Log.e("FragPower", "togglePower(): Dolby audio effect is null!");
            return;
        }
        try {
            if (!dolbyAudioEffect.hasControl() && iDsFragObserver instanceof MainActivity) {
                ((MainActivity) iDsFragObserver).releaseDolbyAudio();
                dolbyAudioEffect = iDsFragObserver.getDolbyAudioEffect();
                if (dolbyAudioEffect == null) {
                    Log.e("FragPower", "togglePower(): Dolby audio effect is null after reacquire!");
                    return;
                }
            }
            boolean z = !dolbyAudioEffect.getDsOn();
            if (dolbyAudioEffect.hasControl()) {
                dolbyAudioEffect.setDsOn(z);
                SpatialAudioProfile.applyDolbyPower(this.mContext, dolbyAudioEffect);
                updatePowerUI(z);
                // The engine changes synchronously, so mirror it immediately instead of
                // waiting for a DMS broadcast or the next Activity onResume().
                this.mFObserver.dsPowerChanged(z);
            } else {
                Log.w("FragPower", "Dolby audio effect is out of control in FragPower");
            }
        } catch (Exception e) {
            Log.e("FragPower", "togglePower(): Error toggling DsOn", e);
        }
    }
}
