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

import org.json.JSONObject;

public final class MainActivity extends Activity implements SensorEventListener {
    private final UdpSender sender = new UdpSender();
    private SensorManager sensors;
    private Sensor gyroscope;
    private TextView status;
    private EditText host;
    private MjpegView capture;
    private boolean connected;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(createLayout());
        sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
        gyroscope = sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
    }

    private View createLayout() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 32, 32, 32);

        TextView title = new TextView(this);
        title.setText("Musely Gamepad");
        title.setTextSize(24);
        layout.addView(title);

        host = new EditText(this);
        host.setHint("Ubuntu bridge IP address");
        host.setSingleLine(true);
        layout.addView(host);

        Button connect = new Button(this);
        connect.setText("Connect");
        connect.setOnClickListener(view -> toggleConnection(connect));
        layout.addView(connect);

        status = new TextView(this);
        status.setText("Not connected");
        layout.addView(status);

        TextView hint = new TextView(this);
        hint.setText("Connect the G8, then use its buttons and sticks. Phone gyro data is sent automatically.");
        layout.addView(hint);

        capture = new MjpegView(this, null);
        capture.setMinimumHeight(360);
        layout.addView(capture, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1.0f));

        layout.setFocusableInTouchMode(true);
        layout.requestFocus();
        return layout;
    }

    private void toggleConnection(Button button) {
        if (connected) {
            connected = false;
            sender.close();
            sensors.unregisterListener(this);
            capture.stop();
            button.setText("Connect");
            status.setText("Not connected");
            return;
        }

        try {
            sender.connect(host.getText().toString().trim());
            connected = true;
            sender.send(UdpSender.json(
                    "type", "hello",
                    "device", "android",
                    "app_version", "0.1.0"));
            if (gyroscope != null) {
                sensors.registerListener(this, gyroscope, SensorManager.SENSOR_DELAY_GAME);
            }
            capture.start("http://" + host.getText().toString().trim() + ":38128/capture.mjpg");
            button.setText("Disconnect");
            status.setText("Connected to " + host.getText().toString().trim() + ":38127");
        } catch (Exception error) {
            status.setText("Unable to connect: " + error.getMessage());
        }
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
        if (!connected || event.sensor.getType() != Sensor.TYPE_GYROSCOPE) {
            return;
        }
        sender.send(UdpSender.json(
                "type", "motion",
                "gyro", vector(event.values),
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
