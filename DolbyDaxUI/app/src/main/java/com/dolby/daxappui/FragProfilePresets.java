package com.dolby.daxappui;

import android.annotation.SuppressLint;
import android.content.Context;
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
import android.widget.AdapterView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.dolby.dax.DolbyAudioEffect;
import com.dolby.dax.SpatialAudioProfile;
import java.util.ArrayList;
import java.util.List;

public class FragProfilePresets extends Fragment implements AdapterView.OnItemClickListener {
    private boolean mTabletLayout;
    private TabletProfilesAdapter mTabletProfilesAdapter;
    private IDsFragObserver mFObserver = null;
    private LinearLayout mPresetsContent;
    private LinearLayout mProfileCardsContainer;
    private final List<View> mCardViews = new ArrayList<>();
    private final List<Integer> mCardProfiles = new ArrayList<>();
    private int mSelectedProfile = 0;
    private boolean mDolbyEnabled = true;
    private AudioManager mDeviceAudioManager;
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final Runnable mRouteRefreshTask = this::refreshCardsUI;
    private final AudioDeviceCallback mAudioDeviceCallback = new AudioDeviceCallback() {
        @Override
        public void onAudioDevicesAdded(AudioDeviceInfo[] addedDevices) {
            refreshSpatialAudioState();
        }

        @Override
        public void onAudioDevicesRemoved(AudioDeviceInfo[] removedDevices) {
            refreshSpatialAudioState();
        }
    };

    @Override // android.support.v4.app.Fragment
    public void onAttach(Context context) {
        super.onAttach(context);
        try {
            this.mFObserver = (IDsFragObserver) context;
        } catch (ClassCastException unused) {
            throw new ClassCastException(context + " must implement IDsFragObserver");
        }
    }

