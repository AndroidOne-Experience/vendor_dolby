package com.dolby.daxappui;

import com.dolby.dax.SpatialAudioProfile;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

class TabletProfilesAdapter extends BaseAdapter {
    private final Context mContext;
    private int mSelectedProfile = SpatialAudioProfile.toPosition(0);
    private final String[] mProfileNames = DAXApplication.getInstance().getProfileNames();
    private final Profile[] mProfiles = new Profile[SpatialAudioProfile.count()];

    @Override // android.widget.Adapter
    public long getItemId(int i) {
        return i;
    }

    private class Holder {
        ImageView imageView;
        int position;
        TextView title;

        private Holder() {
        }
    }

    TabletProfilesAdapter(Context context) {
        this.mContext = context;
        int offset = SpatialAudioProfile.isSupported() ? 1 : 0;
        if (offset == 1) this.mProfiles[0] = new Profile(R.drawable.ic_spatial_profile, R.drawable.ic_spatial_profile);
        this.mProfiles[offset] = new Profile(R.drawable.ic_dynamic_profile_panel, R.drawable.ic_dynamic_unselected_profile_panel);
        this.mProfiles[offset + 1] = new Profile(R.drawable.ic_movie_profile_panel, R.drawable.ic_movie_unselected_profile_panel);
        this.mProfiles[offset + 2] = new Profile(R.drawable.ic_music_profile_panel, R.drawable.ic_music_unselected_profile_panel);
        this.mProfiles[offset + 3] = new Profile(R.drawable.ic_custom_profile_panel, R.drawable.ic_custom_unselected_profile_panel);
    }

    @Override // android.widget.Adapter
    public int getCount() {
        return this.mProfiles.length;
    }

    @Override // android.widget.Adapter
    public Profile getItem(int i) {
        return this.mProfiles[i];
    }
    @Override
    public boolean isEnabled(int position) {
        int profile = SpatialAudioProfile.fromPosition(position);
        if (profile == SpatialAudioProfile.ID) {
            return SpatialAudioProfile.isBluetoothMediaRouteActive(this.mContext);
        }
        return true;
    }

    @Override // android.widget.Adapter
    public View getView(int i, View view, ViewGroup viewGroup) {
        Holder holder;
        if (view == null) {
            view = LayoutInflater.from(this.mContext).inflate(R.layout.profile_list_item, (ViewGroup) null);
            holder = new Holder();
            holder.imageView = (ImageView) view.findViewById(R.id.profileIcon);
            holder.title = (TextView) view.findViewById(R.id.profileName);
            holder.position = i;
            view.setTag(holder);
        } else {
            holder = (Holder) view.getTag();
        }
        boolean enabled = isEnabled(i);
        view.setAlpha(enabled ? 1.0f : 0.45f);
        holder.title.setText(this.mProfileNames[i]);
        holder.imageView.setImageResource(this.mProfiles[i].getIcon(i == this.mSelectedProfile));
        holder.title.setTextColor(DAXApplication.resolveThemeColor(
                this.mContext, R.attr.m3OnPrimaryContainer, R.color.colorSelectedTabText));
        return view;
    }

    void setProfileSelected(int i) {
        this.mSelectedProfile = i;
        notifyDataSetChanged();
    }
}
