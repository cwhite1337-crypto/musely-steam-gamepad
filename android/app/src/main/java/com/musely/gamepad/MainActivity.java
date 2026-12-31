package com.musely.gamepad;

import android.app.Activity;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.util.TypedValue;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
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
    private static final int STEAM_BLUE = Color.rgb(102, 192, 244);
    private static final int BG = Color.rgb(27, 40, 56);
    private static final int BG_DEEP = Color.rgb(23, 26, 33);
    private static final int TEXT = Color.rgb(199, 213, 224);
    private static final int MUTED = Color.rgb(139, 155, 170);
    private static final int CARD = Color.rgb(34, 49, 68);
    private static final int CARD_PRESSED = Color.rgb(49, 70, 94);
    private static final int ACTIVE_TAB = Color.rgb(61, 108, 142);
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
    private TextView controllerState;
    private EditText notesField;
    private String currentGame = "";
    private boolean bridgeReachable;
    private final Handler statusHandler = new Handler(Looper.getMainLooper());
    private TextView timerText;
    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private long timerStartedAt;
    private boolean timerRunning;
    private java.io.File latestSavedCapture;
    private final Button[] pageTabs = new Button[7];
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
    private Button optionsButton;
    private float pointerSpeed = 1f;
    private float scrollSpeed = 1f;
    private float deadzone = 0.08f;
    private boolean haptics = true;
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
        root.setGravity(android.view.Gravity.CENTER_VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(28), dp(16), dp(28), dp(16));

        LinearLayout intro = new LinearLayout(this);
        intro.setOrientation(LinearLayout.VERTICAL);
        intro.setGravity(android.view.Gravity.CENTER_VERTICAL);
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

        if (!getPreferences(MODE_PRIVATE).getString("bridge_token", "").isEmpty()) {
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
        String savedToken = getPreferences(MODE_PRIVATE).getString("bridge_token", "");
        String savedHost = getPreferences(MODE_PRIVATE).getString("bridge_host", "");
        host.setText(savedHost);
        sender.setToken(savedToken);
        return root;
    }

    private LinearLayout.LayoutParams formButtonParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(52));
        params.setMargins(0, dp(8), 0, 0);
        return params;
    }

    private View step(String number, String message) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));
        TextView badge = text(number, 12, Color.rgb(18, 30, 40), true);
        badge.setGravity(android.view.Gravity.CENTER);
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
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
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
        profile.setGravity(android.view.Gravity.CENTER_VERTICAL);
        profile.setPadding(dp(6), 0, dp(10), 0);
        profile.setBackground(pressable(CARD, CARD_PRESSED, dp(22)));
        profileAvatar = new android.widget.ImageView(this);
        profileAvatar.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        profile.addView(profileAvatar, new LinearLayout.LayoutParams(dp(32), dp(32)));
        profileName = text("Steam", 11, TEXT, true);
        profileName.setPadding(dp(8), 0, 0, 0);
        profileName.setMaxWidth(dp(78));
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
        connPill = pill();
        Button play = new Button(this);
        play.setText("▶ GAMEPLAY");
        stylePrimaryButton(play);
        play.setOnClickListener(view -> enterGameplay());
        header.addView(play, new LinearLayout.LayoutParams(dp(112), dp(34)));
        header.addView(padPill, pillParams());
        header.addView(gyroPill, pillParams());
        header.addView(connPill, pillParams());
        optionsButton = new Button(this);
        optionsButton.setText("⚙");
        optionsButton.setAllCaps(false);
        setTextSize(optionsButton, 18);
        optionsButton.setTextColor(TEXT);
        optionsButton.setPadding(0, 0, 0, 0);
        optionsButton.setBackground(pressable(CARD, CARD_PRESSED, dp(8)));
        optionsButton.setOnClickListener(view -> {
            perfPageVisible = false;
            pagesFlipper.setDisplayedChild(7);
            updatePageSelection(7);
        });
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
        pages.addView(createOptionsPage());
        pagesFlipper = pages;

        rail.addView(pageButton("🏠  HOME", 0, pages));
        rail.addView(pageButton("🕹  GAMES", 1, pages));
        rail.addView(pageButton("👥  FRIENDS", 2, pages));
        rail.addView(pageButton("📝  NOTES", 3, pages));
        rail.addView(pageButton("⏰  TIMER", 4, pages));
        rail.addView(pageButton("🎮  CONTROLLER", 5, pages));
        rail.addView(pageButton("📈  PERFORMANCE", 6, pages));
        body.addView(rail, new LinearLayout.LayoutParams(dp(170), -1));
        body.addView(pages, new LinearLayout.LayoutParams(0, -1, 1.0f));
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        companionStatus = text("Ready", 11, STEAM_BLUE, false);
        companionStatus.setGravity(android.view.Gravity.CENTER_VERTICAL);
        companionStatus.setSingleLine(true);
        companionStatus.setEllipsize(TextUtils.TruncateAt.END);
        companionStatus.setPadding(dp(14), 0, dp(14), 0);
        companionStatus.setBackgroundColor(BG_DEEP);
        root.addView(companionStatus, new LinearLayout.LayoutParams(-1, dp(34)));

        updatePageSelection(0);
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
        setPill(gyroPill, gyro ? "● GYRO" : "○ NO GYRO", gyro);
        if (controllerState != null) {
            controllerState.setText(
                    (pad ? "● " + controllerNames() : "○ No controller detected")
                            + "\n○ Layout: " + (nintendoLayout ? "Nintendo (A/B, X/Y swapped)" : "Xbox")
                            + "\n" + (gyro ? "● Gyro active (phone sensor)" : "○ No gyro sensor")
                            + "\n" + (bridgeReachable ? "● Bridge " : "○ Bridge unreachable ")
                            + bridgeHost());
        }
    }

    private void setPill(TextView pill, String label, boolean good) {
        pill.setText(label);
        pill.setTextColor(good ? GOOD : BAD);
    }

    private TextView pill() {
        TextView pill = text("", 10, MUTED, true);
        pill.setGravity(android.view.Gravity.CENTER);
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
            boolean reachable = false;
            try {
                JSONObject session = new JSONObject(new String(bridgeRequest(
                        "http://" + bridge + ":38129/api/session", "GET", null, 2500),
                        java.nio.charset.StandardCharsets.UTF_8));
                reachable = true;
                name = session.optString("name", "");
            } catch (Exception error) {
                // Offline or unpaired; the pill reports it.
            }
            final String game = name;
            final boolean ok = reachable;
            runOnUiThread(() -> {
                bridgeReachable = ok;
                if (game != null) {
                    setCurrentGame(game);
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
    }

    private void enterGameplay() {
        gameplayMode = true;
        lastSent.clear();
        sender.send(UdpSender.json("type", "reset"));
        setContentView(createGameplayLayout());
        refreshGameplayPad();
    }

    private void exitGameplay() {
        gameplayMode = false;
        lastSent.clear();
        sender.send(UdpSender.json("type", "reset"));
        gameplayGame = null;
        gameplayPad = null;
        gameplayEcho = null;
        keyboardPanel = null;
        perfStrip = null;
        perfStripGraph = null;
        kbShift = kbCtrl = kbAlt = kbFn = false;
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
        gameplayPad.setText(pad ? "● " + controllerNames() + "  ·  controls go to the PC"
                : "○ No controller detected  ·  plug any controller into the phone");
        gameplayPad.setTextColor(pad ? GOOD : BAD);
    }

    private View createGameplayLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(BG_DEEP);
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
        center.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        center.setPadding(dp(10), 0, dp(10), 0);
        TextView mode = text("GAMEPLAY MODE", 10, STEAM_GREEN, true);
        mode.setLetterSpacing(0.2f);
        center.addView(mode);
        gameplayGame = text(currentGame.isEmpty() ? "No game detected" : currentGame,
                14, Color.WHITE, true);
        gameplayGame.setGravity(android.view.Gravity.CENTER);
        gameplayGame.setMaxLines(2);
        gameplayGame.setEllipsize(TextUtils.TruncateAt.END);
        gameplayGame.setPadding(0, dp(4), 0, dp(2));
        center.addView(gameplayGame);
        gameplayPad = text("", 10, MUTED, false);
        gameplayPad.setGravity(android.view.Gravity.CENTER);
        center.addView(gameplayPad);
        gameplayEcho = text("", 22, STEAM_BLUE, true);
        gameplayEcho.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        gameplayEcho.setGravity(android.view.Gravity.CENTER);
        center.addView(gameplayEcho, new LinearLayout.LayoutParams(-1, dp(30)));
        perfStrip = text("", 10, MUTED, false);
        perfStrip.setGravity(android.view.Gravity.CENTER);
        perfStrip.setSingleLine(true);
        perfStripGraph = new GraphView(this);
        boolean stripOn = prefs().getBoolean("perf_strip", true);
        perfStrip.setVisibility(stripOn ? View.VISIBLE : View.GONE);
        perfStripGraph.setVisibility(stripOn ? View.VISIBLE : View.GONE);
        center.addView(perfStrip);
        center.addView(perfStripGraph, new LinearLayout.LayoutParams(-1, dp(24)));
        startPerfPolling();

        LinearLayout keysSteam = tileRow();
        addQuickKey(keysSteam, "🎮", "STEAM", STEAM_BLUE,
                () -> sender.sendAction("steam_menu"), this::pulseGuideButton);
        center.addView(keysSteam, new LinearLayout.LayoutParams(-1, 0, 1.3f));
        java.util.List<Object[]> tiles = new java.util.ArrayList<>();
        if (prefs().getBoolean("qk_keys", true)) {
            tiles.add(new Object[] {"⌨", "KEYS", Color.rgb(198, 120, 221),
                    (Runnable) this::toggleKeyboard});
        }
        if (prefs().getBoolean("qk_overlay", true)) {
            tiles.add(new Object[] {"🗔", "OVERLAY", STEAM_BLUE, (Runnable) this::toggleSteamOverlay});
        }
        if (prefs().getBoolean("qk_shot", true)) {
            tiles.add(new Object[] {"📸", "SHOT", Color.rgb(255, 179, 71),
                    (Runnable) this::showScreenshotPanel});
        }
        if (prefs().getBoolean("qk_guide", true)) {
            tiles.add(new Object[] {"📖", "GUIDE", GOOD, (Runnable) this::loadCurrentGameGuides});
        }
        if (prefs().getBoolean("qk_replay", true)) {
            tiles.add(new Object[] {"⏪", "REPLAY", Color.rgb(224, 108, 117),
                    (Runnable) () -> showCapturePanel("Instant Replay", true)});
        }
        if (prefs().getBoolean("qk_perf", true)) {
            tiles.add(new Object[] {"📈", "PERF", Color.rgb(86, 204, 196),
                    (Runnable) this::togglePerfStrip});
        }
        for (int index = 0; index < tiles.size(); index += 3) {
            LinearLayout row = tileRow();
            for (int column = index; column < Math.min(index + 3, tiles.size()); column++) {
                Object[] tile = tiles.get(column);
                addQuickKey(row, (String) tile[0], (String) tile[1], (Integer) tile[2],
                        (Runnable) tile[3]);
            }
            center.addView(row, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        }

        Button exit = new Button(this);
        exit.setText("EXIT GAMEPLAY");
        styleSecondaryButton(exit);
        exit.setOnClickListener(view -> exitGameplay());
        LinearLayout.LayoutParams exitParams = new LinearLayout.LayoutParams(-1, dp(38));
        exitParams.setMargins(dp(5), dp(4), dp(5), 0);
        center.addView(exit, exitParams);
        root.addView(center, new LinearLayout.LayoutParams(0, -1, 1.0f));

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
                -1, dp(236), android.view.Gravity.BOTTOM));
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
        top.add(new String[]{"⌫", "backspace", "1.6"});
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
        fourth.add(new String[]{"↑", "up", "1.2"});
        addKeyRow(fourth);

        java.util.List<String[]> bottom = new java.util.ArrayList<>();
        bottom.add(new String[]{"Alt", "alt", "1.5"});
        bottom.add(new String[]{"Del", "delete", "1.2"});
        bottom.add(new String[]{"Space", "space", "6"});
        bottom.add(new String[]{"←", "left", "1.2"});
        bottom.add(new String[]{"↓", "down", "1.2"});
        bottom.add(new String[]{"→", "right", "1.2"});
        bottom.add(new String[]{"✕", "hide", "1.5"});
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
            TextView view = text(label, 12, active ? Color.WHITE : TEXT, true);
            view.setGravity(android.view.Gravity.CENTER);
            view.setBackground(pressable(active ? Color.rgb(44, 98, 148) : CARD,
                    CARD_PRESSED, dp(6)));
            view.setClickable(true);
            view.setOnClickListener(clicked -> {
                clicked.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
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
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1.35f);
        params.setMargins(dp(4), dp(4), dp(4), dp(4));
        root.addView(pad, params);
    }

    private void clickHost(String button) {
        sender.send(UdpSender.json("type", "click", "button", button, "value", 1));
        sender.send(UdpSender.json("type", "click", "button", button, "value", 0));
    }

    private void addQuickKey(LinearLayout row, String icon, String title, int accent,
            Runnable action) {
        addQuickKey(row, icon, title, accent, action, null);
    }

    private void addQuickKey(LinearLayout row, String icon, String title, int accent,
            Runnable action, Runnable longAction) {
        LinearLayout key = new LinearLayout(this);
        key.setOrientation(LinearLayout.VERTICAL);
        key.setGravity(android.view.Gravity.CENTER);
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
            if (haptics) {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            }
            action.run();
        });
        TextView glyph = text(icon, 20, accent, false);
        glyph.setGravity(android.view.Gravity.CENTER);
        key.addView(glyph);
        TextView caption = text(title, 9, TEXT, true);
        caption.setGravity(android.view.Gravity.CENTER);
        key.addView(caption);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1.0f);
        params.setMargins(dp(3), dp(3), dp(3), dp(3));
        row.addView(key, params);
    }

    private String notesKey() {
        return currentGame.isEmpty() ? "steam_notes" : "notes:" + currentGame;
    }

    private void loadNotes() {
        if (notesField != null) {
            notesField.setText(getPreferences(MODE_PRIVATE).getString(notesKey(), ""));
        }
    }

    private View createHomePage() {
        LinearLayout page = pageLayout();
        LinearLayout rowOne = tileRow();
        addTile(rowOne, tile("🎮", "STEAM MENU", "Open the Steam overlay", STEAM_BLUE,
                () -> {
                    sender.sendAction("steam_menu");
                    companionStatus.setText("Steam Menu sent to the host");
                }));
        addTile(rowOne, tile("📸", "SCREENSHOT", "Capture, then save or delete",
                Color.rgb(255, 179, 71), this::showScreenshotPanel));
        page.addView(rowOne, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        LinearLayout rowTwo = tileRow();
        addTile(rowTwo, tile("⏪", "INSTANT REPLAY", "Rewind the last 30 seconds",
                Color.rgb(224, 108, 117), () -> showCapturePanel("Instant Replay", true)));
        addTile(rowTwo, tile("📖", "GUIDES & WIKIS", "Walkthroughs for this game",
                GOOD, this::loadCurrentGameGuides));
        page.addView(rowTwo, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        return page;
    }

    private View createNotesPage() {
        LinearLayout page = pageLayout();
        LinearLayout head = new LinearLayout(this);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView hint = text("Autosaved on this phone, one note per game", 11, MUTED, false);
        head.addView(hint, new LinearLayout.LayoutParams(0, -2, 1.0f));
        Button clear = new Button(this);
        clear.setText("CLEAR");
        styleSecondaryButton(clear);
        clear.setOnClickListener(view -> {
            notesField.setText("");
            companionStatus.setText("Note cleared");
        });
        head.addView(clear, new LinearLayout.LayoutParams(dp(110), dp(40)));
        page.addView(head, new LinearLayout.LayoutParams(-1, dp(44)));

        notesField = new EditText(this);
        notesField.setHint("Quest step, puzzle code, build idea...");
        notesField.setGravity(android.view.Gravity.TOP);
        notesField.setTextColor(TEXT);
        notesField.setHintTextColor(Color.rgb(117, 130, 143));
        setTextSize(notesField, 14);
        notesField.setPadding(dp(14), dp(12), dp(14), dp(12));
        notesField.setBackground(roundRect(CARD, dp(12)));
        notesField.setText(getPreferences(MODE_PRIVATE).getString(notesKey(), ""));
        notesField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                getPreferences(MODE_PRIVATE).edit()
                        .putString(notesKey(), s.toString()).apply();
            }
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, 0, 1.0f);
        params.setMargins(0, dp(6), 0, 0);
        page.addView(notesField, params);
        return page;
    }

    private View createGamesPage() {
        LinearLayout page = pageLayout();
        LinearLayout head = new LinearLayout(this);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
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
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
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
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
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
            if (friend == null) {
                continue;
            }
            LinearLayout row = new LinearLayout(this);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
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
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(56));
            params.setMargins(0, 0, 0, dp(5));
            friendsList.addView(row, params);
        }
        if (array.length() == 0) {
            friendsList.addView(text("No friends found in the local Steam data", 12, MUTED, false));
        }
        companionStatus.setText(array.length() + " friends");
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
        inputRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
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
            params.gravity = mine ? android.view.Gravity.END : android.view.Gravity.START;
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
        timerText.setGravity(android.view.Gravity.CENTER);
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
        page.addView(sectionLabel("CONTROLLER"));
        controllerState = text("", 15, TEXT, false);
        controllerState.setLineSpacing(0, 1.3f);
        controllerState.setPadding(dp(18), dp(14), dp(18), dp(14));
        controllerState.setBackground(roundRect(CARD, dp(12)));
        page.addView(controllerState, new LinearLayout.LayoutParams(-1, 0, 0.8f));
        LinearLayout row = tileRow();
        addTile(row, tile("📱", "GYRO", "Sensor status", STEAM_BLUE, this::showGyroStatus));
        addTile(row, tile("🔘", "BUTTON MAP", "What is forwarded",
                Color.rgb(255, 179, 71), this::showButtonMapping));
        addTile(row, tile("🔀", "A/B LAYOUT", "Swap for Nintendo-style pads",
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

    private void loadOptions() {
        pointerSpeed = prefs().getInt("pointer_speed", 100) / 100f;
        scrollSpeed = prefs().getInt("scroll_speed", 100) / 100f;
        deadzone = prefs().getInt("deadzone", 8) / 100f;
        haptics = prefs().getBoolean("haptics", true);
        gyroOn = prefs().getBoolean("gyro", true);
        nintendoLayout = prefs().getBoolean("nintendo_layout", false);
        if (prefs().getBoolean("keep_awake", true)) {
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private float withDeadzone(float value) {
        float magnitude = Math.abs(value);
        if (magnitude < deadzone) {
            return 0f;
        }
        return Math.signum(value) * (magnitude - deadzone) / (1f - deadzone);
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
            perfStrip.setText("FPS " + latestValue(fps, "")
                    + "  ·  CPU " + latestValue(series(samples, "cpu_temp"), "°")
                    + "  ·  GPU " + latestValue(series(samples, "gpu_temp"), "°")
                    + " " + latestValue(gpu, "%"));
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
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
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
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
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
        value.setGravity(android.view.Gravity.END);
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
        addToggle(page, "Instant replay", "", "qk_replay", true, null);
        addToggle(page, "Performance strip button", "", "qk_perf", true, null);

        page.addView(sectionLabel("CONTROLLER"));
        addToggle(page, "Nintendo A/B layout", "Swap A/B and X/Y for Switch-style pads",
                "nintendo_layout", false, this::refreshControllerViews);
        addSlider(page, "Stick dead zone", "deadzone", 8, 0, 30, "%");
        addToggle(page, "Send gyro to the PC", "Turn off to save battery and Wi-Fi traffic",
                "gyro", true, null);

        page.addView(sectionLabel("DISPLAY AND FEEL"));
        addToggle(page, "Haptic feedback", "Tiny buzz on quick keys", "haptics", true, null);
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
            optionsButton.setText(pending ? "⚙•" : "⚙");
            optionsButton.setTextColor(pending ? STEAM_GREEN : TEXT);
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
        tile.setGravity(android.view.Gravity.CENTER);
        tile.setPadding(dp(10), dp(8), dp(10), dp(8));
        tile.setBackground(pressable(CARD, CARD_PRESSED, dp(8)));
        tile.setClickable(true);
        tile.setOnClickListener(view -> {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            action.run();
        });
        TextView badge = text(icon, 20, TEXT, false);
        badge.setGravity(android.view.Gravity.CENTER);
        badge.setBackground(roundRect(Color.argb(60, Color.red(accent),
                Color.green(accent), Color.blue(accent)), dp(14)));
        tile.addView(badge, new LinearLayout.LayoutParams(dp(60), dp(60)));
        TextView heading = text(title, 13, TEXT, true);
        heading.setGravity(android.view.Gravity.CENTER);
        heading.setPadding(0, dp(8), 0, 0);
        tile.addView(heading);
        TextView caption = text(subtitle, 10, MUTED, false);
        caption.setGravity(android.view.Gravity.CENTER);
        tile.addView(caption);
        return tile;
    }

    private Button pageButton(String label, int page, ViewFlipper pages) {
        Button button = new Button(this);
        button.setText(label);
        setTextSize(button, 11);
        button.setAllCaps(false);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);
        button.setPadding(dp(12), 0, dp(8), 0);
        pageTabs[page] = button;
        button.setOnClickListener(view -> {
            pages.setDisplayedChild(page);
            updatePageSelection(page);
            perfPageVisible = page == 6;
            if (perfPageVisible) {
                startPerfPolling();
            }
            if (page == 1) {
                loadGames();
            } else if (page == 2) {
                loadFriends();
            }
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, 0, 1.0f);
        params.setMargins(0, dp(3), 0, dp(3));
        button.setLayoutParams(params);
        return button;
    }

    private void updatePageSelection(int selectedPage) {
        for (int index = 0; index < pageTabs.length; index++) {
            Button tab = pageTabs[index];
            if (tab == null) {
                continue;
            }
            boolean selected = index == selectedPage;
            tab.setTextColor(selected ? Color.WHITE : MUTED);
            if (selected) {
                GradientDrawable fill = new GradientDrawable(
                        GradientDrawable.Orientation.LEFT_RIGHT,
                        new int[] {ACTIVE_TAB, Color.rgb(34, 55, 76)});
                fill.setCornerRadius(dp(6));
                GradientDrawable bar = roundRect(STEAM_BLUE, dp(2));
                LayerDrawable layers = new LayerDrawable(new GradientDrawable[] {fill, bar});
                layers.setLayerInset(1, 0, dp(8), 0, dp(8));
                layers.setLayerGravity(1, android.view.Gravity.START);
                layers.setLayerWidth(1, dp(4));
                tab.setBackground(layers);
            } else {
                tab.setBackground(pressable(Color.TRANSPARENT, CARD_PRESSED, dp(6)));
            }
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

    private void showCapturePanel(String title, boolean replay) {
        Dialog dialog = new PadDialog();
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout shell = dialogShell(title.toUpperCase() + "  /  MUSLEY");

        TextView state = new TextView(this);
        state.setText(replay
                ? "Instant replay preview  •  host capture stream"
                : "Screenshot requested  •  latest host capture preview");
        state.setTextColor(STEAM_BLUE);
        setTextSize(state, 13);
        state.setPadding(16, 12, 16, 12);
        shell.addView(state);

        String bridgeHost = bridgeHost();
        VideoView replayVideo = null;
        MjpegView livePreview = null;
        SeekBar timeline = null;
        Button playPause = null;
        if (replay) {
            replayVideo = new VideoView(this);
            replayVideo.setBackgroundColor(Color.BLACK);
            shell.addView(replayVideo, new LinearLayout.LayoutParams(-1, 0, 1.0f));
            timeline = new SeekBar(this);
            timeline.setMax(1);
            shell.addView(timeline, new LinearLayout.LayoutParams(-1, 64));
            LinearLayout playback = new LinearLayout(this);
            playback.setGravity(android.view.Gravity.CENTER_VERTICAL);
            playPause = new Button(this);
            playPause.setText("PLAY");
            styleSecondaryButton(playPause);
            playback.addView(playPause, new LinearLayout.LayoutParams(0, 82, 1.0f));
            shell.addView(playback);
            if (!bridgeHost.isEmpty()) {
                java.util.Map<String, String> authHeaders = new java.util.HashMap<>();
                authHeaders.put("Authorization", "Bearer " + bridgeToken());
                replayVideo.setVideoURI(Uri.parse(
                        "http://" + bridgeHost + ":38128/replay/playback?seconds=30"),
                        authHeaders);
                VideoView video = replayVideo;
                SeekBar scrubber = timeline;
                Button toggle = playPause;
                video.setOnPreparedListener(player -> {
                    scrubber.setMax(Math.max(1, player.getDuration()));
                    state.setText("Instant replay ready  •  last " + (player.getDuration() / 1000)
                            + " seconds");
                    toggle.setText("PLAY");
                });
                video.setOnCompletionListener(player -> toggle.setText("PLAY"));
                toggle.setOnClickListener(view -> {
                    if (video.isPlaying()) {
                        video.pause();
                        toggle.setText("PLAY");
                        sendReplayState(bridgeHost, true, video.getCurrentPosition());
                    } else {
                        video.start();
                        toggle.setText("PAUSE");
                        sendReplayState(bridgeHost, false, video.getCurrentPosition());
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
                        if (video.isPlaying()) {
                            video.pause();
                            toggle.setText("PLAY");
                        }
                    }

                    @Override
                    public void onStopTrackingTouch(SeekBar bar) {
                        sendReplayState(bridgeHost, true, video.getCurrentPosition());
                    }
                });
            } else {
                state.setText("Connect to a bridge to load the instant replay.");
                playPause.setEnabled(false);
            }
        } else {
            livePreview = new MjpegView(this, null);
            livePreview.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            shell.addView(livePreview, new LinearLayout.LayoutParams(-1, 0, 1.0f));
            if (!bridgeHost.isEmpty()) {
                livePreview.start("http://" + bridgeHost + ":38128/capture.mjpg", bridgeToken());
            } else {
                state.setText("Connect to a bridge to view the capture stream.");
            }
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button save = new Button(this);
        save.setText(replay ? "SAVE REPLAY" : "SAVE SCREENSHOT");
        styleSecondaryButton(save);
        save.setOnClickListener(view -> {
            save.setText("SAVING...");
            saveCurrentHostCapture(replay ? "replay" : "capture", save);
        });
        if (bridgeHost.isEmpty()) {
            save.setEnabled(false);
        }
        actions.addView(save, new LinearLayout.LayoutParams(0, 90, 1.0f));
        Button delete = new Button(this);
        delete.setText("DELETE SAVED");
        styleSecondaryButton(delete);
        delete.setOnClickListener(view -> {
            boolean hadCapture = latestSavedCapture != null;
            deleteSavedCapture();
            state.setText(hadCapture ? "Saved capture deleted" : "No saved capture to delete");
        });
        actions.addView(delete, new LinearLayout.LayoutParams(0, 90, 1.0f));
        Button close = new Button(this);
        close.setText("CLOSE");
        styleSecondaryButton(close);
        close.setOnClickListener(view -> dialog.dismiss());
        actions.addView(close, new LinearLayout.LayoutParams(0, 90, 1.0f));
        shell.addView(actions);

        dialog.setContentView(shell);
        VideoView video = replayVideo;
        MjpegView preview = livePreview;
        dialog.setOnDismissListener(ignored -> {
            if (preview != null) {
                preview.stop();
            }
            if (video != null) {
                video.stopPlayback();
            }
        });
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
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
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

    private void sendReplayState(String bridgeHost, boolean paused, int positionMs) {
        new Thread(() -> {
            try {
                byte[] body = ("{\"paused\":" + paused
                        + ",\"position\":" + (positionMs / 1000.0) + "}").getBytes();
                bridgeRequest("http://" + bridgeHost + ":38128/replay/state",
                        "POST", body, 2000);
            } catch (Exception ignored) {
                // Playback remains local if the host state endpoint is unavailable.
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

    private void saveCurrentHostCapture(String prefix, Button saveButton) {
        String bridgeHost = bridgeHost();
        new Thread(() -> {
            try {
                boolean replay = "replay".equals(prefix);
                byte[] bytes = replay
                        ? bridgeRequest("http://" + bridgeHost
                                + ":38128/replay/export?seconds=30", "GET", null, 45000)
                        : captureHostScreenshot(bridgeHost);
                latestSavedCapture = replay
                        ? saveBytesToPhone(bytes, prefix, ".mp4")
                        : saveBytesToPhone(bytes, prefix);
                String saved = replay ? "SAVED REPLAY" : "SAVED SCREENSHOT";
                runOnUiThread(() -> saveButton.setText(
                        latestSavedCapture == null ? "SAVE FAILED" : saved));
            } catch (Exception ignored) {
                latestSavedCapture = null;
                runOnUiThread(() -> saveButton.setText("SAVE FAILED"));
            }
        }).start();
    }

    private java.io.File saveBytesToPhone(byte[] bytes, String prefix) {
        return saveBytesToPhone(bytes, prefix, ".png");
    }

    private java.io.File saveBytesToPhone(byte[] bytes, String prefix, String extension) {
        try {
            java.io.File directory = new java.io.File(
                    getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES), "Musely");
            if (!directory.exists() && !directory.mkdirs()) {
                return null;
            }
            java.io.File output = new java.io.File(
                    directory, prefix + "-" + System.currentTimeMillis() + extension);
            try (java.io.FileOutputStream stream = new java.io.FileOutputStream(output)) {
                stream.write(bytes);
            }
            return output;
        } catch (Exception ignored) {
            return null;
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

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        trackTwoFingerSwipe(event);
        return super.dispatchTouchEvent(event);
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
        button.setGravity(android.view.Gravity.CENTER);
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
                HttpURLConnection connection = (HttpURLConnection) new URL(
                        "http://" + bridgeHost + ":38129/api/pair").openConnection();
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
                    String token = new JSONObject(response).getString("token");
                    getPreferences(MODE_PRIVATE).edit()
                            .putString("bridge_host", bridgeHost)
                            .putString("bridge_token", token)
                            .apply();
                    runOnUiThread(() -> {
                        sender.setToken(token);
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

    private boolean senderTokenMissing() {
        return getPreferences(MODE_PRIVATE).getString("bridge_token", "").isEmpty();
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
        sendAxisIfChanged("left_x", withDeadzone(event.getAxisValue(MotionEvent.AXIS_X)));
        sendAxisIfChanged("left_y", withDeadzone(event.getAxisValue(MotionEvent.AXIS_Y)));
        sendAxisIfChanged("right_x", withDeadzone(event.getAxisValue(axes.rightX)));
        sendAxisIfChanged("right_y", withDeadzone(event.getAxisValue(axes.rightY)));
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
    protected void onDestroy() {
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
