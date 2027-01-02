package com.musely.gamepad;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Gravity;
import android.view.View;
import android.util.TypedValue;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ScrollView;
import android.widget.ViewFlipper;
import android.app.Dialog;
import android.view.Window;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.net.Uri;
import android.widget.VideoView;
import android.widget.SeekBar;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.HapticFeedbackConstants;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.URL;

public final class MainActivity extends Activity implements SensorEventListener {
    private static int STEAM_BLUE = Color.rgb(0, 0, 0);
    private static int BG = Color.rgb(0, 0, 0);
    private static int BG_DEEP = Color.rgb(0, 0, 0);
    private static int TEXT = Color.rgb(0, 0, 0);
    private static int MUTED = Color.rgb(0, 0, 0);
    private static int CARD = Color.rgb(0, 0, 0);
    private static int CARD_PRESSED = Color.rgb(0, 0, 0);
    private static int ACTIVE_TAB = Color.rgb(0, 0, 0);
    private static final int STEAM_GREEN = Color.rgb(117, 176, 34);
    private static final int GOOD = Color.rgb(109, 220, 130);
    private static final int BAD = Color.rgb(240, 128, 128);
    private final UdpSender sender = new UdpSender();
    private SensorManager sensors;
    private Sensor gyroscope;
    private Sensor accelerometer;
    private final float[] latestGyro = new float[3];
    private final float[] latestAccel = new float[] {0.0f, 0.0f, 9.81f};
    private TextView status;
    private EditText host;
    private EditText pairCode;
    private boolean connected;
    private TextView companionStatus;
    private TextView gameLabel;
    private boolean gameplayMode;
    private float scrollRemainder;
    private boolean nintendoLayout;
    private LinearLayout keyboardPanel;
    private boolean kbShift;
    private boolean kbCtrl;
    private boolean kbAlt;
    private boolean kbFn;
    private final java.util.Map<Integer, AxisLayout> axisLayouts = new java.util.HashMap<>();
    private static final float SCROLL_DP_PER_STEP = 14f;
    private static final float POINTER_GAIN = 2.2f;
    private TextView gameplayGame;
    private TextView gameplayPad;
    private TextView gameplayEcho;
    private final java.util.HashMap<String, Float> lastSent = new java.util.HashMap<>();
    private TextView connPill;
    private TextView padPill;
    private TextView gyroPill;
    private TextView batteryPill;
    private TextView controllerState;
    private NotesStore notesStore;
    private String notesGame = "";
    private boolean notesFollowGame = true;
    private String notesTag = "";
    private NotesStore.Note activeNote;
    private boolean notesLoading;
    private Button notesGameButton;
    private LinearLayout notesTagRow;
    private LinearLayout notesListBox;
    private EditText noteTitle;
    private EditText noteTags;
    private EditText noteBody;
    private String currentGame = "";
    private String currentAppId = "";
    private String achGameId = "";
    private String achGameName = "";
    private boolean achFollow = true;
    private boolean achPageVisible;
    private boolean achScheduled;
    private int achFilter;
    private JSONObject achData;
    private final java.util.Set<String> achSeen = new java.util.HashSet<>();
    private String achSeenApp = "";
    private LinearLayout achList;
    private LinearLayout achChips;
    private TextView achTitle;
    private TextView achSummary;
    private android.widget.ProgressBar achBar;
    private TextView gameplayAch;
    private android.widget.ProgressBar gameplayAchBar;
    private boolean bridgeReachable;
    private final Handler statusHandler = new Handler(Looper.getMainLooper());
    private TextView timerText;
    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private long timerStartedAt;
    private boolean timerRunning;
    private java.io.File latestSavedCapture;
    private static final int PAGE_OPTIONS = 9;
    private static final int PAGE_MESSAGES = 10;
    private static final int PAGE_POWER = 11;
    // Rail sections, each listing the flipper pages shown as tabs above the content.
    private static final int[][] SECTIONS = {{0}, {1, 8, 7}, {2, 10}, {3, 4}, {5, 6, 11}};
    private static final String[] PAGE_NAMES = {"Home", "Games", "Friends", "Notes", "Timer",
            "Controller", "Performance", "Gallery", "Achievements", "Options", "Messages", "Power"};
    private final Button[] sectionTabs = new Button[SECTIONS.length];
    private final int[] sectionLast = new int[SECTIONS.length];
    private int currentPage;
    private LinearLayout subTabs;
    private LinearLayout messagesList;
    private TextView powerStatus;
    private TextView overviewStats;
    private TextView overviewTitle;
    private TextView overviewNews;
    private String overviewNewsUrl = "";
    private long overviewFetchedAt;
    private LinearLayout gamesList;
    private EditText gamesSearch;
    private final java.util.List<JSONObject> installedGames = new java.util.ArrayList<>();
    private boolean launchInProgress;
    private LinearLayout friendsList;
    private android.widget.ImageView profileAvatar;
    private TextView profileName;
    private String profileSteamId = "";
    private final android.util.LruCache<String, Bitmap> imageCache =
            new android.util.LruCache<>(80);
    private static final String INSTALL_ACTION = "com.musely.gamepad.INSTALL_RESULT";
    private ViewFlipper pagesFlipper;
    private android.widget.ImageButton optionsButton;
    private Theme currentTheme;
    private float pointerSpeed = 1f;
    private float scrollSpeed = 1f;
    private float deadzone = 0.04f;
    private boolean haptics = true;
    private boolean soundsOn = true;
    private UiSounds uiSounds;
    private boolean pageChanged;
    private float touchDownX;
    private float touchDownY;
    private boolean gyroOn = true;
    private boolean chatEnabled;
    private TextView updateStatus;
    private Button installAppButton;
    private Button updateBridgeButton;
    private AppUpdater.Release appRelease;
    private boolean bridgeUpdateAvailable;
    private String bridgeVersion = "";
    private TextView perfStrip;
    private GraphView perfStripGraph;
    private TextView perfHint;
    private boolean perfPageVisible;
    private boolean perfScheduled;
    private final java.util.List<MetricCard> metricCards = new java.util.ArrayList<>();

    private static final class MetricCard {
        final String key;
        final String unit;
        final int color;
        final float max;
        TextView value;
        GraphView graph;

        MetricCard(String key, String unit, int color, float max) {
            this.key = key;
            this.unit = unit;
            this.color = color;
            this.max = max;
        }
    }

