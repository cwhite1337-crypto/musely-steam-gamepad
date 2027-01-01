package com.musely.gamepad;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.AttributeSet;
import android.widget.ImageView;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

final class MjpegView extends ImageView {
    private volatile boolean running;
    private Thread reader;

    MjpegView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setScaleType(ScaleType.FIT_CENTER);
        setBackgroundColor(0xff000000);
    }

    void start(String streamUrl, String token, String pin) {
        stop();
        running = true;
        reader = new Thread(() -> readStream(streamUrl, token, pin), "mjpeg-reader");
        reader.start();
    }

    void stop() {
        running = false;
        if (reader != null) {
            reader.interrupt();
            reader = null;
        }
    }

    private void readStream(String streamUrl, String token, String pin) {
        HttpURLConnection connection = null;
        try {
            connection = BridgeTls.open(streamUrl, pin);
            if (token != null && !token.isEmpty()) {
                connection.setRequestProperty("Authorization", "Bearer " + token);
            }
            connection.setConnectTimeout(3000);
            connection.setReadTimeout(0);
            connection.connect();
            try (BufferedInputStream input = new BufferedInputStream(connection.getInputStream())) {
                ByteArrayOutputStream frame = null;
                int previous = -1;
                int current;
                while (running && (current = input.read()) != -1) {
                    if (frame == null) {
                        if (previous == 0xff && current == 0xd8) {
                            frame = new ByteArrayOutputStream();
                            frame.write(0xff);
                            frame.write(0xd8);
                        }
                    } else {
                        frame.write(current);
                        if (previous == 0xff && current == 0xd9) {
                            byte[] jpeg = frame.toByteArray();
                            Bitmap bitmap = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length);
                            if (bitmap != null) {
                                post(() -> setImageBitmap(bitmap));
                            }
                            frame = null;
                        }
                    }
                    previous = current;
                }
            }
        } catch (Exception ignored) {
            // The stream can disappear when the selected window closes.
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }
}
