package com.musely.gamepad;

import android.app.Activity;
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
    private final Button[] pageTabs = new Button[6];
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

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setFlags(
                android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN,
                android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(
                android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        setContentView(createLayout());
        sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
        gyroscope = sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        accelerometer = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        new Handler(Looper.getMainLooper()).postDelayed(this::connectSavedBridge, 500);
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
        gameLabel.setPadding(dp(18), 0, dp(12), 0);
        gameLabel.setSingleLine(true);
        gameLabel.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(gameLabel, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout profile = new LinearLayout(this);
        profile.setGravity(android.view.Gravity.CENTER_VERTICAL);
        profile.setPadding(dp(6), 0, dp(14), 0);
        profile.setBackground(pressable(CARD, CARD_PRESSED, dp(22)));
        profileAvatar = new android.widget.ImageView(this);
        profileAvatar.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        profile.addView(profileAvatar, new LinearLayout.LayoutParams(dp(32), dp(32)));
        profileName = text("Steam", 11, TEXT, true);
        profileName.setPadding(dp(8), 0, 0, 0);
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
        play.setText("▶  GAMEPLAY");
        stylePrimaryButton(play);
        play.setOnClickListener(view -> enterGameplay());
        header.addView(play, new LinearLayout.LayoutParams(dp(130), dp(34)));
        header.addView(padPill, pillParams());
        header.addView(gyroPill, pillParams());
        header.addView(connPill, pillParams());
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

        rail.addView(pageButton("🏠  HOME", 0, pages));
        rail.addView(pageButton("🕹  GAMES", 1, pages));
        rail.addView(pageButton("👥  FRIENDS", 2, pages));
        rail.addView(pageButton("📝  NOTES", 3, pages));
        rail.addView(pageButton("⏰  TIMER", 4, pages));
        rail.addView(pageButton("🎮  CONTROLLER", 5, pages));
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

    private boolean gamepadConnected() {
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice device = InputDevice.getDevice(id);
            if (device != null && (device.getSources() & InputDevice.SOURCE_GAMEPAD)
                    == InputDevice.SOURCE_GAMEPAD) {
                return true;
            }
        }
        return false;
    }

    private void refreshPills() {
        if (connPill == null) {
            return;
        }
        boolean pad = gamepadConnected();
        boolean gyro = gyroscope != null;
        setPill(connPill, bridgeReachable ? "● BRIDGE" : "● OFFLINE", bridgeReachable);
        setPill(padPill, pad ? "● G8" : "○ NO G8", pad);
        setPill(gyroPill, gyro ? "● GYRO" : "○ NO GYRO", gyro);
        if (controllerState != null) {
            controllerState.setText(
                    (pad ? "● Galileo G8 connected" : "○ No controller detected")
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
        pill.setPadding(dp(10), 0, dp(10), 0);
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
        setContentView(createCompanionLayout());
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
        gameplayPad.setText(pad ? "● G8 connected  ·  controls go to the PC"
                : "○ No controller detected  ·  plug the G8 into the phone");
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
                        scrollRemainder += dy;
                        int steps = (int) (scrollRemainder / SCROLL_DP_PER_STEP);
                        if (steps != 0) {
                            scrollRemainder -= steps * SCROLL_DP_PER_STEP;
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
        center.addView(gameplayEcho, new LinearLayout.LayoutParams(-1, dp(40)));

        LinearLayout keysTop = tileRow();
        addQuickKey(keysTop, "🎮", "STEAM", STEAM_BLUE, () -> sender.sendAction("steam_menu"));
        addQuickKey(keysTop, "📸", "SHOT", Color.rgb(255, 179, 71), this::showScreenshotPanel);
        center.addView(keysTop, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        LinearLayout keysBottom = tileRow();
        addQuickKey(keysBottom, "📖", "GUIDE", GOOD, this::loadCurrentGameGuides);
        addQuickKey(keysBottom, "⏪", "REPLAY", Color.rgb(224, 108, 117),
                () -> showCapturePanel("Instant Replay", true));
        center.addView(keysBottom, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        Button exit = new Button(this);
        exit.setText("EXIT GAMEPLAY");
        styleSecondaryButton(exit);
        exit.setOnClickListener(view -> exitGameplay());
        LinearLayout.LayoutParams exitParams = new LinearLayout.LayoutParams(-1, dp(38));
        exitParams.setMargins(dp(5), dp(4), dp(5), 0);
        center.addView(exit, exitParams);
        root.addView(center, new LinearLayout.LayoutParams(0, -1, 1.0f));

        TrackpadView rightPad = new TrackpadView(this, "MOUSE", "tap = left click",
                new TrackpadView.Listener() {
                    @Override
                    public void onDrag(float dx, float dy) {
                        sender.send(UdpSender.json("type", "pointer",
                                "dx", dx * POINTER_GAIN, "dy", dy * POINTER_GAIN));
                    }

                    @Override
                    public void onTap() {
                        clickHost("left");
                    }
                });
        addPad(root, rightPad);
        return root;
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
        LinearLayout key = new LinearLayout(this);
        key.setOrientation(LinearLayout.VERTICAL);
        key.setGravity(android.view.Gravity.CENTER);
        key.setBackground(pressable(CARD, CARD_PRESSED, dp(8)));
        key.setClickable(true);
        key.setOnClickListener(view -> {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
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
            loadImage(game.optString("icon_url"), icon);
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
        head.addView(text("Tap a friend to chat", 11, MUTED, false),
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
                org.json.JSONArray array = new JSONObject(new String(bridgeRequest(
                        "http://" + bridge + ":38129/api/friends", "GET", null, 6000),
                        java.nio.charset.StandardCharsets.UTF_8)).getJSONArray("friends");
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
            row.setOnClickListener(view -> showChatDialog(friend));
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
        page.addView(sectionLabel("GALILEO G8"));
        controllerState = text("", 15, TEXT, false);
        controllerState.setLineSpacing(0, 1.3f);
        controllerState.setPadding(dp(18), dp(14), dp(18), dp(14));
        controllerState.setBackground(roundRect(CARD, dp(12)));
        page.addView(controllerState, new LinearLayout.LayoutParams(-1, 0, 0.8f));
        LinearLayout row = tileRow();
        addTile(row, tile("📱", "GYRO", "Sensor status", STEAM_BLUE, this::showGyroStatus));
        addTile(row, tile("🔘", "BUTTON MAP", "What is forwarded",
                Color.rgb(255, 179, 71), this::showButtonMapping));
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
        details.setText("A / B / X / Y\nLB / RB / LT / RT\nSTART / SELECT\n\n"
                + "Left and right sticks are forwarded continuously. "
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
        sendAxisIfChanged("left_x", event.getAxisValue(MotionEvent.AXIS_X));
        sendAxisIfChanged("left_y", event.getAxisValue(MotionEvent.AXIS_Y));
        sendAxisIfChanged("right_x", event.getAxisValue(MotionEvent.AXIS_Z));
        sendAxisIfChanged("right_y", event.getAxisValue(MotionEvent.AXIS_RZ));
        sendAxisIfChanged("lt", Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
                event.getAxisValue(MotionEvent.AXIS_BRAKE)));
        sendAxisIfChanged("rt", Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
                event.getAxisValue(MotionEvent.AXIS_GAS)));
        float hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X);
        float hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
        sendAxisIfChanged("dpad_left", hatX < -0.5f ? 1f : 0f);
        sendAxisIfChanged("dpad_right", hatX > 0.5f ? 1f : 0f);
        sendAxisIfChanged("dpad_up", hatY < -0.5f ? 1f : 0f);
        sendAxisIfChanged("dpad_down", hatY > 0.5f ? 1f : 0f);
        return true;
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
            case KeyEvent.KEYCODE_BUTTON_A: return "a";
            case KeyEvent.KEYCODE_BUTTON_B: return "b";
            case KeyEvent.KEYCODE_BUTTON_X: return "x";
            case KeyEvent.KEYCODE_BUTTON_Y: return "y";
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
        if (!connected || event.sensor.getType() != Sensor.TYPE_GYROSCOPE) {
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
        sender.close();
        sensors.unregisterListener(this);
        super.onDestroy();
    }
}
