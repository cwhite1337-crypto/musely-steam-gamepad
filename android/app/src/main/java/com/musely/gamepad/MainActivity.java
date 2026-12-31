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
    private static final int SURFACE = Color.rgb(27, 34, 43);
    private static final int TEXT = Color.rgb(235, 235, 235);
    private static final int MUTED = Color.rgb(160, 172, 184);
    private final UdpSender sender = new UdpSender();
    private SensorManager sensors;
    private Sensor gyroscope;
    private Sensor accelerometer;
    private final float[] latestGyro = new float[3];
    private final float[] latestAccel = new float[] {0.0f, 0.0f, 9.81f};
    private TextView status;
    private EditText host;
    private EditText pairCode;
    private MjpegView capture;
    private boolean connected;
    private TextView companionStatus;
    private TextView timerText;
    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private long timerStartedAt;
    private boolean timerRunning;
    private java.io.File latestSavedCapture;
    private final Button[] pageTabs = new Button[4];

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
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(28, 24, 28, 20);
        layout.setBackgroundColor(Color.rgb(23, 29, 37));

        TextView title = new TextView(this);
        title.setText("MUSELY  /  GAMEPAD");
        setTextSize(title, 20);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(TEXT);
        title.setLetterSpacing(0.08f);
        layout.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("A second screen for your Steam session");
        setTextSize(subtitle, 13);
        subtitle.setTextColor(MUTED);
        subtitle.setPadding(0, 5, 0, 22);
        layout.addView(subtitle);

        TextView pairingTitle = sectionLabel("PAIR YOUR PHONE");
        layout.addView(pairingTitle);

        host = new EditText(this);
        host.setHint("Bridge IP address");
        host.setSingleLine(true);
        styleInput(host);
        layout.addView(host);

        pairCode = new EditText(this);
        pairCode.setHint("Six-digit pairing code");
        pairCode.setSingleLine(true);
        pairCode.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        styleInput(pairCode);
        layout.addView(pairCode);

        Button discover = new Button(this);
        discover.setText("Find bridge on this network");
        styleSecondaryButton(discover);
        discover.setOnClickListener(view -> discoverBridge());
        layout.addView(discover);

        Button pair = new Button(this);
        pair.setText("Pair with bridge");
        stylePrimaryButton(pair);
        pair.setOnClickListener(view -> pairWithBridge(pairCode.getText().toString().trim()));
        layout.addView(pair);

        TextView connectionTitle = sectionLabel("CONNECTION");
        connectionTitle.setPadding(0, 20, 0, 0);
        layout.addView(connectionTitle);

        Button connect = new Button(this);
        connect.setText("Connect");
        styleSecondaryButton(connect);
        connect.setOnClickListener(view -> toggleConnection(connect));
        layout.addView(connect);

        status = new TextView(this);
        status.setText("Not connected");
        status.setTextColor(STEAM_BLUE);
        setTextSize(status, 13);
        status.setPadding(0, 10, 0, 6);
        layout.addView(status);

        TextView hint = new TextView(this);
        hint.setText("Connect the G8, then use its buttons and sticks. Phone gyro data is sent automatically.");
        hint.setTextColor(MUTED);
        setTextSize(hint, 12);
        hint.setPadding(0, 0, 0, 12);
        layout.addView(hint);

        capture = new MjpegView(this, null);
        capture.setMinimumHeight(360);
        layout.addView(capture, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1.0f));

        layout.setFocusableInTouchMode(true);
        layout.requestFocus();
        String savedToken = getPreferences(MODE_PRIVATE).getString("bridge_token", "");
        String savedHost = getPreferences(MODE_PRIVATE).getString("bridge_host", "");
        host.setText(savedHost);
        sender.setToken(savedToken);
        return layout;
    }

    private void connectSavedBridge() {
        if (connected || senderTokenMissing() || host == null
                || host.getText().toString().trim().isEmpty()) {
            return;
        }
        connectBridge();
    }

    private View createCompanionLayout() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(23, 29, 37));
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(24, 20, 24, 24);
        scroll.addView(layout);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("MUSELY");
        setTextSize(title, 22);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(TEXT);
        title.setLetterSpacing(0.12f);
        topBar.addView(title, new LinearLayout.LayoutParams(0, 116, 1.0f));
        TextView hostBadge = new TextView(this);
        hostBadge.setText("CONNECTED");
        setTextSize(hostBadge, 12);
        hostBadge.setTextColor(STEAM_BLUE);
        hostBadge.setGravity(android.view.Gravity.CENTER);
        hostBadge.setPadding(10, 0, 10, 0);
        hostBadge.setBackground(roundRect(Color.rgb(27, 55, 78), 5));
        topBar.addView(hostBadge, new LinearLayout.LayoutParams(-2, 72));
        layout.addView(topBar);

        companionStatus = new TextView(this);
        companionStatus.setText("G8 connected  •  gyro active  •  ready for your game");
        companionStatus.setTextColor(STEAM_BLUE);
        setTextSize(companionStatus, 13);
        companionStatus.setPadding(20, 20, 20, 20);
        companionStatus.setBackground(roundRect(Color.rgb(27, 55, 78), 7));
        layout.addView(companionStatus);

        ViewFlipper pages = new ViewFlipper(this);
        pages.setAnimateFirstView(false);
        pages.addView(createHomePage());
        pages.addView(createNotesPage());
        pages.addView(createToolsPage());
        pages.addView(createControllerPage());

        LinearLayout navigation = new LinearLayout(this);
        navigation.setPadding(0, 24, 0, 20);
        navigation.addView(pageButton("HOME", 0, pages));
        navigation.addView(pageButton("NOTES", 1, pages));
        navigation.addView(pageButton("TOOLS", 2, pages));
        navigation.addView(pageButton("CONTROLLER", 3, pages));
        layout.addView(navigation);
        layout.addView(pages, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        return scroll;
    }

    private View createHomePage() {
        LinearLayout page = pageLayout();
        page.addView(sectionLabel("QUICK ACCESS"));
        LinearLayout rowOne = gridRow();
        addGridButton(rowOne, actionButton("STEAM MENU\nSHIFT + TAB", "steam_menu"));
        addGridButton(rowOne, actionButton("SCREENSHOT\nF12", "screenshot"));
        page.addView(rowOne, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        LinearLayout rowTwo = gridRow();
        addGridButton(rowTwo, toolButton("CAPTURE\nINSTANT REPLAY", "Capture controls are ready."));
        addGridButton(rowTwo, toolButton("GUIDES\nMAPS & WIKIS", "Open a guide or map beside your game."));
        page.addView(rowTwo, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        return page;
    }

    private View createNotesPage() {
        LinearLayout page = pageLayout();
        page.addView(sectionLabel("GAME NOTES"));
        TextView hint = new TextView(this);
        hint.setText("Saved locally for this game session");
        hint.setTextColor(MUTED);
        setTextSize(hint, 13);
        page.addView(hint);
        EditText notes = new EditText(this);
        notes.setHint("Quest step, puzzle code, build idea...");
        notes.setGravity(android.view.Gravity.TOP);
        notes.setText(getPreferences(MODE_PRIVATE).getString("steam_notes", ""));
        notes.setTextColor(TEXT);
        notes.setHintTextColor(Color.rgb(117, 130, 143));
        setTextSize(notes, 16);
        notes.setPadding(16, 16, 16, 16);
        notes.setBackground(roundRect(Color.rgb(29, 37, 47), 7));
        page.addView(notes, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        Button save = new Button(this);
        save.setText("SAVE NOTE");
        styleSecondaryButton(save);
        save.setOnClickListener(view -> {
            getPreferences(MODE_PRIVATE).edit()
                    .putString("steam_notes", notes.getText().toString()).apply();
            companionStatus.setText("Game note saved on this phone");
        });
        page.addView(save);
        return page;
    }

    private View createToolsPage() {
        LinearLayout page = pageLayout();
        page.addView(sectionLabel("TOOLS"));
        addFlexiblePageButton(page, toolButton("MAPS & GUIDES", "Open a guide or map beside your game."));
        addFlexiblePageButton(page, toolButton("CAPTURE WINDOW", "Capture controls are ready."));
        page.addView(sectionLabel("SESSION TIMER"));
        timerText = new TextView(this);
        timerText.setText("00:00:00");
        timerText.setTextColor(TEXT);
        setTextSize(timerText, 30);
        timerText.setTypeface(Typeface.MONOSPACE);
        timerText.setGravity(android.view.Gravity.CENTER);
        timerText.setBackground(roundRect(Color.rgb(29, 37, 47), 7));
        page.addView(timerText, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        Button timer = new Button(this);
        timer.setText("START TIMER");
        styleSecondaryButton(timer);
        timer.setOnClickListener(view -> toggleTimer(timer));
        page.addView(timer);
        return page;
    }

    private View createControllerPage() {
        LinearLayout page = pageLayout();
        page.addView(sectionLabel("GALILEO G8"));
        TextView state = new TextView(this);
        state.setText("CONNECTED\nGyro active\nInput forwarding ready");
        state.setTextColor(TEXT);
        setTextSize(state, 20);
        state.setPadding(20, 20, 20, 20);
        state.setBackground(roundRect(Color.rgb(29, 37, 47), 7));
        page.addView(state, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        addFlexiblePageButton(page, toolButton(
                "GYRO STATUS", "Phone gyro forwarding is active.", this::showGyroStatus));
        addFlexiblePageButton(page, toolButton(
                "BUTTON MAPPING", "Showing controls forwarded to Steam.", this::showButtonMapping));
        Button disconnect = new Button(this);
        disconnect.setText("DISCONNECT");
        styleSecondaryButton(disconnect);
        disconnect.setOnClickListener(view -> toggleConnection(disconnect));
        page.addView(disconnect);
        return page;
    }

    private LinearLayout pageLayout() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, 14, 0, 14);
        page.setLayoutParams(new ViewFlipper.LayoutParams(-1, -1));
        return page;
    }

    private void addFlexiblePageButton(LinearLayout page, Button button) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, 0, 1.0f);
        params.setMargins(0, 0, 0, 14);
        button.setLayoutParams(params);
        page.addView(button);
    }

    private LinearLayout gridRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 0, 0, 14);
        return row;
    }

    private void addGridButton(LinearLayout row, Button button) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1.0f);
        params.setMargins(0, 0, 14, 0);
        button.setLayoutParams(params);
        row.addView(button);
    }

    private Button pageButton(String label, int page, ViewFlipper pages) {
        Button button = new Button(this);
        button.setText(label);
        setTextSize(button, 12);
        button.setAllCaps(false);
        button.setGravity(android.view.Gravity.CENTER);
        button.setPadding(12, 0, 12, 0);
        pageTabs[page] = button;
        button.setOnClickListener(view -> {
            pages.setDisplayedChild(page);
            updatePageSelection(page);
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, 92, 1.0f);
        params.setMargins(0, 0, 8, 0);
        button.setLayoutParams(params);
        updatePageSelection(0);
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
            tab.setBackground(roundRect(
                    selected ? Color.rgb(45, 93, 128) : Color.rgb(29, 37, 47), 5));
        }
    }

    private Button actionButton(String label, String action) {
        Button button = new Button(this);
        button.setText(label);
        styleSecondaryButton(button);
        button.setBackground(roundRect(Color.rgb(42, 55, 69), 7));
        setTextSize(button, 11);
        button.setTextColor(Color.WHITE);
        button.setGravity(android.view.Gravity.CENTER);
        button.setPadding(14, 0, 14, 0);
        button.setOnClickListener(view -> {
            if ("screenshot".equals(action)) {
                showScreenshotPanel();
            } else {
                sender.sendAction(action);
                companionStatus.setText(label + " sent to Steam");
            }
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, 112);
        params.setMargins(0, 0, 0, 14);
        button.setLayoutParams(params);
        return button;
    }

    private Button toolButton(String label, String message) {
        Runnable action;
        if (label.startsWith("GUIDES") || label.startsWith("MAPS")) {
            action = this::loadCurrentGameGuides;
        } else if (label.startsWith("CAPTURE")) {
            action = () -> showCapturePanel("Instant Replay", true);
        } else {
            action = () -> companionStatus.setText(message);
        }
        return toolButton(label, message, action);
    }

    private Button toolButton(String label, String message, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        styleSecondaryButton(button);
        button.setBackground(roundRect(Color.rgb(31, 40, 50), 7));
        setTextSize(button, 11);
        button.setTextColor(Color.WHITE);
        button.setGravity(android.view.Gravity.CENTER);
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, 94);
        params.setMargins(0, 0, 0, 14);
        button.setLayoutParams(params);
        return button;
    }

    private void showGyroStatus() {
        Dialog dialog = new Dialog(this);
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
        Dialog dialog = new Dialog(this);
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
        String bridgeHost = host == null ? "" : host.getText().toString().trim();
        if (bridgeHost.isEmpty()) {
            showGuidePanel("https://steamcommunity.com", "Steam Community");
            return;
        }
        companionStatus.setText("Finding the current Steam game...");
        new Thread(() -> {
            try {
                HttpURLConnection connection = (HttpURLConnection) new URL(
                        "http://" + bridgeHost + ":38129/api/session").openConnection();
                connection.setConnectTimeout(2500);
                connection.setReadTimeout(2500);
                connection.connect();
                StringBuilder body = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        body.append(line);
                    }
                } finally {
                    connection.disconnect();
                }
                JSONObject session = new JSONObject(body.toString());
                String name = session.optString("name", "Steam Community");
                String guideUrl = session.optString(
                        "guide_url", "https://steamcommunity.com");
                runOnUiThread(() -> showGuidePanel(guideUrl, name));
            } catch (Exception error) {
                runOnUiThread(() -> showGuidePanel(
                        "https://steamcommunity.com", "Steam Community"));
            }
        }).start();
    }

    private void showGuidePanel(String guideUrl, String gameName) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout shell = dialogShell("GUIDES  /  " + gameName.toUpperCase());

        WebView browser = new WebView(this);
        WebSettings settings = browser.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        browser.setBackgroundColor(Color.rgb(23, 29, 37));
        browser.loadUrl(guideUrl);
        shell.addView(browser, new LinearLayout.LayoutParams(-1, 0, 1.0f));

        Button close = new Button(this);
        close.setText("CLOSE GUIDES");
        styleSecondaryButton(close);
        close.setOnClickListener(view -> dialog.dismiss());
        shell.addView(close, new LinearLayout.LayoutParams(-1, 90));

        dialog.setContentView(shell);
        dialog.setOnDismissListener(ignored -> browser.destroy());
        showFullscreenDialog(dialog);
    }

    private void showCapturePanel(String title, boolean replay) {
        Dialog dialog = new Dialog(this);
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

        String bridgeHost = host == null ? "" : host.getText().toString().trim();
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
                replayVideo.setVideoURI(Uri.parse(
                        "http://" + bridgeHost + ":38128/replay/playback?seconds=30"));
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
                livePreview.start("http://" + bridgeHost + ":38128/capture.mjpg");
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

    private void sendReplayState(String bridgeHost, boolean paused, int positionMs) {
        new Thread(() -> {
            try {
                HttpURLConnection connection = (HttpURLConnection) new URL(
                        "http://" + bridgeHost + ":38128/replay/state").openConnection();
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);
                connection.setConnectTimeout(2000);
                connection.setReadTimeout(2000);
                byte[] body = ("{\"paused\":" + paused
                        + ",\"position\":" + (positionMs / 1000.0) + "}").getBytes();
                connection.setFixedLengthStreamingMode(body.length);
                connection.setRequestProperty("Content-Type", "application/json");
                connection.connect();
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(body);
                }
                connection.getResponseCode();
                connection.disconnect();
            } catch (Exception ignored) {
                // Playback remains local if the host state endpoint is unavailable.
            }
        }).start();
    }

    private void showScreenshotPanel() {
        Dialog dialog = new Dialog(this);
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

        String bridgeHost = host == null ? "" : host.getText().toString().trim();
        if (bridgeHost.isEmpty()) {
            state.setText("Connect to a bridge before requesting a screenshot.");
            return;
        }
        new Thread(() -> {
            try {
                HttpURLConnection capture = (HttpURLConnection) new URL(
                        "http://" + bridgeHost + ":38129/api/screenshot").openConnection();
                capture.setRequestMethod("POST");
                capture.setDoOutput(true);
                capture.setConnectTimeout(3000);
                capture.setReadTimeout(15000);
                capture.connect();
                if (capture.getResponseCode() >= 300) {
                    throw new IllegalStateException("Screenshot capture failed");
                }
                capture.disconnect();

                HttpURLConnection download = (HttpURLConnection) new URL(
                        "http://" + bridgeHost + ":38129/api/screenshot/latest")
                        .openConnection();
                download.setConnectTimeout(3000);
                download.connect();
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                try (java.io.InputStream input = download.getInputStream()) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        bytes.write(buffer, 0, count);
                    }
                } finally {
                    download.disconnect();
                }
                capturedBytes[0] = bytes.toByteArray();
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
                runOnUiThread(() -> state.setText(
                        "Screenshot failed. Check the host display capture permission."));
            }
        }).start();
    }

    private void saveCurrentHostCapture(String prefix, Button saveButton) {
        String bridgeHost = host == null ? "" : host.getText().toString().trim();
        new Thread(() -> {
            try {
                if ("replay".equals(prefix)) {
                    HttpURLConnection download = (HttpURLConnection) new URL(
                            "http://" + bridgeHost + ":38128/replay/export?seconds=30")
                            .openConnection();
                    download.setConnectTimeout(3000);
                    download.setReadTimeout(45000);
                    download.connect();
                    if (download.getResponseCode() >= 300) {
                        throw new IllegalStateException("Replay export failed");
                    }
                    java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                    try (java.io.InputStream input = download.getInputStream()) {
                        byte[] buffer = new byte[8192];
                        int count;
                        while ((count = input.read(buffer)) != -1) {
                            bytes.write(buffer, 0, count);
                        }
                    } finally {
                        download.disconnect();
                    }
                    latestSavedCapture = saveBytesToPhone(
                            bytes.toByteArray(), prefix, ".mp4");
                    runOnUiThread(() -> saveButton.setText(
                            latestSavedCapture == null ? "SAVE FAILED" : "SAVED REPLAY"));
                    return;
                }
                HttpURLConnection capture = (HttpURLConnection) new URL(
                        "http://" + bridgeHost + ":38129/api/screenshot").openConnection();
                capture.setRequestMethod("POST");
                capture.setDoOutput(true);
                capture.setConnectTimeout(3000);
                capture.setReadTimeout(15000);
                capture.connect();
                if (capture.getResponseCode() >= 300) {
                    throw new IllegalStateException("Capture failed");
                }
                capture.disconnect();
                HttpURLConnection download = (HttpURLConnection) new URL(
                        "http://" + bridgeHost + ":38129/api/screenshot/latest")
                        .openConnection();
                download.connect();
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                try (java.io.InputStream input = download.getInputStream()) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        bytes.write(buffer, 0, count);
                    }
                } finally {
                    download.disconnect();
                }
                latestSavedCapture = saveBytesToPhone(bytes.toByteArray(), prefix);
                runOnUiThread(() -> saveButton.setText(
                        latestSavedCapture == null ? "SAVE FAILED" : "SAVED SCREENSHOT"));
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

    private Button navButton(String label, String message) {
        Button button = new Button(this);
        button.setText(label);
        setTextSize(button, 10);
        button.setTextColor(label.equals("PLAY") ? TEXT : MUTED);
        button.setAllCaps(false);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setBackground(roundRect(
                label.equals("PLAY") ? Color.rgb(45, 93, 128) : Color.rgb(29, 37, 47), 4));
        button.setOnClickListener(view -> companionStatus.setText(message));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, 42, 1.0f);
        params.setMargins(0, 0, 6, 0);
        button.setLayoutParams(params);
        return button;
    }

    private void toggleTimer(Button button) {
        if (timerRunning) {
            timerRunning = false;
            button.setText("Start timer");
            return;
        }
        timerRunning = true;
        timerStartedAt = System.currentTimeMillis();
        button.setText("Stop timer");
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
                String discoveredCode = info.optString("pairing_code", "");
                runOnUiThread(() -> {
                    host.setText(discoveredHost);
                    getPreferences(MODE_PRIVATE).edit()
                            .putString("bridge_host", discoveredHost)
                            .apply();
                    if (!discoveredCode.isEmpty()) {
                        pairCode.setText(discoveredCode);
                    }
                    status.setText("Found " + info.optString("name", "Musely bridge"));
                });
            } catch (Exception error) {
                runOnUiThread(() -> status.setText(
                        "Bridge not found. Check Wi-Fi and firewall UDP 38130."));
            }
        }).start();
    }

    private TextView sectionLabel(String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(STEAM_BLUE);
        setTextSize(label, 9);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setLetterSpacing(0.1f);
        label.setPadding(0, 0, 0, 7);
        return label;
    }

    private void styleInput(EditText input) {
        input.setTextColor(TEXT);
        input.setHintTextColor(Color.rgb(117, 130, 143));
        setTextSize(input, 15);
        input.setPadding(14, 0, 14, 0);
        input.setBackground(roundRect(SURFACE, 4));
        input.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 50));
    }

    private void stylePrimaryButton(Button button) {
        button.setTextColor(Color.rgb(18, 30, 40));
        setTextSize(button, 14);
        button.setAllCaps(false);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setBackground(roundRect(STEAM_BLUE, 4));
    }

    private void styleSecondaryButton(Button button) {
        button.setTextColor(Color.WHITE);
        setTextSize(button, 11);
        button.setAllCaps(false);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setBackground(roundRect(Color.rgb(56, 69, 82), 4));
        button.setGravity(android.view.Gravity.CENTER);
        button.setAlpha(1.0f);
        button.setPadding(14, 0, 14, 0);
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
            sender.close();
            sensors.unregisterListener(this);
            if (capture != null) {
                capture.stop();
            }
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
                    "app_version", "0.1.7"));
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

    private boolean senderTokenMissing() {
        return getPreferences(MODE_PRIVATE).getString("bridge_token", "").isEmpty();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (connected && event.getAction() != KeyEvent.ACTION_MULTIPLE) {
            String control = controlForKey(event.getKeyCode());
            if (control != null) {
                sendButton(control, event.getAction() == KeyEvent.ACTION_DOWN);
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (connected && (event.getSource() & InputDevice.SOURCE_JOYSTICK) != 0
                && event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            sendAxis("left_x", event.getAxisValue(MotionEvent.AXIS_X));
            sendAxis("left_y", event.getAxisValue(MotionEvent.AXIS_Y));
            sendAxis("right_x", event.getAxisValue(MotionEvent.AXIS_Z));
            sendAxis("right_y", event.getAxisValue(MotionEvent.AXIS_RZ));
        }
        return super.dispatchGenericMotionEvent(event);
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
