package com.dolby.daxappui;

import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.support.v4.app.FragmentManager;
import android.support.v4.app.FragmentTransaction;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

public class FragMainContent extends Fragment {
    @Override // android.support.v4.app.Fragment
    public View onCreateView(LayoutInflater layoutInflater, ViewGroup viewGroup, Bundle bundle) {
        View view = layoutInflater.inflate(R.layout.content_main, viewGroup, false);
        FragmentManager childFragmentManager = getChildFragmentManager();
        FragmentTransaction beginTransaction = childFragmentManager.beginTransaction();
        if (getResources().getBoolean(R.bool.tabletLayout) && childFragmentManager.findFragmentById(R.id.fragProfilePanelTablet) == null) {
            beginTransaction.replace(R.id.fragProfilePanelTablet, new FragProfilePanel());
        }
        if (childFragmentManager.findFragmentById(R.id.fragProfilePanel) == null) {
            beginTransaction.replace(R.id.fragProfilePanel, new FragProfilePresets());
        }
        beginTransaction.commit();
        return view;
    }
}