    private final android.content.BroadcastReceiver installReceiver =
            new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(android.content.Context context, Intent intent) {
                    int result = intent.getIntExtra(
                            android.content.pm.PackageInstaller.EXTRA_STATUS, -1);
                    if (result == android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION) {
                        Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                        if (confirm != null) {
                            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(confirm);
                        }
                    } else if (result != android.content.pm.PackageInstaller.STATUS_SUCCESS) {
                        setUpdateStatus("Install failed: " + intent.getStringExtra(
                                android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE));
                    }
                }
            };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setFlags(
                android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN,
                android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
        loadOptions();
        notesStore = new NotesStore(getPreferences(MODE_PRIVATE));
        Theme.init(this);
        applyTheme(Theme.byId(prefs().getString("theme", Theme.DEFAULT_ID)));
        hideSystemBars();
        getWindow().getDecorView().setOnSystemUiVisibilityChangeListener(visibility -> {
            boolean barsShown = (visibility & View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) == 0;
            if (barsShown && System.currentTimeMillis() > barsAllowedUntil) {
                hideSystemBars();
            }
        });
        setContentView(createLayout());
        sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
        android.content.IntentFilter installFilter = new android.content.IntentFilter(INSTALL_ACTION);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(installReceiver, installFilter, RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(installReceiver, installFilter);
        }
        ((android.hardware.input.InputManager) getSystemService(INPUT_SERVICE))
                .registerInputDeviceListener(deviceListener, null);
        gyroscope = sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        accelerometer = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        new Handler(Looper.getMainLooper()).postDelayed(this::connectSavedBridge, 500);
        if (prefs().getBoolean("auto_check", true)) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> checkForUpdates(false), 4000);
        }
    }

    private View createLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.CENTER_VERTICAL);
        root.setBackground(backdrop(BG));
        root.setPadding(dp(28), dp(16), dp(28), dp(16));

        LinearLayout intro = new LinearLayout(this);
        intro.setOrientation(LinearLayout.VERTICAL);
        intro.setGravity(Gravity.CENTER_VERTICAL);
        intro.setPadding(dp(8), 0, dp(28), 0);
        TextView title = text("MUSELY", 24, TEXT, true);
        title.setLetterSpacing(0.14f);
        intro.addView(title);
        TextView subtitle = text("A second screen for your Steam session", 12, MUTED, false);
        subtitle.setPadding(0, dp(4), 0, dp(24));
        intro.addView(subtitle);
        intro.addView(step("1", "Start the Musely bridge on your Steam PC"));
        intro.addView(step("2", "Tap FIND BRIDGE, or type its IP address"));
        intro.addView(step("3", "Enter the 6-digit code shown on the PC"));
        root.addView(intro, new LinearLayout.LayoutParams(0, -2, 1.0f));

        ScrollView formScroll = new ScrollView(this);
        formScroll.setFillViewport(true);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(18), dp(20), dp(18));
        form.setBackground(roundRect(CARD, dp(14)));
        formScroll.addView(form);

        form.addView(sectionLabel("PAIR YOUR PHONE"));

        host = new EditText(this);
        host.setHint("Bridge IP address");
        host.setSingleLine(true);
        host.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        styleInput(host);
        form.addView(host);

        pairCode = new EditText(this);
        pairCode.setHint("6-digit pairing code");
        pairCode.setSingleLine(true);
        pairCode.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        pairCode.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        styleInput(pairCode);
        form.addView(pairCode);

        Button discover = new Button(this);
        discover.setText("FIND BRIDGE");
        styleSecondaryButton(discover);
        discover.setOnClickListener(view -> discoverBridge());
        form.addView(discover, formButtonParams());

        Button pair = new Button(this);
        pair.setText("PAIR");
        stylePrimaryButton(pair);
        pair.setOnClickListener(view -> pairWithBridge(pairCode.getText().toString().trim()));
        pairCode.setOnEditorActionListener((view, action, event) -> {
            pair.performClick();
            return true;
        });
        form.addView(pair, formButtonParams());

        if (!senderTokenMissing()) {
            Button connect = new Button(this);
            connect.setText("CONNECT TO SAVED BRIDGE");
            styleSecondaryButton(connect);
            connect.setOnClickListener(view -> toggleConnection(connect));
            form.addView(connect, formButtonParams());
        }

        status = text("Not connected", 11, STEAM_BLUE, false);
        status.setPadding(0, dp(10), 0, 0);
        form.addView(status);

        root.addView(formScroll, new LinearLayout.LayoutParams(0, -2, 1.0f));

        root.setFocusableInTouchMode(true);
        root.requestFocus();
        String savedHost = getPreferences(MODE_PRIVATE).getString("bridge_host", "");
        host.setText(savedHost);
        applySavedPairing();
        return root;
    }

    private LinearLayout.LayoutParams formButtonParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(52));
        params.setMargins(0, dp(8), 0, 0);
        return params;
    }

    private View step(String number, String message) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));
        TextView badge = text(number, 12, Color.rgb(18, 30, 40), true);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(roundRect(STEAM_BLUE, dp(16)));
        row.addView(badge, new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView body = text(message, 12, TEXT, false);
        body.setPadding(dp(14), 0, 0, 0);
        row.addView(body, new LinearLayout.LayoutParams(0, -2, 1.0f));
        return row;
    }

    private void connectSavedBridge() {
        if (connected || senderTokenMissing() || host == null
                || host.getText().toString().trim().isEmpty()) {
            return;
        }
        connectBridge();
    }

    private View createCompanionLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable backdrop = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[] {BG, Color.rgb(23, 29, 37)});
        root.setBackground(backdrop);
        root.setPadding(0, 0, 0, 0);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(BG_DEEP);
        header.setPadding(dp(16), 0, dp(14), 0);
        TextView brand = text("MUSELY", 16, Color.WHITE, true);
        brand.setLetterSpacing(0.14f);
        header.addView(brand);
        gameLabel = text("No game detected", 12, MUTED, false);
        gameLabel.setPadding(dp(12), 0, dp(8), 0);
        gameLabel.setSingleLine(true);
        gameLabel.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(gameLabel, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout profile = new LinearLayout(this);
        profile.setGravity(Gravity.CENTER_VERTICAL);
        profile.setPadding(dp(6), 0, dp(10), 0);
        profile.setBackground(pressable(CARD, CARD_PRESSED, dp(22)));
        profileAvatar = new android.widget.ImageView(this);
        profileAvatar.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        profile.addView(profileAvatar, new LinearLayout.LayoutParams(dp(32), dp(32)));
        profileName = text("Steam", 11, TEXT, true);
        profileName.setPadding(dp(8), 0, 0, 0);
        profileName.setMaxWidth(dp(190));
        profileName.setSingleLine(true);
        profileName.setEllipsize(TextUtils.TruncateAt.END);
        profile.addView(profileName);
        profile.setOnClickListener(view -> {
            if (!profileSteamId.isEmpty()) {
                showGuidePanel("https://steamcommunity.com/profiles/" + profileSteamId,
                        profileName.getText().toString());
            }
        });
        LinearLayout.LayoutParams profileParams = new LinearLayout.LayoutParams(-2, dp(38));
        profileParams.setMargins(0, 0, dp(10), 0);
        header.addView(profile, profileParams);
        padPill = pill();
        gyroPill = pill();
        batteryPill = pill();
        connPill = pill();
        Button play = new Button(this);
        play.setText("GAMEPLAY");
        android.graphics.drawable.Drawable playIcon = icon("play", Color.WHITE);
        playIcon.setBounds(0, 0, dp(14), dp(14));
        play.setCompoundDrawablesRelative(playIcon, null, null, null);
        play.setCompoundDrawablePadding(dp(6));
        play.setPadding(dp(10), 0, dp(10), 0);
        play.setSingleLine(true);
        stylePrimaryButton(play);
        play.setOnClickListener(view -> enterGameplay());
        header.addView(play, new LinearLayout.LayoutParams(dp(124), dp(34)));
        optionsButton = new android.widget.ImageButton(this);
        optionsButton.setImageDrawable(icon("settings", TEXT));
        optionsButton.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        optionsButton.setPadding(dp(8), dp(8), dp(8), dp(8));
        optionsButton.setBackground(pressable(CARD, CARD_PRESSED, dp(8)));
        optionsButton.setOnClickListener(view -> selectPage(PAGE_OPTIONS));
        LinearLayout.LayoutParams optionsParams = new LinearLayout.LayoutParams(dp(44), dp(34));
        optionsParams.setMargins(dp(8), 0, 0, 0);
        header.addView(optionsButton, optionsParams);
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(48)));
        View accentLine = new View(this);
        accentLine.setBackgroundColor(Color.argb(160, 102, 192, 244));
        root.addView(accentLine, new LinearLayout.LayoutParams(-1, dp(1)));

        LinearLayout body = new LinearLayout(this);
        body.setPadding(dp(10), dp(4), dp(14), 0);
        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setPadding(0, dp(6), dp(12), dp(6));

        ViewFlipper pages = new ViewFlipper(this);
        pages.setAnimateFirstView(false);
        pages.addView(createHomePage());
        pages.addView(createGamesPage());
        pages.addView(createFriendsPage());
        pages.addView(createNotesPage());
        pages.addView(createToolsPage());
        pages.addView(createControllerPage());
        pages.addView(createPerformancePage());
        pages.addView(createGalleryPage());
        pages.addView(createAchievementsPage());
        pages.addView(createOptionsPage());
        pages.addView(createMessagesPage());
        pages.addView(createPowerPage());
        pagesFlipper = pages;

        rail.addView(sectionButton("house", "HOME", 0));
        rail.addView(sectionButton("gamepad-2", "LIBRARY", 1));
        rail.addView(sectionButton("users", "SOCIAL", 2));
        rail.addView(sectionButton("notebook-pen", "TOOLS", 3));
        rail.addView(sectionButton("activity", "DEVICE", 4));
        subTabs = new LinearLayout(this);
        subTabs.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(subTabs, new LinearLayout.LayoutParams(-1, dp(30)));
        content.addView(pages, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        body.addView(rail, new LinearLayout.LayoutParams(dp(170), -1));
        body.addView(content, new LinearLayout.LayoutParams(0, -1, 1.0f));
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        companionStatus = text("Ready", 11, STEAM_BLUE, false);
        companionStatus.setGravity(Gravity.CENTER_VERTICAL);
        companionStatus.setSingleLine(true);
        companionStatus.setEllipsize(TextUtils.TruncateAt.END);
        companionStatus.setPadding(dp(14), 0, dp(14), 0);
        LinearLayout footer = new LinearLayout(this);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setBackgroundColor(BG_DEEP);
        footer.setPadding(0, 0, dp(14), 0);
        footer.addView(companionStatus, new LinearLayout.LayoutParams(0, -1, 1.0f));
        footer.addView(batteryPill, pillParams());
        footer.addView(padPill, pillParams());
        footer.addView(gyroPill, pillParams());
        footer.addView(connPill, pillParams());
        root.addView(footer, new LinearLayout.LayoutParams(-1, dp(38)));

        selectPage(0);
        loadProfile();
        refreshPills();
        statusHandler.removeCallbacks(statusPoll);
        statusHandler.post(statusPoll);
        return root;
    }

    private final Runnable statusPoll = new Runnable() {
        @Override
        public void run() {
            if (!connected) {
                return;
            }
            refreshPills();
            refreshGameplayPad();
            refreshGame();
            statusHandler.postDelayed(this, 6000);
        }
    };

    private java.util.List<InputDevice> controllers() {
        java.util.List<InputDevice> found = new java.util.ArrayList<>();
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice device = InputDevice.getDevice(id);
            if (device != null && !device.isVirtual()
                    && ((device.getSources() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                    || (device.getSources() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK)) {
                found.add(device);
            }
        }
        return found;
    }

    private boolean gamepadConnected() {
        return !controllers().isEmpty();
    }

    private String controllerNames() {
        StringBuilder names = new StringBuilder();
        for (InputDevice device : controllers()) {
            if (names.length() > 0) {
                names.append(", ");
            }
            names.append(device.getName());
        }
        return names.toString();
    }

    private String controllerPillName() {
        java.util.List<InputDevice> found = controllers();
        if (found.isEmpty()) {
            return "";
        }
        return found.size() > 1 ? found.size() + " PADS" : "PAD";
    }

    private final android.hardware.input.InputManager.InputDeviceListener deviceListener =
            new android.hardware.input.InputManager.InputDeviceListener() {
                @Override
                public void onInputDeviceAdded(int deviceId) {
                    axisLayouts.remove(deviceId);
                    refreshControllerViews();
                }

                @Override
                public void onInputDeviceRemoved(int deviceId) {
                    axisLayouts.remove(deviceId);
                    refreshControllerViews();
                }

                @Override
                public void onInputDeviceChanged(int deviceId) {
                    axisLayouts.remove(deviceId);
                    refreshControllerViews();
                }
            };

    private void refreshControllerViews() {
        refreshPills();
        refreshGameplayPad();
    }

    private void refreshPills() {
        if (connPill == null) {
            return;
        }
        boolean pad = gamepadConnected();
        boolean gyro = gyroscope != null;
        setPill(connPill, bridgeReachable ? "● BRIDGE" : "● OFFLINE", bridgeReachable);
        setPill(padPill, pad ? "● " + controllerPillName() : "○ NO PAD", pad);
        setPill(gyroPill, !gyro ? "○ NO GYRO" : gyroOn ? "● GYRO" : "○ GYRO OFF", gyro && gyroOn);
        refreshBatteryPill();
        if (controllerState != null) {
            controllerState.setText(
                    (pad ? "● " + controllerNames() : "○ No controller detected")
                            + "\n○ Layout: " + (nintendoLayout ? "Nintendo (A/B, X/Y swapped)" : "Xbox")
                            + "\n" + (gyro ? "● Gyro active (phone sensor)" : "○ No gyro sensor")
                            + "\n" + (bridgeReachable ? "● Bridge " : "○ Bridge unreachable ")
                            + bridgeHost());
        }
    }

    private void refreshBatteryPill() {
        Intent battery = registerReceiver(null,
                new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery == null || batteryPill == null) {
            return;
        }
        int level = battery.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
        int scale = battery.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
        if (level < 0 || scale <= 0) {
            return;
        }
        int percent = Math.round(level * 100f / scale);
        int status = battery.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1);
        boolean charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING
                || status == android.os.BatteryManager.BATTERY_STATUS_FULL;
        batteryPill.setText((charging ? "⚡ " : "▮ ") + percent + "%");
        batteryPill.setTextColor(charging || percent >= 30 ? GOOD
                : percent >= 15 ? Color.rgb(245, 190, 90) : BAD);
    }

    private void setPill(TextView pill, String label, boolean good) {
        pill.setText(label);
        pill.setTextColor(good ? GOOD : BAD);
    }

    private TextView pill() {
        TextView pill = text("", 10, MUTED, true);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(7), 0, dp(7), 0);
        pill.setBackground(roundRect(CARD, dp(14)));
        return pill;
    }

    private LinearLayout.LayoutParams pillParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(28));
        params.setMargins(dp(6), 0, 0, 0);
        return params;
    }

    private void refreshGame() {
        String bridge = bridgeHost();
        if (bridge.isEmpty()) {
            return;
        }
        new Thread(() -> {
            String name = null;
            String appId = "";
            boolean reachable = false;
            try {
                JSONObject session = new JSONObject(new String(bridgeRequest(
                        "http://" + bridge + ":38129/api/session", "GET", null, 2500),
                        java.nio.charset.StandardCharsets.UTF_8));
                reachable = true;
                name = session.optBoolean("running", true) ? session.optString("name", "") : "";
                appId = session.optString("app_id", "");
            } catch (Exception error) {
                // Offline or unpaired; the pill reports it.
            }
            final String game = name;
            final String gameAppId = appId;
            final boolean ok = reachable;
            runOnUiThread(() -> {
                bridgeReachable = ok;
                if (ok && prefs().getString("pc_mac", "").isEmpty()) {
                    loadPowerInfo();
                }
                if (game != null) {
                    boolean changed = !gameAppId.equals(currentAppId);
                    currentAppId = gameAppId;
                    setCurrentGame(game);
                    if (currentPage == 0 && !gameAppId.isEmpty() && (changed
                            || System.currentTimeMillis() - overviewFetchedAt > 30000)) {
                        loadOverview();
                    }
                }
                refreshPills();
            });
        }).start();
    }

    private void setCurrentGame(String game) {
        if (game.equals(currentGame)) {
            return;
        }
        currentGame = game;
        if (gameLabel != null) {
            gameLabel.setText(game.isEmpty() ? "No game detected" : "Playing  " + game);
            gameLabel.setTextColor(game.isEmpty() ? MUTED : TEXT);
        }
        if (gameplayGame != null) {
            gameplayGame.setText(game.isEmpty() ? "No game detected" : game);
        }
        loadNotes();
        if (achFollow) {
            achGameId = currentAppId;
            achGameName = game;
            loadAchievements();
        }
    }

    private void enterGameplay() {
        gameplayMode = true;
        lastSent.clear();
        sender.send(UdpSender.json("type", "reset"));
        setContentView(createGameplayLayout());
        refreshGameplayPad();
        loadAchievements();
        startAchPolling();
    }

    private void exitGameplay() {
        gameplayMode = false;
        lastSent.clear();
        sender.send(UdpSender.json("type", "reset"));
        gyroKey = null;
        gameplayGame = null;
        gameplayPad = null;
        gameplayEcho = null;
        keyboardPanel = null;
        perfStrip = null;
        perfStripGraph = null;
        gameplayAch = null;
        gameplayAchBar = null;
        kbShift = kbCtrl = kbAlt = kbFn = false;
        if (connected) {
            setContentView(createCompanionLayout());
        } else {
            recreate();
        }
    }

    private void echoInput(String label) {
        if (gameplayEcho != null) {
            gameplayEcho.setText(label);
        }
    }

    private void refreshGameplayPad() {
        if (gameplayPad == null) {
            return;
        }
        boolean pad = gamepadConnected();
        gameplayPad.setText(pad ? "● " + controllerNames() : "○ No controller");
        gameplayPad.setTextColor(pad ? GOOD : BAD);
    }

    private View createGameplayLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setBackground(backdrop(BG_DEEP));
        root.setPadding(dp(12), dp(10), dp(12), dp(10));

        TrackpadView leftPad = new TrackpadView(this, "SCROLL", "tap = right click",
                new TrackpadView.Listener() {
                    @Override
                    public void onDrag(float dx, float dy) {
                        float stepSize = SCROLL_DP_PER_STEP / scrollSpeed;
                        scrollRemainder += dy;
                        int steps = (int) (scrollRemainder / stepSize);
                        if (steps != 0) {
                            scrollRemainder -= steps * stepSize;
                            sender.send(UdpSender.json("type", "scroll", "steps", steps));
                        }
                    }

                    @Override
                    public void onTap() {
                        clickHost("right");
                    }
                });
        addPad(root, leftPad);

        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        center.setPadding(dp(10), 0, dp(10), 0);
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        gameplayGame = text(currentGame.isEmpty() ? "No game detected" : currentGame,
                13, Color.WHITE, true);
        gameplayGame.setSingleLine(true);
        gameplayGame.setEllipsize(TextUtils.TruncateAt.END);
        gameplayGame.setPadding(dp(4), 0, 0, 0);
        header.addView(gameplayGame, new LinearLayout.LayoutParams(0, -2, 1.0f));
        Button exit = new Button(this);
        exit.setText("EXIT");
        exit.setTextSize(10);
        styleSecondaryButton(exit);
        exit.setPadding(dp(8), 0, dp(8), 0);
        exit.setOnClickListener(view -> exitGameplay());
        header.addView(exit, new LinearLayout.LayoutParams(dp(56), dp(28)));
        center.addView(header, new LinearLayout.LayoutParams(-1, dp(30)));
        LinearLayout status = new LinearLayout(this);
        status.setOrientation(LinearLayout.HORIZONTAL);
        gameplayPad = text("", 10, MUTED, false);
        gameplayPad.setSingleLine(true);
        gameplayPad.setEllipsize(TextUtils.TruncateAt.END);
        gameplayPad.setPadding(dp(4), 0, 0, 0);
        status.addView(gameplayPad, new LinearLayout.LayoutParams(0, -2, 1.0f));
        gameplayEcho = text("", 11, STEAM_BLUE, true);
        gameplayEcho.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        gameplayEcho.setGravity(Gravity.END);
        gameplayEcho.setSingleLine(true);
        status.addView(gameplayEcho, new LinearLayout.LayoutParams(0, -2, 1.0f));
        center.addView(status, new LinearLayout.LayoutParams(-1, dp(16)));
        perfStrip = text("", 10, MUTED, false);
        perfStrip.setGravity(Gravity.CENTER);
        perfStrip.setSingleLine(true);
        perfStripGraph = new GraphView(this);
        boolean stripOn = prefs().getBoolean("perf_strip", true);
        perfStrip.setVisibility(stripOn ? View.VISIBLE : View.GONE);
        perfStripGraph.setVisibility(stripOn ? View.VISIBLE : View.GONE);
        center.addView(perfStrip);
        center.addView(perfStripGraph, new LinearLayout.LayoutParams(-1, dp(14)));
        gameplayAch = text("", 10, MUTED, false);
        gameplayAch.setGravity(Gravity.CENTER);
        gameplayAch.setSingleLine(true);
        gameplayAch.setVisibility(View.GONE);
        center.addView(gameplayAch);
        gameplayAchBar = achievementBar();
        gameplayAchBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, dp(4));
        barParams.setMargins(0, 0, 0, dp(4));
        center.addView(gameplayAchBar, barParams);
        startPerfPolling();

        java.util.List<Object[]> tiles = new java.util.ArrayList<>();
        tiles.add(new Object[] {"gamepad-2", "STEAM", STEAM_BLUE, (Runnable) () -> sender.sendAction("steam_menu"),
                (Runnable) this::pulseGuideButton});
        if (prefs().getBoolean("qk_keys", true)) {
            tiles.add(new Object[] {"keyboard", "KEYS", Color.rgb(198, 120, 221),
                    (Runnable) this::toggleKeyboard});
        }
        if (prefs().getBoolean("qk_overlay", true)) {
            tiles.add(new Object[] {"layers", "LAYER", STEAM_BLUE, (Runnable) this::toggleSteamOverlay});
        }
        if (prefs().getBoolean("qk_shot", true)) {
            tiles.add(new Object[] {"camera", "SHOT", Color.rgb(255, 179, 71),
                    (Runnable) this::showScreenshotPanel});
        }
        if (prefs().getBoolean("qk_guide", true)) {
            tiles.add(new Object[] {"book-open", "GUIDE", GOOD, (Runnable) this::loadCurrentGameGuides});
        }
        if (prefs().getBoolean("qk_replay", true)) {
            tiles.add(new Object[] {"rewind", "REPLAY", Color.rgb(224, 108, 117),
                    (Runnable) this::openReplay});
        }
        if (prefs().getBoolean("qk_perf", true)) {
            tiles.add(new Object[] {"gauge", "PERF", Color.rgb(86, 204, 196),
                    (Runnable) this::togglePerfStrip});
        }
        if (prefs().getBoolean("qk_fps", true)) {
            tiles.add(new Object[] {"activity", "FPS", Color.rgb(97, 175, 239),
                    (Runnable) () -> sender.sendAction("perf_overlay")});
        }
        if (prefs().getBoolean("qk_map", true)) {
            tiles.add(new Object[] {"map", "MAP", Color.rgb(86, 204, 196), (Runnable) this::showMapPanel});
        }
        tiles.add(new Object[] {"smartphone", "GYRO", GOOD, (Runnable) this::toggleGyro});
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setGravity(Gravity.CENTER);
        Object[] steam = tiles.remove(0);
        LinearLayout steamRow = tileRow();
        steamRow.addView(new View(this), new LinearLayout.LayoutParams(0, -1, 1.0f));
        LinearLayout steamKey = addQuickKey(steamRow, (String) steam[0], (String) steam[1],
                (Integer) steam[2], (Runnable) steam[3], (Runnable) steam[4]);
        steamKey.setBackground(pressable(Color.argb(70, 102, 192, 244), CARD_PRESSED, dp(40)));
        steamKey.removeAllViews();
        steamKey.addView(iconView((String) steam[0], (Integer) steam[2], dp(2)),
                new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView steamCaption = text("STEAM", 10, TEXT, true);
        steamCaption.setGravity(Gravity.CENTER);
        steamKey.addView(steamCaption);
        ((LinearLayout.LayoutParams) steamKey.getLayoutParams()).weight = 1.6f;
        steamRow.addView(new View(this), new LinearLayout.LayoutParams(0, -1, 1.0f));
        grid.addView(steamRow, new LinearLayout.LayoutParams(-1, dp(92)));
        int columns = 3;
        for (int index = 0; index < tiles.size(); index += columns) {
            LinearLayout row = tileRow();
            for (int column = index; column < index + columns; column++) {
                if (column >= tiles.size()) {
                    LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(0, -1, 1.0f);
                    gap.setMargins(dp(3), dp(3), dp(3), dp(3));
                    row.addView(new View(this), gap);
                    continue;
                }
                Object[] tile = tiles.get(column);
                LinearLayout key = addQuickKey(row, (String) tile[0], (String) tile[1],
                        (Integer) tile[2], (Runnable) tile[3],
                        tile.length > 4 ? (Runnable) tile[4] : null);
                if ("GYRO".equals(tile[1])) {
                    gyroKey = key;
                }
            }
            grid.addView(row, new LinearLayout.LayoutParams(-1, dp(62)));
        }
        center.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        refreshGyroKey();
        root.addView(center, new LinearLayout.LayoutParams(0, -1, 1.35f));

        TrackpadView rightPad = new TrackpadView(this, "MOUSE", "tap = click  ·  tap, then hold = drag",
                new TrackpadView.Listener() {
                    @Override
                    public void onDrag(float dx, float dy) {
                        float gain = POINTER_GAIN * pointerSpeed * Math.min(2.5f, 1f + (float) Math.hypot(dx, dy) * 0.15f);
                        sender.send(UdpSender.json("type", "pointer",
                                "dx", dx * gain, "dy", dy * gain));
                    }

                    @Override
                    public void onTap() {
                        clickHost("left");
                    }

                    @Override
                    public void onHoldStart() {
                        sender.send(UdpSender.json("type", "click", "button", "left", "value", 1));
                    }

                    @Override
                    public void onHoldEnd() {
                        sender.send(UdpSender.json("type", "click", "button", "left", "value", 0));
                    }
                }).enableTapHold();
        addPad(root, rightPad);

        FrameLayout frame = new FrameLayout(this);
        frame.addView(root, new FrameLayout.LayoutParams(-1, -1));
        keyboardPanel = new LinearLayout(this);
        keyboardPanel.setOrientation(LinearLayout.VERTICAL);
        keyboardPanel.setBackgroundColor(BG_DEEP);
        keyboardPanel.setPadding(dp(8), dp(6), dp(8), dp(6));
        keyboardPanel.setVisibility(View.GONE);
        frame.addView(keyboardPanel, new FrameLayout.LayoutParams(
                -1, dp(236), Gravity.BOTTOM));
        return frame;
    }

    private void toggleKeyboard() {
        if (keyboardPanel == null) {
            return;
        }
        boolean show = keyboardPanel.getVisibility() != View.VISIBLE;
        if (show) {
            renderKeyboard();
        }
        keyboardPanel.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private static final String[] SHIFTED = {
            "1!", "2@", "3#", "4$", "5%", "6^", "7&", "8*", "9(", "0)", "-_", "=+",
            "[{", "]}", "\\|", ";:", "'\"", ",<", ".>", "/?"};

    private String shiftedLabel(String base) {
        for (String pair : SHIFTED) {
            if (pair.startsWith(base)) {
                return pair.substring(1);
            }
        }
        return base.toUpperCase(java.util.Locale.ROOT);
    }

    private void renderKeyboard() {
        keyboardPanel.removeAllViews();
        java.util.List<String[]> top = new java.util.ArrayList<>();
        top.add(new String[]{"Esc", "esc", "1"});
        top.add(new String[]{kbFn ? "ABC" : "Fn", "fn", "1"});
        if (kbFn) {
            for (int number = 1; number <= 12; number++) {
                top.add(new String[]{"F" + number, "f" + number, "1"});
            }
        } else {
            for (char digit : "1234567890".toCharArray()) {
                top.add(new String[]{String.valueOf(digit), String.valueOf(digit), "1"});
            }
            top.add(new String[]{"-", "minus", "1"});
            top.add(new String[]{"=", "equal", "1"});
        }
        top.add(new String[]{"@delete", "backspace", "1.6"});
        addKeyRow(top);

        java.util.List<String[]> second = new java.util.ArrayList<>();
        second.add(new String[]{"Tab", "tab", "1.5"});
        for (char letter : "qwertyuiop".toCharArray()) {
            second.add(new String[]{String.valueOf(letter), String.valueOf(letter), "1"});
        }
        second.add(new String[]{"[", "lbracket", "1"});
        second.add(new String[]{"]", "rbracket", "1"});
        second.add(new String[]{"\\", "backslash", "1.2"});
        addKeyRow(second);

        java.util.List<String[]> third = new java.util.ArrayList<>();
        third.add(new String[]{"Ctrl", "ctrl", "1.7"});
        for (char letter : "asdfghjkl".toCharArray()) {
            third.add(new String[]{String.valueOf(letter), String.valueOf(letter), "1"});
        }
        third.add(new String[]{";", "semicolon", "1"});
        third.add(new String[]{"'", "apostrophe", "1"});
        third.add(new String[]{"Enter", "enter", "2"});
        addKeyRow(third);

        java.util.List<String[]> fourth = new java.util.ArrayList<>();
        fourth.add(new String[]{"Shift", "shift", "2.2"});
        for (char letter : "zxcvbnm".toCharArray()) {
            fourth.add(new String[]{String.valueOf(letter), String.valueOf(letter), "1"});
        }
        fourth.add(new String[]{",", "comma", "1"});
        fourth.add(new String[]{".", "period", "1"});
        fourth.add(new String[]{"/", "slash", "1"});
        fourth.add(new String[]{"@arrow-up", "up", "1.2"});
        addKeyRow(fourth);

        java.util.List<String[]> bottom = new java.util.ArrayList<>();
        bottom.add(new String[]{"Alt", "alt", "1.5"});
        bottom.add(new String[]{"Del", "delete", "1.2"});
        bottom.add(new String[]{"Space", "space", "6"});
        bottom.add(new String[]{"@arrow-left", "left", "1.2"});
        bottom.add(new String[]{"@arrow-down", "down", "1.2"});
        bottom.add(new String[]{"@arrow-right", "right", "1.2"});
        bottom.add(new String[]{"@chevron-down", "hide", "1.5"});
        addKeyRow(bottom);
    }

    private void addKeyRow(java.util.List<String[]> keys) {
        LinearLayout row = new LinearLayout(this);
        for (String[] spec : keys) {
            String key = spec[1];
            boolean modifier = key.equals("shift") || key.equals("ctrl") || key.equals("alt");
            boolean active = (key.equals("shift") && kbShift) || (key.equals("ctrl") && kbCtrl)
                    || (key.equals("alt") && kbAlt) || (key.equals("fn") && kbFn);
            String label = spec[0];
            if (kbShift && !modifier && label.length() == 1) {
                label = shiftedLabel(label);
            }
            View view;
            if (label.startsWith("@")) {
                view = iconView(label.substring(1), active ? Color.WHITE : TEXT, dp(6));
            } else {
                TextView caption = text(label, 12, active ? Color.WHITE : TEXT, true);
                caption.setGravity(Gravity.CENTER);
                view = caption;
            }
            view.setBackground(pressable(active ? ACTIVE_TAB : CARD,
                    CARD_PRESSED, dp(6)));
            view.setClickable(true);
            view.setOnClickListener(clicked -> {
                pressKey(key);
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, -1, Float.parseFloat(spec[2]));
            params.setMargins(dp(2), dp(2), dp(2), dp(2));
            row.addView(view, params);
        }
        keyboardPanel.addView(row, new LinearLayout.LayoutParams(-1, 0, 1.0f));
    }

    private void pressKey(String key) {
        switch (key) {
            case "hide":
                keyboardPanel.setVisibility(View.GONE);
                return;
            case "fn":
                kbFn = !kbFn;
                renderKeyboard();
                return;
            case "shift":
                kbShift = !kbShift;
                renderKeyboard();
                return;
            case "ctrl":
                kbCtrl = !kbCtrl;
                renderKeyboard();
                return;
            case "alt":
                kbAlt = !kbAlt;
                renderKeyboard();
                return;
            default:
                break;
        }
        org.json.JSONArray mods = new org.json.JSONArray();
        if (kbShift) {
            mods.put("shift");
        }
        if (kbCtrl) {
            mods.put("ctrl");
        }
        if (kbAlt) {
            mods.put("alt");
        }
        sender.send(UdpSender.json("type", "key", "key", key, "mods", mods));
        echoInput(key.toUpperCase(java.util.Locale.ROOT));
        if (kbShift || kbCtrl || kbAlt) {
            kbShift = false;
            kbCtrl = false;
            kbAlt = false;
            renderKeyboard();
        }
    }

    private void pulseGuideButton() {
        sendButton("home", true);
        statusHandler.postDelayed(() -> sendButton("home", false), 150);
    }

    private void addPad(LinearLayout root, TrackpadView pad) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1.0f);
        params.setMargins(dp(4), dp(4), dp(4), dp(4));
        root.addView(pad, params);
    }

    private void clickHost(String button) {
        sender.send(UdpSender.json("type", "click", "button", button, "value", 1));
        sender.send(UdpSender.json("type", "click", "button", button, "value", 0));
    }

    private LinearLayout addQuickKey(LinearLayout row, String icon, String title, int accent,
            Runnable action) {
        return addQuickKey(row, icon, title, accent, action, null);
    }

    private void fillQuickKey(LinearLayout key, String icon, String title, int accent) {
        key.removeAllViews();
        int size = currentTheme != null && currentTheme.sprite != null ? dp(32) : dp(24);
        key.addView(iconView(icon, accent, dp(2)), new LinearLayout.LayoutParams(size, size));
        TextView caption = text(title, 8, TEXT, true);
        caption.setPadding(0, 0, 0, 0);
        caption.setSingleLine(true);
        caption.setGravity(Gravity.CENTER);
        key.addView(caption);
    }

    private LinearLayout addQuickKey(LinearLayout row, String icon, String title, int accent,
            Runnable action, Runnable longAction) {
        LinearLayout key = new LinearLayout(this);
        key.setOrientation(LinearLayout.VERTICAL);
        key.setGravity(Gravity.CENTER);
        key.setBackground(pressable(CARD, CARD_PRESSED, dp(8)));
        key.setClickable(true);
        if (longAction != null) {
            key.setOnLongClickListener(view -> {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                longAction.run();
                return true;
            });
        }
        key.setOnClickListener(view -> {
            action.run();
        });
        fillQuickKey(key, icon, title, accent);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1.0f);
        params.setMargins(dp(3), dp(3), dp(3), dp(3));
        row.addView(key, params);
        return key;
    }

    private LinearLayout gyroKey;

    private void refreshGyroKey() {
        if (gyroKey != null) {
            fillQuickKey(gyroKey, "smartphone", gyroOn ? "GYRO" : "GYRO ✕",
                    gyroOn ? GOOD : MUTED);
        }
        if (gyroPill != null) {
            setPill(gyroPill, gyroscope == null ? "○ NO GYRO" : gyroOn ? "● GYRO" : "○ GYRO OFF",
                    gyroscope != null && gyroOn);
        }
    }

    private void toggleGyro() {
        if (gyroscope == null) {
            echoInput("No gyro sensor");
            return;
        }
        gyroOn = !gyroOn;
        prefs().edit().putBoolean("gyro", gyroOn).apply();
        if (!gyroOn && connected) {
            // Stop the PC from holding the last tilt.
            sender.send(UdpSender.json("type", "motion", "gyro", vector(new float[3]),
                    "accel", vector(latestAccel), "timestamp", System.currentTimeMillis() / 1000.0));
        }
        refreshGyroKey();
        echoInput(gyroOn ? "Gyro on" : "Gyro off");
    }

    private String notesGameName() {
        return notesGame.isEmpty() ? "General" : notesGame;
    }

    private void loadNotes() {
        if (notesFollowGame) {
            notesGame = currentGame;
        }
        refreshNotes();
    }

    private void refreshNotes() {
        if (noteBody == null) {
            return;
        }
        java.util.List<NotesStore.Note> shown = renderNoteLists();
        boolean stillShown = false;
        for (NotesStore.Note note : shown) {
            stillShown |= activeNote != null && note.id.equals(activeNote.id);
        }
        if (!stillShown) {
            activeNote = shown.isEmpty() ? null : shown.get(0);
            renderNoteLists();
        }
        notesLoading = true;
        boolean has = activeNote != null;
        noteTitle.setEnabled(has);
        noteTags.setEnabled(has);
        noteBody.setEnabled(has);
        noteTitle.setText(has ? activeNote.title : "");
        noteTags.setText(has ? joinTags(activeNote.tags) : "");
        noteBody.setText(has ? activeNote.body : "");
        noteBody.setHint(has ? "Quest step, puzzle code, build idea..."
                : "No notes for " + notesGameName() + " yet. Tap NEW to add one.");
        notesLoading = false;
    }

    /** Redraws the tag chips and note list without touching the text being edited. */
    private java.util.List<NotesStore.Note> renderNoteLists() {
        notesGameButton.setText(notesGameName().toUpperCase(java.util.Locale.ROOT));
        java.util.List<String> tags = notesStore.tags(notesGame);
        if (!notesTag.isEmpty() && !tags.contains(notesTag)) {
            notesTag = "";
        }
        notesTagRow.removeAllViews();
        notesTagRow.addView(tagChip("ALL", notesTag.isEmpty(), () -> {
            notesTag = "";
            refreshNotes();
        }));
        for (String tag : tags) {
            notesTagRow.addView(tagChip("#" + tag, tag.equals(notesTag), () -> {
                notesTag = tag;
                refreshNotes();
            }));
        }
        java.util.List<NotesStore.Note> shown = new java.util.ArrayList<>();
        for (NotesStore.Note note : notesStore.list(notesGame)) {
            boolean editing = activeNote != null && note.id.equals(activeNote.id);
            if (notesTag.isEmpty() || note.tags.contains(notesTag) || editing) {
                shown.add(note);
            }
        }
        notesListBox.removeAllViews();
        for (NotesStore.Note note : shown) {
            boolean selected = activeNote != null && note.id.equals(activeNote.id);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(12), dp(8), dp(12), dp(8));
            row.setBackground(roundRect(selected ? ACTIVE_TAB : CARD, dp(8)));
            row.addView(text(note.title.isEmpty() ? "Untitled" : note.title, 13,
                    selected ? Color.WHITE : TEXT, true));
            StringBuilder line = new StringBuilder();
            for (String tag : note.tags) {
                line.append('#').append(tag).append("  ");
            }
            if (line.length() > 0) {
                row.addView(text(line.toString().trim(), 10,
                        selected ? Color.argb(210, 255, 255, 255) : MUTED, false));
            }
            row.setOnClickListener(view -> {
                activeNote = note;
                refreshNotes();
            });
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
            rowParams.setMargins(0, 0, 0, dp(5));
            notesListBox.addView(row, rowParams);
        }
        return shown;
    }

    private String joinTags(java.util.List<String> tags) {
        StringBuilder out = new StringBuilder();
        for (String tag : tags) {
            out.append(out.length() == 0 ? "" : ", ").append(tag);
        }
        return out.toString();
    }

    private TextView tagChip(String label, boolean selected, Runnable action) {
        TextView chip = text(label, 11, selected ? Color.WHITE : MUTED, true);
        chip.setPadding(dp(10), dp(5), dp(10), dp(5));
        chip.setBackground(roundRect(selected ? ACTIVE_TAB : CARD, dp(12)));
        chip.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.setMargins(0, 0, dp(6), 0);
        chip.setLayoutParams(params);
        return chip;
    }

    private void saveActiveNote() {
        if (notesLoading || activeNote == null) {
            return;
        }
        activeNote.title = noteTitle.getText().toString();
        activeNote.body = noteBody.getText().toString();
        activeNote.tags = NotesStore.parseTags(noteTags.getText().toString());
        activeNote.updated = System.currentTimeMillis();
        notesStore.save(notesGame, activeNote);
        renderNoteLists();
    }

    private void pickNotesGame() {
        java.util.List<String> names = new java.util.ArrayList<>();
        java.util.List<String> values = new java.util.ArrayList<>();
        if (!currentGame.isEmpty()) {
            names.add("Follow the running game: " + currentGame);
            values.add(currentGame);
        }
        names.add("General");
        values.add("");
        for (String game : notesStore.games()) {
            if (!game.isEmpty() && !game.equals(currentGame)) {
                names.add(game);
                values.add(game);
            }
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Notes for")
                .setItems(names.toArray(new String[0]), (dialog, which) -> {
                    notesGame = values.get(which);
                    notesFollowGame = !currentGame.isEmpty() && notesGame.equals(currentGame);
                    notesTag = "";
                    activeNote = null;
                    refreshNotes();
                }).show();
    }

    private View createHomePage() {
        LinearLayout page = pageLayout();
        page.addView(createOverviewCard(), new LinearLayout.LayoutParams(-1, dp(72)));
        LinearLayout rowOne = tileRow();
        addTile(rowOne, tile("trophy", "ACHIEVEMENTS", "Track progress for this game",
                STEAM_BLUE, () -> selectPage(8)));
        addTile(rowOne, tile("images", "GALLERY", "Screenshots and clips",
                Color.rgb(255, 179, 71), () -> selectPage(7)));
        page.addView(rowOne, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        LinearLayout rowTwo = tileRow();
        addTile(rowTwo, tile("rewind", "CLIPS", "Save the last 30 seconds",
                Color.rgb(224, 108, 117), this::openReplay));
        addTile(rowTwo, tile("book-open", "GUIDES & WIKIS", "Walkthroughs for this game",
                GOOD, this::loadCurrentGameGuides));
        page.addView(rowTwo, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        return page;
    }

    private View createOverviewCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(4), dp(16), dp(4));
        card.setBackground(roundRect(CARD, dp(8)));
        overviewTitle = text("GAME OVERVIEW", 9, STEAM_BLUE, true);
        overviewTitle.setSingleLine(true);
        card.addView(overviewTitle);
        overviewStats = text("Launch a game to see playtime and news", 13, TEXT, false);
        overviewStats.setPadding(0, dp(2), 0, 0);
        card.addView(overviewStats);
        overviewNews = text("", 11, MUTED, false);
        overviewNews.setSingleLine(true);
        overviewNews.setEllipsize(TextUtils.TruncateAt.END);
        overviewNews.setOnClickListener(view -> {
            if (!overviewNewsUrl.isEmpty()) {
                showGuidePanel(overviewNewsUrl, "News");
            }
        });
        card.addView(overviewNews);
        LinearLayout.LayoutParams margin = new LinearLayout.LayoutParams(-1, -1);
        margin.setMargins(dp(5), dp(5), dp(5), dp(5));
        card.setLayoutParams(margin);
        return card;
    }

    private String formatMinutes(long minutes) {
        return minutes >= 60 ? String.format(java.util.Locale.US, "%.1f h", minutes / 60.0)
                : minutes + " min";
    }

    private void loadOverview() {
        String bridge = bridgeHost();
        if (bridge.isEmpty() || currentAppId.isEmpty() || overviewStats == null) {
            return;
        }
        overviewFetchedAt = System.currentTimeMillis();
        String appId = currentAppId;
        new Thread(() -> {
            try {
                JSONObject reply = new JSONObject(new String(bridgeRequest(
                        "http://" + bridge + ":38129/api/overview?app_id=" + Uri.encode(appId),
                        "GET", null, 8000), java.nio.charset.StandardCharsets.UTF_8));
                StringBuilder stats = new StringBuilder();
                int session = reply.isNull("session_seconds") ? -1 : reply.optInt("session_seconds");
                if (session >= 0) {
                    stats.append("Session ").append(formatMinutes(session / 60)).append("   ·   ");
                }
                stats.append("Total ").append(formatMinutes(reply.optLong("playtime_minutes")));
                long last = reply.optLong("last_played");
                if (last > 0) {
                    stats.append("   ·   Last played ").append(android.text.format.DateUtils
                            .getRelativeTimeSpanString(last * 1000L, System.currentTimeMillis(),
                                    android.text.format.DateUtils.DAY_IN_MILLIS));
                }
                org.json.JSONArray news = reply.optJSONArray("news");
                JSONObject first = news == null ? null : news.optJSONObject(0);
                String headline = first == null ? "" : "News: " + first.optString("title");
                String url = first == null ? "" : first.optString("url");
                runOnUiThread(() -> {
                    overviewTitle.setText("GAME OVERVIEW  ·  " + currentGame.toUpperCase());
                    overviewStats.setText(stats);
                    overviewNews.setText(headline);
                    overviewNewsUrl = url;
                });
            } catch (Exception error) {
                // Overview is optional; the card keeps its previous text.
            }
        }).start();
    }

    private View createNotesPage() {
        LinearLayout page = pageLayout();
        LinearLayout panes = new LinearLayout(this);
        page.addView(panes, new LinearLayout.LayoutParams(-1, -1));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setPadding(0, 0, dp(8), 0);
        panes.addView(left, new LinearLayout.LayoutParams(0, -1, 0.9f));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        notesGameButton = new Button(this);
        notesGameButton.setSingleLine(true);
        notesGameButton.setEllipsize(TextUtils.TruncateAt.END);
        styleSecondaryButton(notesGameButton);
        android.graphics.drawable.Drawable chevron = icon("chevron-down", TEXT);
        chevron.setBounds(0, 0, dp(14), dp(14));
        notesGameButton.setCompoundDrawablesRelative(null, null, chevron, null);
        notesGameButton.setOnClickListener(view -> pickNotesGame());
        top.addView(notesGameButton, new LinearLayout.LayoutParams(0, dp(40), 1.0f));
        Button add = new Button(this);
        add.setText("NEW");
        stylePrimaryButton(add);
        add.setOnClickListener(view -> {
            activeNote = notesStore.create(notesGame);
            if (!notesTag.isEmpty()) {
                activeNote.tags.add(notesTag);
                notesStore.save(notesGame, activeNote);
            }
            refreshNotes();
            noteTitle.requestFocus();
        });
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(dp(80), dp(40));
        addParams.setMargins(dp(6), 0, 0, 0);
        top.addView(add, addParams);
        left.addView(top, new LinearLayout.LayoutParams(-1, dp(44)));

        android.widget.HorizontalScrollView tagScroll = new android.widget.HorizontalScrollView(this);
        tagScroll.setHorizontalScrollBarEnabled(false);
        notesTagRow = new LinearLayout(this);
        notesTagRow.setPadding(0, dp(6), 0, dp(6));
        tagScroll.addView(notesTagRow);
        left.addView(tagScroll, new LinearLayout.LayoutParams(-1, dp(40)));

        ScrollView listScroll = new ScrollView(this);
        notesListBox = new LinearLayout(this);
        notesListBox.setOrientation(LinearLayout.VERTICAL);
        listScroll.addView(notesListBox, new LinearLayout.LayoutParams(-1, -2));
        left.addView(listScroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        panes.addView(right, new LinearLayout.LayoutParams(0, -1, 1.5f));

        noteTitle = noteField("Section title", true);
        right.addView(noteTitle, new LinearLayout.LayoutParams(-1, dp(44)));
        noteTags = noteField("Tags, separated by commas (quest, boss, build)", true);
        LinearLayout.LayoutParams tagsParams = new LinearLayout.LayoutParams(-1, dp(40));
        tagsParams.setMargins(0, dp(6), 0, 0);
        right.addView(noteTags, tagsParams);
        noteBody = noteField("", false);
        noteBody.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(-1, 0, 1.0f);
        bodyParams.setMargins(0, dp(6), 0, 0);
        right.addView(noteBody, bodyParams);
        Button delete = new Button(this);
        delete.setText("DELETE THIS SECTION");
        styleSecondaryButton(delete);
        delete.setOnClickListener(view -> {
            if (activeNote != null) {
                notesStore.delete(notesGame, activeNote.id);
                activeNote = null;
                refreshNotes();
                companionStatus.setText("Section deleted");
            }
        });
        LinearLayout.LayoutParams deleteParams = new LinearLayout.LayoutParams(-1, dp(38));
        deleteParams.setMargins(0, dp(6), 0, 0);
        right.addView(delete, deleteParams);
        notesGame = currentGame;
        refreshNotes();
        return page;
    }

    private EditText noteField(String hint, boolean singleLine) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setSingleLine(singleLine);
        field.setTextColor(TEXT);
        field.setHintTextColor(MUTED);
        setTextSize(field, singleLine ? 13 : 14);
        field.setPadding(dp(12), dp(8), dp(12), dp(8));
        field.setBackground(roundRect(CARD, dp(10)));
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                saveActiveNote();
            }
        });
        return field;
    }

    private View createGamesPage() {
        LinearLayout page = pageLayout();
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        gamesSearch = new EditText(this);
        gamesSearch.setHint("Search installed games");
        gamesSearch.setSingleLine(true);
        gamesSearch.setTextColor(TEXT);
        gamesSearch.setHintTextColor(Color.rgb(117, 130, 143));
        setTextSize(gamesSearch, 13);
        gamesSearch.setPadding(dp(14), 0, dp(14), 0);
        gamesSearch.setBackground(roundRect(CARD, dp(10)));
        gamesSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                renderGames();
            }
        });
        head.addView(gamesSearch, new LinearLayout.LayoutParams(0, dp(44), 1.0f));
        Button refresh = new Button(this);
        refresh.setText("REFRESH");
        styleSecondaryButton(refresh);
        refresh.setOnClickListener(view -> loadGames());
        LinearLayout.LayoutParams refreshParams = new LinearLayout.LayoutParams(dp(130), dp(44));
        refreshParams.setMargins(dp(8), 0, 0, 0);
        head.addView(refresh, refreshParams);
        page.addView(head, new LinearLayout.LayoutParams(-1, dp(48)));

        ScrollView scroll = new ScrollView(this);
        gamesList = new LinearLayout(this);
        gamesList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(gamesList, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, 0, 1.0f);
        params.setMargins(0, dp(6), 0, 0);
        page.addView(scroll, params);
        return page;
    }

    private void loadGames() {
        String bridge = bridgeHost();
        if (bridge.isEmpty()) {
            return;
        }
        companionStatus.setText("Reading installed games...");
        new Thread(() -> {
            try {
                JSONObject response = new JSONObject(new String(bridgeRequest(
                        "http://" + bridge + ":38129/api/games", "GET", null, 8000),
                        java.nio.charset.StandardCharsets.UTF_8));
                org.json.JSONArray array = response.getJSONArray("games");
                java.util.List<JSONObject> loaded = new java.util.ArrayList<>();
                for (int index = 0; index < array.length(); index++) {
                    loaded.add(array.getJSONObject(index));
                }
                runOnUiThread(() -> {
                    installedGames.clear();
                    installedGames.addAll(loaded);
                    renderGames();
                    companionStatus.setText(loaded.size() + " installed games");
                });
            } catch (Exception error) {
                runOnUiThread(() ->
                        companionStatus.setText("Could not read games: " + error.getMessage()));
            }
        }).start();
    }

    private void renderGames() {
        gamesList.removeAllViews();
        String query = gamesSearch.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
        for (JSONObject game : installedGames) {
            String name = game.optString("name");
            if (!query.isEmpty() && !name.toLowerCase(java.util.Locale.ROOT).contains(query)) {
                continue;
            }
            boolean running = game.optBoolean("running");
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), 0, dp(16), 0);
            row.setClickable(true);
            row.setBackground(pressable(running ? ACTIVE_TAB : CARD, CARD_PRESSED, dp(10)));
            android.widget.ImageView icon = new android.widget.ImageView(this);
            icon.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            loadGameArt(game.optString("app_id"), game.optString("icon_url"), icon);
            row.addView(icon, new LinearLayout.LayoutParams(dp(110), dp(41)));
            TextView title = text(running ? name + "    ● RUNNING" : name, 13,
                    running ? Color.WHITE : TEXT, false);
            title.setPadding(dp(14), 0, 0, 0);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(title, new LinearLayout.LayoutParams(0, -2, 1.0f));
            row.setOnClickListener(view -> confirmLaunch(game));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(56));
            params.setMargins(0, 0, 0, dp(5));
            gamesList.addView(row, params);
        }
        if (gamesList.getChildCount() == 0) {
            gamesList.addView(text("No games found", 12, MUTED, false));
        }
    }

    private void confirmLaunch(JSONObject game) {
        if (launchInProgress) {
            return;
        }
        String name = game.optString("name");
        String appId = game.optString("app_id");
        String message = game.optBoolean("running")
                ? name + " is already running."
                : "This closes the game that is running now and starts " + name + ".";
        new android.app.AlertDialog.Builder(this)
                .setTitle("Switch to " + name + "?")
                .setMessage(message)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Launch", (dialog, which) -> launchGame(appId, name))
                .show();
    }

    private void launchGame(String appId, String name) {
        String bridge = bridgeHost();
        launchInProgress = true;
        companionStatus.setText("Launching " + name + "...");
        new Thread(() -> {
            String result;
            try {
                byte[] body = new JSONObject().put("app_id", appId).toString()
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8);
                JSONObject response = new JSONObject(new String(bridgeRequest(
                        "http://" + bridge + ":38129/api/launch", "POST", body, 30000),
                        java.nio.charset.StandardCharsets.UTF_8));
                result = "already_running".equals(response.optString("status"))
                        ? name + " is already running" : "Launching " + name;
            } catch (Exception error) {
                result = "Launch failed: " + error.getMessage();
            }
            final String message = result;
            runOnUiThread(() -> {
                launchInProgress = false;
                companionStatus.setText(message);
                loadGames();
                refreshGame();
            });
        }).start();
    }

    // Prefer the art Steam already cached on the PC; newer games 404 on the public capsule URL.
    private void loadGameArt(String appId, String fallbackUrl, android.widget.ImageView target) {
        String bridge = bridgeHost();
        String key = "game-art:" + appId;
        Bitmap cached = imageCache.get(key);
        if (cached != null) {
            target.setImageBitmap(cached);
            return;
        }
        target.setBackgroundColor(Color.rgb(27, 40, 56));
        new Thread(() -> {
            try {
                byte[] data = bridgeRequest("http://" + bridge + ":38129/api/games/art?app_id="
                        + java.net.URLEncoder.encode(appId, "UTF-8"), "GET", null, 6000);
                Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
                if (bitmap != null) {
                    imageCache.put(key, bitmap);
                    runOnUiThread(() -> target.setImageBitmap(bitmap));
                    return;
                }
            } catch (Exception error) {
                // Fall through to the public capsule image.
            }
            runOnUiThread(() -> loadImage(fallbackUrl, target));
        }).start();
    }

    private void loadImage(String url, android.widget.ImageView target) {
        if (url == null || url.isEmpty()) {
            return;
        }
        Bitmap cached = imageCache.get(url);
        if (cached != null) {
            target.setImageBitmap(cached);
            return;
        }
        target.setBackgroundColor(Color.rgb(27, 40, 56));
        new Thread(() -> {
            try {
                HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
                connection.setConnectTimeout(4000);
                connection.setReadTimeout(6000);
                Bitmap bitmap = BitmapFactory.decodeStream(connection.getInputStream());
                connection.disconnect();
                if (bitmap != null) {
                    imageCache.put(url, bitmap);
                    runOnUiThread(() -> target.setImageBitmap(bitmap));
                }
            } catch (Exception error) {
                // Missing art leaves the placeholder colour.
            }
        }).start();
    }

    private void loadProfile() {
        String bridge = bridgeHost();
        if (bridge.isEmpty()) {
            return;
        }
        new Thread(() -> {
            try {
                JSONObject me = new JSONObject(new String(bridgeRequest(
                        "http://" + bridge + ":38129/api/profile", "GET", null, 4000),
                        java.nio.charset.StandardCharsets.UTF_8));
                if (me.optString("name").isEmpty()) {
                    return;
                }
                runOnUiThread(() -> {
                    profileSteamId = me.optString("steam_id");
                    profileName.setText(me.optString("name"));
                    loadImage(me.optString("avatar_url"), profileAvatar);
                });
            } catch (Exception error) {
                // The header keeps its placeholder until the bridge answers.
            }
        }).start();
    }

    private View createFriendsPage() {
        LinearLayout page = pageLayout();
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(text("Tap a friend to open their chat in Steam on the PC", 11, MUTED, false),
                new LinearLayout.LayoutParams(0, -2, 1.0f));
        Button chat = new Button(this);
        chat.setText("STEAM CHAT");
        styleSecondaryButton(chat);
        chat.setOnClickListener(view -> showGuidePanel("https://steamcommunity.com/chat/",
                "Steam Chat"));
        head.addView(chat, new LinearLayout.LayoutParams(dp(170), dp(44)));
        page.addView(head, new LinearLayout.LayoutParams(-1, dp(48)));

        ScrollView scroll = new ScrollView(this);
        friendsList = new LinearLayout(this);
        friendsList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(friendsList, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, 0, 1.0f);
        params.setMargins(0, dp(6), 0, 0);
        page.addView(scroll, params);
        return page;
    }

    private void loadFriends() {
        String bridge = bridgeHost();
        if (bridge.isEmpty()) {
            return;
        }
        new Thread(() -> {
            try {
                JSONObject reply = new JSONObject(new String(bridgeRequest(
                        "http://" + bridge + ":38129/api/friends", "GET", null, 6000),
                        java.nio.charset.StandardCharsets.UTF_8));
                chatEnabled = reply.optBoolean("chat");
                org.json.JSONArray array = reply.getJSONArray("friends");
                runOnUiThread(() -> renderFriends(array));
            } catch (Exception error) {
                runOnUiThread(() ->
                        companionStatus.setText("Could not read friends: " + error.getMessage()));
            }
        }).start();
    }

    private void renderFriends(org.json.JSONArray array) {
        friendsList.removeAllViews();
        for (int index = 0; index < array.length(); index++) {
            JSONObject friend = array.optJSONObject(index);
            if (friend != null) {
                addFriendRow(friendsList, friendRow(friend));
            }
        }
        if (array.length() == 0) {
            friendsList.addView(text("No friends found in the local Steam data", 12, MUTED, false));
        }
        companionStatus.setText(array.length() + " friends");
        renderMessages(array);
    }

    private void addFriendRow(LinearLayout list, View row) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(56));
        params.setMargins(0, 0, 0, dp(5));
        list.addView(row, params);
    }

    private View friendRow(JSONObject friend) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), 0, dp(16), 0);
        row.setClickable(true);
        row.setBackground(pressable(CARD, CARD_PRESSED, dp(10)));
        android.widget.ImageView avatar = new android.widget.ImageView(this);
        avatar.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        loadImage(friend.optString("avatar_url"), avatar);
        row.addView(avatar, new LinearLayout.LayoutParams(dp(40), dp(40)));
        String status = friend.optString("status", "unknown");
        String game = friend.optString("game");
        int unread = friend.optInt("unread");
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(dp(14), 0, 0, 0);
        labels.addView(text(friend.optString("name"), 13, TEXT, false));
        String detail = !game.isEmpty() ? "Playing " + game
                : status.equals("unknown") ? "" : capitalize(status);
        if (!detail.isEmpty()) {
            labels.addView(text(detail, 10, game.isEmpty() ? MUTED : Color.rgb(144, 186, 60), false));
        }
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (unread > 0) {
            row.addView(text(unread + " new", 10, Color.WHITE, true));
        }
        TextView dot = text("●", 14, statusColor(status), false);
        dot.setPadding(dp(12), 0, 0, 0);
        row.addView(dot);
        row.setOnClickListener(view -> {
            if (chatEnabled) {
                showChatDialog(friend);
            } else {
                openChatOnHost(friend.optString("steam_id"), friend.optString("name"));
            }
        });
        return row;
    }

    private View createMessagesPage() {
        LinearLayout page = pageLayout();
        ScrollView scroll = new ScrollView(this);
        messagesList = new LinearLayout(this);
        messagesList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(messagesList, new LinearLayout.LayoutParams(-1, -2));
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        return page;
    }

    private void renderMessages(org.json.JSONArray array) {
        messagesList.removeAllViews();
        if (!chatEnabled) {
            messagesList.addView(text("In-app chat is off on the PC, so tapping a friend opens "
                    + "their chat in Steam on the PC instead. See docs/security.md to turn it on.",
                    11, MUTED, false));
        }
        boolean anyUnread = false;
        for (int pass = 0; pass < 2; pass++) {
            boolean headerAdded = false;
            for (int index = 0; index < array.length(); index++) {
                JSONObject friend = array.optJSONObject(index);
                if (friend == null) {
                    continue;
                }
                String status = friend.optString("status");
                boolean unread = friend.optInt("unread") > 0;
                boolean online = status.equals("online") || status.equals("play");
                if (pass == 0 ? !unread : unread || !online) {
                    continue;
                }
                if (!headerAdded) {
                    TextView header = sectionLabel(pass == 0 ? "UNREAD" : "ONLINE NOW");
                    header.setPadding(0, dp(6), 0, dp(6));
                    messagesList.addView(header);
                    headerAdded = true;
                }
                anyUnread |= unread;
                addFriendRow(messagesList, friendRow(friend));
            }
        }
        if (messagesList.getChildCount() == (chatEnabled ? 0 : 1)) {
            messagesList.addView(text("No unread messages and nobody online", 12, MUTED, false));
        }
    }

    private View createPowerPage() {
        LinearLayout page = pageLayout();
        page.addView(sectionLabel("PC POWER"));
        powerStatus = text("", 11, MUTED, false);
        powerStatus.setPadding(0, 0, 0, dp(6));
        page.addView(powerStatus);
        LinearLayout row = tileRow();
        addTile(row, tile("power", "WAKE PC", "Wake-on-LAN magic packet", GOOD, this::wakePc));
        addTile(row, tile("moon", "SLEEP", "Suspend the PC",
                Color.rgb(255, 179, 71), () -> confirmPower("sleep", "Put the PC to sleep?")));
        addTile(row, tile("rotate-cw", "REBOOT", "Restart the PC",
                Color.rgb(224, 108, 117), () -> confirmPower("reboot",
                        "Reboot the PC? Anything unsaved in your game is lost.")));
        page.addView(row, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        refreshPowerStatus();
        return page;
    }

    private void refreshPowerStatus() {
        if (powerStatus == null) {
            return;
        }
        String mac = prefs().getString("pc_mac", "");
        boolean wireless = prefs().getBoolean("pc_wireless", false);
        powerStatus.setText(mac.isEmpty()
                ? "Connect to the PC once so the phone can learn its address for waking."
                : "PC address " + mac + (wireless
                        ? "  ·  it is on Wi-Fi, and most PCs cannot wake from Wi-Fi"
                        : "  ·  Wake-on-LAN must be enabled in the PC's BIOS and network settings"));
    }

    private void loadPowerInfo() {
        refreshPowerStatus();
        String bridge = bridgeHost();
        if (bridge.isEmpty()) {
            return;
        }
        new Thread(() -> {
            try {
                JSONObject reply = new JSONObject(new String(bridgeRequest(
                        "http://" + bridge + ":38129/api/power", "GET", null, 4000),
                        java.nio.charset.StandardCharsets.UTF_8));
                prefs().edit().putString("pc_mac", reply.optString("mac"))
                        .putBoolean("pc_wireless", reply.optBoolean("wireless")).apply();
                runOnUiThread(this::refreshPowerStatus);
            } catch (Exception error) {
                // Offline: keep the address learned earlier.
            }
        }).start();
    }

    private void confirmPower(String action, String question) {
        new android.app.AlertDialog.Builder(this)
                .setTitle(action.equals("sleep") ? "Sleep PC" : "Reboot PC")
                .setMessage(question)
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("YES", (dialog, which) -> sendPowerAction(action))
                .show();
    }

    private void sendPowerAction(String action) {
        String bridge = bridgeHost();
        if (bridge.isEmpty()) {
            return;
        }
        new Thread(() -> {
            String result;
            try {
                bridgeRequest("http://" + bridge + ":38129/api/power", "POST",
                        ("{\"action\":\"" + action + "\"}").getBytes(
                                java.nio.charset.StandardCharsets.UTF_8), 5000);
                result = action.equals("sleep") ? "PC is going to sleep" : "PC is rebooting";
            } catch (Exception error) {
                result = "Could not " + action + " the PC: " + error.getMessage();
            }
            String message = result;
            runOnUiThread(() -> companionStatus.setText(message));
        }).start();
    }

    private void wakePc() {
        String mac = prefs().getString("pc_mac", "");
        if (!mac.matches("(?i)([0-9a-f]{2}:){5}[0-9a-f]{2}")) {
            companionStatus.setText("Connect to the PC once so the phone can learn its address");
            return;
        }
        new Thread(() -> {
            String result;
            try {
                byte[] hardware = new byte[6];
                String[] parts = mac.split(":");
                for (int index = 0; index < 6; index++) {
                    hardware[index] = (byte) Integer.parseInt(parts[index], 16);
                }
                byte[] packet = new byte[102];
                java.util.Arrays.fill(packet, 0, 6, (byte) 0xFF);
                for (int copy = 0; copy < 16; copy++) {
                    System.arraycopy(hardware, 0, packet, 6 + copy * 6, 6);
                }
                java.util.List<java.net.InetAddress> targets = new java.util.ArrayList<>();
                targets.add(java.net.InetAddress.getByName("255.255.255.255"));
                android.net.DhcpInfo dhcp = ((android.net.wifi.WifiManager)
                        getApplicationContext().getSystemService(WIFI_SERVICE)).getDhcpInfo();
                if (dhcp != null && dhcp.netmask != 0) {
                    int broadcast = (dhcp.ipAddress & dhcp.netmask) | ~dhcp.netmask;
                    targets.add(java.net.InetAddress.getByAddress(new byte[] {
                            (byte) broadcast, (byte) (broadcast >> 8),
                            (byte) (broadcast >> 16), (byte) (broadcast >> 24)}));
                }
                try (java.net.DatagramSocket socket = new java.net.DatagramSocket()) {
                    socket.setBroadcast(true);
                    for (java.net.InetAddress target : targets) {
                        for (int port : new int[] {9, 7}) {
                            socket.send(new java.net.DatagramPacket(packet, packet.length, target, port));
                        }
                    }
                }
                result = "Wake signal sent to " + mac;
            } catch (Exception error) {
                result = "Could not send the wake signal: " + error.getMessage();
            }
            String message = result;
            runOnUiThread(() -> companionStatus.setText(message));
        }).start();
    }

    private String capitalize(String value) {
        return value.isEmpty() ? value : Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private int statusColor(String status) {
        switch (status) {
            case "online":
                return Color.rgb(87, 203, 222);
            case "play":
                return Color.rgb(144, 186, 60);
            case "away":
            case "snooze":
            case "busy":
                return Color.rgb(230, 190, 90);
            default:
                return Color.rgb(110, 120, 130);
        }
    }

    private void showChatDialog(JSONObject friend) {
        String name = friend.optString("name");
        String steamId = friend.optString("steam_id");
        Dialog dialog = new PadDialog();
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout shell = dialogShell(name.toUpperCase());

        ScrollView scroll = new ScrollView(this);
        LinearLayout log = new LinearLayout(this);
        log.setOrientation(LinearLayout.VERTICAL);
        log.setPadding(dp(6), dp(6), dp(6), dp(6));
        scroll.addView(log, new LinearLayout.LayoutParams(-1, -2));
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText input = new EditText(this);
        input.setHint("Message " + name);
        input.setSingleLine(true);
        input.setTextColor(TEXT);
        input.setHintTextColor(Color.rgb(117, 130, 143));
        setTextSize(input, 13);
        input.setPadding(dp(14), 0, dp(14), 0);
        input.setBackground(roundRect(CARD, dp(10)));
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        inputRow.addView(input, new LinearLayout.LayoutParams(0, dp(48), 1.0f));
        Button sendButton = new Button(this);
        sendButton.setText("SEND");
        styleSecondaryButton(sendButton);
        LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(dp(110), dp(48));
        sendParams.setMargins(dp(8), 0, 0, 0);
        inputRow.addView(sendButton, sendParams);
        shell.addView(inputRow, new LinearLayout.LayoutParams(-1, dp(52)));

        LinearLayout buttons = new LinearLayout(this);
        Button onPc = new Button(this);
        onPc.setText("OPEN ON PC");
        styleSecondaryButton(onPc);
        onPc.setOnClickListener(view -> openChatOnHost(steamId, name));
        Button close = new Button(this);
        close.setText("CLOSE");
        styleSecondaryButton(close);
        close.setOnClickListener(view -> dialog.dismiss());
        buttons.addView(onPc, new LinearLayout.LayoutParams(0, dp(44), 1.0f));
        buttons.addView(close, new LinearLayout.LayoutParams(0, dp(44), 1.0f));
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(-1, dp(48));
        buttonParams.setMargins(0, dp(4), 0, 0);
        shell.addView(buttons, buttonParams);

        Handler poller = new Handler(Looper.getMainLooper());
        Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> {
            pollChat(steamId, log, scroll);
            poller.postDelayed(refresh[0], 3000);
        };
        Runnable send = () -> {
            String message = input.getText().toString().trim();
            if (message.isEmpty()) {
                return;
            }
            input.setText("");
            sendChat(steamId, message, log, scroll);
        };
        sendButton.setOnClickListener(view -> send.run());
        input.setOnEditorActionListener((view, action, event) -> {
            send.run();
            return true;
        });

        dialog.setContentView(shell);
        dialog.getWindow().setSoftInputMode(
                android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.setOnDismissListener(ignored -> poller.removeCallbacks(refresh[0]));
        showFullscreenDialog(dialog);
        refresh[0].run();
    }

    private void pollChat(String steamId, LinearLayout log, ScrollView scroll) {
        String bridge = bridgeHost();
        new Thread(() -> {
            org.json.JSONArray messages = null;
            String error = null;
            try {
                messages = new JSONObject(new String(bridgeRequest(
                        "http://" + bridge + ":38129/api/chat/messages?steam_id=" + steamId,
                        "GET", null, 8000), java.nio.charset.StandardCharsets.UTF_8))
                        .getJSONArray("messages");
            } catch (Exception failure) {
                error = failure.getMessage();
            }
            final org.json.JSONArray result = messages;
            final String problem = error;
            runOnUiThread(() -> renderChat(log, scroll, result, problem));
        }).start();
    }

    private void renderChat(LinearLayout log, ScrollView scroll, org.json.JSONArray messages,
                            String problem) {
        if (problem != null) {
            log.removeAllViews();
            log.addView(text("Steam chat is unavailable on the PC (" + problem + ")",
                    12, MUTED, false));
            return;
        }
        String signature = messages.toString();
        if (signature.equals(log.getTag())) {
            return;
        }
        log.setTag(signature);
        log.removeAllViews();
        if (messages.length() == 0) {
            log.addView(text("No messages yet. Say hi!", 12, MUTED, false));
        }
        for (int index = 0; index < messages.length(); index++) {
            JSONObject message = messages.optJSONObject(index);
            if (message == null) {
                continue;
            }
            boolean mine = message.optBoolean("mine");
            TextView bubble = text(message.optString("text"), 13, Color.WHITE, false);
            bubble.setPadding(dp(14), dp(8), dp(14), dp(8));
            bubble.setBackground(roundRect(mine ? ACTIVE_TAB : CARD, dp(14)));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
            params.gravity = mine ? Gravity.END : Gravity.START;
            params.setMargins(mine ? dp(120) : 0, dp(3), mine ? 0 : dp(120), dp(3));
            log.addView(bubble, params);
        }
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private void sendChat(String steamId, String message, LinearLayout log, ScrollView scroll) {
        String bridge = bridgeHost();
        new Thread(() -> {
            String problem = null;
            try {
                bridgeRequest("http://" + bridge + ":38129/api/chat/send", "POST",
                        new JSONObject().put("steam_id", steamId).put("text", message)
                                .toString().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                        10000);
            } catch (Exception failure) {
                problem = failure.getMessage();
            }
            final String error = problem;
            runOnUiThread(() -> {
                if (error != null) {
                    companionStatus.setText("Message not sent: " + error);
                }
                pollChat(steamId, log, scroll);
            });
        }).start();
    }

    private void openChatOnHost(String steamId, String name) {
        String bridge = bridgeHost();
        new Thread(() -> {
            String result;
            try {
                bridgeRequest("http://" + bridge + ":38129/api/chat", "POST",
                        new JSONObject().put("steam_id", steamId).toString()
                                .getBytes(java.nio.charset.StandardCharsets.UTF_8), 6000);
                result = "Chat with " + name + " opened on the PC";
            } catch (Exception error) {
                result = "Could not open chat: " + error.getMessage();
            }
            final String message = result;
            runOnUiThread(() -> companionStatus.setText(message));
        }).start();
    }

    private View createToolsPage() {
        LinearLayout page = pageLayout();
        page.addView(sectionLabel("SESSION TIMER"));
        timerText = text("00:00:00", 36, TEXT, true);
        timerText.setTypeface(Typeface.MONOSPACE);
        timerText.setGravity(Gravity.CENTER);
        timerText.setBackground(roundRect(CARD, dp(12)));
        page.addView(timerText, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        LinearLayout buttons = new LinearLayout(this);
        Button timer = new Button(this);
        timer.setText(timerRunning ? "STOP" : "START");
        stylePrimaryButton(timer);
        timer.setOnClickListener(view -> toggleTimer(timer));
        LinearLayout.LayoutParams startParams = new LinearLayout.LayoutParams(0, dp(52), 1.0f);
        startParams.setMargins(0, dp(8), dp(8), 0);
        buttons.addView(timer, startParams);
        Button reset = new Button(this);
        reset.setText("RESET");
        styleSecondaryButton(reset);
        reset.setOnClickListener(view -> {
            timerStartedAt = System.currentTimeMillis();
            timerText.setText("00:00:00");
        });
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(0, dp(52), 1.0f);
        resetParams.setMargins(0, dp(8), 0, 0);
        buttons.addView(reset, resetParams);
        page.addView(buttons);
        return page;
    }

    private View createControllerPage() {
        LinearLayout page = pageLayout();
        controllerState = text("", 15, TEXT, false);
        controllerState.setLineSpacing(0, 1.3f);
        controllerState.setPadding(dp(18), dp(14), dp(18), dp(14));
        controllerState.setBackground(roundRect(CARD, dp(12)));
        page.addView(controllerState, new LinearLayout.LayoutParams(-1, 0, 0.8f));
        LinearLayout row = tileRow();
        addTile(row, tile("smartphone", "GYRO", "Sensor status", STEAM_BLUE, this::showGyroStatus));
        addTile(row, tile("circle-dot", "BUTTON MAP", "What is forwarded",
                Color.rgb(255, 179, 71), this::showButtonMapping));
        addTile(row, tile("shuffle", "A/B LAYOUT", "Swap for Nintendo-style pads",
                GOOD, () -> {
                    nintendoLayout = !nintendoLayout;
                    getPreferences(MODE_PRIVATE).edit()
                            .putBoolean("nintendo_layout", nintendoLayout).apply();
                    refreshPills();
                }));
        Button disconnect = new Button(this);
        disconnect.setText("DISCONNECT");
        styleSecondaryButton(disconnect);
        disconnect.setOnClickListener(view -> toggleConnection(disconnect));
        page.addView(row, new LinearLayout.LayoutParams(-1, 0, 1.4f));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(48));
        params.setMargins(0, dp(6), 0, 0);
        page.addView(disconnect, params);
        refreshPills();
        return page;
    }

    private android.content.SharedPreferences prefs() {
        return getPreferences(MODE_PRIVATE);
    }

    private void applyRumble(float strong, float weak, int milliseconds) {
        if (!prefs().getBoolean("game_rumble", true)) {
            return;
        }
        float level = Math.max(strong, weak);
        // The G8 has no motors, so game rumble plays on the phone in the player's hands.
        android.os.Vibrator phone = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
        java.util.List<android.os.Vibrator> targets = new java.util.ArrayList<>();
        if (phone != null && phone.hasVibrator()) {
            targets.add(phone);
        }
        for (android.os.Vibrator vibrator : targets) {
            if (level <= 0.01f) {
                vibrator.cancel();
            } else {
                long length = milliseconds > 0 ? Math.min(milliseconds, 2000) : 1500;
                vibrator.vibrate(android.os.VibrationEffect.createOneShot(length,
                        Math.max(1, Math.min(255, Math.round(level * 255)))));
            }
        }
    }

    private void loadOptions() {
        pointerSpeed = prefs().getInt("pointer_speed", 100) / 100f;
        scrollSpeed = prefs().getInt("scroll_speed", 100) / 100f;
        deadzone = prefs().getInt("deadzone", 4) / 100f;
        haptics = prefs().getBoolean("haptics", true);
        soundsOn = prefs().getBoolean("ui_sounds", true);
        gyroOn = prefs().getBoolean("gyro", true);
        nintendoLayout = prefs().getBoolean("nintendo_layout", false);
        if (prefs().getBoolean("keep_awake", true)) {
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    // Radial dead zone: the stick is judged as a whole, so slow diagonal aim stays smooth.
    private void sendStick(String xControl, String yControl, float x, float y) {
        float magnitude = (float) Math.hypot(x, y);
        float scale = 0f;
        if (magnitude >= deadzone) {
            float scaled = Math.min(1f, (magnitude - deadzone) / (1f - deadzone));
            scale = scaled / magnitude;
        }
        sendAxisIfChanged(xControl, x * scale);
        sendAxisIfChanged(yControl, y * scale);
    }

    // Steam's overlay hotkey is Shift+Tab and the same shortcut opens and closes it.
    private void toggleSteamOverlay() {
        sender.send(UdpSender.json("type", "key", "key", "tab",
                "mods", new org.json.JSONArray().put("shift")));
        echoInput("OVERLAY");
    }

    private void togglePerfStrip() {
        if (perfStrip == null) {
            return;
        }
        int next = perfStrip.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE;
        perfStrip.setVisibility(next);
        perfStripGraph.setVisibility(next);
        if (next == View.VISIBLE) {
            startPerfPolling();
        }
    }

    // ---- live performance -------------------------------------------------

    private volatile boolean perfInFlight;

    private void startPerfPolling() {
        if (!perfScheduled) {
            perfScheduled = true;
            statusHandler.post(perfPoll);
        }
    }

    private final Runnable perfPoll = new Runnable() {
        @Override
        public void run() {
            boolean wanted = gameplayMode
                    ? perfStrip != null && perfStrip.getVisibility() == View.VISIBLE
                    : perfPageVisible;
            if (!wanted) {
                perfScheduled = false;
                return;
            }
            String bridge = bridgeHost();
            if (connected && !bridge.isEmpty() && !perfInFlight) {
                perfInFlight = true;
                new Thread(() -> {
                    try {
                        org.json.JSONArray samples = new JSONObject(new String(bridgeRequest(
                                "http://" + bridge + ":38129/api/performance?seconds=60",
                                "GET", null, 4000),
                                java.nio.charset.StandardCharsets.UTF_8)).getJSONArray("samples");
                        runOnUiThread(() -> applyPerformance(samples));
                    } catch (Exception ignored) {
                        // Keep polling; the connection may just be briefly down.
                    } finally {
                        perfInFlight = false;
                    }
                }).start();
            }
            statusHandler.postDelayed(this, 1000);
        }
    };

    private float[] series(org.json.JSONArray samples, String key) {
        float[] values = new float[samples.length()];
        for (int index = 0; index < values.length; index++) {
            JSONObject sample = samples.optJSONObject(index);
            values[index] = sample == null || sample.isNull(key)
                    ? Float.NaN : (float) sample.optDouble(key);
        }
        return values;
    }

    private String latestValue(float[] values, String unit) {
        for (int index = values.length - 1; index >= 0; index--) {
            if (!Float.isNaN(values[index])) {
                return Math.round(values[index]) + unit;
            }
        }
        return "—";
    }

    private boolean hasData(float[] values) {
        for (float value : values) {
            if (!Float.isNaN(value)) {
                return true;
            }
        }
        return false;
    }

    private void applyPerformance(org.json.JSONArray samples) {
        float[] fps = series(samples, "fps");
        for (MetricCard card : metricCards) {
            float[] values = series(samples, card.key);
            card.value.setText(latestValue(values, card.unit));
            card.graph.setData(values, card.color, card.max);
        }
        if (perfHint != null) {
            perfHint.setVisibility(hasData(fps) ? View.GONE : View.VISIBLE);
        }
        if (perfStrip != null) {
            float[] gpu = series(samples, "gpu");
            String cpuLoad = latestValue(series(samples, "cpu"), "%");
            String cpuTemp = latestValue(series(samples, "cpu_temp"), "°");
            perfStrip.setText((hasData(fps) ? "FPS " + latestValue(fps, "") + "  ·  " : "")
                    + "CPU " + cpuLoad + " " + cpuTemp
                    + "  ·  GPU " + latestValue(gpu, "%") + " "
                    + latestValue(series(samples, "gpu_temp"), "°"));
            boolean showFps = hasData(fps);
            perfStripGraph.setData(showFps ? fps : gpu, showFps ? GOOD : STEAM_BLUE,
                    showFps ? 0f : 100f);
        }
    }

    private View createPerformancePage() {
        LinearLayout page = pageLayout();
        page.addView(sectionLabel("LIVE PERFORMANCE  ·  LAST 60 SECONDS"));
        metricCards.clear();
        addMetricRow(page,
                metricCard("fps", "FPS", " fps", GOOD, 0f),
                metricCard("cpu_temp", "CPU TEMP", "°C", Color.rgb(255, 179, 71), 100f),
                metricCard("gpu_temp", "GPU TEMP", "°C", BAD, 100f));
        addMetricRow(page,
                metricCard("cpu", "CPU LOAD", "%", STEAM_BLUE, 100f),
                metricCard("gpu", "GPU LOAD", "%", Color.rgb(198, 120, 221), 100f),
                metricCard("ram", "MEMORY", "%", Color.rgb(86, 204, 196), 100f));
        perfHint = text("FPS needs a MangoHud log on the PC. Launch the game with "
                + "mangohud (docs/performance.md); temperatures and load work without it.",
                10, MUTED, false);
        perfHint.setPadding(dp(4), dp(6), dp(4), 0);
        page.addView(perfHint);
        return page;
    }

    private View metricCard(String key, String title, String unit, int color, float max) {
        MetricCard card = new MetricCard(key, unit, color, max);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(8), dp(10), dp(8));
        box.setBackground(roundRect(CARD, dp(10)));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(text(title, 9, MUTED, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        card.value = text("—", 18, color, true);
        head.addView(card.value);
        box.addView(head);
        card.graph = new GraphView(this);
        LinearLayout.LayoutParams graphParams = new LinearLayout.LayoutParams(-1, 0, 1.0f);
        graphParams.setMargins(0, dp(4), 0, 0);
        box.addView(card.graph, graphParams);
        metricCards.add(card);
        return box;
    }

    private void addMetricRow(LinearLayout page, View... cards) {
        LinearLayout row = new LinearLayout(this);
        for (View card : cards) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1.0f);
            params.setMargins(dp(3), dp(3), dp(3), dp(3));
            row.addView(card, params);
        }
        page.addView(row, new LinearLayout.LayoutParams(-1, 0, 1.0f));
    }

    // ---- options ------------------------------------------------------------

    private LinearLayout optionRow(String title, String detail) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(8), dp(14), dp(8));
        row.setBackground(roundRect(CARD, dp(10)));
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(text(title, 13, TEXT, false));
        if (!detail.isEmpty()) {
            labels.addView(text(detail, 10, MUTED, false));
        }
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1.0f));
        return row;
    }

    private void addOptionRow(LinearLayout parent, View row) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, 0, 0, dp(5));
        parent.addView(row, params);
    }

    private void addToggle(LinearLayout parent, String title, String detail, String key,
            boolean fallback, Runnable changed) {
        LinearLayout row = optionRow(title, detail);
        android.widget.Switch toggle = new android.widget.Switch(this);
        toggle.setChecked(prefs().getBoolean(key, fallback));
        toggle.setOnCheckedChangeListener((button, on) -> {
            prefs().edit().putBoolean(key, on).apply();
            loadOptions();
            if (changed != null) {
                changed.run();
            }
        });
        row.addView(toggle);
        addOptionRow(parent, row);
    }

    private void addSlider(LinearLayout parent, String title, String key, int fallback,
            int min, int max, String suffix) {
        LinearLayout row = optionRow(title, "");
        TextView value = text("", 12, STEAM_BLUE, true);
        value.setGravity(Gravity.END);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        int current = prefs().getInt(key, fallback);
        bar.setProgress(current - min);
        value.setText(current + suffix);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                value.setText((progress + min) + suffix);
                if (fromUser) {
                    prefs().edit().putInt(key, progress + min).apply();
                    loadOptions();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        row.addView(bar, new LinearLayout.LayoutParams(dp(200), -2));
        row.addView(value, new LinearLayout.LayoutParams(dp(54), -2));
        addOptionRow(parent, row);
    }

    private void addThemePicker(LinearLayout page) {
        String selected = currentTheme.id;
        String group = "";
        LinearLayout row = null;
        for (Theme theme : Theme.ALL) {
            if (!theme.group.equals(group)) {
                group = theme.group;
                TextView label = text(group.equals("COLORS") ? "Colors" : "Game inspired", 11, MUTED, true);
                label.setPadding(dp(4), dp(10), 0, dp(4));
                page.addView(label);
                row = null;
            }
            if (row == null || row.getChildCount() == 4) {
                row = new LinearLayout(this);
                page.addView(row, new LinearLayout.LayoutParams(-1, dp(92)));
            }
            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.VERTICAL);
            chip.setGravity(Gravity.CENTER);
            boolean active = theme.id.equals(selected);
            GradientDrawable border = roundRect(theme.bg, dp(8));
            border.setStroke(dp(active ? 3 : 1), active ? theme.accent : theme.card);
            chip.setBackground(border);
            android.view.View swatch = new View(this);
            swatch.setBackground(theme.sprite == null
                    ? roundRect(theme.accent, dp(10))
                    : new Theme.SpriteDrawable(theme, dp(3), 255, false));
            chip.addView(swatch, new LinearLayout.LayoutParams(dp(32), dp(32)));
            TextView name = text(theme.name, 10, theme.text, true);
            name.setGravity(Gravity.CENTER);
            name.setPadding(0, dp(4), 0, 0);
            chip.addView(name);
            chip.setOnClickListener(view -> {
                prefs().edit().putString("theme", theme.id).apply();
                recreate();
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1.0f);
            params.setMargins(dp(3), dp(3), dp(3), dp(3));
            row.addView(chip, params);
        }
        TextView note = text("Game themes are fan-made colour palettes with original sprites, "
                + "not official artwork.", 10, MUTED, false);
        note.setPadding(dp(4), dp(8), dp(4), dp(4));
        page.addView(note);
    }

    private View createOptionsPage() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(4), dp(4), dp(8), dp(12));
        scroll.addView(page, new LinearLayout.LayoutParams(-1, -2));

        page.addView(sectionLabel("UPDATES"));
        LinearLayout updates = optionRow("Musely " + appVersion(), "");
        updateStatus = text(updateText.isEmpty() ? "Tap check to look for a new version." : updateText,
                11, MUTED, false);
        ((LinearLayout) updates.getChildAt(0)).addView(updateStatus);
        addOptionRow(page, updates);
        LinearLayout buttons = new LinearLayout(this);
        Button check = new Button(this);
        check.setText("CHECK FOR UPDATES");
        stylePrimaryButton(check);
        check.setOnClickListener(view -> checkForUpdates(true));
        buttons.addView(check, new LinearLayout.LayoutParams(0, dp(44), 1.0f));
        installAppButton = new Button(this);
        installAppButton.setText("INSTALL APP UPDATE");
        styleSecondaryButton(installAppButton);
        installAppButton.setOnClickListener(view -> installAppUpdate());
        buttons.addView(installAppButton, new LinearLayout.LayoutParams(0, dp(44), 1.0f));
        updateBridgeButton = new Button(this);
        updateBridgeButton.setText("UPDATE PC BRIDGE");
        styleSecondaryButton(updateBridgeButton);
        updateBridgeButton.setOnClickListener(view -> updateBridge());
        buttons.addView(updateBridgeButton, new LinearLayout.LayoutParams(0, dp(44), 1.0f));
        page.addView(buttons, new LinearLayout.LayoutParams(-1, -2));
        refreshUpdateViews();
        addToggle(page, "Check for updates when the app opens", "", "auto_check", true, null);

        page.addView(sectionLabel("THEME"));
        addThemePicker(page);

        page.addView(sectionLabel("GAMEPLAY SCREEN"));
        addSlider(page, "Mouse pad speed", "pointer_speed", 100, 40, 250, "%");
        addSlider(page, "Scroll pad speed", "scroll_speed", 100, 40, 250, "%");
        addToggle(page, "Performance strip", "FPS, temperatures and a mini graph under the game name",
                "perf_strip", true, null);

        page.addView(sectionLabel("QUICK KEYS ON THE GAMEPLAY SCREEN"));
        addToggle(page, "Keyboard", "", "qk_keys", true, null);
        addToggle(page, "Steam overlay", "Sends Shift+Tab, Steam's default overlay shortcut",
                "qk_overlay", true, null);
        addToggle(page, "Screenshot", "", "qk_shot", true, null);
        addToggle(page, "Game guide", "", "qk_guide", true, null);
        addToggle(page, "Clips", "", "qk_replay", true, null);
        addToggle(page, "Steam FPS overlay", "Sends Ctrl+F10 to show or hide Steam's performance monitor",
                "qk_fps", true, null);
        addToggle(page, "Performance strip button", "", "qk_perf", true, null);

        page.addView(sectionLabel("CONTROLLER"));
        addToggle(page, "Nintendo A/B layout", "Swap A/B and X/Y for Switch-style pads",
                "nintendo_layout", false, this::refreshControllerViews);
        addSlider(page, "Stick dead zone", "deadzone", 4, 0, 30, "%");
        addToggle(page, "Send gyro to the PC", "Turn off to save battery and Wi-Fi traffic",
                "gyro", true, this::refreshGyroKey);

        page.addView(sectionLabel("DISPLAY AND FEEL"));
        addToggle(page, "Haptic feedback", "Tiny buzz when you tap buttons", "haptics", true, null);
        addToggle(page, "Game rumble", "Buzz the phone when the game rumbles", "game_rumble", true,
                null);
        addToggle(page, "Interface sounds", "Soft clicks and page-change tones", "ui_sounds", true,
                null);
        addToggle(page, "Keep the screen on", "", "keep_awake", true, null);

        page.addView(sectionLabel("ABOUT"));
        LinearLayout about = optionRow("Open source on GitHub",
                "Releases, docs and issue tracker");
        Button open = new Button(this);
        open.setText("OPEN");
        styleSecondaryButton(open);
        open.setOnClickListener(view -> showGuidePanel(
                "https://github.com/" + AppUpdater.REPO, "Musely on GitHub"));
        about.addView(open, new LinearLayout.LayoutParams(dp(110), dp(40)));
        addOptionRow(page, about);

        LinearLayout developers = optionRow("Game developers: submit map data",
                "Add your game's official map to the app");
        Button submitMaps = new Button(this);
        submitMaps.setText("SUBMIT");
        styleSecondaryButton(submitMaps);
        submitMaps.setOnClickListener(view -> showGuidePanel(
                "https://github.com/cwhite1337-crypto/musely-map-packs", "Musely map packs"));
        developers.addView(submitMaps, new LinearLayout.LayoutParams(dp(110), dp(40)));
        addOptionRow(page, developers);

        LinearLayout support = optionRow("Support the project",
                "Venmo @pecaroo22, completely optional");
        Button tip = new Button(this);
        tip.setText("VENMO");
        styleSecondaryButton(tip);
        tip.setOnClickListener(view -> startActivity(new Intent(Intent.ACTION_VIEW,
                android.net.Uri.parse("https://venmo.com/u/pecaroo22"))));
        support.addView(tip, new LinearLayout.LayoutParams(dp(110), dp(40)));
        addOptionRow(page, support);
        return scroll;
    }

    // ---- updates ------------------------------------------------------------

    private String updateText = "";

    private void setUpdateStatus(String message) {
        runOnUiThread(() -> {
            updateText = message;
            if (updateStatus != null) {
                updateStatus.setText(message);
            }
        });
    }

    private void refreshUpdateViews() {
        if (installAppButton != null) {
            installAppButton.setVisibility(appRelease != null ? View.VISIBLE : View.GONE);
        }
        if (updateBridgeButton != null) {
            updateBridgeButton.setVisibility(bridgeUpdateAvailable ? View.VISIBLE : View.GONE);
        }
        if (optionsButton != null) {
            boolean pending = appRelease != null || bridgeUpdateAvailable;
            optionsButton.setImageDrawable(icon("settings", pending ? STEAM_GREEN : TEXT));
        }
    }

    private void checkForUpdates(boolean manual) {
        if (manual) {
            setUpdateStatus("Checking GitHub…");
        }
        String bridge = bridgeHost();
        new Thread(() -> {
            AppUpdater.Release release = null;
            String failure = null;
            try {
                release = AppUpdater.latest();
            } catch (Exception error) {
                failure = String.valueOf(error.getMessage());
            }
            JSONObject bridgeInfo = null;
            if (connected && !bridge.isEmpty()) {
                try {
                    bridgeInfo = new JSONObject(new String(bridgeRequest(
                            "http://" + bridge + ":38129/api/update/check", "GET", null, 8000),
                            java.nio.charset.StandardCharsets.UTF_8));
                } catch (Exception ignored) {
                    // An older bridge has no update endpoint.
                }
            }
            final AppUpdater.Release found = release;
            final String error = failure;
            final JSONObject bridgeResult = bridgeInfo;
            runOnUiThread(() -> showUpdateResult(found, error, bridgeResult, manual));
        }).start();
    }

    private void showUpdateResult(AppUpdater.Release release, String failure,
            JSONObject bridgeInfo, boolean manual) {
        appRelease = release != null && AppUpdater.isNewer(release.version, appVersion())
                ? release : null;
        bridgeUpdateAvailable = bridgeInfo != null && bridgeInfo.optBoolean("update_available");
        StringBuilder lines = new StringBuilder();
        if (failure != null) {
            lines.append("Couldn't reach GitHub: ").append(failure);
        } else if (appRelease != null) {
            lines.append("App ").append(appRelease.version).append(" is available");
        } else {
            lines.append("App is up to date");
        }
        if (bridgeInfo == null) {
            lines.append("\nPC bridge: connect to check it");
        } else if (bridgeUpdateAvailable) {
            lines.append("\nPC bridge ").append(bridgeInfo.optString("latest_version"))
                    .append(" is available (running ")
                    .append(bridgeInfo.optString("current_version")).append(")");
        } else {
            lines.append("\nPC bridge ").append(bridgeInfo.optString("current_version"))
                    .append(" is up to date");
        }
        if (manual || appRelease != null || bridgeUpdateAvailable) {
            setUpdateStatus(lines.toString());
        }
        refreshUpdateViews();
    }

    private void installAppUpdate() {
        AppUpdater.Release release = appRelease;
        if (release == null) {
            return;
        }
        setUpdateStatus("Downloading " + release.version + "…");
        new Thread(() -> {
            try {
                java.io.File apk = AppUpdater.download(release, new java.io.File(getCacheDir(), "updates"));
                runOnUiThread(() -> installApk(apk));
            } catch (Exception error) {
                setUpdateStatus("Update failed: " + error.getMessage());
            }
        }).start();
    }

    private void installApk(java.io.File apk) {
        if (!getPackageManager().canRequestPackageInstalls()) {
            setUpdateStatus("Allow Musely to install apps, then tap Install again");
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    android.net.Uri.parse("package:" + getPackageName())));
            return;
        }
        try {
            UpdateRelaunchReceiver.armRelaunch(this);
            android.content.pm.PackageInstaller installer = getPackageManager().getPackageInstaller();
            int id = installer.createSession(new android.content.pm.PackageInstaller.SessionParams(
                    android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL));
            try (android.content.pm.PackageInstaller.Session session = installer.openSession(id)) {
                try (OutputStream output = session.openWrite("musely.apk", 0, apk.length());
                        java.io.InputStream input = new java.io.FileInputStream(apk)) {
                    byte[] buffer = new byte[65536];
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        output.write(buffer, 0, count);
                    }
                    session.fsync(output);
                }
                int flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT
                        | (android.os.Build.VERSION.SDK_INT >= 31
                                ? android.app.PendingIntent.FLAG_MUTABLE : 0);
                session.commit(android.app.PendingIntent.getBroadcast(this, id,
                        new Intent(INSTALL_ACTION).setPackage(getPackageName()), flags)
                        .getIntentSender());
            }
            setUpdateStatus("Waiting for Android to confirm the install…");
        } catch (java.io.IOException error) {
            setUpdateStatus("Install failed: " + error.getMessage());
        }
    }

    private void updateBridge() {
        String bridge = bridgeHost();
        setUpdateStatus("Asking the PC to update…");
        new Thread(() -> {
            try {
                JSONObject reply = new JSONObject(new String(bridgeRequest(
                        "http://" + bridge + ":38129/api/update/apply", "POST",
                        "{}".getBytes(java.nio.charset.StandardCharsets.UTF_8), 120000),
                        java.nio.charset.StandardCharsets.UTF_8));
                setUpdateStatus(reply.optString("message", "Bridge is updating") + " "
                        + "(reconnects on its own in about 15 seconds)");
                bridgeUpdateAvailable = false;
                runOnUiThread(this::refreshUpdateViews);
            } catch (Exception error) {
                setUpdateStatus("Bridge update failed: " + error.getMessage()
                        + ". Check ~/.local/state/musely/bridge.log on the PC.");
            }
        }).start();
    }

    private LinearLayout pageLayout() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, dp(6), 0, dp(6));
        page.setLayoutParams(new ViewFlipper.LayoutParams(-1, -1));
        return page;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void applyTheme(Theme theme) {
        STEAM_BLUE = theme.accent;
        BG = theme.bg;
        BG_DEEP = theme.bgDeep;
        TEXT = theme.text;
        MUTED = theme.muted();
        CARD = theme.card;
        CARD_PRESSED = theme.cardPressed();
        ACTIVE_TAB = theme.activeTab();
        currentTheme = theme;
    }

    private android.graphics.drawable.Drawable backdrop(int color) {
        if (currentTheme == null || currentTheme.sprite == null) {
            return new android.graphics.drawable.ColorDrawable(color);
        }
        return new LayerDrawable(new android.graphics.drawable.Drawable[] {
                new android.graphics.drawable.ColorDrawable(color),
                new Theme.SpriteDrawable(currentTheme, dp(5), 26, true)});
    }

    private String themeIconsFor;
    private java.util.Map<String, String[]> themeIcons = new java.util.HashMap<>();

    private android.graphics.drawable.Drawable themedIcon(String name) {
        if (currentTheme == null || currentTheme.sprite == null) {
            return null;
        }
        if (!currentTheme.id.equals(themeIconsFor)) {
            themeIcons = Theme.loadIcons(this, currentTheme);
            themeIconsFor = currentTheme.id;
        }
        String key;
        switch (name) {
            case "gamepad-2": key = "gamepad"; break;
            case "notebook-pen": key = "notebook"; break;
            case "book-open": key = "book"; break;
            default: key = name;
        }
        String[] rows = themeIcons.get(key);
        return rows == null ? null : new Theme.IconDrawable(currentTheme, rows);
    }

    private android.graphics.drawable.Drawable icon(String name, int color) {
        android.graphics.drawable.Drawable themed = themedIcon(name);
        if (themed != null) {
            themed.setAlpha(color == MUTED ? 110 : 255);
            return themed;
        }
        int id = getResources().getIdentifier(
                "ic_" + name.replace('-', '_'), "drawable", getPackageName());
        android.graphics.drawable.Drawable drawable = id == 0
                ? new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
                : getDrawable(id).mutate();
        drawable.setTint(color);
        return drawable;
    }

    private android.widget.ImageView iconView(String name, int color, int padding) {
        android.widget.ImageView view = new android.widget.ImageView(this);
        view.setImageDrawable(icon(name, color));
        view.setPadding(padding, padding, padding, padding);
        view.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        return view;
    }

    private TextView text(String value, float size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        setTextSize(view, size);
        view.setTypeface(Typeface.create(
                bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return view;
    }

    private StateListDrawable pressable(int normal, int pressed, int radius) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_pressed}, roundRect(pressed, radius));
        states.addState(new int[] {}, roundRect(normal, radius));
        return states;
    }

    private LinearLayout tileRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        return row;
    }

    private void addTile(LinearLayout row, View tile) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1.0f);
        params.setMargins(dp(5), dp(5), dp(5), dp(5));
        row.addView(tile, params);
    }

    private View tile(String icon, String title, String subtitle, int accent, Runnable action) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(10), dp(8), dp(10), dp(8));
        tile.setBackground(pressable(CARD, CARD_PRESSED, dp(8)));
        tile.setClickable(true);
        tile.setOnClickListener(view -> {
            action.run();
        });
        android.widget.ImageView badge = iconView(icon, accent, dp(12));
        badge.setBackground(roundRect(Color.argb(60, Color.red(accent),
                Color.green(accent), Color.blue(accent)), dp(14)));
        tile.addView(badge, new LinearLayout.LayoutParams(dp(46), dp(46)));
        TextView heading = text(title, 13, TEXT, true);
        heading.setGravity(Gravity.CENTER);
        heading.setPadding(0, dp(5), 0, 0);
        tile.addView(heading);
        TextView caption = text(subtitle, 10, MUTED, false);
        caption.setGravity(Gravity.CENTER);
        tile.addView(caption);
        return tile;
    }

    private Button sectionButton(String iconName, String label, int section) {
        Button button = new Button(this);
        button.setText(label);
        android.graphics.drawable.Drawable railIcon = icon(iconName, MUTED);
        int railSize = currentTheme != null && currentTheme.sprite != null ? dp(30) : dp(18);
        railIcon.setBounds(0, 0, railSize, railSize);
        button.setCompoundDrawablesRelative(railIcon, null, null, null);
        button.setCompoundDrawablePadding(dp(10));
        setTextSize(button, 11);
        button.setAllCaps(false);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        button.setPadding(dp(12), 0, dp(8), 0);
        sectionTabs[section] = button;
        sectionLast[section] = SECTIONS[section][0];
        button.setOnClickListener(view -> selectPage(sectionLast[section]));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, 0, 1.0f);
        params.setMargins(0, dp(3), 0, dp(3));
        button.setLayoutParams(params);
        return button;
    }

    private int sectionOf(int page) {
        for (int section = 0; section < SECTIONS.length; section++) {
            for (int candidate : SECTIONS[section]) {
                if (candidate == page) {
                    return section;
                }
            }
        }
        return -1;
    }

    private void selectPage(int page) {
        pageChanged = pageChanged || page != currentPage;
        currentPage = page;
        companionStatus.setText("");
        pagesFlipper.setDisplayedChild(page);
        int section = sectionOf(page);
        if (section >= 0) {
            sectionLast[section] = page;
        }
        updatePageSelection(page);
        perfPageVisible = page == 6;
        if (perfPageVisible) {
            startPerfPolling();
        }
        achPageVisible = page == 8;
        if (achPageVisible) {
            loadAchievements();
            startAchPolling();
        }
        if (page == 7) {
            refreshGallery();
        } else if (page == 1) {
            loadGames();
        } else if (page == 2 || page == PAGE_MESSAGES) {
            loadFriends();
        } else if (page == 0) {
            loadOverview();
        } else if (page == PAGE_POWER) {
            loadPowerInfo();
        }
    }

    private void updatePageSelection(int selectedPage) {
        int selectedSection = sectionOf(selectedPage);
        for (int index = 0; index < sectionTabs.length; index++) {
            Button tab = sectionTabs[index];
            if (tab == null) {
                continue;
            }
            boolean selected = index == selectedSection;
            tab.setTextColor(selected ? Color.WHITE : MUTED);
            if (tab.getCompoundDrawablesRelative()[0] != null) {
                tab.getCompoundDrawablesRelative()[0].setTint(selected ? Color.WHITE : MUTED);
            }
            if (selected) {
                GradientDrawable fill = new GradientDrawable(
                        GradientDrawable.Orientation.LEFT_RIGHT,
                        new int[] {ACTIVE_TAB, CARD});
                fill.setCornerRadius(dp(6));
                GradientDrawable bar = roundRect(STEAM_BLUE, dp(2));
                LayerDrawable layers = new LayerDrawable(new GradientDrawable[] {fill, bar});
                layers.setLayerInset(1, 0, dp(8), 0, dp(8));
                layers.setLayerGravity(1, Gravity.START);
                layers.setLayerWidth(1, dp(4));
                tab.setBackground(layers);
            } else {
                tab.setBackground(pressable(Color.TRANSPARENT, CARD_PRESSED, dp(6)));
            }
        }
        buildSubTabs(selectedSection, selectedPage);
    }

    private void buildSubTabs(int section, int selectedPage) {
        subTabs.removeAllViews();
        if (section < 0 || SECTIONS[section].length < 2) {
            subTabs.setVisibility(View.GONE);
            return;
        }
        subTabs.setVisibility(View.VISIBLE);
        for (int page : SECTIONS[section]) {
            boolean selected = page == selectedPage;
            Button tab = new Button(this);
            tab.setText(PAGE_NAMES[page].toUpperCase());
            tab.setAllCaps(false);
            setTextSize(tab, 11);
            tab.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tab.setTextColor(selected ? Color.WHITE : MUTED);
            tab.setPadding(dp(16), 0, dp(16), 0);
            tab.setBackground(selected
                    ? roundRect(ACTIVE_TAB, dp(6)) : pressable(Color.TRANSPARENT, CARD_PRESSED, dp(6)));
            tab.setOnClickListener(view -> selectPage(page));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(26));
            params.setMargins(0, dp(2), dp(6), dp(2));
            subTabs.addView(tab, params);
        }
    }

    private void showGyroStatus() {
        Dialog dialog = new PadDialog();
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout shell = dialogShell("GYRO STATUS");
        TextView details = new TextView(this);
        details.setText(gyroscope == null
                ? "This phone does not report a gyroscope sensor."
                : "Gyroscope forwarding is active while connected.\n\n"
                        + "The latest sensor sample is sent to the bridge automatically.");
        details.setTextColor(TEXT);
        setTextSize(details, 16);
        details.setPadding(0, 8, 0, 16);
        shell.addView(details, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        Button close = new Button(this);
        close.setText("CLOSE");
        styleSecondaryButton(close);
        close.setOnClickListener(view -> dialog.dismiss());
        shell.addView(close, new LinearLayout.LayoutParams(-1, 90));
        dialog.setContentView(shell);
        showFullscreenDialog(dialog);
    }

    private void showButtonMapping() {
        Dialog dialog = new PadDialog();
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout shell = dialogShell("BUTTON MAPPING");
        TextView details = new TextView(this);
        details.setText("A / B / X / Y\nLB / RB / LT / RT\nSTART / SELECT / HOME\nD-pad and both sticks\n\n"
                + "Works with any Android-compatible controller: Xbox, PlayStation, "
                + "Switch, GameSir, Backbone and generic pads. Use A/B LAYOUT to swap "
                + "A/B and X/Y for Nintendo-style pads. "
                + "Phone gyro data is forwarded while connected.");
        details.setTextColor(TEXT);
        setTextSize(details, 16);
        details.setPadding(0, 8, 0, 16);
        shell.addView(details, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        Button close = new Button(this);
        close.setText("CLOSE");
        styleSecondaryButton(close);
        close.setOnClickListener(view -> dialog.dismiss());
        shell.addView(close, new LinearLayout.LayoutParams(-1, 90));
        dialog.setContentView(shell);
        showFullscreenDialog(dialog);
    }

    private void loadCurrentGameGuides() {
        String bridgeHost = bridgeHost();
        if (bridgeHost.isEmpty()) {
            showGuidePanel("https://steamcommunity.com", "Steam Community");
            return;
        }
        companionStatus.setText("Finding the current Steam game...");
        new Thread(() -> {
            try {
                JSONObject session = new JSONObject(new String(bridgeRequest(
                        "http://" + bridgeHost + ":38129/api/session", "GET", null, 2500),
                        java.nio.charset.StandardCharsets.UTF_8));
                String name = session.optString("name", "Steam Community");
                String guideUrl = session.optString(
                        "guide_url", "https://steamcommunity.com");
                runOnUiThread(() -> showGuidePanel(guideUrl, "Guides  /  " + name));
            } catch (Exception error) {
                runOnUiThread(() -> {
                    companionStatus.setText("Host game unavailable: " + error.getMessage());
                    showGuidePanel("https://steamcommunity.com", "Steam Community");
                });
            }
        }).start();
    }

    private void showGuidePanel(String guideUrl, String gameName) {
        Dialog dialog = new PadDialog();
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout shell = dialogShell(gameName.toUpperCase());

        WebView browser = new WebView(this);
        WebSettings settings = browser.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        browser.setWebViewClient(new android.webkit.WebViewClient());
        browser.setBackgroundColor(Color.rgb(23, 29, 37));
        browser.loadUrl(guideUrl);
        shell.addView(browser, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        Button close = new Button(this);
        close.setText("CLOSE");
        styleSecondaryButton(close);
        close.setOnClickListener(view -> dialog.dismiss());
        shell.addView(close, new LinearLayout.LayoutParams(-1, 90));

        dialog.setContentView(shell);
        dialog.setOnDismissListener(ignored -> browser.destroy());
        showFullscreenDialog(dialog);
    }

    private void showReplayPanel() {
        Dialog dialog = new PadDialog();
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout shell = dialogShell("CLIPS  /  MUSELY");

        TextView state = new TextView(this);
        state.setText("Loading the last 30 seconds from Steam's recording...");
        state.setTextColor(STEAM_BLUE);
        setTextSize(state, 13);
        state.setPadding(16, 12, 16, 12);
        shell.addView(state);

        String bridgeHost = bridgeHost();
        Runnable[] reloadClips = new Runnable[1];
        LinearLayout content = new LinearLayout(this);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        VideoView video = new VideoView(this);
        left.addView(video, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        SeekBar scrubber = new SeekBar(this);
        scrubber.setMax(1);
        left.addView(scrubber, new LinearLayout.LayoutParams(-1, 64));
        Button toggle = new Button(this);
        toggle.setText("PLAY");
        styleSecondaryButton(toggle);
        content.addView(left, new LinearLayout.LayoutParams(0, -1, 1.0f));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(dp(12), 0, 0, 0);
        right.addView(sectionLabel("CLIPS"));
        android.widget.ScrollView clipScroll = new android.widget.ScrollView(this);
        LinearLayout clipList = new LinearLayout(this);
        clipList.setOrientation(LinearLayout.VERTICAL);
        clipScroll.addView(clipList, new android.view.ViewGroup.LayoutParams(-1, -2));
        right.addView(clipScroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        content.addView(right, new LinearLayout.LayoutParams(dp(260), -1));
        shell.addView(content, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        java.util.function.Consumer<java.io.File> playFile = file -> {
            video.setVideoPath(file.getPath());
            video.setOnPreparedListener(player -> {
                scrubber.setMax(Math.max(1, player.getDuration()));
                state.setText(displayName(file));
                player.start();
                toggle.setText("PAUSE");
            });
        };
        java.util.function.Consumer<String> openClip = clipId -> {
            java.io.File saved = savedSteamClip(clipId);
            if (saved != null) {
                playFile.accept(saved);
                return;
            }
            state.setText("Preparing the clip on your PC. Long clips can take a minute...");
            new Thread(() -> {
                java.io.File file = null;
                try {
                    file = downloadSteamClip(bridgeHost, clipId);
                } catch (Exception ignored) {
                    // The status line explains the failure.
                }
                java.io.File done = file;
                runOnUiThread(() -> {
                    if (done == null) {
                        state.setText("Couldn't fetch that clip from the PC.");
                        return;
                    }
                    refreshGallery();
                    playFile.accept(done);
                    reloadClips[0].run();
                });
            }).start();
        };
        reloadClips[0] = () -> new Thread(() -> {
            java.util.List<String[]> clips = new java.util.ArrayList<>();
            try {
                org.json.JSONArray array = new org.json.JSONObject(new String(bridgeRequest(
                        "http://" + bridgeHost + ":38129/api/clips", "GET", null, 6000)))
                        .optJSONArray("clips");
                for (int i = 0; array != null && i < array.length(); i++) {
                    org.json.JSONObject item = array.getJSONObject(i);
                    clips.add(new String[] {item.getString("id"), item.optString("stamp"),
                            String.valueOf(Math.round(item.optDouble("seconds")))});
                }
            } catch (Exception ignored) {
                // An empty list is shown below.
            }
            java.util.Set<String> linked = new java.util.HashSet<>();
            for (String[] clip : clips) {
                linked.add(prefs().getString("steamclip:" + clip[0], ""));
            }
            java.io.File[] local = mediaDir().listFiles((dir, name) ->
                    name.toLowerCase(java.util.Locale.US).endsWith(".mp4") && !linked.contains(name));
            if (local != null) {
                java.util.Arrays.sort(local, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
            }
            runOnUiThread(() -> {
                knownClipIds.clear();
                clipList.removeAllViews();
                if (local != null) {
                    for (java.io.File file : local) {
                        TextView row = text(displayName(file), 12, TEXT, false);
                        row.setPadding(dp(10), dp(10), dp(10), dp(10));
                        row.setMaxLines(2);
                        row.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                        row.setBackground(pressable(CARD, CARD_PRESSED, dp(8)));
                        row.setOnClickListener(view -> playFile.accept(file));
                        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
                        params.setMargins(0, 0, 0, dp(6));
                        clipList.addView(row, params);
                    }
                }
                if (clips.isEmpty() && (local == null || local.length == 0)) {
                    TextView empty = text("No clips yet. Tap TAKE CLIP during a game.",
                            12, MUTED, false);
                    empty.setPadding(dp(4), dp(8), dp(4), 0);
                    clipList.addView(empty);
                    return;
                }
                for (String[] clip : clips) {
                    knownClipIds.add(clip[0]);
                    clipList.addView(steamClipRow(bridgeHost, clip, openClip));
                }
            });
        }).start();
        if (!bridgeHost.isEmpty()) {
            reloadClips[0].run();
            state.setText("TAKE CLIP saves the last 30 seconds of Steam's recording. Clips you saved in Steam show on the right.");
        } else {
            state.setText("Connect to a bridge to see your Steam clips.");
        }
        video.setOnCompletionListener(player -> toggle.setText("PLAY"));
        video.setOnErrorListener((player, what, extra) -> {
            state.setText("Replay not available. Turn on Background Recording in Steam > "
                    + "Settings > Game Recording, then play for a few seconds.");
            return true;
        });
        toggle.setOnClickListener(view -> {
            if (video.isPlaying()) {
                video.pause();
                toggle.setText("PLAY");
            } else {
                video.start();
                toggle.setText("PAUSE");
            }
        });
        scrubber.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) {
                    video.seekTo(progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
            }
        });
        Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (!dialog.isShowing()) {
                    return;
                }
                if (video.isPlaying()) {
                    scrubber.setProgress(video.getCurrentPosition());
                }
                scrubber.postDelayed(this, 300);
            }
        };
        scrubber.postDelayed(tick, 300);

        LinearLayout actions = new LinearLayout(this);
        Button take = new Button(this);
        take.setText("TAKE CLIP");
        stylePrimaryButton(take);
        take.setEnabled(!bridgeHost.isEmpty());
        take.setOnClickListener(view -> {
            take.setEnabled(false);
            take.setText("SAVING CLIP...");
            state.setText("Saving the last 30 seconds from Steam's recording...");
            new Thread(() -> {
                java.io.File clip = null;
                try {
                    clip = downloadReplay(bridgeHost);
                } catch (Exception ignored) {
                    // The status line explains the failure.
                }
                java.io.File saved = clip;
                runOnUiThread(() -> {
                    take.setEnabled(true);
                    take.setText("TAKE CLIP");
                    if (saved == null) {
                        state.setText("Couldn't save a clip. Is Background Recording on in Steam?");
                        return;
                    }
                    reloadClips[0].run();
                    refreshGallery();
                    playFile.accept(saved);
                });
            }).start();
        });
        actions.addView(toggle, new LinearLayout.LayoutParams(0, dp(52), 1.0f));
        actions.addView(take, new LinearLayout.LayoutParams(0, dp(52), 2.0f));
        Button close = new Button(this);
        close.setText("CLOSE");
        styleSecondaryButton(close);
        close.setOnClickListener(view -> dialog.dismiss());
        actions.addView(close, new LinearLayout.LayoutParams(0, dp(52), 1.0f));
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(-1, -2);
        actionParams.bottomMargin = dp(24);
        actions.setLayoutParams(actionParams);
        shell.addView(actions);

        dialog.setContentView(shell);
        dialog.setOnDismissListener(ignored -> video.stopPlayback());
        showFullscreenDialog(dialog);
    }

    private String bridgeHost() {
        return host == null ? "" : host.getText().toString().trim();
    }

    private String bridgeToken() {
        return getPreferences(MODE_PRIVATE).getString("bridge_token", "");
    }

    private HttpURLConnection openBridge(String url, String method, int readTimeoutMs)
            throws java.io.IOException {
        HttpURLConnection connection = BridgeTls.open(url,
                getPreferences(MODE_PRIVATE).getString("bridge_pin", ""));
        connection.setRequestMethod(method);
        connection.setConnectTimeout(3000);
        connection.setReadTimeout(readTimeoutMs);
        String token = bridgeToken();
        if (!token.isEmpty()) {
            connection.setRequestProperty("Authorization", "Bearer " + token);
        }
        return connection;
    }

    private byte[] bridgeRequest(String url, String method, byte[] body, int readTimeoutMs)
            throws java.io.IOException {
        HttpURLConnection connection = openBridge(url, method, readTimeoutMs);
        try {
            if (body != null) {
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(body.length);
                connection.setRequestProperty("Content-Type", "application/json");
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(body);
                }
            }
            int status = connection.getResponseCode();
            if (status == 401) {
                throw new java.io.IOException("Pair with this bridge again");
            }
            if (status >= 300) {
                throw new java.io.IOException("Bridge returned HTTP " + status);
            }
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            try (java.io.InputStream input = connection.getInputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    bytes.write(buffer, 0, count);
                }
            }
            return bytes.toByteArray();
        } finally {
            connection.disconnect();
        }
    }

    private byte[] captureHostScreenshot(String bridgeHost) throws java.io.IOException {
        String base = "http://" + bridgeHost + ":38129/api/screenshot";
        bridgeRequest(base, "POST", new byte[0], 15000);
        return bridgeRequest(base + "/latest", "GET", null, 10000);
    }

    private void showMapPanel() {
        String bridge = bridgeHost();
        if (bridge.isEmpty()) {
            toast("Connect to a bridge first.");
            return;
        }
        Dialog dialog = new PadDialog();
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(BG_DEEP);
        MapView map = new MapView(this);
        map.setColors(BG_DEEP, Color.argb(40, 255, 255, 255), Color.argb(200, 86, 204, 196),
                Color.rgb(255, 214, 102));
        map.setRotation90(prefs().getInt("map_rotation", 0));
        shell.addView(map, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        TextView status = text("Connecting...", 11, MUTED, false);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(4), 0, dp(2));
        shell.addView(status);

        LinearLayout bar = new LinearLayout(this);
        String[][] buttons = {{"+", "zoomin"}, {"-", "zoomout"}, {"CENTER", "center"},
                {"ROTATE", "rotate"}, {"CAPTURE", "capture"}, {"CLEAR", "clear"}, {"CLOSE", "close"}};
        final boolean[] open = {true};
        final boolean[] captureRequested = {false};
        final int[] generation = {-1};
        final int[] next = {0};
        final int[] layoutNext = {0};
        final boolean[] clearRequested = {false};
        for (String[] spec : buttons) {
            Button button = new Button(this);
            button.setText(spec[0]);
            styleSecondaryButton(button);
            button.setOnClickListener(view -> {
                switch (spec[1]) {
                    case "zoomin": map.zoom(1.4f); break;
                    case "zoomout": map.zoom(1f / 1.4f); break;
                    case "center": map.recenter(); break;
                    case "rotate":
                        map.rotate();
                        prefs().edit().putInt("map_rotation", map.getRotation90()).apply();
                        break;
                    case "capture": captureRequested[0] = true; break;
                    case "clear": clearRequested[0] = true; break;
                    default: dialog.dismiss(); break;
                }
            });
            bar.addView(button, new LinearLayout.LayoutParams(0, dp(34), 1.0f));
        }
        shell.addView(bar);
        dialog.setContentView(shell);
        dialog.setOnDismissListener(view -> open[0] = false);
        showFullscreenDialog(dialog);

        final String appId = currentAppId;
        new Thread(() -> {
            String base = "http://" + bridge + ":38129/api/map/";
            String shotKey = "";
            boolean hasShot = false;
            String note = "";
            long noteUntil = 0;
            long lastShotCheck = 0;
            while (open[0]) {
                try {
                    if (clearRequested[0]) {
                        clearRequested[0] = false;
                        bridgeRequest(base + "clear", "POST",
                                new JSONObject().put("app_id", appId).toString().getBytes(), 4000);
                    }
                    JSONObject reply = new JSONObject(new String(bridgeRequest(base + "state?app_id="
                            + Uri.encode(appId) + "&since=" + next[0] + "&generation="
                            + Math.max(0, generation[0]) + "&layout_since=" + layoutNext[0], "GET", null, 5000)));
                    boolean reset = reply.optBoolean("reset") || generation[0] < 0;
                    org.json.JSONArray flat = reply.optJSONArray("cells");
                    int[] values = new int[flat == null ? 0 : flat.length()];
                    for (int index = 0; index < values.length; index++) {
                        values[index] = flat.getInt(index);
                    }
                    org.json.JSONArray layoutFlat = reply.optJSONArray("layout");
                    int[] layoutValues = new int[layoutFlat == null ? 0 : layoutFlat.length()];
                    for (int index = 0; index < layoutValues.length; index++) {
                        layoutValues[index] = layoutFlat.getInt(index);
                    }
                    float layoutCell = (float) reply.optDouble("layout_cm", 200);
                    layoutNext[0] = reply.optInt("layout_next");
                    generation[0] = reply.optInt("generation");
                    next[0] = reply.optInt("next");
                    String state = reply.optString("status");
                    boolean tracking = reply.has("x");
                    double x = reply.optDouble("x"), y = reply.optDouble("y");
                    boolean capture = captureRequested[0];
                    captureRequested[0] = false;
                    if (capture) {
                        try {
                            JSONObject result = new JSONObject(new String(bridgeRequest(base + "capture",
                                    "POST", new JSONObject().put("app_id", appId).toString().getBytes(), 25000)));
                            boolean aligned = result.optBoolean("calibrated");
                            note = aligned ? "Map saved and aligned"
                                    : "Map saved - walk a bit, then capture again to align it";
                        } catch (java.io.IOException failure) {
                            String why = String.valueOf(failure.getMessage());
                            note = why.endsWith("422") ? "Open the in-game map first, then tap CAPTURE"
                                    : why.endsWith("409") ? "Wait until the map says live, then capture"
                                    : "Capture failed: " + why;
                        }
                        noteUntil = System.currentTimeMillis() + 6000;
                    }
                    Bitmap newShot = null;
                    double[] newTransform = null;
                    boolean shotChanged = false;
                    if (tracking && (capture || System.currentTimeMillis() - lastShotCheck > 4000)) {
                        lastShotCheck = System.currentTimeMillis();
                        JSONObject listing = new JSONObject(new String(
                                bridgeRequest(base + "shots?app_id=" + Uri.encode(appId), "GET", null, 5000)));
                        org.json.JSONArray groups = listing.optJSONArray("shots");
                        JSONObject best = null;
                        double[] bestTransform = null;
                        for (int index = 0; groups != null && index < groups.length(); index++) {
                            JSONObject group = groups.getJSONObject(index);
                            JSONObject t = group.optJSONObject("transform");
                            org.json.JSONArray size = group.optJSONArray("size");
                            if (t == null || size == null) {
                                continue;
                            }
                            double[] transform = {t.getDouble("ar"), t.getDouble("ai"),
                                    t.getDouble("br"), t.getDouble("bi")};
                            double[] pixel = MapView.toPixels(transform, x, y);
                            boolean inside = pixel[0] >= 0 && pixel[1] >= 0
                                    && pixel[0] <= size.getInt(0) && pixel[1] <= size.getInt(1);
                            if (inside && (best == null || group.optLong("updated") > best.optLong("updated"))) {
                                best = group;
                                bestTransform = transform;
                            }
                        }
                        if (best == null) {
                            shotChanged = hasShot;
                            hasShot = false;
                            shotKey = "";
                        } else {
                            String key = best.optString("id") + ":" + best.optLong("updated");
                            if (!key.equals(shotKey)) {
                                byte[] png = bridgeRequest(base + "shot?app_id=" + Uri.encode(appId)
                                        + "&id=" + Uri.encode(best.optString("id")), "GET", null, 10000);
                                newShot = BitmapFactory.decodeByteArray(png, 0, png.length);
                                newTransform = bestTransform;
                                shotKey = key;
                                shotChanged = true;
                            }
                            hasShot = true;
                        }
                    }
                    final boolean applyShot = shotChanged;
                    final Bitmap shotBitmap = newShot;
                    final double[] shotTransform = newTransform;
                    final boolean shotPresent = hasShot;
                    final String shownNote = System.currentTimeMillis() < noteUntil ? note : "";
                    double heading = reply.optDouble("heading");
                    float cell = (float) reply.optDouble("cell_cm", 100);
                    String detail = reply.optString("detail");
                    String game = reply.optString("game");
                    int total = reply.optInt("total");
                    runOnUiThread(() -> {
                        if (reset) {
                            map.reset();
                        }
                        map.setCellSize(cell);
                        map.setLayoutCellSize(layoutCell);
                        map.addLayout(layoutValues, layoutValues.length);
                        map.addCells(values, values.length);
                        map.setPlayer(tracking, x, y, heading);
                        if (applyShot) {
                            map.setShot(shotBitmap, shotTransform);
                        }
                        boolean ok = "tracking".equals(state);
                        map.setMessage(!ok ? detail : !shownNote.isEmpty() ? shownNote
                                : shotPresent ? "" : "No map picture here. Open the game's map, then tap CAPTURE");
                        status.setText(game + "  ·  " + (ok ? "live" : state.replace('_', ' '))
                                + "  ·  " + total + " cells explored");
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> status.setText("Map: " + error.getMessage()));
                }
                try {
                    Thread.sleep(250);
                } catch (InterruptedException ignored) {
                    return;
                }
            }
        }).start();
    }

    private void showScreenshotPanel() {
        Dialog dialog = new PadDialog();
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout shell = dialogShell("SCREENSHOT  /  MUSely");
        TextView state = new TextView(this);
        state.setText("Capturing the current game screen...");
        state.setTextColor(STEAM_BLUE);
        setTextSize(state, 13);
        state.setPadding(16, 12, 16, 12);
        shell.addView(state);

        android.widget.ImageView image = new android.widget.ImageView(this);
        image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        image.setBackgroundColor(Color.BLACK);
        shell.addView(image, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        final byte[][] capturedBytes = new byte[1][];
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button save = new Button(this);
        save.setText("SAVE");
        styleSecondaryButton(save);
        save.setOnClickListener(view -> {
            if (capturedBytes[0] != null) {
                latestSavedCapture = saveBytesToPhone(capturedBytes[0], "screenshot");
                state.setText(latestSavedCapture == null
                        ? "Unable to save screenshot"
                        : "Saved screenshot to Musely Pictures");
            } else {
                state.setText("Capture a screenshot before saving it.");
            }
        });
        actions.addView(save, new LinearLayout.LayoutParams(0, 90, 1.0f));
        Button delete = new Button(this);
        delete.setText("DELETE");
        styleSecondaryButton(delete);
        delete.setOnClickListener(view -> {
            boolean hadCapture = latestSavedCapture != null;
            deleteSavedCapture();
            image.setImageDrawable(null);
            state.setText(hadCapture ? "Screenshot deleted" : "No saved screenshot to delete");
        });
        actions.addView(delete, new LinearLayout.LayoutParams(0, 90, 1.0f));
        Button close = new Button(this);
        close.setText("CLOSE");
        styleSecondaryButton(close);
        close.setOnClickListener(view -> dialog.dismiss());
        actions.addView(close, new LinearLayout.LayoutParams(0, 90, 1.0f));
        shell.addView(actions);
        dialog.setContentView(shell);
        showFullscreenDialog(dialog);

        String bridgeHost = bridgeHost();
        if (bridgeHost.isEmpty()) {
            state.setText("Connect to a bridge before requesting a screenshot.");
            return;
        }
        new Thread(() -> {
            try {
                capturedBytes[0] = captureHostScreenshot(bridgeHost);
                Bitmap bitmap = BitmapFactory.decodeByteArray(
                        capturedBytes[0], 0, capturedBytes[0].length);
                runOnUiThread(() -> {
                    if (bitmap == null) {
                        state.setText("The host returned an invalid screenshot.");
                    } else {
                        image.setImageBitmap(bitmap);
                        state.setText("Screenshot captured from the active game");
                    }
                });
            } catch (Exception error) {
                runOnUiThread(() -> state.setText("Screenshot failed: " + error.getMessage()));
            }
        }).start();
    }

    private java.io.File saveBytesToPhone(byte[] bytes, String prefix) {
        return saveBytesToPhone(bytes, prefix, ".png");
    }

    private java.io.File saveBytesToPhone(byte[] bytes, String prefix, String extension) {
        try {
            java.io.File output = newMediaFile(".mp4".equals(extension));
            if (output == null) {
                return null;
            }
            try (java.io.FileOutputStream stream = new java.io.FileOutputStream(output)) {
                stream.write(bytes);
            }
            return output;
        } catch (Exception ignored) {
            return null;
        }
    }

    private void openReplay() {
        if (prefs().getBoolean("replay_intro_seen", false)) {
            showReplayPanel();
            return;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Set up Instant Replay")
                .setMessage("Instant Replay rewinds footage that Steam's own Game Recording "
                        + "already captured on your PC.\n\n"
                        + "1. On the PC, open Steam > Settings > Game Recording and turn on "
                        + "Background Recording.\n"
                        + "2. While you play, tap TAKE CLIP here. It saves the last 30 seconds to "
                        + "this phone without touching your PC.\n"
                        + "3. Clips you save in Steam with Ctrl+F11 also show up in the list. "
                        + "Rename or share any clip from the Gallery.")
                .setPositiveButton("GOT IT", (dialog, which) -> {
                    prefs().edit().putBoolean("replay_intro_seen", true).apply();
                    showReplayPanel();
                })
                .setNegativeButton("CANCEL", null)
                .show();
    }

    private void loadReplayStatus(String bridgeHost, TextView state) {
        new Thread(() -> {
            try {
                org.json.JSONObject status = new org.json.JSONObject(new String(bridgeRequest(
                        "http://" + bridgeHost + ":38129/api/replay/status", "GET", null, 4000)));
                String value = status.optString("state");
                String message = "recording".equals(value)
                        ? "Steam is recording  •  " + status.optInt("seconds") + " seconds ready"
                        : "no_ffmpeg".equals(value)
                        ? "Install ffmpeg on the PC to build replays"
                        : "No recording yet. Turn on Background Recording in Steam > Settings > "
                                + "Game Recording and start a game.";
                runOnUiThread(() -> state.setText(message));
            } catch (Exception ignored) {
                // The video loader reports connection problems itself.
            }
        }).start();
    }

    private final java.util.Set<String> knownClipIds = new java.util.HashSet<>();

    private java.io.File savedSteamClip(String clipId) {
        String name = prefs().getString("steamclip:" + clipId, "");
        java.io.File file = name.isEmpty() ? null : new java.io.File(mediaDir(), name);
        return file != null && file.isFile() ? file : null;
    }

    private java.io.File downloadReplay(String bridgeHost) throws java.io.IOException {
        return downloadVideo("http://" + bridgeHost + ":38129/api/replay/clip?seconds=30", null);
    }

    private java.io.File downloadSteamClip(String bridgeHost, String clipId)
            throws java.io.IOException {
        return downloadVideo("http://" + bridgeHost + ":38129/api/clips/video?id="
                + Uri.encode(clipId), clipId);
    }

    private java.io.File downloadVideo(String url, String clipId) throws java.io.IOException {
        HttpURLConnection connection = openBridge(url, "GET", 600000);
        try {
            if (connection.getResponseCode() >= 300) {
                throw new java.io.IOException("Bridge returned HTTP " + connection.getResponseCode());
            }
            java.io.File output = newMediaFile(true);
            if (output == null) {
                throw new java.io.IOException("Cannot create file");
            }
            try (java.io.InputStream input = connection.getInputStream();
                    java.io.FileOutputStream stream = new java.io.FileOutputStream(output)) {
                byte[] buffer = new byte[65536];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    stream.write(buffer, 0, count);
                }
            }
            if (clipId != null) {
                prefs().edit().putString("steamclip:" + clipId, output.getName()).apply();
            }
            return output;
        } finally {
            connection.disconnect();
        }
    }

    private View steamClipRow(String bridgeHost, String[] clip,
            java.util.function.Consumer<String> open) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(6), dp(6), dp(6), dp(6));
        row.setBackground(pressable(CARD, CARD_PRESSED, dp(8)));
        android.widget.ImageView thumb = new android.widget.ImageView(this);
        thumb.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        thumb.setBackgroundColor(Color.BLACK);
        row.addView(thumb, new LinearLayout.LayoutParams(dp(96), dp(54)));
        long seconds = Long.parseLong(clip[2]);
        String stamp = clip[1];
        String when = stamp.length() >= 12
                ? stamp.substring(0, 4) + "-" + stamp.substring(4, 6) + "-" + stamp.substring(6, 8)
                        + " " + stamp.substring(8, 10) + ":" + stamp.substring(10, 12)
                : stamp;
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(dp(10), 0, 0, 0);
        labels.addView(text(String.format(java.util.Locale.US, "%d:%02d clip", seconds / 60,
                seconds % 60), 13, TEXT, true));
        labels.addView(text(when + (savedSteamClip(clip[0]) != null ? "  •  SAVED" : ""),
                11, MUTED, false));
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.setOnClickListener(view -> open.accept(clip[0]));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, 0, 0, dp(6));
        row.setLayoutParams(params);
        new Thread(() -> {
            try {
                byte[] data = bridgeRequest("http://" + bridgeHost + ":38129/api/clips/thumb?id="
                        + Uri.encode(clip[0]), "GET", null, 6000);
                Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
                runOnUiThread(() -> thumb.setImageBitmap(bitmap));
            } catch (Exception ignored) {
                // The black placeholder stays.
            }
        }).start();
        return row;
    }

    // Saved media is named "<game> - Replay 2026-12-31 14.05.09.mp4" so the Gallery reads well.
    private java.io.File newMediaFile(boolean replay) {
        java.io.File directory = mediaDir();
        if (!directory.exists() && !directory.mkdirs()) {
            return null;
        }
        String game = currentGame.replaceAll("[\\\\/:*?\"<>|]", "").trim();
        String stamp = new java.text.SimpleDateFormat("yyyy-MM-dd HH.mm.ss",
                java.util.Locale.US).format(new java.util.Date());
        String base = (game.isEmpty() ? "" : game + " - ")
                + (replay ? "Replay " : "Screenshot ") + stamp;
        String extension = replay ? ".mp4" : ".png";
        java.io.File file = new java.io.File(directory, base + extension);
        for (int n = 2; file.exists(); n++) {
            file = new java.io.File(directory, base + " (" + n + ")" + extension);
        }
        return file;
    }

    private java.io.File mediaDir() {
        return MediaProvider.directory(this);
    }

    private LinearLayout galleryGrid;
    private LinearLayout galleryChips;
    private int galleryFilter;
    private final android.util.LruCache<String, android.graphics.Bitmap> thumbnails =
            new android.util.LruCache<>(60);

    private static boolean isReplayFile(java.io.File file) {
        return file.getName().toLowerCase(java.util.Locale.US).endsWith(".mp4");
    }

    private android.widget.ProgressBar achievementBar() {
        android.widget.ProgressBar bar = new android.widget.ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(STEAM_GREEN));
        bar.setProgressBackgroundTintList(
                android.content.res.ColorStateList.valueOf(Color.rgb(46, 60, 74)));
        return bar;
    }

    private void startAchPolling() {
        if (!achScheduled) {
            achScheduled = true;
            statusHandler.postDelayed(achPoll, 30000);
        }
    }

    private final Runnable achPoll = new Runnable() {
        @Override
        public void run() {
            if (!gameplayMode && !achPageVisible) {
                achScheduled = false;
                return;
            }
            loadAchievements();
            statusHandler.postDelayed(this, 30000);
        }
    };

    private View createAchievementsPage() {
        LinearLayout page = pageLayout();
        page.addView(sectionLabel("ACHIEVEMENTS  ·  PER GAME"));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        achTitle = text("No game detected", 16, TEXT, true);
        achTitle.setSingleLine(true);
        achTitle.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(achTitle, new LinearLayout.LayoutParams(0, -2, 1.0f));
        head.addView(tagChip("CHANGE GAME", false, this::pickAchievementGame));
        page.addView(head);
        achSummary = text("", 12, MUTED, false);
        achSummary.setPadding(0, dp(4), 0, dp(4));
        page.addView(achSummary);
        achBar = achievementBar();
        page.addView(achBar, new LinearLayout.LayoutParams(-1, dp(8)));
        achChips = new LinearLayout(this);
        achChips.setPadding(0, dp(10), 0, dp(8));
        page.addView(achChips);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        achList = new LinearLayout(this);
        achList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(achList, new android.view.ViewGroup.LayoutParams(-1, -2));
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        renderAchievements();
        return page;
    }

    private void pickAchievementGame() {
        java.util.List<String> names = new java.util.ArrayList<>();
        java.util.List<String[]> targets = new java.util.ArrayList<>();
        if (!currentAppId.isEmpty()) {
            names.add("Follow the running game: " + currentGame);
            targets.add(new String[] {"", ""});
        }
        for (JSONObject game : installedGames) {
            String id = game.optString("app_id");
            if (!id.isEmpty()) {
                names.add(game.optString("name", id));
                targets.add(new String[] {id, game.optString("name", id)});
            }
        }
        if (installedGames.isEmpty()) {
            loadGames();
            Toast.makeText(this, "Loading your games. Try again in a moment.",
                    Toast.LENGTH_SHORT).show();
            if (names.isEmpty()) {
                return;
            }
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Show achievements for")
                .setItems(names.toArray(new String[0]), (dialog, which) -> {
                    String[] target = targets.get(which);
                    achFollow = target[0].isEmpty();
                    achGameId = achFollow ? currentAppId : target[0];
                    achGameName = achFollow ? currentGame : target[1];
                    loadAchievements();
                })
                .show();
    }

    private void loadAchievements() {
        String bridge = bridgeHost();
        String appId = achGameId.isEmpty() && achFollow ? currentAppId : achGameId;
        if (bridge.isEmpty() || appId.isEmpty()) {
            achData = null;
            renderAchievements();
            return;
        }
        new Thread(() -> {
            JSONObject data = null;
            try {
                data = new JSONObject(new String(bridgeRequest("http://" + bridge
                        + ":38129/api/achievements?app_id=" + Uri.encode(appId), "GET", null, 6000),
                        java.nio.charset.StandardCharsets.UTF_8));
            } catch (Exception ignored) {
                // No schema cached for this game, or the bridge is offline.
            }
            JSONObject result = data;
            runOnUiThread(() -> {
                if (!appId.equals(achGameId.isEmpty() && achFollow ? currentAppId : achGameId)) {
                    return;
                }
                announceUnlocks(appId, result);
                achData = result;
                renderAchievements();
            });
        }).start();
    }

    private void announceUnlocks(String appId, JSONObject data) {
        if (data == null) {
            return;
        }
        java.util.Set<String> now = new java.util.HashSet<>();
        String newest = null;
        org.json.JSONArray items = data.optJSONArray("items");
        for (int index = 0; items != null && index < items.length(); index++) {
            JSONObject item = items.optJSONObject(index);
            if (item != null && item.optBoolean("unlocked")) {
                now.add(item.optString("id"));
                if (!achSeen.contains(item.optString("id")) && newest == null) {
                    newest = item.optString("name");
                }
            }
        }
        boolean sameGame = appId.equals(achSeenApp);
        achSeenApp = appId;
        achSeen.clear();
        achSeen.addAll(now);
        if (sameGame && newest != null) {
            Toast.makeText(this, "Achievement unlocked: " + newest, Toast.LENGTH_LONG).show();
        }
    }

    private void renderAchievements() {
        int unlocked = achData == null ? 0 : achData.optInt("unlocked");
        int total = achData == null ? 0 : achData.optInt("total");
        int progress = total == 0 ? 0 : unlocked * 1000 / total;
        if (gameplayAch != null) {
            gameplayAch.setVisibility(total == 0 ? View.GONE : View.VISIBLE);
            gameplayAchBar.setVisibility(total == 0 ? View.GONE : View.VISIBLE);
            gameplayAch.setText("ACHIEVEMENTS  " + unlocked + " / " + total);
            gameplayAchBar.setProgress(progress);
        }
        if (achList == null) {
            return;
        }
        String shownName = achGameName.isEmpty() ? currentGame : achGameName;
        achTitle.setText(shownName.isEmpty() ? "No game detected" : shownName);
        achSummary.setText(total == 0 ? "" : unlocked + " of " + total + " unlocked  ·  "
                + (progress / 10) + "%");
        achBar.setProgress(progress);
        achBar.setVisibility(total == 0 ? View.INVISIBLE : View.VISIBLE);
        achChips.removeAllViews();
        String[] labels = {"ALL", "UNLOCKED", "LOCKED"};
        for (int index = 0; index < labels.length; index++) {
            int value = index;
            achChips.addView(tagChip(labels[index], achFilter == index, () -> {
                achFilter = value;
                renderAchievements();
            }));
        }
        achList.removeAllViews();
        if (total == 0) {
            achList.addView(text(currentAppId.isEmpty() && achGameId.isEmpty()
                    ? "Start a game on the PC, or choose one with CHANGE GAME."
                    : "No achievements found for this game. Open its Achievements page in "
                            + "Steam once so Steam caches them, or the game has none.",
                    13, MUTED, false));
            return;
        }
        org.json.JSONArray items = achData.optJSONArray("items");
        java.text.DateFormat dates = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM);
        for (int index = 0; items != null && index < items.length(); index++) {
            JSONObject item = items.optJSONObject(index);
            boolean done = item != null && item.optBoolean("unlocked");
            if (item == null || achFilter == 1 && !done || achFilter == 2 && done) {
                continue;
            }
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(12), dp(8));
            row.setBackground(roundRect(CARD, dp(8)));
            row.addView(iconView(done ? "trophy" : "lock", done ? GOOD : MUTED, dp(6)),
                    new LinearLayout.LayoutParams(dp(34), dp(34)));
            LinearLayout labels2 = new LinearLayout(this);
            labels2.setOrientation(LinearLayout.VERTICAL);
            labels2.setPadding(dp(10), 0, 0, 0);
            labels2.addView(text(item.optString("name"), 13, done ? TEXT : MUTED, true));
            String desc = item.optString("desc");
            if (item.optBoolean("hidden") && !done) {
                desc = "Hidden achievement";
            }
            if (!desc.isEmpty()) {
                labels2.addView(text(desc, 11, MUTED, false));
            }
            row.addView(labels2, new LinearLayout.LayoutParams(0, -2, 1.0f));
            long time = item.optLong("time");
            if (done && time > 0) {
                row.addView(text(dates.format(new java.util.Date(time * 1000)), 10, MUTED, false));
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.setMargins(0, 0, 0, dp(6));
            achList.addView(row, params);
        }
    }

    private View createGalleryPage() {
        LinearLayout page = pageLayout();
        page.addView(sectionLabel("GALLERY  ·  SCREENSHOTS AND CLIPS"));
        galleryChips = new LinearLayout(this);
        galleryChips.setPadding(0, 0, 0, dp(8));
        page.addView(galleryChips);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        galleryGrid = new LinearLayout(this);
        galleryGrid.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(galleryGrid, new android.view.ViewGroup.LayoutParams(-1, -2));
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        refreshGallery();
        return page;
    }

    private void refreshGallery() {
        if (galleryGrid == null) {
            return;
        }
        galleryChips.removeAllViews();
        String[] labels = {"ALL", "SCREENSHOTS", "CLIPS"};
        for (int index = 0; index < labels.length; index++) {
            int value = index;
            galleryChips.addView(tagChip(labels[index], galleryFilter == index, () -> {
                galleryFilter = value;
                refreshGallery();
            }));
        }
        galleryGrid.removeAllViews();
        LinearLayout pcBox = new LinearLayout(this);
        pcBox.setOrientation(LinearLayout.VERTICAL);
        galleryGrid.addView(pcBox, new LinearLayout.LayoutParams(-1, -2));
        loadPcMedia(pcBox);
        java.io.File[] files = mediaDir().listFiles((dir, name) -> {
            String lower = name.toLowerCase(java.util.Locale.US);
            return lower.endsWith(".png") || lower.endsWith(".mp4");
        });
        java.util.List<java.io.File> items = new java.util.ArrayList<>();
        if (files != null) {
            for (java.io.File file : files) {
                if (galleryFilter == 1 && isReplayFile(file)
                        || galleryFilter == 2 && !isReplayFile(file)) {
                    continue;
                }
                items.add(file);
            }
        }
        items.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        if (items.isEmpty()) {
            TextView empty = text("Nothing saved yet. Take a screenshot or save an instant replay "
                    + "and it will show up here.", 13, MUTED, false);
            empty.setPadding(dp(4), dp(12), dp(4), 0);
            galleryGrid.addView(empty);
            return;
        }
        final int columns = 4;
        LinearLayout row = null;
        for (int index = 0; index < items.size(); index++) {
            if (index % columns == 0) {
                row = new LinearLayout(this);
                galleryGrid.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            row.addView(galleryCard(items.get(index)), cardParams());
        }
        int filler = (columns - items.size() % columns) % columns;
        for (int index = 0; index < filler; index++) {
            row.addView(new View(this), cardParams());
        }
    }

    // Steam keeps clips and F12 screenshots on the PC, so they survive a phone reinstall.
    private void loadPcMedia(LinearLayout box) {
        final String host = bridgeHost();
        final int filter = galleryFilter;
        if (host.isEmpty()) {
            return;
        }
        new Thread(() -> {
            java.util.List<String[]> clips = new java.util.ArrayList<>();
            java.util.List<String[]> shots = new java.util.ArrayList<>();
            try {
                if (filter != 1) {
                    org.json.JSONArray array = new org.json.JSONObject(new String(bridgeRequest(
                            "http://" + host + ":38129/api/clips", "GET", null, 6000)))
                            .optJSONArray("clips");
                    for (int i = 0; array != null && i < array.length(); i++) {
                        org.json.JSONObject item = array.getJSONObject(i);
                        clips.add(new String[] {item.getString("id"), item.optString("stamp"),
                                String.valueOf(Math.round(item.optDouble("seconds")))});
                    }
                }
                if (filter != 2) {
                    org.json.JSONArray array = new org.json.JSONObject(new String(bridgeRequest(
                            "http://" + host + ":38129/api/steam-screenshots", "GET", null, 6000)))
                            .optJSONArray("screenshots");
                    for (int i = 0; array != null && i < array.length(); i++) {
                        org.json.JSONObject item = array.getJSONObject(i);
                        shots.add(new String[] {item.getString("id"),
                                String.valueOf(item.optLong("modified"))});
                    }
                }
            } catch (Exception ignored) {
                // Offline: only the phone's own media is shown.
            }
            runOnUiThread(() -> {
                box.removeAllViews();
                if (clips.isEmpty() && shots.isEmpty()) {
                    return;
                }
                TextView heading = text("ON THE PC", 11, STEAM_BLUE, true);
                heading.setPadding(dp(4), dp(8), 0, dp(4));
                box.addView(heading);
                for (String[] clip : clips) {
                    box.addView(steamClipRow(host, clip, clipId -> openPcClip(host, clipId)));
                }
                for (String[] shot : shots) {
                    box.addView(pcShotRow(host, shot));
                }
                TextView phone = text("ON THIS PHONE", 11, STEAM_BLUE, true);
                phone.setPadding(dp(4), dp(12), 0, dp(4));
                box.addView(phone);
            });
        }).start();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void openPcClip(String host, String clipId) {
        java.io.File saved = savedSteamClip(clipId);
        if (saved != null) {
            showMediaViewer(saved);
            return;
        }
        toast("Fetching the clip from your PC. Long clips can take a minute...");
        new Thread(() -> {
            java.io.File file = null;
            try {
                file = downloadSteamClip(host, clipId);
            } catch (Exception ignored) {
                // Reported below.
            }
            java.io.File done = file;
            runOnUiThread(() -> {
                if (done == null) {
                    toast("Couldn't fetch that clip from the PC.");
                } else {
                    showMediaViewer(done);
                }
            });
        }).start();
    }

    private View pcShotRow(String host, String[] shot) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(6), dp(6), dp(6), dp(6));
        row.setBackground(pressable(CARD, CARD_PRESSED, dp(8)));
        android.widget.ImageView thumb = new android.widget.ImageView(this);
        thumb.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        thumb.setBackgroundColor(Color.BLACK);
        row.addView(thumb, new LinearLayout.LayoutParams(dp(96), dp(54)));
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(dp(10), 0, 0, 0);
        labels.addView(text("Steam screenshot", 13, TEXT, true));
        labels.addView(text(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",
                java.util.Locale.US).format(new java.util.Date(Long.parseLong(shot[1]) * 1000L)),
                11, MUTED, false));
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, 0, 0, dp(6));
        row.setLayoutParams(params);
        String url = "http://" + host + ":38129/api/steam-screenshots/image?id=" + Uri.encode(shot[0]);
        new Thread(() -> {
            try {
                byte[] data = bridgeRequest(url, "GET", null, 15000);
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = 4;
                Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, options);
                runOnUiThread(() -> thumb.setImageBitmap(bitmap));
            } catch (Exception ignored) {
                // The black placeholder stays.
            }
        }).start();
        row.setOnClickListener(view -> new Thread(() -> {
            java.io.File saved = null;
            try {
                saved = saveBytesToPhone(bridgeRequest(url, "GET", null, 30000), "steam");
            } catch (Exception ignored) {
                // Reported below.
            }
            java.io.File done = saved;
            runOnUiThread(() -> {
                if (done == null) {
                    toast("Couldn't fetch that screenshot from the PC.");
                } else {
                    showMediaViewer(done);
                }
            });
        }).start());
        return row;
    }

    private LinearLayout.LayoutParams cardParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1.0f);
        params.setMargins(dp(4), dp(4), dp(4), dp(4));
        return params;
    }

    private View galleryCard(java.io.File file) {
        boolean replay = isReplayFile(file);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(pressable(CARD, CARD_PRESSED, dp(8)));
        card.setPadding(dp(6), dp(6), dp(6), dp(6));
        android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        android.widget.ImageView thumb = new android.widget.ImageView(this);
        thumb.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        thumb.setBackgroundColor(Color.BLACK);
        frame.addView(thumb, new android.widget.FrameLayout.LayoutParams(-1, dp(96)));
        if (replay) {
            android.widget.ImageView play = iconView("play", Color.WHITE, 0);
            android.widget.FrameLayout.LayoutParams at =
                    new android.widget.FrameLayout.LayoutParams(dp(26), dp(26));
            at.gravity = Gravity.CENTER;
            frame.addView(play, at);
        }
        card.addView(frame, new LinearLayout.LayoutParams(-1, -2));
        TextView name = text(displayName(file), 11, TEXT, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        name.setPadding(0, dp(6), 0, 0);
        card.addView(name);
        TextView meta = text((replay ? "CLIP" : "SCREENSHOT") + "  ·  "
                + android.text.format.Formatter.formatShortFileSize(this, file.length()),
                9, MUTED, false);
        card.addView(meta);
        card.setOnClickListener(view -> showMediaViewer(file));
        loadThumbnail(file, thumb);
        return card;
    }

    private static String displayName(java.io.File file) {
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private void loadThumbnail(java.io.File file, android.widget.ImageView target) {
        String key = file.getPath() + file.lastModified();
        android.graphics.Bitmap cached = thumbnails.get(key);
        if (cached != null) {
            target.setImageBitmap(cached);
            return;
        }
        new Thread(() -> {
            android.graphics.Bitmap bitmap = null;
            try {
                if (isReplayFile(file)) {
                    android.media.MediaMetadataRetriever retriever =
                            new android.media.MediaMetadataRetriever();
                    try {
                        retriever.setDataSource(file.getPath());
                        bitmap = retriever.getScaledFrameAtTime(1000000,
                                android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 480, 270);
                    } finally {
                        retriever.release();
                    }
                } else {
                    bitmap = decodeImage(file, 480);
                }
            } catch (Exception | OutOfMemoryError ignored) {
                // A missing thumbnail only leaves a black tile.
            }
            if (bitmap != null) {
                android.graphics.Bitmap ready = bitmap;
                thumbnails.put(key, ready);
                runOnUiThread(() -> target.setImageBitmap(ready));
            }
        }).start();
    }

    private static android.graphics.Bitmap decodeImage(java.io.File file, int maxWidth) {
        android.graphics.BitmapFactory.Options bounds = new android.graphics.BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeFile(file.getPath(), bounds);
        android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
        while (bounds.outWidth / (options.inSampleSize + 1) > maxWidth) {
            options.inSampleSize = Math.max(1, options.inSampleSize) * 2;
        }
        return android.graphics.BitmapFactory.decodeFile(file.getPath(), options);
    }

    private void showMediaViewer(java.io.File original) {
        final java.io.File[] current = {original};
        boolean replay = isReplayFile(original);
        Dialog dialog = new PadDialog();
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout shell = dialogShell(displayName(original));
        TextView heading = (TextView) shell.getChildAt(0);
        heading.setSingleLine(true);
        heading.setEllipsize(TextUtils.TruncateAt.MIDDLE);

        VideoView video = null;
        SeekBar scrubber = null;
        Button toggle = null;
        if (replay) {
            video = new VideoView(this);
            shell.addView(video, new LinearLayout.LayoutParams(-1, 0, 1.0f));
            scrubber = new SeekBar(this);
            scrubber.setMax(1);
            shell.addView(scrubber, new LinearLayout.LayoutParams(-1, 64));
            toggle = new Button(this);
            toggle.setText("PLAY");
            styleSecondaryButton(toggle);
            shell.addView(toggle, new LinearLayout.LayoutParams(-1, 82));
            final VideoView player = video;
            final SeekBar bar = scrubber;
            final Button playButton = toggle;
            player.setVideoPath(original.getPath());
            player.setOnPreparedListener(media -> bar.setMax(Math.max(1, media.getDuration())));
            player.setOnCompletionListener(media -> playButton.setText("PLAY"));
            player.setOnErrorListener((media, what, extra) -> {
                heading.setText("This phone can't play this replay. Share it to another app.");
                return true;
            });
            playButton.setOnClickListener(view -> {
                if (player.isPlaying()) {
                    player.pause();
                    playButton.setText("PLAY");
                } else {
                    player.start();
                    playButton.setText("PAUSE");
                }
            });
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seek, int progress, boolean fromUser) {
                    if (fromUser) {
                        player.seekTo(progress);
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar seek) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar seek) {
                }
            });
            Runnable tick = new Runnable() {
                @Override
                public void run() {
                    if (!dialog.isShowing()) {
                        return;
                    }
                    if (player.isPlaying()) {
                        bar.setProgress(player.getCurrentPosition());
                    }
                    bar.postDelayed(this, 300);
                }
            };
            bar.postDelayed(tick, 300);
        } else {
            android.widget.ImageView image = new android.widget.ImageView(this);
            image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            image.setImageBitmap(decodeImage(original, 2000));
            shell.addView(image, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        }

        LinearLayout actions = new LinearLayout(this);
        Button rename = new Button(this);
        rename.setText("RENAME");
        styleSecondaryButton(rename);
        rename.setOnClickListener(view -> promptRename(current[0], renamed -> {
            current[0] = renamed;
            heading.setText(displayName(renamed));
            refreshGallery();
        }));
        actions.addView(rename, new LinearLayout.LayoutParams(0, 90, 1.0f));
        Button share = new Button(this);
        share.setText("SHARE");
        stylePrimaryButton(share);
        share.setOnClickListener(view -> shareMedia(current[0]));
        actions.addView(share, new LinearLayout.LayoutParams(0, 90, 1.0f));
        Button delete = new Button(this);
        delete.setText("DELETE");
        styleSecondaryButton(delete);
        delete.setOnClickListener(view -> new android.app.AlertDialog.Builder(this)
                .setTitle("Delete this " + (replay ? "replay" : "screenshot") + "?")
                .setMessage(displayName(current[0]))
                .setPositiveButton("DELETE", (ask, which) -> {
                    current[0].delete();
                    dialog.dismiss();
                    refreshGallery();
                })
                .setNegativeButton("CANCEL", null)
                .show());
        actions.addView(delete, new LinearLayout.LayoutParams(0, 90, 1.0f));
        Button close = new Button(this);
        close.setText("CLOSE");
        styleSecondaryButton(close);
        close.setOnClickListener(view -> dialog.dismiss());
        actions.addView(close, new LinearLayout.LayoutParams(0, 90, 1.0f));
        shell.addView(actions);

        dialog.setContentView(shell);
        VideoView stopTarget = video;
        dialog.setOnDismissListener(ignored -> {
            if (stopTarget != null) {
                stopTarget.stopPlayback();
            }
        });
        showFullscreenDialog(dialog);
    }

    private void promptRename(java.io.File file, java.util.function.Consumer<java.io.File> done) {
        android.widget.EditText input = new android.widget.EditText(this);
        input.setSingleLine(true);
        input.setText(displayName(file));
        input.selectAll();
        new android.app.AlertDialog.Builder(this)
                .setTitle("Rename")
                .setView(input)
                .setPositiveButton("SAVE", (dialog, which) -> {
                    String name = input.getText().toString().replaceAll("[\\\\/:*?\"<>|]", "")
                            .trim();
                    if (name.isEmpty() || name.startsWith(".")) {
                        companionStatus.setText("That name isn't allowed");
                        return;
                    }
                    String full = file.getName();
                    String extension = full.substring(full.lastIndexOf('.'));
                    java.io.File target = new java.io.File(file.getParentFile(), name + extension);
                    if (target.equals(file)) {
                        return;
                    }
                    if (target.exists() || !file.renameTo(target)) {
                        companionStatus.setText("Couldn't rename: that name is taken");
                        return;
                    }
                    done.accept(target);
                })
                .setNegativeButton("CANCEL", null)
                .show();
    }

    private void shareMedia(java.io.File file) {
        Uri uri = MediaProvider.uriFor(file);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType(isReplayFile(file) ? "video/mp4" : "image/png");
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.setClipData(android.content.ClipData.newRawUri(file.getName(), uri));
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(send, "Share " + displayName(file)));
        } catch (Exception error) {
            companionStatus.setText("Nothing on this phone can receive that");
        }
    }

    private void deleteSavedCapture() {
        if (latestSavedCapture != null) {
            latestSavedCapture.delete();
            latestSavedCapture = null;
        }
    }

    private LinearLayout dialogShell(String title) {
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setPadding(24, 20, 24, 20);
        shell.setBackgroundColor(Color.rgb(23, 29, 37));
        TextView heading = new TextView(this);
        heading.setText(title);
        heading.setTextColor(TEXT);
        setTextSize(heading, 18);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setPadding(0, 0, 0, 16);
        shell.addView(heading);
        return shell;
    }

    private long barsAllowedUntil;
    private float twoFingerStartY;
    private float twoFingerStartX;
    private boolean twoFingerTracking;
    private final Runnable rehideBars = this::hideSystemBars;

    private void hideSystemBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    // The navigation bar only appears after a deliberate two-finger swipe.
    private void trackTwoFingerSwipe(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_POINTER_DOWN && event.getPointerCount() == 2) {
            twoFingerTracking = true;
            twoFingerStartX = (event.getX(0) + event.getX(1)) / 2f;
            twoFingerStartY = (event.getY(0) + event.getY(1)) / 2f;
        } else if (action == MotionEvent.ACTION_MOVE && twoFingerTracking && event.getPointerCount() == 2) {
            float dx = (event.getX(0) + event.getX(1)) / 2f - twoFingerStartX;
            float dy = (event.getY(0) + event.getY(1)) / 2f - twoFingerStartY;
            if (Math.abs(dx) > dp(80) || Math.abs(dy) > dp(80)) {
                twoFingerTracking = false;
                barsAllowedUntil = System.currentTimeMillis() + 5000;
                getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
                statusHandler.removeCallbacks(rehideBars);
                statusHandler.postDelayed(rehideBars, 5000);
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            twoFingerTracking = false;
        }
    }

    private void showFullscreenDialog(Dialog dialog) {
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            window.setLayout(
                    android.view.WindowManager.LayoutParams.MATCH_PARENT,
                    android.view.WindowManager.LayoutParams.MATCH_PARENT);
        }
    }

    private void toggleTimer(Button button) {
        if (timerRunning) {
            timerRunning = false;
            button.setText("START");
            return;
        }
        timerRunning = true;
        timerStartedAt = System.currentTimeMillis();
        button.setText("STOP");
        timerHandler.post(timerTick);
    }

    private final Runnable timerTick = new Runnable() {
        @Override
        public void run() {
            if (!timerRunning || timerText == null) {
                return;
            }
            long elapsed = (System.currentTimeMillis() - timerStartedAt) / 1000;
            timerText.setText(String.format(
                    java.util.Locale.US, "%02d:%02d:%02d",
                    elapsed / 3600, (elapsed / 60) % 60, elapsed % 60));
            timerHandler.postDelayed(this, 1000);
        }
    };

    private void setTextSize(TextView view, float pixels) {
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, pixels * 4.0f);
    }

    private void discoverBridge() {
        status.setText("Searching for Musely bridge...");
        new Thread(() -> {
            try (DatagramSocket socket = new DatagramSocket()) {
                socket.setBroadcast(true);
                socket.setSoTimeout(2500);
                byte[] request = "MUSELY_DISCOVER".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                DatagramPacket packet = new DatagramPacket(
                        request, request.length, InetAddress.getByName("255.255.255.255"), 38130);
                socket.send(packet);

                byte[] responseBuffer = new byte[2048];
                DatagramPacket response = new DatagramPacket(responseBuffer, responseBuffer.length);
                socket.receive(response);
                JSONObject info = new JSONObject(
                        new String(response.getData(), 0, response.getLength(),
                                java.nio.charset.StandardCharsets.UTF_8));
                String discoveredHost = response.getAddress().getHostAddress();
                runOnUiThread(() -> {
                    host.setText(discoveredHost);
                    getPreferences(MODE_PRIVATE).edit()
                            .putString("bridge_host", discoveredHost)
                            .apply();
                    pairCode.requestFocus();
                    status.setText("Found " + info.optString("name", "Musely bridge")
                            + ". Enter the code shown on the host.");
                });
            } catch (Exception error) {
                runOnUiThread(() -> status.setText(
                        "Bridge not found. Check Wi-Fi and firewall UDP 38130."));
            }
        }).start();
    }

    private TextView sectionLabel(String text) {
        TextView label = text(text, 9, STEAM_BLUE, true);
        label.setLetterSpacing(0.1f);
        label.setPadding(0, 0, 0, dp(6));
        return label;
    }

    private void styleInput(EditText input) {
        input.setTextColor(TEXT);
        input.setHintTextColor(Color.rgb(117, 130, 143));
        setTextSize(input, 14);
        input.setPadding(dp(14), 0, dp(14), 0);
        input.setBackground(roundRect(BG, dp(10)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(52));
        params.setMargins(0, dp(4), 0, dp(4));
        input.setLayoutParams(params);
    }

    private void stylePrimaryButton(Button button) {
        button.setTextColor(Color.WHITE);
        setTextSize(button, 12);
        button.setAllCaps(false);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setBackground(pressable(STEAM_GREEN, Color.rgb(140, 200, 50), dp(6)));
    }

    private void styleSecondaryButton(Button button) {
        button.setTextColor(Color.WHITE);
        setTextSize(button, 11);
        button.setAllCaps(false);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setBackground(pressable(Color.rgb(52, 80, 106), Color.rgb(70, 104, 134), dp(6)));
        button.setGravity(Gravity.CENTER);
        button.setAlpha(1.0f);
        button.setPadding(dp(12), 0, dp(12), 0);
    }

    private GradientDrawable roundRect(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private void pairWithBridge(String code) {
        String bridgeHost = host.getText().toString().trim();
        if (bridgeHost.isEmpty() || code.length() != 6) {
            status.setText("Enter the bridge IP and six-digit code");
            return;
        }
        status.setText("Pairing...");
        new Thread(() -> {
            try {
                // No pin yet: the certificate seen now becomes the pin once the code is accepted.
                HttpURLConnection connection = BridgeTls.open(
                        "http://" + bridgeHost + ":38129/api/pair", "");
                connection.setConnectTimeout(4000);
                connection.setReadTimeout(8000);
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json");
                byte[] body = UdpSender.json(
                        "device", "android",
                        "code", code).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(body);
                }
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream()))) {
                    String response = reader.readLine();
                    JSONObject reply = new JSONObject(response);
                    String token = reply.getString("token");
                    String pin = BridgeTls.lastSeenFingerprint();
                    if (pin.isEmpty()) {
                        throw new java.io.IOException("No certificate from bridge");
                    }
                    getPreferences(MODE_PRIVATE).edit()
                            .putString("bridge_host", bridgeHost)
                            .putString("bridge_token", token)
                            .putString("bridge_pin", pin)
                            .putString("udp_key_id", reply.getString("key_id"))
                            .putString("udp_key", reply.getString("udp_key"))
                            .apply();
                    runOnUiThread(() -> {
                        applySavedPairing();
                        status.setText("Paired with bridge");
                        connectBridge();
                    });
                }
            } catch (Exception error) {
                runOnUiThread(() -> status.setText("Pairing failed: " + error.getMessage()));
            }
        }).start();
    }

    private void toggleConnection(Button button) {
        if (connected) {
            connected = false;
            bridgeReachable = false;
            currentGame = "";
            statusHandler.removeCallbacks(statusPoll);
            sender.close();
            sensors.unregisterListener(this);
            setContentView(createLayout());
            return;
        }

        connectBridge();
    }

    private void connectBridge() {
        try {
            if (senderTokenMissing()) {
                status.setText("Pair with the bridge first");
                return;
            }
            sender.connect(host.getText().toString().trim());
            sender.setRumbleListener((strong, weak, ms) -> runOnUiThread(() -> applyRumble(strong, weak, ms)));
            connected = true;
            sender.send(UdpSender.json(
                    "type", "hello",
                    "device", "android",
                    "app_version", appVersion()));
            if (gyroscope != null) {
                sensors.registerListener(this, gyroscope, SensorManager.SENSOR_DELAY_GAME);
            }
            if (accelerometer != null) {
                sensors.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
            }
            setContentView(createCompanionLayout());
        } catch (Exception error) {
            status.setText("Unable to connect: " + error.getMessage());
        }
    }

    private String appVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception error) {
            return "unknown";
        }
    }

    // Pairings made before encryption have a token but no pin or packet key, so they must be redone.
    private boolean senderTokenMissing() {
        SharedPreferences saved = getPreferences(MODE_PRIVATE);
        return saved.getString("bridge_token", "").isEmpty()
                || saved.getString("bridge_pin", "").isEmpty()
                || saved.getString("udp_key", "").isEmpty();
    }

    private void applySavedPairing() {
        SharedPreferences saved = getPreferences(MODE_PRIVATE);
        if (senderTokenMissing()) {
            boolean legacy = !saved.getString("bridge_token", "").isEmpty();
            if (legacy && status != null) {
                status.setText("Pair again to switch to the encrypted connection");
            }
            saved.edit().remove("bridge_token").remove("bridge_pin")
                    .remove("udp_key_id").remove("udp_key").apply();
            sender.setKey(null, null);
            return;
        }
        sender.setKey(saved.getString("udp_key_id", ""), saved.getString("udp_key", ""));
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (forwardKey(event)) {
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (forwardMotion(event)) {
            return true;
        }
        return super.dispatchGenericMotionEvent(event);
    }

    @Override
    public void onBackPressed() {
        if (gameplayMode) {
            exitGameplay();
            return;
        }
        super.onBackPressed();
    }

    // Dialogs take focus away from the activity, so they forward controller input too.
    private final class PadDialog extends Dialog {
        PadDialog() {
            super(MainActivity.this);
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            return forwardKey(event) || super.dispatchKeyEvent(event);
        }

        @Override
        public boolean dispatchGenericMotionEvent(MotionEvent event) {
            return forwardMotion(event) || super.dispatchGenericMotionEvent(event);
        }
    }

    private static boolean fromController(int source) {
        return (source & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                || (source & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                || (source & InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD;
    }

    // In gameplay mode every controller event goes to the PC and is swallowed so
    // Android never turns B into Back or the D-pad into UI focus movement.
    private boolean forwardKey(KeyEvent event) {
        if (!gameplayMode || !connected || !fromController(event.getSource())) {
            return false;
        }
        String control = controlForKey(event.getKeyCode());
        if (control != null && event.getRepeatCount() == 0
                && event.getAction() != KeyEvent.ACTION_MULTIPLE) {
            boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
            sendButton(control, down);
            if (down) {
                echoInput(control.toUpperCase(java.util.Locale.ROOT));
            }
        }
        return true;
    }

    private boolean forwardMotion(MotionEvent event) {
        if (!gameplayMode || !connected
                || (event.getSource() & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK
                || event.getActionMasked() != MotionEvent.ACTION_MOVE) {
            return false;
        }
        AxisLayout axes = axisLayoutFor(event.getDevice());
        sendStick("left_x", "left_y", event.getAxisValue(MotionEvent.AXIS_X),
                event.getAxisValue(MotionEvent.AXIS_Y));
        sendStick("right_x", "right_y", event.getAxisValue(axes.rightX),
                event.getAxisValue(axes.rightY));
        float left = Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
                event.getAxisValue(MotionEvent.AXIS_BRAKE));
        float right = Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
                event.getAxisValue(MotionEvent.AXIS_GAS));
        if (axes.zTriggers) {
            left = Math.max(left, axes.trigger(event.getAxisValue(MotionEvent.AXIS_Z)));
            right = Math.max(right, axes.trigger(event.getAxisValue(MotionEvent.AXIS_RZ)));
        }
        sendAxisIfChanged("lt", left);
        sendAxisIfChanged("rt", right);
        float hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X);
        float hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
        sendAxisIfChanged("dpad_left", hatX < -0.5f ? 1f : 0f);
        sendAxisIfChanged("dpad_right", hatX > 0.5f ? 1f : 0f);
        sendAxisIfChanged("dpad_up", hatY < -0.5f ? 1f : 0f);
        sendAxisIfChanged("dpad_down", hatY > 0.5f ? 1f : 0f);
        return true;
    }

    // Controllers disagree on which axes carry the right stick and triggers.
    private static final class AxisLayout {
        int rightX = MotionEvent.AXIS_Z;
        int rightY = MotionEvent.AXIS_RZ;
        boolean zTriggers;
        boolean restsAtMinusOne;

        float trigger(float value) {
            return restsAtMinusOne ? (value + 1f) / 2f : Math.max(0f, value);
        }
    }

    private AxisLayout axisLayoutFor(InputDevice device) {
        if (device == null) {
            return new AxisLayout();
        }
        AxisLayout cached = axisLayouts.get(device.getId());
        if (cached != null) {
            return cached;
        }
        AxisLayout layout = new AxisLayout();
        int joystick = InputDevice.SOURCE_JOYSTICK;
        if (device.getMotionRange(MotionEvent.AXIS_RX, joystick) != null) {
            layout.rightX = MotionEvent.AXIS_RX;
            layout.rightY = MotionEvent.AXIS_RY;
            boolean analogTriggers = device.getMotionRange(MotionEvent.AXIS_LTRIGGER, joystick) != null
                    || device.getMotionRange(MotionEvent.AXIS_BRAKE, joystick) != null;
            InputDevice.MotionRange z = device.getMotionRange(MotionEvent.AXIS_Z, joystick);
            layout.zTriggers = !analogTriggers && z != null
                    && device.getMotionRange(MotionEvent.AXIS_RZ, joystick) != null;
            layout.restsAtMinusOne = z != null && z.getMin() < 0f;
        }
        axisLayouts.put(device.getId(), layout);
        return layout;
    }

    private void sendAxisIfChanged(String control, float value) {
        Float previous = lastSent.get(control);
        if (Math.abs(value - (previous == null ? 0f : previous)) < 0.004f) {
            return;
        }
        lastSent.put(control, value);
        sendAxis(control, value);
    }

    private String controlForKey(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_BUTTON_A: return nintendoLayout ? "b" : "a";
            case KeyEvent.KEYCODE_BUTTON_B: return nintendoLayout ? "a" : "b";
            case KeyEvent.KEYCODE_BUTTON_X: return nintendoLayout ? "y" : "x";
            case KeyEvent.KEYCODE_BUTTON_Y: return nintendoLayout ? "x" : "y";
            case KeyEvent.KEYCODE_BUTTON_C: return "a";
            case KeyEvent.KEYCODE_BUTTON_Z: return "rb";
            case KeyEvent.KEYCODE_BUTTON_L1: return "lb";
            case KeyEvent.KEYCODE_BUTTON_R1: return "rb";
            case KeyEvent.KEYCODE_BUTTON_L2: return "lt";
            case KeyEvent.KEYCODE_BUTTON_R2: return "rt";
            case KeyEvent.KEYCODE_BUTTON_START: return "start";
            case KeyEvent.KEYCODE_BUTTON_SELECT: return "select";
            case KeyEvent.KEYCODE_BUTTON_MODE: return "home";
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return "ls";
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return "rs";
            case KeyEvent.KEYCODE_DPAD_UP: return "dpad_up";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "dpad_down";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "dpad_left";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "dpad_right";
            default: return null;
        }
    }

    private void sendButton(String control, boolean pressed) {
        sender.send(UdpSender.json(
                "type", "button",
                "control", control,
                "value", pressed ? 1.0 : 0.0,
                "timestamp", System.currentTimeMillis() / 1000.0));
    }

    private void sendAxis(String control, float value) {
        sender.send(UdpSender.json(
                "type", "button",
                "control", control,
                "value", value,
                "timestamp", System.currentTimeMillis() / 1000.0));
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(event.values, 0, latestAccel, 0, 3);
            return;
        }
        if (!connected || !gyroOn || event.sensor.getType() != Sensor.TYPE_GYROSCOPE) {
            return;
        }
        System.arraycopy(event.values, 0, latestGyro, 0, 3);
        sender.send(UdpSender.json(
                "type", "motion",
                "gyro", vector(latestGyro),
                "accel", vector(latestAccel),
                "timestamp", System.currentTimeMillis() / 1000.0));
    }

    private JSONObject vector(float[] values) {
        return UdpSender.json(
                "x", values[0],
                "y", values[1],
                "z", values[2]);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        trackTwoFingerSwipe(event);
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            touchDownX = event.getRawX();
            touchDownY = event.getRawY();
            pageChanged = false;
        }
        boolean handled = super.dispatchTouchEvent(event);
        if (action == MotionEvent.ACTION_UP && Math.hypot(event.getRawX() - touchDownX,
                event.getRawY() - touchDownY) < dp(16)) {
            View target = clickableAt(getWindow().getDecorView(), event.getRawX(), event.getRawY());
            if (target != null) {
                if (haptics) {
                    target.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                }
                if (soundsOn) {
                    playUiSound(pageChanged);
                }
            }
        }
        return handled;
    }

    private void playUiSound(boolean page) {
        if (uiSounds == null) {
            uiSounds = new UiSounds(this);
        }
        if (page) {
            uiSounds.page();
        } else {
            uiSounds.click();
        }
    }

    // Deepest clickable view under the finger; trackpads, sliders and text fields stay silent.
    private View clickableAt(View view, float rawX, float rawY) {
        if (view.getVisibility() != View.VISIBLE) {
            return null;
        }
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        if (rawX < location[0] || rawX > location[0] + view.getWidth()
                || rawY < location[1] || rawY > location[1] + view.getHeight()) {
            return null;
        }
        if (view instanceof TrackpadView || view instanceof SeekBar
                || view instanceof android.widget.EditText) {
            return null;
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int index = group.getChildCount() - 1; index >= 0; index--) {
                View found = clickableAt(group.getChildAt(index), rawX, rawY);
                if (found != null) {
                    return found;
                }
            }
        }
        return view.isClickable() && view.hasOnClickListeners() ? view : null;
    }

    @Override
    protected void onDestroy() {
        if (uiSounds != null) {
            uiSounds.release();
            uiSounds = null;
        }
        try {
            unregisterReceiver(installReceiver);
        } catch (IllegalArgumentException ignored) {
        }
        sender.close();
        ((android.hardware.input.InputManager) getSystemService(INPUT_SERVICE))
                .unregisterInputDeviceListener(deviceListener);
        sensors.unregisterListener(this);
        super.onDestroy();
    }
}
