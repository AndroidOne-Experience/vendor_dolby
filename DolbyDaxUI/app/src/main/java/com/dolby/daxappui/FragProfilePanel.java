package com.dolby.daxappui;

import com.dolby.dax.SpatialAudioProfile;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PorterDuff;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.support.v4.app.Fragment;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListAdapter;
import android.widget.RelativeLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import com.dolby.dax.DolbyAudioEffect;
import com.dolby.dax.DsParams;
import com.dolby.daxappui.EqualizerAdapter;

public class FragProfilePanel extends Fragment implements View.OnClickListener, CompoundButton.OnCheckedChangeListener, EqualizerAdapter.IPresetListener, SeekBar.OnSeekBarChangeListener {
    private Context mContext;
    private AudioManager mDeviceAudioManager;
    private final AudioDeviceCallback mAudioDeviceCallback = new AudioDeviceCallback() {
        @Override
        public void onAudioDevicesAdded(AudioDeviceInfo[] addedDevices) {
            updateSpatialAudioAvailability(getView());
        }

        @Override
        public void onAudioDevicesRemoved(AudioDeviceInfo[] removedDevices) {
            updateSpatialAudioAvailability(getView());
        }
    };
    private EqualizerAdapter mEqualizerAdapter;
    private String[] mIeqName;
    private FrameLayout mMask;
    private String mProductVersion;
    private Switch mdeSwitch;
    private Switch msvSwitch;
    private Switch mvlSwitch;
    public int mNum = -1;
    private IDsFragObserver mFObserver = null;
    private boolean mdeState = false;
    private boolean mvlState = false;
    private boolean msvState = false;

    @Override // android.widget.SeekBar.OnSeekBarChangeListener
    public void onStartTrackingTouch(SeekBar seekBar) {
    }

    @Override // android.widget.SeekBar.OnSeekBarChangeListener
    public void onStopTrackingTouch(SeekBar seekBar) {
        if (seekBar != null && seekBar.getId() == R.id.deButton && seekBar.getProgress() == 0 && !this.mdeState) {
            seekBar.setVisibility(View.GONE);
        }
    }

    public static FragProfilePanel newInstance(int i) {
        FragProfilePanel fragProfilePanel = new FragProfilePanel();
        Bundle bundle = new Bundle();
        bundle.putInt("num", i);
        fragProfilePanel.setArguments(bundle);
        return fragProfilePanel;
    }

    @Override // com.dolby.daxappui.EqualizerAdapter.IPresetListener
    public void onPresetChanged(int i, boolean z) {
        if (z && isProfileInteractionLocked()) {
            return;
        }
        View root = getView();
        Context ctx = this.mContext != null ? this.mContext : getContext();
        if (root == null || ctx == null || this.mIeqName == null || i < 0 || i >= this.mIeqName.length) {
            return;
        }
        TextView textView = root.findViewById(R.id.ieqName);
        if (textView == null) {
            return;
        }
        textView.setText(this.mIeqName[i]);
        ImageView imageView = root.findViewById(R.id.icon_off);
        LinearLayout linearLayout = root.findViewById(R.id.equalizerListOffLayout);
        if (linearLayout != null && imageView != null) {
            applyIeqTileBackground(ctx, linearLayout, i == 3);
            imageView.setImageResource(i == 3 ? R.drawable.ic_none_on_ieq : R.drawable.ic_none_off_ieq);
        }
        if (z && this.mFObserver != null) {
            DsClientSettings.INSTANCE.setIeqPreset(this.mFObserver, i);
            this.mFObserver.profileModificationChanged(this.mNum);
        }
    }

    public void setGeqViewEnabled() {
        IDsFragObserver iDsFragObserver = this.mFObserver;
        Context ctx = getContext() != null ? getContext() : this.mContext;
        if (iDsFragObserver == null || ctx == null) {
            return;
        }
        boolean graphicEqualizerOn = DsClientSettings.INSTANCE.getGraphicEqualizerOn(iDsFragObserver, iDsFragObserver.getActivePort());
        View view = getView();
        if (view == null) {
            return;
        }
        if (this.mMask != null) {
            if (graphicEqualizerOn) {
                ViewGroup viewGroup = (ViewGroup) this.mMask.getParent();
                if (viewGroup != null) {
                    viewGroup.removeView(this.mMask);
                }
                TextView textView = view.findViewById(R.id.geqText);
                if (textView != null) {
                    boolean isTablet = getResources().getBoolean(R.bool.tabletLayout);
                    textView.setTextColor(DAXApplication.resolveThemeColor(ctx,
                            isTablet ? R.attr.m3OnSurface : R.attr.m3Primary,
                            isTablet ? R.color.colorText : R.color.m3Primary));
                }
            } else {
                GeqViewLayout geqViewLayout = view.findViewById(R.id.GeqViewLayout);
                TextView textView2 = view.findViewById(R.id.geqText);
                if (geqViewLayout != null && this.mMask.getParent() == null) {
                    geqViewLayout.addView(this.mMask);
                }
                if (textView2 != null) {
                    textView2.setTextColor(DAXApplication.resolveThemeColor(ctx, R.attr.m3Outline, R.color.colorGeqDisableText));
                }
            }
        }
        GeqView geqView = view.findViewById(R.id.geqView);
        if (geqView != null) {
            geqView.invalidate();
        }
        updateGeqLockButton(view);
        updateGeqValuesButton(view);
    }