    @Override // android.support.v4.app.Fragment
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
    }

    @Override // android.support.v4.app.Fragment
    @SuppressLint({"ClickableViewAccessibility"})
    public View onCreateView(LayoutInflater layoutInflater, ViewGroup viewGroup, Bundle bundle) {
        this.mTabletLayout = getResources().getBoolean(R.bool.tabletLayout);
        View inflate = layoutInflater.inflate(R.layout.fragprofilepresets, viewGroup, false);
        if (this.mTabletLayout) {
            AdapterView<?> adapterView = inflate.findViewById(R.id.presetsListView);
            this.mTabletProfilesAdapter = new TabletProfilesAdapter(getActivity());
            if (adapterView != null) {
                @SuppressWarnings("unchecked")
                AdapterView<TabletProfilesAdapter> typedView = (AdapterView<TabletProfilesAdapter>) adapterView;
                typedView.setAdapter(this.mTabletProfilesAdapter);
                typedView.setOnItemClickListener(this);
            }
        } else {
            this.mPresetsContent = inflate.findViewById(R.id.profilePresetsContent);
            this.mProfileCardsContainer = inflate.findViewById(R.id.profileCardsContainer);
            setSplitScreenMode(getActivity() != null && getActivity().isInMultiWindowMode());
            buildProfileCards(layoutInflater);
            syncFromEngine();
            refreshCardsUI();
        }
        return inflate;
    }

    public void setSplitScreenMode(boolean inMultiWindow) {
        if (this.mPresetsContent == null || getContext() == null) {
            return;
        }
        float density = getContext().getResources().getDisplayMetrics().density;
        int bottomPad = Math.round((inMultiWindow ? 12 : 84) * density);
        if (this.mPresetsContent.getPaddingBottom() != bottomPad) {
            this.mPresetsContent.setPaddingRelative(
                    this.mPresetsContent.getPaddingStart(),
                    this.mPresetsContent.getPaddingTop(),
                    this.mPresetsContent.getPaddingEnd(),
                    bottomPad);
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        if (!this.mTabletLayout && SpatialAudioProfile.isSupported() && getContext() != null) {
            this.mDeviceAudioManager = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
            if (this.mDeviceAudioManager != null) {
                this.mDeviceAudioManager.registerAudioDeviceCallback(
                        this.mAudioDeviceCallback, new Handler(Looper.getMainLooper()));
            }
        }
        if (!this.mTabletLayout) {
            syncFromEngine();
            refreshCardsUI();
        }
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && !this.mTabletLayout) {
            syncFromEngine();
            refreshCardsUI();
        }
    }

    @Override
    public void onStop() {
        if (this.mDeviceAudioManager != null) {
            this.mDeviceAudioManager.unregisterAudioDeviceCallback(this.mAudioDeviceCallback);
            this.mDeviceAudioManager = null;
        }
        this.mMainHandler.removeCallbacks(this.mRouteRefreshTask);
        super.onStop();
    }

    private void syncFromEngine() {
        DolbyAudioEffect effect = this.mFObserver != null ? this.mFObserver.getDolbyAudioEffect() : null;
        if (effect == null) {
            return;
        }
        try {
            this.mDolbyEnabled = effect.getDsOn();
            int profile = effect.getProfile();
            if (SpatialAudioProfile.isVisible(profile)) {
                this.mSelectedProfile = profile;
            }
        } catch (Exception e) {
            Log.w("FragProfilePresets", "Error reading initial Dolby state", e);
        }
    }

    private void buildProfileCards(LayoutInflater inflater) {
        if (this.mProfileCardsContainer == null) {
            return;
        }
        this.mProfileCardsContainer.removeAllViews();
        this.mCardViews.clear();
        this.mCardProfiles.clear();

        String[] profileNames = DAXApplication.getInstance().getProfileNames();
        int count = SpatialAudioProfile.count();
        for (int pos = 0; pos < count; pos++) {
            final int profile = SpatialAudioProfile.fromPosition(pos);
            View card = inflater.inflate(R.layout.item_profile_card, this.mProfileCardsContainer, false);
            ImageView iconView = card.findViewById(R.id.profileIcon);
            TextView titleView = card.findViewById(R.id.profileTitle);
            TextView subtitleView = card.findViewById(R.id.profileSubtitle);
            ImageButton editButton = card.findViewById(R.id.profileEditButton);

            if (iconView != null) {
                iconView.setImageResource(getIconRes(profile));
            }
            if (titleView != null && pos < profileNames.length) {
                titleView.setText(profileNames[pos]);
            }
            if (subtitleView != null) {
                subtitleView.setText(getSubtitleRes(profile));
            }

            card.setOnClickListener(v -> {
                if (!this.mDolbyEnabled || this.mFObserver == null) {
                    return;
                }
                if (profile == SpatialAudioProfile.ID && !isSpatialAudioAvailable(getContext())) {
                    return;
                }
                this.mFObserver.chooseProfile(profile);
                this.mFObserver.profileSettingsChanged(profile);
            });

            if (editButton != null) {
                editButton.setOnClickListener(v -> {
                    if (!this.mDolbyEnabled || this.mFObserver == null) {
                        return;
                    }
                    if (profile == SpatialAudioProfile.ID && !isSpatialAudioAvailable(getContext())) {
                        return;
                    }
                    this.mFObserver.chooseProfile(profile);
                    this.mFObserver.profileSettingsChanged(profile);
                    this.mFObserver.openProfileEditor(profile);
                });
            }

            this.mProfileCardsContainer.addView(card);
            this.mCardViews.add(card);
            this.mCardProfiles.add(profile);
        }
    }

    private int getIconRes(int profile) {
        if (profile == SpatialAudioProfile.ID) {
            return R.drawable.ic_spatial_profile;
        }
        switch (profile) {
            case 0:
                return R.drawable.ic_dynamic_profile_panel;
            case 1:
                return R.drawable.ic_movie_profile_panel;
            case 2:
                return R.drawable.ic_music_profile_panel;
            case 3:
            default:
                return R.drawable.ic_custom_profile_panel;
        }
    }

    private boolean isSpatialAudioAvailable(Context ctx) {
        return SpatialAudioProfile.isBluetoothMediaRouteActive(ctx);
    }

    public void refreshSpatialAudioState() {
        if (this.mTabletLayout) {
            if (this.mTabletProfilesAdapter != null) {
                this.mTabletProfilesAdapter.notifyDataSetChanged();
            }
            return;
        }
        refreshCardsUI();
        this.mMainHandler.removeCallbacks(this.mRouteRefreshTask);
        this.mMainHandler.postDelayed(this.mRouteRefreshTask, 200);
    }

    private int getSubtitleRes(int profile) {
        if (profile == SpatialAudioProfile.ID) {
            if (!isSpatialAudioAvailable(getContext())) {
                return R.string.spatial_audio_bluetooth_required;
            }
            return R.string.profile_spatial_subtitle;
        }
        switch (profile) {
            case 0:
                return R.string.profile_dynamic_subtitle;
            case 1:
                return R.string.profile_movie_subtitle;
            case 2:
                return R.string.profile_music_subtitle;
            case 3:
            default:
                return R.string.profile_custom_subtitle;
        }
    }

    private void refreshCardsUI() {
        Context ctx = getContext();
        if (ctx == null || this.mTabletLayout) {
            return;
        }
        boolean spatialAvailable = isSpatialAudioAvailable(ctx);
        for (int i = 0; i < this.mCardViews.size(); i++) {
            View card = this.mCardViews.get(i);
            int profile = this.mCardProfiles.get(i);
            boolean isSpatial = profile == SpatialAudioProfile.ID;
            boolean available = !isSpatial || spatialAvailable;
            boolean interactive = this.mDolbyEnabled && available;
            boolean selected = interactive && (profile == this.mSelectedProfile);

            card.setSelected(selected);
            card.setEnabled(interactive);
            card.setClickable(interactive);
            card.setAlpha(this.mDolbyEnabled ? 1.0f : 0.48f);
            float contentAlpha = (this.mDolbyEnabled && !available) ? 0.45f : 1.0f;

            View iconBadge = card.findViewById(R.id.profileIconBadge);
            if (iconBadge != null) {
                iconBadge.setSelected(selected);
                iconBadge.setAlpha(contentAlpha);
            }
            ImageView iconView = card.findViewById(R.id.profileIcon);
            if (iconView != null) {
                int iconColor = selected
                        ? DAXApplication.resolveThemeColor(ctx, R.attr.m3OnPrimary, R.color.m3OnPrimary)
                        : DAXApplication.resolveThemeColor(ctx, R.attr.m3OnSurfaceVariant, R.color.m3OnSurfaceVariant);
                iconView.setColorFilter(iconColor, PorterDuff.Mode.SRC_IN);
            }
            TextView titleView = card.findViewById(R.id.profileTitle);
            if (titleView != null) {
                titleView.setAlpha(contentAlpha);
                titleView.setTextColor(selected
                        ? DAXApplication.resolveThemeColor(ctx, R.attr.m3OnPrimaryContainer, R.color.m3OnPrimaryContainer)
                        : DAXApplication.resolveThemeColor(ctx, R.attr.m3OnSurface, R.color.m3OnSurface));
            }
            TextView subtitleView = card.findViewById(R.id.profileSubtitle);
            if (subtitleView != null) {
                subtitleView.setAlpha(contentAlpha);
                if (isSpatial) {
                    subtitleView.setText(getSubtitleRes(profile));
                }
                subtitleView.setTextColor(selected
                        ? DAXApplication.resolveThemeColor(ctx, R.attr.m3OnPrimaryContainer, R.color.m3OnPrimaryContainer)
                        : DAXApplication.resolveThemeColor(ctx, R.attr.m3OnSurfaceVariant, R.color.m3OnSurfaceVariant));
                if (selected) {
                    subtitleView.setAlpha(0.85f);
                }
            }
            ImageButton editButton = card.findViewById(R.id.profileEditButton);
            if (editButton != null) {
                editButton.setSelected(selected);
                editButton.setEnabled(interactive);
                editButton.setClickable(interactive);
                editButton.setAlpha(contentAlpha);
                int editColor = selected
                        ? DAXApplication.resolveThemeColor(ctx, R.attr.m3Primary, R.color.m3Primary)
                        : DAXApplication.resolveThemeColor(ctx, R.attr.m3OnSurfaceVariant, R.color.m3OnSurfaceVariant);
                editButton.setColorFilter(editColor, PorterDuff.Mode.SRC_IN);
            }
        }
    }

    public void setDolbyEnabled(boolean enabled) {
        this.mDolbyEnabled = enabled;
        if (!this.mTabletLayout) {
            refreshCardsUI();
        }
    }

    public void updateProfileSettings(int i) {
        if (!SpatialAudioProfile.isVisible(i)) return;
        int position = SpatialAudioProfile.toPosition(i);
        IDsFragObserver iDsFragObserver = this.mFObserver;
        if ((iDsFragObserver == null ? null : iDsFragObserver.getDolbyAudioEffect()) != null) {
            this.mSelectedProfile = i;
            if (this.mTabletLayout) {
                TabletProfilesAdapter tabletProfilesAdapter = this.mTabletProfilesAdapter;
                if (tabletProfilesAdapter != null) {
                    tabletProfilesAdapter.setProfileSelected(position);
                }
            } else {
                refreshCardsUI();
            }
            return;
        }
        Log.e("FragProfilePresets", "updateProfileSettings(): Dolby audio effect is null!");
    }

    public void updateProfileModificationState(int profile) {
        // Phone now edits profiles inside a dedicated FragProfilePanel screen managed by MainActivity.
    }

    public void setGeqViewEnabled(int i) {
        // Phone now edits profiles inside a dedicated FragProfilePanel screen managed by MainActivity.
    }

    @Override // android.widget.AdapterView.OnItemClickListener
    public void onItemClick(AdapterView<?> adapterView, View view, int i, long j) {
        if (getView() == null || this.mFObserver == null || adapterView != getView().findViewById(R.id.presetsListView)) {
            return;
        }
        this.mFObserver.chooseProfile(SpatialAudioProfile.fromPosition(i));
        this.mFObserver.profileSettingsChanged(SpatialAudioProfile.fromPosition(i));
    }
}
