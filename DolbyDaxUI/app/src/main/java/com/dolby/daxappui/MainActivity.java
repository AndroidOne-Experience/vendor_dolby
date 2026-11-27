package com.dolby.daxappui;

import com.dolby.dax.SpatialAudioProfile;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.ColorDrawable;
import android.hardware.usb.UsbDevice;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.support.design.widget.NavigationView;
import android.support.v4.app.Fragment;
import android.support.v4.app.FragmentManager;
import android.support.v4.app.FragmentTransaction;
import android.support.v4.view.MenuItemCompat;
import android.support.v4.view.ViewPager;
import android.support.v4.widget.DrawerLayout;
import android.support.v7.app.ActionBar;
import android.support.v7.app.ActionBarDrawerToggle;
import android.support.v7.app.AlertDialog;
import android.support.v7.app.AppCompatActivity;
import android.support.v7.widget.SwitchCompat;
import android.support.v7.widget.Toolbar;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.text.SpannableStringBuilder;
import android.text.style.TypefaceSpan;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RelativeLayout;
import android.widget.TextView;
import com.dolby.dax.DolbyAudioEffect;
import com.dolby.daxappui.DAXApplication;
import com.dolby.daxappui.exploreDolby.FragExploreDolbyAtmos;
import com.dolby.daxservice.DaxService;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class MainActivity extends AppCompatActivity implements NavigationView.OnNavigationItemSelectedListener, IDsFragObserver {
    private static final String TAG_MAIN_CONTENT = "main_content";
    private static final String TAG_PROFILE_EDITOR = "profile_editor";
    private static final String TAG_SETTINGS = "app_settings";
    private static final String TAG_EXPLORE_DOLBY = "explore_dolby";
    private static AudioManager mAudioManager;
    private static Method methodGetDevicesForStream;
    private int mDevice;
    private DrawerLayout mDrawerLayout;
    private ActionBarDrawerToggle mDrawerToggle;
    private Handler mHandler;
    private RelativeLayout mHdmiLayout;
    private RelativeLayout mPowerOffLayout;
    private String mProductVersion;
    private boolean mTabletLayout;
    private DolbyAudioEffect mDolbyAudio = null;
    private AlertDialog mResetConfirmationDialog;
    private AlertDialog mAppearanceDialog;
    private BroadcastReceiver mDolbyIntentReceiver = new BroadcastReceiver() { // from class: com.dolby.daxappui.MainActivity.1
@Override // android.content.BroadcastReceiver
        public void onReceive(Context context, Intent intent) {
            try {
                String action = intent.getAction();
                Log.d("MainActivity", "mDolbyIntentReceiver, action = " + action);
                if (action.equals("com.dolby.intent.action.DAP_PARAMS_UPDATE")) {
                    String stringExtra = intent.getStringExtra("event name");
                    char c = 65535;
                    switch (stringExtra.hashCode()) {
                        case -1146943738:
                            if (stringExtra.equals("profile_change")) {
                                c = 1;
                                break;
                            }
                            break;
                        case 173585614:
                            if (stringExtra.equals("ds_state_change")) {
                                c = 3;
                                break;
                            }
                            break;
                        case 893024970:
                            if (stringExtra.equals("reset_profile_setting")) {
                                c = 2;
                                break;
                            }
                            break;
                        case 1577092565:
                            if (stringExtra.equals("profile_setting_change")) {
                                c = 0;
                                break;
                            }
                            break;
                    }
                    if (c == 0 || c == 1) {
                        int intExtra = intent.getIntExtra("Integer Value", 0);
                        if (MainActivity.this.mDolbyAudio != null) {
                            try {
                                if (MainActivity.this.mDolbyAudio.getProfile() != intExtra) {
                                    return;
                                }
                            } catch (Exception e) {
                                Log.w("MainActivity", "Error getting profile in mDolbyIntentReceiver", e);
                                MainActivity.this.releaseDolbyAudio();
                            }
                        }
                        if (SpatialAudioProfile.isVisible(intExtra)) {
                            MainActivity.this.profileSettingsChanged(intExtra);
                            return;
                        }
                        Log.d("MainActivity", "profile index is not visible");
                        return;
                    }
                    if (c != 2) {
                        if (c != 3) {
                            return;
                        }
                        MainActivity.this.dsPowerChanged(intent.getIntExtra("Integer Value", 0) > 0);
                        return;
                    } else {
                        int intExtra2 = intent.getIntExtra("Integer Value", 0);
                        if (SpatialAudioProfile.isVisible(intExtra2)) {
                            MainActivity.this.resetProfile(intExtra2);
                            return;
                        }
                        Log.d("MainActivity", "profile index is not visible");
                        return;
                    }
                }
                if (action.equals("audio_server_restarted")) {
                    if (MainActivity.this.mDolbyAudio != null) {
                        try {
                            MainActivity.this.mDolbyAudio.release();
                        } catch (Exception ignored) {}
                        MainActivity.this.mDolbyAudio = null;
                    }
                    try {
                        MainActivity.this.mDolbyAudio = new DolbyAudioEffect(0, 0);
                        Log.d("MainActivity", "Dax effect recreate successfully");
                    } catch (Exception e) {
                        Log.e("MainActivity", "Failed to recreate Dax effect on audio_server_restarted", e);
                        MainActivity.this.mDolbyAudio = null;
                    }
                    if (MainActivity.this.getSupportFragmentManager().getBackStackEntryCount() == 0) {
                        MainActivity.this.setInitUIState();
                    } else {
                        MainActivity.this.syncActiveEditorState();
                    }
                }
            } catch (Exception e) {
                Log.e("MainActivity", "Exception found in MainActivity::onReceive()");
                e.printStackTrace();
            }
        }
    };
    private final BroadcastReceiver mDeviceReceiver = new BroadcastReceiver() { // from class: com.dolby.daxappui.MainActivity.2
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            Bundle extras = intent.getExtras();
            Log.d("MainActivity", "mDeviceReceiver, action = " + action);
            boolean update = false;
            boolean deviceAlreadySelected = false;
            if ("android.intent.action.HEADSET_PLUG".equals(action)) {
                update = true;
                if (extras.getInt("state") != 0) {
                    mDevice = 8;
                    deviceAlreadySelected = true;
                }
            } else if ("android.hardware.usb.action.USB_DEVICE_ATTACHED".equals(action)) {
                UsbDevice device = (UsbDevice) intent.getParcelableExtra("device");
                if (device != null) {
                    for (int index = 0; index < device.getInterfaceCount(); index++) {
                        if (device.getInterface(index).getInterfaceClass() == 1) {
                            mDevice = 16384;
                            update = true;
                        }
                    }
                }
                deviceAlreadySelected = true;
            } else if ("android.hardware.usb.action.USB_DEVICE_DETACHED".equals(action)) {
                if ((getActiveDevices() & 67125248) != 0) {
                    try { Thread.sleep(1000L); } catch (Exception e) { e.printStackTrace(); }
                    update = true;
                }
            } else if ("android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED".equals(action)) {
                int state = intent.getIntExtra("android.bluetooth.profile.extra.STATE", Integer.MIN_VALUE);
                if (state == 2) {
                    mDevice = 128;
                    update = true;
                    deviceAlreadySelected = true;
                } else if (state == 0 && (getActiveDevices() & 896) != 0) {
                    try { Thread.sleep(200L); } catch (Exception e) { e.printStackTrace(); }
                    update = true;
                }
            } else if ("android.bluetooth.adapter.action.STATE_CHANGED".equals(action)) {
                if (intent.getIntExtra("android.bluetooth.adapter.extra.STATE", -1) == 10
                        && (getActiveDevices() & 896) != 0) {
                    try { Thread.sleep(1000L); } catch (Exception e) { e.printStackTrace(); }
                    update = true;
                }
            } else if ("android.intent.action.HDMI_PLUGGED".equals(action)
                    || "android.media.action.HDMI_AUDIO_PLUG".equals(action)) {
                if (intent.getBooleanExtra("state", false)) {
                    if (mDrawerLayout != null) {
                        ViewGroup parent = (ViewGroup) mHdmiLayout.getParent();
                        if (parent != null) parent.removeView(mHdmiLayout);
                        mDrawerLayout.addView(mHdmiLayout);
                    }
                } else if (mHdmiLayout != null) {
                    ViewGroup parent = (ViewGroup) mHdmiLayout.getParent();
                    if (parent != null) parent.removeView(mHdmiLayout);
                }
                update = true;
                deviceAlreadySelected = true;
            }
            if (update) {
                if (!deviceAlreadySelected) mDevice = getActiveDevices();
                setGeqViewEnabled();
                refreshSpatialAudioRouteState();
                if (mHandler != null) {
                    mHandler.postDelayed(MainActivity.this::refreshSpatialAudioRouteState, 200L);
                }
            }
        }
    };

    @Override // android.app.Activity
    public boolean onCreateOptionsMenu(Menu menu) {
        return true;
    }
    private FragMainContent getMainContentFragment() {
        FragmentManager fm = getSupportFragmentManager();
        Fragment tagged = fm.findFragmentByTag(TAG_MAIN_CONTENT);
        if (tagged instanceof FragMainContent) {
            return (FragMainContent) tagged;
        }
        Fragment byId = fm.findFragmentById(R.id.containerView);
        if (byId instanceof FragMainContent) {
            return (FragMainContent) byId;
        }
        return null;
    }

    private FragProfilePanel getActiveProfileEditor() {
        FragmentManager fm = getSupportFragmentManager();
        if (fm.getBackStackEntryCount() == 0) {
            return null;
        }
        Fragment fragment = fm.findFragmentByTag(TAG_PROFILE_EDITOR);
        if (fragment instanceof FragProfilePanel && fragment.isAdded() && !fragment.isRemoving() && fragment.isVisible()) {
            return (FragProfilePanel) fragment;
        }
        return null;
    }

    public void profileSettingsChanged(int i) {
        FragMainContent fragMainContent;
        FragProfilePanel fragProfilePanel;
        // Never let a profile refresh re-select a tab while Dolby is off. The
        // engine still remembers its last active profile, but the UI contract is
        // that no profile pill is shown until Dolby is enabled again.
        if (this.mDolbyAudio != null) {
            try {
                if (!this.mDolbyAudio.getDsOn()) {
                    return;
                }
            } catch (Exception e) {
                Log.w("MainActivity", "Error checking getDsOn in profileSettingsChanged", e);
                releaseDolbyAudio();
            }
        }
        int profile = i;
        if (SpatialAudioProfile.isSupported()
                && profile == SpatialAudioProfile.ID
                && !SpatialAudioProfile.isBluetoothMediaRouteActive(this)) {
            chooseProfile(0);
            profile = 0;
        }
        FragProfilePanel editorPanel = getActiveProfileEditor();
        if (editorPanel != null) {
            editorPanel.updateProfilePanel(profile);
            updateEditorActionBarTitle(profile);
            return;
        }
        if (getSupportFragmentManager().getBackStackEntryCount() != 0 || (fragMainContent = getMainContentFragment()) == null) {
            return;
        }
        FragProfilePresets fragProfilePresets = (FragProfilePresets) fragMainContent.getChildFragmentManager().findFragmentById(R.id.fragProfilePanel);
        if (fragProfilePresets != null) {
            fragProfilePresets.updateProfileSettings(profile);
        }
        if (!this.mTabletLayout || (fragProfilePanel = (FragProfilePanel) fragMainContent.getChildFragmentManager().findFragmentById(R.id.fragProfilePanelTablet)) == null) {
            return;
        }
        fragProfilePanel.updateProfilePanel(profile);
    }

    public int getActiveDevices() {
        try {
            return ((Integer) methodGetDevicesForStream.invoke(mAudioManager, 3)).intValue();
        } catch (Exception e) {
            e.printStackTrace();
            return 0;
        }
    }

    void setGeqViewEnabled() {
        FragMainContent fragMainContent;
        FragProfilePanel fragProfilePanel;
        DolbyAudioEffect dolbyAudioEffect;
        FragProfilePanel editorPanel = getActiveProfileEditor();
        if (editorPanel != null) {
            editorPanel.setGeqViewEnabled();
            return;
        }
        if (getSupportFragmentManager().getBackStackEntryCount() != 0 || (fragMainContent = getMainContentFragment()) == null) {
            return;
        }
        FragProfilePresets fragProfilePresets = (FragProfilePresets) fragMainContent.getChildFragmentManager().findFragmentById(R.id.fragProfilePanel);
        if (fragProfilePresets != null && (dolbyAudioEffect = getDolbyAudioEffect()) != null) {
            try {
                fragProfilePresets.setGeqViewEnabled(dolbyAudioEffect.getProfile());
            } catch (Exception e) {
                Log.w("MainActivity", "Error getting profile in setGeqViewEnabled", e);
                releaseDolbyAudio();
            }
        }
        if (!this.mTabletLayout || (fragProfilePanel = (FragProfilePanel) fragMainContent.getChildFragmentManager().findFragmentById(R.id.fragProfilePanelTablet)) == null) {
            return;
        }
        fragProfilePanel.setGeqViewEnabled();
    }

    @Override
    protected void onApplyThemeResource(Resources.Theme theme, int resid, boolean first) {
        super.onApplyThemeResource(theme, resid, first);
        int themeColor = getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, MODE_PRIVATE)
                .getInt(DAXApplication.APPEARANCE_THEME_COLOR, DAXApplication.THEME_COLOR_MONOCHROME);
        theme.applyStyle(DAXApplication.getThemeOverlayResId(themeColor), true);
    }

    @Override // android.support.v7.app.AppCompatActivity, android.support.v4.app.FragmentActivity, android.support.v4.app.SupportActivity, android.app.Activity
    protected void onCreate(Bundle bundle) {
        ViewGroup viewGroup;
        ActionBar supportActionBar;
        DAXApplication.applyAppearanceMode(this,
                getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, MODE_PRIVATE)
                        .getInt(DAXApplication.APPEARANCE_MODE, DAXApplication.APPEARANCE_DARK));
        super.onCreate(bundle);
        int themeColor = getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, MODE_PRIVATE)
                .getInt(DAXApplication.APPEARANCE_THEME_COLOR, DAXApplication.THEME_COLOR_MONOCHROME);
        getTheme().applyStyle(DAXApplication.getThemeOverlayResId(themeColor), true);
        this.mProductVersion = DAXApplication.getInstance().getProductVersion();
        String str = this.mProductVersion;
        if (str == null) {
            Log.e("MainActivity", "Could not get the product version");
            return;
        }
        String substring = str.substring(0, 3);
        IntentFilter intentFilter = new IntentFilter();
        intentFilter.addAction("com.dolby.intent.action.DAP_PARAMS_UPDATE");
        intentFilter.addAction("audio_server_restarted");
        registerReceiver(this.mDolbyIntentReceiver, intentFilter,
                DaxService.PERMISSION, null);
        try {
            this.mDolbyAudio = new DolbyAudioEffect(0, 0);
        } catch (Exception e) {
            Log.e("MainActivity", "Failed to create DolbyAudioEffect in onCreate", e);
            this.mDolbyAudio = null;
        }
        try {
            Constructor<?>[] declaredConstructors = AudioManager.class.getDeclaredConstructors();
            int length = declaredConstructors.length;
            Constructor<?> constructor = null;
            for (int i = 0; i < length; i++) {
                constructor = declaredConstructors[i];
                if (constructor.getGenericParameterTypes().length == 0) {
                    break;
                }
            }
            constructor.setAccessible(true);
            mAudioManager = (AudioManager) constructor.newInstance(new Object[0]);
            methodGetDevicesForStream = mAudioManager.getClass().getDeclaredMethod("getDevicesForStream", Integer.TYPE);
        } catch (Exception e) {
            e.printStackTrace();
        }
        IntentFilter intentFilter2 = new IntentFilter();
        intentFilter2.addAction("android.intent.action.HEADSET_PLUG");
        intentFilter2.addAction("android.hardware.usb.action.USB_DEVICE_ATTACHED");
        intentFilter2.addAction("android.hardware.usb.action.USB_DEVICE_DETACHED");
        intentFilter2.addAction("android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED");
        intentFilter2.addAction("android.bluetooth.adapter.action.STATE_CHANGED");
        if (28 <= Build.VERSION.SDK_INT) {
            intentFilter2.addAction("android.media.action.HDMI_AUDIO_PLUG");
        } else {
            try {
                Field field = Class.forName("android.view.WindowManagerPolicy").getField("ACTION_HDMI_PLUGGED");
                if (field.getType() == String.class) {
                    intentFilter2.addAction((String) field.get(null));
                }
            } catch (ClassNotFoundException e2) {
                throw new RuntimeException(e2);
            } catch (Exception e3) {
                e3.printStackTrace();
            }
        }
        registerReceiver(this.mDeviceReceiver, intentFilter2);
        this.mTabletLayout = getResources().getBoolean(R.bool.tabletLayout);
        // Let the window determine orientation so short split-screen windows
        // are laid out at their actual size instead of portrait compatibility bounds.
        setContentView(R.layout.activity_main);
        applyAdaptivePowerLayout(getResources().getConfiguration(), isInMultiWindowMode());
        updateSystemBarAppearance();
        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(DAXApplication.resolveThemeColor(this, R.attr.m3Surface, R.color.colorStatusBar));
            getWindow().setNavigationBarColor(DAXApplication.resolveThemeColor(this, R.attr.m3Surface, R.color.m3Surface));
        }
        Toolbar toolbar = (Toolbar) findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayShowTitleEnabled(false);
            getSupportActionBar().setDisplayShowHomeEnabled(false);
            getSupportActionBar().setDisplayHomeAsUpEnabled(false);
        }
        this.mDrawerLayout = (DrawerLayout) findViewById(R.id.drawer_layout);
        this.mDrawerToggle = new ActionBarDrawerToggle(this, this.mDrawerLayout, toolbar, R.string.navigation_drawer_open, R.string.navigation_drawer_close);
        this.mDrawerToggle.setDrawerIndicatorEnabled(false);
        this.mDrawerToggle.setToolbarNavigationClickListener(new View.OnClickListener() { // from class: com.dolby.daxappui.-$$Lambda$MainActivity$HSGO6IFSkcelc_691wXyeHK-KLk
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$onCreate$0$MainActivity(view);
            }
        });
        this.mDrawerLayout.addDrawerListener(this.mDrawerToggle);
        this.mDrawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
        final NavigationView navigationView = (NavigationView) findViewById(R.id.nav_view);
        navigationView.setNavigationItemSelectedListener(this);
        navigationView.setItemIconTintList(null);
        View settingsButton = findViewById(R.id.settingsButton);
        if (settingsButton != null) {
            settingsButton.setOnClickListener(view -> openSettingsPage());
        }
        View toolbarPowerButton = findViewById(R.id.toolbarPowerButton);
        if (toolbarPowerButton != null) {
            toolbarPowerButton.setOnClickListener(view -> togglePowerFromToolbar());
            toolbarPowerButton.setSoundEffectsEnabled(false);
            boolean initialPowerOn = true;
            if (this.mDolbyAudio != null) {
                try {
                    initialPowerOn = this.mDolbyAudio.getDsOn();
                } catch (Exception ignored) {}
            }
            updateToolbarPowerButton(initialPowerOn);
        }
        final FragmentManager fm = getSupportFragmentManager();
        if (bundle == null) {
            FragmentTransaction beginTransaction = fm.beginTransaction();
            beginTransaction.replace(R.id.containerView, new FragMainContent(), TAG_MAIN_CONTENT);
            beginTransaction.commit();
        }
        fm.addOnBackStackChangedListener(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            syncChromeForBackStack(fm);
        });
        this.mPowerOffLayout = (RelativeLayout) getLayoutInflater().inflate(R.layout.power_off, (ViewGroup) null).findViewById(R.id.poweroffLayout);
        this.mPowerOffLayout.setLayoutParams(new RelativeLayout.LayoutParams(-1, -1));
        if (this.mTabletLayout && (supportActionBar = getSupportActionBar()) != null) {
            supportActionBar.setBackgroundDrawable(new ColorDrawable(DAXApplication.resolveThemeColor(this, R.attr.m3Surface, R.color.colorTitleBar)));
        }
        TextView textView = (TextView) this.mPowerOffLayout.findViewById(R.id.powerOffText);
        if (textView != null) {
            if (substring.equals("DS1")) {
                textView.setText(getResources().getString(R.string.ds1_power_off_text));
            } else {
                textView.setText(getResources().getString(R.string.power_off_text));
            }
        }
        this.mHandler = new Handler();
        final LinearLayout linearLayout = (LinearLayout) findViewById(R.id.mainLayout);
        linearLayout.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() { // from class: com.dolby.daxappui.MainActivity.3
            @Override // android.view.ViewTreeObserver.OnGlobalLayoutListener
            public void onGlobalLayout() {
                linearLayout.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                View logoView = MainActivity.this.findViewById(R.id.dsLogoText);
                if (logoView instanceof TextView) {
                    TextView textView2 = (TextView) logoView;
                    if (MainActivity.this.mProductVersion.substring(0, 3).equals("DS1")) {
                        navigationView.getMenu().findItem(R.id.nav_exploredolby).setVisible(false);
                        textView2.setText(MainActivity.this.getResources().getString(R.string.app_name_ds1));
                    } else {
                        textView2.setText(MainActivity.this.getResources().getString(R.string.app_title));
                    }
                }
            }
        });
        this.mHdmiLayout = (RelativeLayout) getLayoutInflater().inflate(R.layout.hdmi_page, (ViewGroup) null).findViewById(R.id.hdmi_layout);
        this.mHdmiLayout.setLayoutParams(new RelativeLayout.LayoutParams(-1, -1));
        if (this.mHdmiLayout != null && (viewGroup = (ViewGroup) this.mHdmiLayout.getParent()) != null) {
            viewGroup.removeView(this.mHdmiLayout);
        }
        navigationView.getMenu();
        final MenuItem launcherItem = navigationView.getMenu().findItem(R.id.nav_launcher_icon);
        if (launcherItem != null) {
            final ComponentName aliasComponent = new ComponentName(this, "com.dolby.daxappui.MainActivityLauncherAlias");
            final View actionView = MenuItemCompat.getActionView(launcherItem);
            final Switch switchView = (actionView != null) ? (Switch) actionView.findViewById(R.id.nav_switch_launcher_icon) : null;
            if (switchView != null) {
                int enabledState = getPackageManager().getComponentEnabledSetting(aliasComponent);
                boolean isHidden = (enabledState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED);
                switchView.setChecked(isHidden);
                switchView.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        int newState = isChecked
                                ? PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                                : PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
                        getPackageManager().setComponentEnabledSetting(aliasComponent, newState, PackageManager.DONT_KILL_APP);
                    }
                });
            }
        }
        if (bundle != null && fm.getBackStackEntryCount() > 0) {
            syncChromeForBackStack(fm);
        }
    }

    public /* synthetic */ void lambda$onCreate$0$MainActivity(View view) {
        onBackPressed();
    }

    @Override // android.support.v4.app.FragmentActivity, android.app.Activity
    protected void onPause() {
        Log.i("MainActivity", "onPause()");
        super.onPause();
        DolbyAudioEffect dolbyAudioEffect = this.mDolbyAudio;
        if (dolbyAudioEffect != null) {
            try {
                dolbyAudioEffect.release();
            } catch (Exception ignored) {}
            this.mDolbyAudio = null;
        }
    }

    @Override // android.support.v4.app.FragmentActivity, android.app.Activity
    protected void onResume() {
        Log.i("MainActivity", "onResume()");
        super.onResume();
        int appearanceMode = getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, MODE_PRIVATE)
                .getInt(DAXApplication.APPEARANCE_MODE, DAXApplication.APPEARANCE_DARK);
        if (appearanceMode == DAXApplication.APPEARANCE_SYSTEM) {
            boolean currentlyDark = (getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            if (currentlyDark != DAXApplication.systemUsesDarkTheme(this)) {
                DAXApplication.applyAppearanceMode(this, appearanceMode);
                recreate();
                return;
            }
        }
        if (this.mDolbyAudio == null) {
            try {
                this.mDolbyAudio = new DolbyAudioEffect(0, 0);
                if (!this.mDolbyAudio.hasControl()) {
                    Log.w("MainActivity", "Dolby audio effect is out of control");
                }
            } catch (Exception e) {
                Log.e("MainActivity", "Failed to create DolbyAudioEffect in onResume", e);
                this.mDolbyAudio = null;
            }
        }
        if (getSupportFragmentManager().getBackStackEntryCount() == 0) {
            setInitUIState();
        } else {
            syncActiveEditorState();
        }
        refreshSpatialAudioRouteState();
    }

    @Override // android.support.v7.app.AppCompatActivity, android.support.v4.app.FragmentActivity, android.app.Activity
    public void onStart() {
        super.onStart();
        this.mDevice = getActiveDevices();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyAdaptivePowerLayout(newConfig, isInMultiWindowMode());
    }

    @Override
    public void onMultiWindowModeChanged(boolean isInMultiWindowMode, Configuration newConfig) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig);
        applyAdaptivePowerLayout(newConfig, isInMultiWindowMode);
    }

    private void applyAdaptivePowerLayout(Configuration configuration, boolean inMultiWindow) {
        Configuration cfg = configuration != null ? configuration : getResources().getConfiguration();
        boolean ultraCompact = cfg.screenHeightDp > 0 && cfg.screenHeightDp < 340;
        boolean compact = ultraCompact || inMultiWindow || (cfg.screenHeightDp > 0 && cfg.screenHeightDp < 560);
        boolean atRoot = getSupportFragmentManager().getBackStackEntryCount() == 0;

        View powerDock = findViewById(R.id.powerDockContainer);
        if (powerDock != null) {
            if (inMultiWindow) {
                powerDock.setVisibility(View.GONE);
            } else {
                powerDock.setVisibility(atRoot ? View.VISIBLE : View.GONE);
                float density = getResources().getDisplayMetrics().density;
                int topPad = Math.round((ultraCompact ? 0 : (compact ? 2 : 6)) * density);
                int bottomPad = Math.round((ultraCompact ? 4 : (compact ? 6 : 14)) * density);
                powerDock.setPadding(
                        powerDock.getPaddingLeft(),
                        topPad,
                        powerDock.getPaddingRight(),
                        bottomPad);
            }
        }

        View toolbarPowerButton = findViewById(R.id.toolbarPowerButton);
        if (toolbarPowerButton != null) {
            toolbarPowerButton.setVisibility(inMultiWindow ? View.VISIBLE : View.GONE);
        }

        FragPower fragPower = (FragPower) getSupportFragmentManager().findFragmentById(R.id.fragPower);
        if (fragPower != null) {
            fragPower.applyAdaptiveSizing(compact, ultraCompact);
        }

        FragMainContent rootMain = getMainContentFragment();
        if (rootMain != null && rootMain.isAdded()) {
            FragProfilePresets presets = (FragProfilePresets) rootMain.getChildFragmentManager()
                    .findFragmentById(R.id.fragProfilePanel);
            if (presets != null) {
                presets.setSplitScreenMode(inMultiWindow);
            }
        }
    }

    @Override // android.app.Activity, android.view.Window.Callback
    public void onWindowFocusChanged(boolean z) {
        DolbyAudioEffect dolbyAudioEffect;
        Log.i("MainActivity", "onWindowFocusChanged(" + z + ")");
        super.onWindowFocusChanged(z);
        // An app-owned dialog has its own window, so showing it temporarily removes
        // focus from the activity. Keep the effect alive while the reset dialog is
        // visible; Continue needs this same controlled effect to perform the reset.
        if (!z && ((this.mResetConfirmationDialog != null && this.mResetConfirmationDialog.isShowing())
                || (this.mAppearanceDialog != null && this.mAppearanceDialog.isShowing()))) {
            return;
        }
        if (!z || this.mDolbyAudio != null) {
            if (z || (dolbyAudioEffect = this.mDolbyAudio) == null) {
                return;
            }
            try {
                dolbyAudioEffect.release();
            } catch (Exception ignored) {}
            this.mDolbyAudio = null;
            return;
        }
        try {
            this.mDolbyAudio = new DolbyAudioEffect(0, 0);
            if (!this.mDolbyAudio.hasControl()) {
                Log.w("MainActivity", "Dolby audio effect is out of control");
            }
        } catch (Exception e) {
            Log.e("MainActivity", "Failed to create DolbyAudioEffect in onWindowFocusChanged", e);
            this.mDolbyAudio = null;
        }
        if (getSupportFragmentManager().getBackStackEntryCount() == 0) {
            setInitUIState();
        } else {
            syncActiveEditorState();
        }
    }

    @Override // android.support.v7.app.AppCompatActivity, android.support.v4.app.FragmentActivity, android.app.Activity
    protected void onDestroy() {
        super.onDestroy();
        if (this.mResetConfirmationDialog != null) {
            this.mResetConfirmationDialog.dismiss();
            this.mResetConfirmationDialog = null;
        }
        if (this.mAppearanceDialog != null) {
            this.mAppearanceDialog.dismiss();
            this.mAppearanceDialog = null;
        }
        DolbyAudioEffect dolbyAudioEffect = this.mDolbyAudio;
        if (dolbyAudioEffect != null) {
            try {
                dolbyAudioEffect.release();
            } catch (Exception ignored) {}
            this.mDolbyAudio = null;
        }
        unregisterReceiver(this.mDolbyIntentReceiver);
        unregisterReceiver(this.mDeviceReceiver);
    }

    @Override // android.support.v4.app.FragmentActivity, android.app.Activity
    public void onBackPressed() {
        if (this.mDrawerLayout != null && this.mDrawerLayout.isDrawerOpen(8388611)) {
            this.mDrawerLayout.closeDrawer(8388611);
            return;
        }
        FragmentManager supportFragmentManager = getSupportFragmentManager();
        if (supportFragmentManager.getBackStackEntryCount() == 0) {
            super.onBackPressed();
            return;
        }
        supportFragmentManager.popBackStackImmediate();
        syncChromeForBackStack(supportFragmentManager);
    }

    private void restoreRootChrome() {
        View dolbyToolbar = findViewById(R.id.dolbyToolbar);
        if (dolbyToolbar != null) {
            dolbyToolbar.setVisibility(View.VISIBLE);
        }
        View editorToolbarActions = findViewById(R.id.editorToolbarActions);
        if (editorToolbarActions != null) {
            editorToolbarActions.setVisibility(View.GONE);
        }
        View logoView = findViewById(R.id.dsLogoText);
        if (logoView != null) {
            logoView.setVisibility(View.VISIBLE);
        }
        applyAdaptivePowerLayout(getResources().getConfiguration(), isInMultiWindowMode());
        ActionBar supportActionBar = getSupportActionBar();
        if (supportActionBar != null) {
            supportActionBar.setBackgroundDrawable(new ColorDrawable(DAXApplication.resolveThemeColor(this, R.attr.m3Surface, R.color.colorTitleBar)));
            supportActionBar.setDisplayShowTitleEnabled(false);
            supportActionBar.setDisplayShowHomeEnabled(false);
            supportActionBar.setDisplayHomeAsUpEnabled(false);
        }
        NavigationView navigationView = findViewById(R.id.nav_view);
        if (navigationView != null) {
            MenuItem exploreItem = navigationView.getMenu().findItem(R.id.nav_exploredolby);
            if (exploreItem != null) {
                exploreItem.setChecked(false);
            }
        }
        this.mDrawerToggle.setDrawerIndicatorEnabled(false);
        this.mDrawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
        if (this.mTabletLayout) {
            FragMainContent main = getMainContentFragment();
            if (main != null && main.isAdded()) {
                FragProfilePanel panel = (FragProfilePanel) main.getChildFragmentManager()
                        .findFragmentById(R.id.fragProfilePanelTablet);
                if (panel != null && panel.getView() != null) {
                    View geqView = panel.getView().findViewById(R.id.geqView);
                    if (geqView != null) {
                        geqView.invalidate();
                    }
                }
            }
        }
    }

    private void applyEditorChrome(int profile) {
        View dolbyToolbar = findViewById(R.id.dolbyToolbar);
        if (dolbyToolbar != null) {
            dolbyToolbar.setVisibility(View.GONE);
        }
        View editorToolbarActions = findViewById(R.id.editorToolbarActions);
        if (editorToolbarActions != null) {
            editorToolbarActions.setVisibility(View.VISIBLE);
        }
        View logoView = findViewById(R.id.dsLogoText);
        if (logoView != null) {
            logoView.setVisibility(View.GONE);
        }
        View powerDock = findViewById(R.id.powerDockContainer);
        if (powerDock != null) {
            powerDock.setVisibility(View.GONE);
        }
        ActionBar supportActionBar = getSupportActionBar();
        if (supportActionBar != null) {
            supportActionBar.setBackgroundDrawable(new ColorDrawable(DAXApplication.resolveThemeColor(this, R.attr.m3Surface, R.color.colorTitleBar)));
            supportActionBar.setDisplayShowHomeEnabled(true);
            supportActionBar.setDisplayHomeAsUpEnabled(true);
            supportActionBar.setDisplayShowTitleEnabled(true);
            updateEditorActionBarTitle(profile);
        }
        this.mDrawerToggle.setDrawerIndicatorEnabled(false);
        this.mDrawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
    }

    private void applySettingsChrome() {
        View dolbyToolbar = findViewById(R.id.dolbyToolbar);
        if (dolbyToolbar != null) {
            dolbyToolbar.setVisibility(View.GONE);
        }
        View editorToolbarActions = findViewById(R.id.editorToolbarActions);
        if (editorToolbarActions != null) {
            editorToolbarActions.setVisibility(View.GONE);
        }
        View logoView = findViewById(R.id.dsLogoText);
        if (logoView != null) {
            logoView.setVisibility(View.GONE);
        }
        View powerDock = findViewById(R.id.powerDockContainer);
        if (powerDock != null) {
            powerDock.setVisibility(View.GONE);
        }
        ActionBar supportActionBar = getSupportActionBar();
        if (supportActionBar != null) {
            supportActionBar.setBackgroundDrawable(new ColorDrawable(DAXApplication.resolveThemeColor(this, R.attr.m3Surface, R.color.colorTitleBar)));
            supportActionBar.setDisplayShowHomeEnabled(true);
            supportActionBar.setDisplayHomeAsUpEnabled(true);
            supportActionBar.setDisplayShowTitleEnabled(true);
            supportActionBar.setTitle(R.string.settings_title);
        }
        this.mDrawerToggle.setDrawerIndicatorEnabled(false);
        this.mDrawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
    }

    private void applyExploreChrome(CharSequence title) {
        View dolbyToolbar = findViewById(R.id.dolbyToolbar);
        if (dolbyToolbar != null) {
            dolbyToolbar.setVisibility(View.GONE);
        }
        View editorToolbarActions = findViewById(R.id.editorToolbarActions);
        if (editorToolbarActions != null) {
            editorToolbarActions.setVisibility(View.GONE);
        }
        View logoView = findViewById(R.id.dsLogoText);
        if (logoView != null) {
            logoView.setVisibility(View.GONE);
        }
        View powerDock = findViewById(R.id.powerDockContainer);
        if (powerDock != null) {
            powerDock.setVisibility(View.GONE);
        }
        ActionBar supportActionBar = getSupportActionBar();
        if (supportActionBar != null) {
            supportActionBar.setBackgroundDrawable(new ColorDrawable(DAXApplication.resolveThemeColor(this, R.attr.m3Surface, R.color.colorActionBar)));
            supportActionBar.setDisplayShowHomeEnabled(true);
            supportActionBar.setDisplayHomeAsUpEnabled(true);
            supportActionBar.setDisplayShowTitleEnabled(true);
            SpannableStringBuilder spannableStringBuilder = new SpannableStringBuilder(title);
            spannableStringBuilder.setSpan(new TypefaceSpan("fonts/SourceSansPro-Regular.otf"), 0, spannableStringBuilder.length(), 33);
            supportActionBar.setTitle(spannableStringBuilder);
        }
        this.mDrawerToggle.setDrawerIndicatorEnabled(false);
        this.mDrawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
    }

    private void updateEditorActionBarTitle(int profile) {
        ActionBar supportActionBar = getSupportActionBar();
        if (supportActionBar == null || !SpatialAudioProfile.isVisible(profile)) {
            return;
        }
        String[] names = DAXApplication.getInstance().getProfileNames();
        int pos = SpatialAudioProfile.toPosition(profile);
        if (pos >= 0 && pos < names.length) {
            supportActionBar.setTitle(names[pos]);
        }
    }

    private void syncActiveEditorState() {
        FragProfilePanel editorPanel = getActiveProfileEditor();
        if (editorPanel == null) {
            return;
        }
        DolbyAudioEffect effect = getDolbyAudioEffect();
        if (effect == null) {
            return;
        }
        try {
            if (!effect.getDsOn()) {
                getSupportFragmentManager().popBackStackImmediate(TAG_PROFILE_EDITOR, FragmentManager.POP_BACK_STACK_INCLUSIVE);
                restoreRootChrome();
                setInitUIState();
                return;
            }
            int activeProfile = effect.getProfile();
            if (!SpatialAudioProfile.isVisible(activeProfile)) {
                activeProfile = 0;
            }
            editorPanel.updateProfilePanel(activeProfile);
            updateEditorActionBarTitle(activeProfile);
        } catch (Exception e) {
            Log.w("MainActivity", "Error syncing active editor state", e);
        }
    }

    @Override // com.dolby.daxappui.IDsFragObserver
    public void openProfileEditor(int profile) {
        if (!SpatialAudioProfile.isVisible(profile) || this.mTabletLayout) {
            return;
        }
        if (profile == SpatialAudioProfile.ID && !SpatialAudioProfile.isBluetoothMediaRouteActive(this)) {
            return;
        }
        DolbyAudioEffect effect = getDolbyAudioEffect();
        if (effect != null) {
            try {
                if (!effect.getDsOn()) {
                    return;
                }
            } catch (Exception e) {
                Log.w("MainActivity", "Error checking DsOn in openProfileEditor", e);
            }
        }
        FragmentManager fm = getSupportFragmentManager();
        if (fm.getBackStackEntryCount() > 0) {
            return;
        }
        FragMainContent mainFrag = getMainContentFragment();
        FragmentTransaction tx = fm.beginTransaction();
        tx.setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out,
                android.R.anim.fade_in, android.R.anim.fade_out);
        if (mainFrag != null) {
            tx.hide(mainFrag);
        }
        tx.add(R.id.containerView, FragProfilePanel.newInstance(profile), TAG_PROFILE_EDITOR);
        tx.addToBackStack(TAG_PROFILE_EDITOR);
        tx.commit();
        applyEditorChrome(profile);
    }

    private void syncChromeForBackStack(FragmentManager fm) {
        int count = fm.getBackStackEntryCount();
        Log.d("MainActivity", "syncChromeForBackStack count=" + count);
        if (count == 0) {
            restoreRootChrome();
            setInitUIState();
            return;
        }
        String topTag = fm.getBackStackEntryAt(count - 1).getName();
        Log.d("MainActivity", "syncChromeForBackStack topTag=" + topTag);
        if (TAG_EXPLORE_DOLBY.equals(topTag)) {
            applyExploreChrome(getString(R.string.explore_dolby));
        } else if (TAG_SETTINGS.equals(topTag)) {
            applySettingsChrome();
        } else if (TAG_PROFILE_EDITOR.equals(topTag)) {
            Fragment editor = fm.findFragmentByTag(TAG_PROFILE_EDITOR);
            int editorProfile = 0;
            if (editor instanceof FragProfilePanel) {
                editorProfile = ((FragProfilePanel) editor).mNum;
            }
            if (!SpatialAudioProfile.isVisible(editorProfile) && this.mDolbyAudio != null) {
                try {
                    editorProfile = this.mDolbyAudio.getProfile();
                } catch (Exception ignored) {
                    editorProfile = 0;
                }
            }
            applyEditorChrome(editorProfile);
        }
    }

    private void openSettingsPage() {
        FragmentManager fm = getSupportFragmentManager();
        if (fm.getBackStackEntryCount() > 0) {
            return;
        }
        FragMainContent mainFrag = getMainContentFragment();
        FragmentTransaction tx = fm.beginTransaction();
        tx.setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out,
                android.R.anim.fade_in, android.R.anim.fade_out);
        if (mainFrag != null) {
            tx.hide(mainFrag);
        }
        tx.add(R.id.containerView, new FragSettings(), TAG_SETTINGS);
        tx.addToBackStack(TAG_SETTINGS);
        tx.commit();
        applySettingsChrome();
    }

    void openExploreDolby() {
        FragmentManager fm = getSupportFragmentManager();
        int count = fm.getBackStackEntryCount();
        Fragment currentTop;
        if (count > 0) {
            String topTag = fm.getBackStackEntryAt(count - 1).getName();
            if (TAG_EXPLORE_DOLBY.equals(topTag)) {
                return;
            }
            currentTop = fm.findFragmentByTag(topTag);
        } else {
            currentTop = getMainContentFragment();
        }
        FragmentTransaction beginTransaction = fm.beginTransaction();
        beginTransaction.setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out,
                android.R.anim.fade_in, android.R.anim.fade_out);
        if (currentTop != null && currentTop.isAdded()) {
            beginTransaction.hide(currentTop);
        }
        beginTransaction.add(R.id.containerView, new FragExploreDolbyAtmos(), TAG_EXPLORE_DOLBY);
        beginTransaction.addToBackStack(TAG_EXPLORE_DOLBY);
        beginTransaction.commit();
        applyExploreChrome(getString(R.string.explore_dolby));
    }

    @Override // android.support.v7.app.AppCompatActivity, android.support.v4.app.FragmentActivity, android.support.v4.app.SupportActivity, android.app.Activity
    protected void onSaveInstanceState(Bundle bundle) {
        super.onSaveInstanceState(bundle);
        Menu menu = ((NavigationView) findViewById(R.id.nav_view)).getMenu();
        for (int i = 0; i < menu.size(); i++) {
            if (menu.getItem(i).isChecked()) {
                bundle.putInt("currentNavItem", i);
            }
        }
    }

    @Override // android.app.Activity
    public boolean onOptionsItemSelected(MenuItem menuItem) {
        if (menuItem != null && menuItem.getItemId() == android.R.id.home && getSupportFragmentManager().getBackStackEntryCount() > 0) {
            onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(menuItem);
    }

    @Override // android.support.design.widget.NavigationView.OnNavigationItemSelectedListener
    public boolean onNavigationItemSelected(MenuItem menuItem) {
        int itemId = menuItem.getItemId();
        if (itemId == R.id.nav_exploredolby) {
            openExploreDolby();
        } else if (itemId == R.id.nav_launcher_icon) {
            MenuItem launcherItem = ((NavigationView) findViewById(R.id.nav_view)).getMenu().findItem(R.id.nav_launcher_icon);
            if (launcherItem != null) {
                View actionView = MenuItemCompat.getActionView(launcherItem);
                Switch switchView = (actionView != null) ? (Switch) actionView.findViewById(R.id.nav_switch_launcher_icon) : null;
                if (switchView != null) {
                    switchView.toggle();
                }
            }
            return true;
        } else if (itemId == R.id.nav_appearance) {
            menuItem.setChecked(false);
            this.mDrawerLayout.closeDrawer(8388611);
            this.mHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    MainActivity.this.showAppearanceDialog();
                }
            }, 250L);
            return true;
        } else if (itemId == R.id.nav_reset) {
            menuItem.setChecked(false);
            this.mDrawerLayout.closeDrawer(8388611);
            this.mHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    MainActivity.this.showResetConfirmationDialog();
                }
            }, 250L);
            return true;
        }
        this.mHandler.postDelayed(new Runnable() { // from class: com.dolby.daxappui.MainActivity.4
            @Override // java.lang.Runnable
            public void run() {
                MainActivity.this.mDrawerLayout.closeDrawer(8388611);
            }
        }, 250L);
        return true;
    }

    void showResetConfirmationDialog() {
        if (this.mResetConfirmationDialog != null && this.mResetConfirmationDialog.isShowing()) {
            return;
        }

        View dialogView = getLayoutInflater().inflate(R.layout.dialog_reset_confirmation, null);
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(dialogView)
                .create();
        this.mResetConfirmationDialog = dialog;

        dialogView.findViewById(R.id.resetContinueButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                DsClientSettings.INSTANCE.resetAllProfileSpecificSettings(MainActivity.this);
                GeqView.clearAllInteractionLocks(MainActivity.this);
                DaxService.notifyResetAllProfiles(MainActivity.this);
                MainActivity.this.chooseProfile(0);
                MainActivity.this.profileSettingsChanged(0);
                dialog.dismiss();
            }
        });
        dialog.setOnDismissListener(dialogInterface -> mResetConfirmationDialog = null);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams attributes = window.getAttributes();
            attributes.dimAmount = 0.72f;
            window.setAttributes(attributes);
            window.setWindowAnimations(R.style.ResetDialogAnimation);
            int horizontalMargin = Math.round(24 * getResources().getDisplayMetrics().density);
            int maxWidth = Math.round(420 * getResources().getDisplayMetrics().density);
            int availableWidth = getResources().getDisplayMetrics().widthPixels - (horizontalMargin * 2);
            window.setLayout(Math.min(availableWidth, maxWidth), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void showAppearanceDialog() {
        if (this.mAppearanceDialog != null && this.mAppearanceDialog.isShowing()) {
            return;
        }

        final int[] modes = {
                DAXApplication.APPEARANCE_LIGHT,
                DAXApplication.APPEARANCE_DARK,
                DAXApplication.APPEARANCE_SYSTEM
        };
        int savedMode = getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, MODE_PRIVATE)
                .getInt(DAXApplication.APPEARANCE_MODE, DAXApplication.APPEARANCE_DARK);
        int checkedItem = savedMode == DAXApplication.APPEARANCE_LIGHT ? 0
                : savedMode == DAXApplication.APPEARANCE_SYSTEM ? 2 : 1;

        View dialogView = getLayoutInflater().inflate(R.layout.dialog_appearance, null);
        final View[] options = {
                dialogView.findViewById(R.id.appearanceOptionLight),
                dialogView.findViewById(R.id.appearanceOptionDark),
                dialogView.findViewById(R.id.appearanceOptionSystem)
        };
        final ImageView[] checks = {
                dialogView.findViewById(R.id.appearanceCheckLight),
                dialogView.findViewById(R.id.appearanceCheckDark),
                dialogView.findViewById(R.id.appearanceCheckSystem)
        };

        updateAppearanceSelection(options, checks, checkedItem);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(dialogView)
                .create();
        this.mAppearanceDialog = dialog;

        for (int i = 0; i < options.length; i++) {
            final int which = i;
            options[i].setOnClickListener(view -> {
                updateAppearanceSelection(options, checks, which);
                int selectedMode = modes[which];
                getSharedPreferences(DAXApplication.APPEARANCE_PREFERENCES, MODE_PRIVATE)
                        .edit()
                        .putInt(DAXApplication.APPEARANCE_MODE, selectedMode)
                        .apply();
                dialog.dismiss();
                DAXApplication.applyAppearanceMode(MainActivity.this, selectedMode);
                recreate();
            });
        }

        dialogView.findViewById(R.id.appearanceCancelButton)
                .setOnClickListener(view -> dialog.dismiss());
        dialog.setOnDismissListener(dialogInterface -> mAppearanceDialog = null);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams attributes = window.getAttributes();
            attributes.dimAmount = 0.64f;
            window.setAttributes(attributes);
            window.setWindowAnimations(R.style.ResetDialogAnimation);
            int horizontalMargin = Math.round(24 * getResources().getDisplayMetrics().density);
            int maxWidth = Math.round(420 * getResources().getDisplayMetrics().density);
            int availableWidth = getResources().getDisplayMetrics().widthPixels - (horizontalMargin * 2);
            window.setLayout(Math.min(availableWidth, maxWidth), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void updateAppearanceSelection(View[] options, ImageView[] checks, int selectedIndex) {
        for (int i = 0; i < options.length; i++) {
            boolean selected = i == selectedIndex;
            options[i].setSelected(selected);
            checks[i].setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
        }
    }

    private void updateSystemBarAppearance() {
        if (Build.VERSION.SDK_INT < 23) {
            return;
        }
        boolean lightTheme = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES;
        int visibility = getWindow().getDecorView().getSystemUiVisibility();
        if (lightTheme) {
            visibility |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) {
                visibility |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        } else {
            visibility &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) {
                visibility &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        }
        getWindow().getDecorView().setSystemUiVisibility(visibility);
    }

    private void setInitUIState() {
        DolbyAudioEffect dolbyAudioEffect;
        if (getSupportFragmentManager().getBackStackEntryCount() != 0 || (dolbyAudioEffect = getDolbyAudioEffect()) == null) {
            return;
        }
        try {
            dsPowerChanged(dolbyAudioEffect.getDsOn());
            int profile = dolbyAudioEffect.getProfile();
            if (!SpatialAudioProfile.isVisible(profile)
                    || (SpatialAudioProfile.isSupported()
                    && profile == SpatialAudioProfile.ID
                    && !SpatialAudioProfile.isBluetoothMediaRouteActive(this))) {
                chooseProfile(0);
                profile = 0;
            }
            profileSettingsChanged(profile);
        } catch (Exception e) {
            Log.e("MainActivity", "Failed to setInitUIState", e);
        }
    }

    private void refreshSpatialAudioRouteState() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        FragMainContent rootMain = getMainContentFragment();
        if (rootMain != null && rootMain.isAdded()) {
            FragProfilePresets presets = (FragProfilePresets) rootMain.getChildFragmentManager()
                    .findFragmentById(R.id.fragProfilePanel);
            if (presets != null) {
                presets.refreshSpatialAudioState();
            }
        }
        if (SpatialAudioProfile.isSupported() && !SpatialAudioProfile.isBluetoothMediaRouteActive(this)) {
            FragProfilePanel editorPanel = getActiveProfileEditor();
            if (editorPanel != null && editorPanel.mNum == SpatialAudioProfile.ID) {
                getSupportFragmentManager().popBackStackImmediate(TAG_PROFILE_EDITOR, FragmentManager.POP_BACK_STACK_INCLUSIVE);
                restoreRootChrome();
            }
        }
    }

    private void togglePowerFromToolbar() {
        FragPower fragPower = (FragPower) getSupportFragmentManager().findFragmentById(R.id.fragPower);
        if (fragPower != null) {
            fragPower.togglePower();
            return;
        }
        DolbyAudioEffect effect = getDolbyAudioEffect();
        if (effect == null) {
            return;
        }
        try {
            if (!effect.hasControl()) {
                releaseDolbyAudio();
                effect = getDolbyAudioEffect();
                if (effect == null) {
                    return;
                }
            }
            boolean nextEnabled = !effect.getDsOn();
            if (effect.hasControl()) {
                effect.setDsOn(nextEnabled);
                SpatialAudioProfile.applyDolbyPower(this, effect);
                dsPowerChanged(nextEnabled);
            }
        } catch (Exception e) {
            Log.e("MainActivity", "togglePowerFromToolbar(): Error toggling DsOn", e);
        }
    }

    private void updateToolbarPowerButton(boolean enabled) {
        ImageButton toolbarPowerButton = findViewById(R.id.toolbarPowerButton);
        if (toolbarPowerButton == null) {
            return;
        }
        toolbarPowerButton.setSelected(enabled);
        int fgColor = enabled
                ? DAXApplication.resolveThemeColor(this, R.attr.m3OnPrimary, R.color.m3OnPrimary)
                : DAXApplication.resolveThemeColor(this, R.attr.m3OnSurfaceVariant, R.color.m3OnSurfaceVariant);
        toolbarPowerButton.setColorFilter(fgColor, PorterDuff.Mode.SRC_IN);
    }

    public void dsPowerChanged(boolean z) {
        FragMainContent fragMainContent;
        FragMainContent fragMainContent2;
        ViewGroup viewGroup;
        FragPower fragPower = (FragPower) getSupportFragmentManager().findFragmentById(R.id.fragPower);
        if (fragPower != null) {
            fragPower.updatePowerUI(z);
        }
        updateToolbarPowerButton(z);
        ListView listView = (ListView) findViewById(R.id.presetsListView);
        if (!z && getActiveProfileEditor() != null) {
            getSupportFragmentManager().popBackStackImmediate(TAG_PROFILE_EDITOR, FragmentManager.POP_BACK_STACK_INCLUSIVE);
            restoreRootChrome();
        }
        FragMainContent rootMain = getMainContentFragment();
        FragProfilePresets fragProfilePresets = rootMain == null ? null
                : (FragProfilePresets) rootMain.getChildFragmentManager().findFragmentById(R.id.fragProfilePanel);
        if (fragProfilePresets != null) {
            fragProfilePresets.setDolbyEnabled(z);
        }
        if (z) {
            RelativeLayout relativeLayout = this.mPowerOffLayout;
            if (relativeLayout != null && (viewGroup = (ViewGroup) relativeLayout.getParent()) != null) {
                viewGroup.removeView(this.mPowerOffLayout);
            }
            ActionBar supportActionBar = getSupportActionBar();
            if (supportActionBar != null) {
                supportActionBar.setBackgroundDrawable(new ColorDrawable(DAXApplication.resolveThemeColor(this, R.attr.m3Surface, R.color.colorTitleBar)));
                boolean atRoot = getSupportFragmentManager().getBackStackEntryCount() == 0;
                supportActionBar.setDisplayShowHomeEnabled(!atRoot);
                supportActionBar.setDisplayHomeAsUpEnabled(!atRoot);
            }
            if (this.mDolbyAudio != null) {
                try {
                    int profile = this.mDolbyAudio.getProfile();
                    if (SpatialAudioProfile.isVisible(profile)) {
                        profileSettingsChanged(profile);
                    }
                } catch (RuntimeException e) {
                    Log.w("MainActivity", "Unable to refresh profile selection", e);
                }
            }
            if (listView != null) {
                listView.setEnabled(true);
            }
            if (getSupportFragmentManager().getBackStackEntryCount() == 0 && (fragMainContent2 = getMainContentFragment()) != null && fragMainContent2.getView() != null && this.mTabletLayout) {
                FragProfilePanel fragProfilePanel = (FragProfilePanel) fragMainContent2.getChildFragmentManager().findFragmentById(R.id.fragProfilePanelTablet);
                if (fragProfilePanel != null && fragProfilePanel.getView() != null) {
                    fragProfilePanel.getView().setVisibility(View.VISIBLE);
                }
                ((RelativeLayout) fragMainContent2.getView().findViewById(R.id.titleBar)).setBackgroundColor(DAXApplication.resolveThemeColor(this, R.attr.m3Surface, R.color.colorTitleBar));
            }
            if (getSupportFragmentManager().getBackStackEntryCount() == 0) {
                this.mDrawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
                this.mDrawerToggle.setDrawerIndicatorEnabled(false);
            }
            return;
        }
        if (getSupportFragmentManager().getBackStackEntryCount() == 0 && (fragMainContent = getMainContentFragment()) != null && fragMainContent.getView() != null && this.mTabletLayout) {
            FragProfilePanel fragProfilePanel2 = (FragProfilePanel) fragMainContent.getChildFragmentManager().findFragmentById(R.id.fragProfilePanelTablet);
            if (fragProfilePanel2 != null && fragProfilePanel2.getView() != null) {
                fragProfilePanel2.getView().setVisibility(View.INVISIBLE);
            }
            ((RelativeLayout) fragMainContent.getView().findViewById(R.id.titleBar)).setBackground(new ColorDrawable(DAXApplication.resolveThemeColor(this, R.attr.m3SurfaceContainer, R.color.dup_0x7f05002d)));
        }
        if (listView != null) {
            listView.setEnabled(false);
        }
        if (this.mTabletLayout) {
            ViewGroup containerView = (ViewGroup) findViewById(R.id.containerView);
            if (containerView != null && this.mPowerOffLayout != null) {
                ViewGroup viewGroup2 = (ViewGroup) this.mPowerOffLayout.getParent();
                if (viewGroup2 != null) {
                    viewGroup2.removeView(this.mPowerOffLayout);
                }
                containerView.addView(this.mPowerOffLayout);
            }
        }
        if (getSupportFragmentManager().getBackStackEntryCount() == 0) {
            this.mDrawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
            this.mDrawerToggle.setDrawerIndicatorEnabled(false);
        }
    }

    @Override
    public void profileModificationChanged(int profile) {
        if (!SpatialAudioProfile.isVisible(profile)) {
            return;
        }
        FragProfilePanel editorPanel = getActiveProfileEditor();
        if (editorPanel != null) {
            editorPanel.updateResetButtonState(profile);
            return;
        }
        if (getSupportFragmentManager().getBackStackEntryCount() != 0) {
            return;
        }
        FragMainContent main = getMainContentFragment();
        if (main == null) {
            return;
        }
        FragProfilePresets presets = (FragProfilePresets) main.getChildFragmentManager()
                .findFragmentById(R.id.fragProfilePanel);
        if (presets != null) {
            presets.updateProfileModificationState(profile);
        }
        if (this.mTabletLayout) {
            FragProfilePanel panel = (FragProfilePanel) main.getChildFragmentManager()
                    .findFragmentById(R.id.fragProfilePanelTablet);
            if (panel != null) {
                panel.updateResetButtonState(profile);
            }
        }
    }

    public synchronized void releaseDolbyAudio() {
        if (this.mDolbyAudio != null) {
            try {
                this.mDolbyAudio.release();
            } catch (Exception ignored) {}
            this.mDolbyAudio = null;
        }
    }

    @Override // com.dolby.daxappui.IDsFragObserver
    public DolbyAudioEffect getDolbyAudioEffect() {
        if (this.mDolbyAudio == null) {
            try {
                this.mDolbyAudio = new DolbyAudioEffect(0, 0);
            } catch (Exception e) {
                Log.w("MainActivity", "Cannot initialize DolbyAudioEffect in getDolbyAudioEffect", e);
                this.mDolbyAudio = null;
            }
        }
        return this.mDolbyAudio;
    }

    @Override // com.dolby.daxappui.IDsFragObserver
    public void chooseProfile(int i) {
        if (i == SpatialAudioProfile.ID && !SpatialAudioProfile.isBluetoothMediaRouteActive(this)) {
            Log.w("MainActivity", "Ignoring Spatial Audio selection while BT media route is inactive");
            return;
        }
        DolbyAudioEffect dolbyAudioEffect = getDolbyAudioEffect();
        if (dolbyAudioEffect != null) {
            try {
                if (!dolbyAudioEffect.hasControl()) {
                    releaseDolbyAudio();
                    dolbyAudioEffect = getDolbyAudioEffect();
                }
                if (dolbyAudioEffect != null && dolbyAudioEffect.hasControl()) {
                    if (dolbyAudioEffect.getProfile() != i) {
                        dolbyAudioEffect.setProfile(i);
                    }
                    SpatialAudioProfile.apply(this, i, dolbyAudioEffect.getDsOn());
                    DaxService.notifyProfileSelected(this, i, SpatialAudioProfile.getActiveMediaRoute(this));
                    return;
                }
                Log.w("MainActivity", "Dolby audio effect is out of control in chooseProfile");
            } catch (Exception e) {
                Log.e("MainActivity", "Error in chooseProfile", e);
            }
        }
    }

    @Override // com.dolby.daxappui.IDsFragObserver
    public int getActivePort() {
        int i = this.mDevice;
        if (i == 2) {
            return Constants.DEFAULT_SPEAKER_PORT;
        }
        if (i == 4 || i == 8) {
            return Constants.DEFAULT_HEADPHONE_PORT;
        }
        if (i == 128) {
            return Constants.DEFAULT_BLUETOOTH_PORT;
        }
        if (i == 1024) {
            return Constants.DEFAULT_HDMI_PORT;
        }
        if (i == 16384) {
            return Constants.DEFAULT_USB_PORT;
        }
        if (i == 32768) {
            return Constants.DEFAULT_MIRACAST_PORT;
        }
        return Constants.DEFAULT_SPEAKER_PORT;
    }

    @Override // com.dolby.daxappui.IDsFragObserver
    public void resetProfile(int i) {
        profileSettingsChanged(i);
    }
}