    @Override // android.support.v4.app.Fragment
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        this.mNum = getArguments() != null ? getArguments().getInt("num") : 1;
    }
@Override // android.support.v4.app.Fragment
    public void onAttach(Context context) {
        super.onAttach(context);
        try {
            this.mFObserver = (IDsFragObserver) context;
            this.mvlState = DsClientSettings.INSTANCE.getVolumeLevelerOn(this.mFObserver);
            this.msvState = DsClientSettings.INSTANCE.getSpeakerVirtualizerOn(this.mFObserver);
            this.mProductVersion = DAXApplication.getInstance().getProductVersion();
            this.mIeqName = new String[4];
            this.mIeqName[0] = context.getString(R.string.bright);
            this.mIeqName[1] = context.getString(R.string.balanced);
            this.mIeqName[2] = context.getString(R.string.warm);
            this.mIeqName[3] = context.getString(R.string.no_effect);
            this.mContext = context;
            if (this.mvlSwitch != null) this.mvlSwitch.setChecked(this.mvlState);
            if (this.msvSwitch != null) this.msvSwitch.setChecked(this.msvState);
            SharedPreferences sharedPreferences = this.mContext.getSharedPreferences("dax_dea_default", 0);
            SharedPreferences.Editor edit = sharedPreferences.edit();
            if (sharedPreferences.getBoolean("firstrun", true)) {
                sharedPreferences.edit().putBoolean("firstrun", false).apply();
                if (this.mFObserver.getDolbyAudioEffect() == null) {
                    Log.e("FragProfilePanel", "mAudioEffect is null when save default dea at firstrun");
                    return;
                }
                try {
                    edit.putInt("DialogEnhancerAmountForMovie", this.mFObserver.getDolbyAudioEffect().getDapParameter(1, DsParams.DialogEnhancementAmount.toInt())[0]);
                    edit.putInt("DialogEnhancerAmountForCustom", this.mFObserver.getDolbyAudioEffect().getDapParameter(3, DsParams.DialogEnhancementAmount.toInt())[0]);
                    edit.apply();
                } catch (Exception e) {
                    Log.e("FragProfilePanel", "Failed to save default dea at firstrun", e);
                }
            }
        } catch (ClassCastException unused) {
            throw new ClassCastException(context.toString() + " must implement IDsFragObserver");
        }
    }

    @Override // android.support.v4.app.Fragment
    public View onCreateView(LayoutInflater layoutInflater, ViewGroup viewGroup, Bundle bundle) {
        View inflate = layoutInflater.inflate(R.layout.profile_panel, viewGroup, false);
        Context ctx = getContext() != null ? getContext() : this.mContext;
        boolean isDax3 = this.mProductVersion != null && this.mProductVersion.startsWith("DAX3");
        if (ctx != null) {
            this.mMask = new FrameLayout(ctx);
            this.mMask.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
            this.mMask.setBackgroundColor(getResources().getColor(R.color.colorMaskBackground, ctx.getTheme()));
            this.mMask.setClickable(true);
        }
        boolean z = getResources().getBoolean(R.bool.tabletLayout);
        int i3 = this.mNum;
        if (z) {
            GridView gridView = inflate.findViewById(R.id.equalizerListView);
            if (gridView != null && ctx != null) {
                LinearLayout linearLayout = inflate.findViewById(R.id.equalizerListOff);
                ImageView imageView = inflate.findViewById(R.id.icon_off);
                LinearLayout linearLayout2 = inflate.findViewById(R.id.equalizerListOffLayout);
                int ieqPreset = DsClientSettings.INSTANCE.getIeqPreset(this.mFObserver);
                if (ieqPreset < 0 || ieqPreset >= this.mIeqName.length) {
                    ieqPreset = 3;
                }
                ((TextView) inflate.findViewById(R.id.ieqName)).setText(this.mIeqName[ieqPreset]);
                if (ieqPreset != 3) {
                    applyIeqTileBackground(ctx, linearLayout2, false);
                    imageView.setImageResource(R.drawable.ic_none_off_ieq);
                } else {
                    applyIeqTileBackground(ctx, linearLayout2, true);
                    imageView.setImageResource(R.drawable.ic_none_on_ieq);
                }
                linearLayout.setOnClickListener(this);
                this.mEqualizerAdapter = new EqualizerAdapter(ctx, this);
                gridView.setAdapter((ListAdapter) this.mEqualizerAdapter);
            }
            RelativeLayout relativeLayout = inflate.findViewById(R.id.deView);
            if (relativeLayout != null) {
                if (isDax3 && (i3 == 1 || i3 == 3)) {
                    SeekBar seekBar = inflate.findViewById(R.id.deButton);
                    if (seekBar != null) {
                        if (DsClientSettings.INSTANCE.getDialogEnhancerOn(this.mFObserver)) {
                            seekBar.setProgress(DsClientSettings.INSTANCE.getDialogEnhancerAmount(this.mFObserver));
                        } else {
                            seekBar.setProgress(0);
                        }
                        seekBar.setOnSeekBarChangeListener(this);
                    }
                    relativeLayout.setVisibility(View.VISIBLE);
                } else {
                    relativeLayout.setVisibility(View.GONE);
                }
            }
            GeqView geqView = inflate.findViewById(R.id.geqView);
            if (geqView != null && geqView.mSelectedBar == -1) {
                geqView.onUpdateGeqData();
            }
            // Reset and lock buttons are wired below after both tablet and phone branches.
        } else {
            RelativeLayout relativeLayout2 = inflate.findViewById(R.id.ieqLayout);
            if (relativeLayout2 != null) {
                if ((i3 == 2 || i3 == 3 || i3 == SpatialAudioProfile.ID) && ctx != null) {
                    relativeLayout2.setVisibility(View.VISIBLE);
                    int ieqPreset2 = DsClientSettings.INSTANCE.getIeqPreset(this.mFObserver);
                    if (ieqPreset2 < 0 || ieqPreset2 >= this.mIeqName.length) {
                        ieqPreset2 = 3;
                    }
                    ((TextView) inflate.findViewById(R.id.ieqName)).setText(this.mIeqName[ieqPreset2]);
                    GridView gridView2 = inflate.findViewById(R.id.equalizerListView);
                    LinearLayout linearLayout3 = inflate.findViewById(R.id.equalizerListOff);
                    ImageView imageView3 = inflate.findViewById(R.id.icon_off);
                    LinearLayout linearLayout4 = inflate.findViewById(R.id.equalizerListOffLayout);
                    if (ieqPreset2 == 3) {
                        applyIeqTileBackground(ctx, linearLayout4, true);
                        imageView3.setImageResource(R.drawable.ic_none_on_ieq);
                    } else {
                        applyIeqTileBackground(ctx, linearLayout4, false);
                        imageView3.setImageResource(R.drawable.ic_none_off_ieq);
                    }
                    linearLayout3.setOnClickListener(this);
                    this.mEqualizerAdapter = new EqualizerAdapter(ctx, this);
                    gridView2.setAdapter((ListAdapter) this.mEqualizerAdapter);
                    this.mEqualizerAdapter.setIeqSelection(ieqPreset2, false);
                } else {
                    relativeLayout2.setVisibility(View.GONE);
                }
            }
            RelativeLayout relativeLayout3 = inflate.findViewById(R.id.deView);
            if (relativeLayout3 != null) {
                if (isDax3 && (i3 == 1 || i3 == 3)) {
                    relativeLayout3.setVisibility(View.VISIBLE);
                    this.mdeState = DsClientSettings.INSTANCE.getDialogEnhancerOn(this.mFObserver);
                    SeekBar seekBar2 = inflate.findViewById(R.id.deButton);
                    if (seekBar2 != null) {
                        if (this.mdeState) {
                            seekBar2.setVisibility(View.VISIBLE);
                            seekBar2.setProgress(DsClientSettings.INSTANCE.getDialogEnhancerAmount(this.mFObserver));
                        } else {
                            seekBar2.setVisibility(View.GONE);
                        }
                        seekBar2.setOnSeekBarChangeListener(this);
                    }
                } else {
                    relativeLayout3.setVisibility(View.GONE);
                }
            }
            TextView descView = inflate.findViewById(R.id.profileDescription);
            if (descView != null) {
                descView.setVisibility(i3 == 0 ? View.VISIBLE : View.GONE);
            }
            GeqView geqView2 = inflate.findViewById(R.id.geqView);
            if (geqView2 != null && geqView2.mSelectedBar == -1) {
                geqView2.onUpdateGeqData();
            }
            boolean graphicEqualizerOn = DsClientSettings.INSTANCE.getGraphicEqualizerOn(this.mFObserver, this.mFObserver != null ? this.mFObserver.getActivePort() : Constants.DEFAULT_SPEAKER_PORT);
            TextView textView = inflate.findViewById(R.id.geqText);
            if (this.mMask != null && ctx != null) {
                if (graphicEqualizerOn) {
                    ViewGroup viewGroup2 = (ViewGroup) this.mMask.getParent();
                    if (viewGroup2 != null) {
                        viewGroup2.removeView(this.mMask);
                    }
                    if (textView != null) {
                        textView.setTextColor(DAXApplication.resolveThemeColor(ctx, R.attr.m3Primary, R.color.m3Primary));
                    }
                } else {
                    GeqViewLayout relativeLayout4 = inflate.findViewById(R.id.GeqViewLayout);
                    if (relativeLayout4 != null && this.mMask.getParent() == null) {
                        relativeLayout4.addView(this.mMask);
                    }
                    if (textView != null) {
                        textView.setTextColor(DAXApplication.resolveThemeColor(ctx, R.attr.m3Outline, R.color.colorSwitchDisableText));
                    }
                }
            }
            inflate.setTag(i3);
        }
        bindToolbarActionButtons(inflate);
        updateResetButtonState(inflate, i3);
        if (this.mFObserver != null) {
            this.mvlState = DsClientSettings.INSTANCE.getVolumeLevelerOn(this.mFObserver);
            this.msvState = DsClientSettings.INSTANCE.getSpeakerVirtualizerOn(this.mFObserver);
            this.mdeState = DsClientSettings.INSTANCE.getDialogEnhancerOn(this.mFObserver);
        }

        this.mvlSwitch = inflate.findViewById(R.id.vlButton);
        if (this.mvlSwitch != null) {
            this.mvlSwitch.setOnCheckedChangeListener(null);
            this.mvlSwitch.setChecked(this.mvlState);
            this.mvlSwitch.setOnCheckedChangeListener(this);
        }
        this.msvSwitch = inflate.findViewById(R.id.svButton);
        Switch r2 = this.msvSwitch;
        if (r2 != null) {
            r2.setOnCheckedChangeListener(null);
            r2.setChecked(this.msvState);
            r2.setOnCheckedChangeListener(this);
            r2.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        }
        this.mdeSwitch = inflate.findViewById(R.id.deButtonSwitch);
        if (this.mdeSwitch != null) {
            this.mdeSwitch.setOnCheckedChangeListener(null);
            this.mdeSwitch.setChecked(this.mdeState);
            this.mdeSwitch.setOnCheckedChangeListener(this);
        }
        updateGeqLockButton(inflate);
        updateGeqValuesButton(inflate);
        updateSpatialAudioAvailability(inflate);
        return inflate;
    }

    private View findLockButton(View root) {
        if (root != null) {
            View local = root.findViewById(R.id.geqLockButton);
            if (local != null) {
                return local;
            }
        }
        return getActivity() != null ? getActivity().findViewById(R.id.editorLockButton) : null;
    }

    private View findValuesButton(View root) {
        if (root != null) {
            View local = root.findViewById(R.id.geqValuesButton);
            if (local != null) {
                return local;
            }
        }
        return getActivity() != null ? getActivity().findViewById(R.id.editorValuesButton) : null;
    }

    private View findResetButton(View root) {
        if (root != null) {
            View local = root.findViewById(R.id.profileResetButton);
            if (local != null) {
                return local;
            }
        }
        return getActivity() != null ? getActivity().findViewById(R.id.editorResetButton) : null;
    }

    private void bindToolbarActionButtons(View root) {
        View valuesButton = findValuesButton(root);
        if (valuesButton != null) {
            valuesButton.setOnClickListener(this);
        }
        View lockButton = findLockButton(root);
        if (lockButton != null) {
            lockButton.setOnClickListener(this);
        }
        View resetButton = findResetButton(root);
        if (resetButton != null) {
            resetButton.setOnClickListener(this);
        }
    }

    private void updateSpatialAudioAvailability(View root) {
        if (root == null) return;
        Context ctx = getContext() != null ? getContext() : this.mContext;
        boolean unavailable = this.mNum == SpatialAudioProfile.ID
                && ctx != null
                && !SpatialAudioProfile.isBluetoothMediaRouteActive(ctx);
        View controls = root.findViewById(R.id.profileControls);
        if (controls != null) {
            controls.setVisibility(unavailable ? View.GONE : View.VISIBLE);
        }
        View unavailableView = root.findViewById(R.id.spatialAudioUnavailable);
        if (unavailableView != null) {
            unavailableView.setVisibility(unavailable ? View.VISIBLE : View.GONE);
        }
        if (!getResources().getBoolean(R.bool.tabletLayout) && getActivity() != null) {
            View toolbarActions = getActivity().findViewById(R.id.editorToolbarActions);
            if (toolbarActions != null) {
                if (unavailable) {
                    toolbarActions.setVisibility(View.GONE);
                } else if (isResumed()) {
                    toolbarActions.setVisibility(View.VISIBLE);
                }
            }
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        Context ctx = getContext() != null ? getContext() : this.mContext;
        if (SpatialAudioProfile.isSupported() && ctx != null) {
            mDeviceAudioManager = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (mDeviceAudioManager != null) {
                mDeviceAudioManager.registerAudioDeviceCallback(mAudioDeviceCallback,
                        new Handler(Looper.getMainLooper()));
            }
        }
        View root = getView();
        bindToolbarActionButtons(root);
        updateGeqLockButton(root);
        updateGeqValuesButton(root);
        updateResetButtonState(root, this.mNum);
        updateSpatialAudioAvailability(root);
        if (root != null) {
            View geqView = root.findViewById(R.id.geqView);
            if (geqView != null) {
                geqView.invalidate();
            }
        }
    }

    @Override
    public void onStop() {
        if (mDeviceAudioManager != null) {
            mDeviceAudioManager.unregisterAudioDeviceCallback(mAudioDeviceCallback);
            mDeviceAudioManager = null;
        }
        super.onStop();
    }

    private void updateGeqLockButton(View root) {
        if (root == null) {
            return;
        }
        GeqView geqView = (GeqView) root.findViewById(R.id.geqView);
        View lockButton = findLockButton(root);
        if (geqView == null || lockButton == null) {
            return;
        }
        geqView.setInteractionProfile(this.mNum);
        boolean locked = geqView.isInteractionLocked();
        lockButton.setSelected(locked);
        if (lockButton instanceof ImageView) {
            ImageView lockImage = (ImageView) lockButton;
            lockImage.setImageResource(locked ? R.drawable.ic_eq_lock : R.drawable.ic_eq_unlock);
            Context ctx = getContext() != null ? getContext() : this.mContext;
            if (ctx != null) {
                int iconColor = DAXApplication.resolveThemeColor(ctx,
                        locked ? R.attr.m3OnPrimary : R.attr.m3OnSurface,
                        locked ? R.color.m3OnPrimary : R.color.m3OnSurface);
                lockImage.setColorFilter(iconColor, PorterDuff.Mode.SRC_IN);
            }
        }
        lockButton.setContentDescription(getString(locked ? R.string.unlock_equalizer : R.string.lock_equalizer));
        updateProfileLockControls(root, locked);
    }

    private void updateGeqValuesButton(View root) {
        if (root == null) {
            return;
        }
        GeqView geqView = (GeqView) root.findViewById(R.id.geqView);
        View valuesButton = findValuesButton(root);
        if (geqView == null || valuesButton == null) {
            return;
        }
        valuesButton.setVisibility(View.VISIBLE);
        boolean showValues = geqView.isShowGainValues();
        valuesButton.setSelected(showValues);
        if (valuesButton instanceof ImageView) {
            ImageView valuesImage = (ImageView) valuesButton;
            valuesImage.setImageResource(R.drawable.ic_eq_values);
            Context ctx = getContext() != null ? getContext() : this.mContext;
            if (ctx != null) {
                int iconColor = DAXApplication.resolveThemeColor(ctx,
                        showValues ? R.attr.m3OnPrimary : R.attr.m3OnSurface,
                        showValues ? R.color.m3OnPrimary : R.color.m3OnSurface);
                valuesImage.setColorFilter(iconColor, PorterDuff.Mode.SRC_IN);
            }
        }
        valuesButton.setContentDescription(getString(showValues ? R.string.hide_eq_values : R.string.show_eq_values));
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void updateProfileLockControls(View root, boolean locked) {
        boolean controlsEnabled = !locked;

        View resetButton = findResetButton(root);
        if (resetButton != null) {
            resetButton.setEnabled(controlsEnabled);
            resetButton.setClickable(controlsEnabled);
            resetButton.setAlpha(locked ? 0.45f : 1.0f);
        }

        View.OnTouchListener lockTouchBlocker = locked ? (v, event) -> true : null;

        int[] protectedSwitchIds = {
                R.id.vlButton,
                R.id.svButton,
                R.id.deButtonSwitch
        };
        for (int id : protectedSwitchIds) {
            View protectedSwitch = root.findViewById(id);
            if (protectedSwitch != null) {
                protectedSwitch.setEnabled(true);
                protectedSwitch.setClickable(true);
                protectedSwitch.setAlpha(1.0f);
                protectedSwitch.setOnTouchListener(lockTouchBlocker);
            }
        }

        // Keep Intelligent Tone and Profile settings switches/slider visually unchanged
        // while the profile is locked; only interaction is blocked.
        if (this.mEqualizerAdapter != null) {
            this.mEqualizerAdapter.setInteractionLocked(locked);
        }

        // Dialogue Enhancer has two interactive controls: the enable switch and amount slider.
        View deSeekBar = root.findViewById(R.id.deButton);
        if (deSeekBar != null) {
            deSeekBar.setEnabled(true);
            deSeekBar.setClickable(true);
            deSeekBar.setAlpha(1.0f);
            deSeekBar.setOnTouchListener(lockTouchBlocker);
        }
    }

    private boolean isProfileInteractionLocked() {
        View root = getView();
        if (root == null) {
            return false;
        }
        GeqView geqView = (GeqView) root.findViewById(R.id.geqView);
        if (geqView == null) {
            return false;
        }
        geqView.setInteractionProfile(this.mNum);
        return geqView.isInteractionLocked();
    }

    private void toggleGeqLock() {
        View root = getView();
        if (root == null) {
            return;
        }
        GeqView geqView = (GeqView) root.findViewById(R.id.geqView);
        if (geqView == null) {
            return;
        }
        geqView.setInteractionProfile(this.mNum);
        geqView.setInteractionLocked(!geqView.isInteractionLocked());
        updateGeqLockButton(root);
    }

    private void toggleGeqValues() {
        View root = getView();
        if (root == null) {
            return;
        }
        GeqView geqView = (GeqView) root.findViewById(R.id.geqView);
        if (geqView == null) {
            return;
        }
        geqView.setShowGainValues(!geqView.isShowGainValues());
        updateGeqValuesButton(root);
    }

    @Override // android.view.View.OnClickListener
    public void onClick(View view) {
        if (view == null) {
            return;
        }
        int clickedId = view.getId();
        if (clickedId == R.id.geqLockButton || clickedId == R.id.editorLockButton) {
            toggleGeqLock();
            return;
        }
        if (clickedId == R.id.geqValuesButton || clickedId == R.id.editorValuesButton) {
            toggleGeqValues();
            return;
        }
        IDsFragObserver iDsFragObserver = this.mFObserver;
        DolbyAudioEffect dolbyAudioEffect = iDsFragObserver == null ? null : iDsFragObserver.getDolbyAudioEffect();
        if (dolbyAudioEffect != null) {
            View root = getView();
            if (R.id.profileResetButton == clickedId || R.id.editorResetButton == clickedId) {
                GeqView geqView = root == null ? null : root.findViewById(R.id.geqView);
                if (geqView != null) {
                    geqView.setInteractionProfile(this.mNum);
                    if (geqView.isInteractionLocked()) {
                        return;
                    }
                }
                int profile = SpatialAudioProfile.isVisible(this.mNum) ? this.mNum : dolbyAudioEffect.getProfile();
                DsClientSettings.INSTANCE.resetProfileSpecificSettings(this.mFObserver, profile);
                this.mFObserver.resetProfile(profile);
            } else if (R.id.equalizerListOff == clickedId) {
                if (isProfileInteractionLocked() || root == null) {
                    return;
                }
                Context ctx = this.mContext != null ? this.mContext : getContext();
                ImageView imageView = root.findViewById(R.id.icon_off);
                LinearLayout offLayout = root.findViewById(R.id.equalizerListOffLayout);
                if (offLayout != null && ctx != null) {
                    applyIeqTileBackground(ctx, offLayout, true);
                }
                if (imageView != null) {
                    imageView.setImageResource(R.drawable.ic_none_on_ieq);
                }
                if (this.mEqualizerAdapter != null) {
                    this.mEqualizerAdapter.setIeqSelection(3, true);
                }
            }
            return;
        }
        Log.e("FragProfilePanel", "onClick(): Dolby audio effect is null!");
    }


    /**
     * Refresh only the derived reset affordance. This is intentionally lightweight so
     * sliders/EQ gestures can update it without rebuilding the whole profile panel.
     */
    public void updateResetButtonState(int profile) {
        updateResetButtonState(getView(), profile);
    }

    private void updateResetButtonState(View root, int profile) {
        if (root == null || this.mFObserver == null) {
            return;
        }
        View resetButton = findResetButton(root);
        if (resetButton == null) {
            return;
        }
        boolean modified = DsClientSettings.INSTANCE.isProfileSpecificSettingsModified(this.mFObserver, profile);
        int hiddenVisibility = resetButton.getId() == R.id.editorResetButton ? View.GONE : View.INVISIBLE;
        resetButton.setVisibility(modified ? View.VISIBLE : hiddenVisibility);
    }

    static void applyIeqTileBackground(Context ctx, View tileView, boolean selected) {
        if (ctx == null || tileView == null) {
            return;
        }
        float density = ctx.getResources().getDisplayMetrics().density;
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        bg.setCornerRadius(16.0f * density);
        int fillColor = selected
                ? DAXApplication.resolveSelectedContainerColor(ctx, 0xFF343434, 0xFFCECECE)
                : DAXApplication.resolveThemeColor(ctx, R.attr.m3SurfaceContainerHigh, R.color.m3SurfaceContainerHigh);
        bg.setColor(fillColor);
        tileView.setBackground(bg);
    }

    public void updateProfilePanel(int i) {
        this.mNum = i;
        View view = getView();
        updateSpatialAudioAvailability(view);
        if (view == null || this.mFObserver == null) {
            return;
        }
        Context ctx = this.mContext != null ? this.mContext : getContext();
        RelativeLayout relativeLayout = view.findViewById(R.id.ieqLayout);
        if (relativeLayout != null) {
            if ((i == 2 || i == 3 || i == SpatialAudioProfile.ID) && ctx != null) {
                relativeLayout.setVisibility(View.VISIBLE);
                int ieqPreset = DsClientSettings.INSTANCE.getIeqPreset(this.mFObserver);
                if (ieqPreset < 0 || ieqPreset >= this.mIeqName.length) {
                    ieqPreset = 3;
                }
                TextView ieqNameView = view.findViewById(R.id.ieqName);
                if (ieqNameView != null) {
                    ieqNameView.setText(this.mIeqName[ieqPreset]);
                }
                ImageView imageView = view.findViewById(R.id.icon_off);
                LinearLayout linearLayout = view.findViewById(R.id.equalizerListOffLayout);
                if (linearLayout != null && imageView != null) {
                    if (ieqPreset == 3) {
                        applyIeqTileBackground(ctx, linearLayout, true);
                        imageView.setImageResource(R.drawable.ic_none_on_ieq);
                    } else {
                        applyIeqTileBackground(ctx, linearLayout, false);
                        imageView.setImageResource(R.drawable.ic_none_off_ieq);
                    }
                }
                EqualizerAdapter equalizerAdapter = this.mEqualizerAdapter;
                if (equalizerAdapter != null) {
                    equalizerAdapter.setIeqSelection(ieqPreset, false);
                }
            } else {
                relativeLayout.setVisibility(View.GONE);
            }
        }
        RelativeLayout relativeLayout2 = view.findViewById(R.id.deView);
        boolean isDax3 = this.mProductVersion != null && this.mProductVersion.startsWith("DAX3");
        if (relativeLayout2 != null && isDax3) {
            if (i == 0 || i == 2 || i == SpatialAudioProfile.ID) {
                relativeLayout2.setVisibility(View.GONE);
            } else {
                relativeLayout2.setVisibility(View.VISIBLE);
                this.mdeState = DsClientSettings.INSTANCE.getDialogEnhancerOn(this.mFObserver);
                Switch deSwitch = view.findViewById(R.id.deButtonSwitch);
                if (deSwitch != null) {
                    deSwitch.setOnCheckedChangeListener(null);
                    deSwitch.setChecked(this.mdeState);
                    deSwitch.setOnCheckedChangeListener(this);
                }
                SeekBar seekBar = view.findViewById(R.id.deButton);
                if (seekBar != null) {
                    if (this.mdeState) {
                        seekBar.setVisibility(View.VISIBLE);
                        seekBar.setProgress(DsClientSettings.INSTANCE.getDialogEnhancerAmount(this.mFObserver));
                    } else {
                        seekBar.setVisibility(View.GONE);
                    }
                }
            }
        }
        TextView textView = view.findViewById(R.id.profileDescription);
        if (textView != null) {
            textView.setVisibility(i == 0 ? View.VISIBLE : View.GONE);
        }
        GeqView geqView = view.findViewById(R.id.geqView);
        if (geqView != null && geqView.mSelectedBar == -1) {
            geqView.onUpdateGeqData();
        }
        updateGeqLockButton(view);
        updateGeqValuesButton(view);
        updateResetButtonState(i);
        this.mvlState = DsClientSettings.INSTANCE.getVolumeLevelerOn(this.mFObserver);
        if (this.mvlSwitch != null) {
            this.mvlSwitch.setOnCheckedChangeListener(null);
            this.mvlSwitch.setChecked(this.mvlState);
            this.mvlSwitch.setOnCheckedChangeListener(this);
            this.mvlSwitch.invalidate();
        }
        this.msvState = DsClientSettings.INSTANCE.getSpeakerVirtualizerOn(this.mFObserver);
        if (this.msvSwitch != null) {
            this.msvSwitch.setOnCheckedChangeListener(null);
            this.msvSwitch.setChecked(this.msvState);
            this.msvSwitch.setOnCheckedChangeListener(this);
            this.msvSwitch.invalidate();
        }
        if (this.mdeSwitch != null) {
            this.mdeSwitch.setOnCheckedChangeListener(null);
            this.mdeSwitch.setChecked(this.mdeState);
            this.mdeSwitch.setOnCheckedChangeListener(this);
            this.mdeSwitch.invalidate();
        }
        setGeqViewEnabled();
    }

    @Override // android.widget.CompoundButton.OnCheckedChangeListener
    public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
        if (compoundButton == null || this.mFObserver == null) {
            return;
        }
        int id = compoundButton.getId();
        if ((id == R.id.deButtonSwitch || id == R.id.vlButton || id == R.id.svButton)
                && isProfileInteractionLocked()) {
            compoundButton.setOnCheckedChangeListener(null);
            compoundButton.setChecked(!z);
            compoundButton.setOnCheckedChangeListener(this);
            return;
        }
        DsClientSettings dsClientSettings = DsClientSettings.INSTANCE;
        boolean changed = false;
        try {
            if (id == R.id.deButtonSwitch) {
                if (z != dsClientSettings.getDialogEnhancerOn(this.mFObserver)) {
                    dsClientSettings.setDialogEnhancerOn(this.mFObserver, z);
                    changed = true;
                }
                this.mdeState = z;
                View currentView = getView();
                if (currentView != null) {
                    SeekBar seekBar = currentView.findViewById(R.id.deButton);
                    if (seekBar != null) {
                        if (z) {
                            seekBar.setVisibility(View.VISIBLE);
                            seekBar.setProgress(dsClientSettings.getDialogEnhancerAmount(this.mFObserver));
                            seekBar.setOnSeekBarChangeListener(this);
                        } else {
                            seekBar.setVisibility(View.GONE);
                        }
                    }
                }
            } else if (id == R.id.vlButton) {
                if (z != dsClientSettings.getVolumeLevelerOn(this.mFObserver)) {
                    dsClientSettings.setVolumeLevelerOn(this.mFObserver, z);
                    changed = true;
                }
            } else if (id == R.id.svButton) {
                if (z != dsClientSettings.getSpeakerVirtualizerOn(this.mFObserver)) {
                    dsClientSettings.setSpeakerVirtualizerOn(this.mFObserver, z);
                    changed = true;
                }
            }
            if (changed) {
                this.mFObserver.profileModificationChanged(this.mNum);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override // android.support.v4.app.Fragment
    public void onDestroyView() {
        if (!getResources().getBoolean(R.bool.tabletLayout) && getActivity() != null) {
            View editorLockButton = getActivity().findViewById(R.id.editorLockButton);
            if (editorLockButton != null) {
                editorLockButton.setOnClickListener(null);
            }
            View editorResetButton = getActivity().findViewById(R.id.editorResetButton);
            if (editorResetButton != null) {
                editorResetButton.setOnClickListener(null);
            }
        }
        super.onDestroyView();
    }

    @Override // android.support.v4.app.Fragment
    public void onDestroy() {
        super.onDestroy();
    }

    @Override // android.widget.SeekBar.OnSeekBarChangeListener
    public void onProgressChanged(SeekBar seekBar, int i, boolean z) {
        if (!z || this.mFObserver == null) {
            return;
        }
        if (isProfileInteractionLocked()) {
            int currentAmount = DsClientSettings.INSTANCE.getDialogEnhancerOn(this.mFObserver)
                    ? DsClientSettings.INSTANCE.getDialogEnhancerAmount(this.mFObserver)
                    : 0;
            seekBar.setProgress(currentAmount);
            return;
        }
        boolean dialogEnhancerOn = DsClientSettings.INSTANCE.getDialogEnhancerOn(this.mFObserver);
        if (i == 0) {
            if (dialogEnhancerOn) {
                DsClientSettings.INSTANCE.setDialogEnhancerOn(this.mFObserver, false);
                Context ctx = this.mContext != null ? this.mContext : getContext();
                if (ctx != null) {
                    SharedPreferences sharedPreferences = ctx.getSharedPreferences("dax_dea_default", 0);
                    String str = null;
                    int i2 = this.mNum;
                    if (i2 == 1) {
                        str = "DialogEnhancerAmountForMovie";
                    } else if (i2 == 3) {
                        str = "DialogEnhancerAmountForCustom";
                    }
                    if (str != null) {
                        DsClientSettings.INSTANCE.setDialogEnhancerAmount(this.mFObserver, sharedPreferences.getInt(str, 0));
                    }
                }
            }
            this.mdeState = false;
            if (this.mdeSwitch != null && this.mdeSwitch.isChecked()) {
                this.mdeSwitch.setOnCheckedChangeListener(null);
                this.mdeSwitch.setChecked(false);
                this.mdeSwitch.setOnCheckedChangeListener(this);
            }
            this.mFObserver.profileModificationChanged(this.mNum);
            return;
        }
        DsClientSettings.INSTANCE.setDialogEnhancerOn(this.mFObserver, true);
        DsClientSettings.INSTANCE.setDialogEnhancerAmount(this.mFObserver, i);
        this.mdeState = true;
        if (this.mdeSwitch != null && !this.mdeSwitch.isChecked()) {
            this.mdeSwitch.setOnCheckedChangeListener(null);
            this.mdeSwitch.setChecked(true);
            this.mdeSwitch.setOnCheckedChangeListener(this);
        }
        this.mFObserver.profileModificationChanged(this.mNum);
    }
}
