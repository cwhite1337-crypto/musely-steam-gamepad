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
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ScrollView;
import android.graphics.Color;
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

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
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
        title.setTextSize(20);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(TEXT);
        title.setLetterSpacing(0.08f);
        layout.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("A second screen for your Steam session");
        subtitle.setTextSize(13);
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
        status.setTextSize(13);
        status.setPadding(0, 10, 0, 6);
        layout.addView(status);

        TextView hint = new TextView(this);
        hint.setText("Connect the G8, then use its buttons and sticks. Phone gyro data is sent automatically.");
        hint.setTextColor(MUTED);
        hint.setTextSize(12);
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
        layout.setPadding(22, 22, 22, 24);
        scroll.addView(layout);

        TextView title = new TextView(this);
        title.setText("MUSELY  /  STEAM COMPANION");
        title.setTextSize(24);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(TEXT);
        title.setLetterSpacing(0.06f);
        layout.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Your second screen for the current Steam session");
        subtitle.setTextSize(13);
        subtitle.setTextColor(MUTED);
        subtitle.setPadding(0, 6, 0, 18);
        layout.addView(subtitle);

        companionStatus = new TextView(this);
        companionStatus.setText("●  Connected to Steam host");
        companionStatus.setTextColor(STEAM_BLUE);
        companionStatus.setTextSize(13);
        companionStatus.setPadding(15, 13, 15, 13);
        companionStatus.setBackground(roundRect(Color.rgb(27, 55, 78), 7));
        layout.addView(companionStatus);

        TextView quickLabel = sectionLabel("QUICK ACCESS");
        quickLabel.setPadding(0, 22, 0, 8);
        layout.addView(quickLabel);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.addView(actionButton("Steam menu\nShift + Tab", "steam_menu"));
        actions.addView(actionButton("Screenshot\nF12", "screenshot"));
        layout.addView(actions);

        TextView toolsLabel = sectionLabel("TOOLBOX");
        toolsLabel.setPadding(0, 20, 0, 8);
        layout.addView(toolsLabel);
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.addView(toolButton("Maps & guides", "Open a guide or map beside your game."));
        tools.addView(toolButton("Timer", "Track a run, puzzle, or cooldown."));
        layout.addView(tools);

        TextView notesLabel = sectionLabel("GAME NOTES");
        notesLabel.setPadding(0, 20, 0, 8);
        layout.addView(notesLabel);
        EditText notes = new EditText(this);
        notes.setHint("Quest step, puzzle code, build idea...");
        notes.setGravity(android.view.Gravity.TOP);
        notes.setMinHeight(150);
        notes.setText(getPreferences(MODE_PRIVATE).getString("steam_notes", ""));
        notes.setTextColor(TEXT);
        notes.setHintTextColor(Color.rgb(117, 130, 143));
        notes.setTextSize(14);
        notes.setPadding(14, 14, 14, 14);
        notes.setBackground(roundRect(Color.rgb(29, 37, 47), 7));
        notes.setOnFocusChangeListener((view, focused) -> {
            if (!focused) {
                getPreferences(MODE_PRIVATE).edit()
                        .putString("steam_notes", notes.getText().toString())
                        .apply();
            }
        });
        layout.addView(notes, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 150));

        TextView timerLabel = sectionLabel("SESSION TIMER");
        timerLabel.setPadding(0, 20, 0, 8);
        layout.addView(timerLabel);
        timerText = new TextView(this);
        timerText.setText("00:00:00");
        timerText.setTextColor(TEXT);
        timerText.setTextSize(26);
        timerText.setTypeface(Typeface.MONOSPACE);
        timerText.setPadding(0, 8, 0, 8);
        timerText.setPadding(15, 12, 15, 4);
        timerText.setBackground(roundRect(Color.rgb(29, 37, 47), 7));
        layout.addView(timerText);
        Button timer = new Button(this);
        timer.setText("Start timer");
        styleSecondaryButton(timer);
        timer.setOnClickListener(view -> toggleTimer(timer));
        layout.addView(timer);

        TextView captureLabel = sectionLabel("SECONDARY WINDOW");
        captureLabel.setPadding(0, 20, 0, 8);
        layout.addView(captureLabel);
        capture = new MjpegView(this, null);
        capture.setMinimumHeight(260);
        capture.setPadding(0, 0, 0, 0);
        capture.setBackground(roundRect(Color.BLACK, 7));
        layout.addView(capture, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 300));
        capture.start("http://" + host.getText().toString().trim() + ":38128/capture.mjpg");

        Button disconnect = new Button(this);
        disconnect.setText("Disconnect from Steam");
        styleSecondaryButton(disconnect);
        disconnect.setOnClickListener(view -> toggleConnection(disconnect));
        layout.addView(disconnect);
        return scroll;
    }

    private Button actionButton(String label, String action) {
        Button button = new Button(this);
        button.setText(label);
        styleSecondaryButton(button);
        button.setTextSize(13);
        button.setGravity(android.view.Gravity.CENTER_VERTICAL);
        button.setPadding(14, 0, 14, 0);
        button.setOnClickListener(view -> {
            sender.sendAction(action);
            companionStatus.setText(label + " sent to Steam");
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, 58, 1.0f);
        params.setMargins(0, 0, 8, 0);
        button.setLayoutParams(params);
        return button;
    }

    private Button toolButton(String label, String message) {
        Button button = new Button(this);
        button.setText(label);
        styleSecondaryButton(button);
        button.setTextSize(13);
        button.setGravity(android.view.Gravity.CENTER_VERTICAL);
        button.setOnClickListener(view -> companionStatus.setText(message));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, 72, 1.0f);
        params.setMargins(0, 0, 8, 0);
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
        label.setTextSize(11);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setLetterSpacing(0.12f);
        label.setPadding(0, 0, 0, 7);
        return label;
    }

    private void styleInput(EditText input) {
        input.setTextColor(TEXT);
        input.setHintTextColor(Color.rgb(117, 130, 143));
        input.setTextSize(15);
        input.setPadding(14, 0, 14, 0);
        input.setBackground(roundRect(SURFACE, 4));
        input.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 50));
    }

    private void stylePrimaryButton(Button button) {
        button.setTextColor(Color.rgb(18, 30, 40));
        button.setTextSize(14);
        button.setAllCaps(false);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setBackground(roundRect(STEAM_BLUE, 4));
    }

    private void styleSecondaryButton(Button button) {
        button.setTextColor(TEXT);
        button.setTextSize(14);
        button.setAllCaps(false);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setBackground(roundRect(Color.rgb(56, 69, 82), 4));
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
