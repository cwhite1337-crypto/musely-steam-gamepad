package com.musely.gamepad;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;

/** Short synthesized UI sounds (click, page change, toggle), generated at runtime. */
final class UiSounds {
    private static final int RATE = 22050;
    private final SoundPool pool;
    private int click;
    private int page;
    private int toggle;

    UiSounds(Context context) {
        pool = new SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .build();
        click = load(context, "click", new double[][] {{1500, 0.030}}, 0.35);
        page = load(context, "page", new double[][] {{620, 0.045}, {930, 0.070}}, 0.35);
        toggle = load(context, "toggle", new double[][] {{880, 0.035}, {1320, 0.050}}, 0.35);
    }

    void click() {
        pool.play(click, 1f, 1f, 1, 0, 1f);
    }

    void page() {
        pool.play(page, 1f, 1f, 1, 0, 1f);
    }

    void toggle() {
        pool.play(toggle, 1f, 1f, 1, 0, 1f);
    }

    void release() {
        pool.release();
    }

    private int load(Context context, String name, double[][] notes, double volume) {
        try {
            File file = new File(context.getCacheDir(), "ui-" + name + ".wav");
            ByteArrayOutputStream pcm = new ByteArrayOutputStream();
            for (double[] note : notes) {
                int samples = (int) (RATE * note[1]);
                for (int i = 0; i < samples; i++) {
                    double t = (double) i / samples;
                    double envelope = Math.min(1.0, i / 40.0) * Math.pow(1.0 - t, 2.0);
                    double value = Math.sin(2 * Math.PI * note[0] * i / RATE) * envelope * volume;
                    short sample = (short) (value * Short.MAX_VALUE);
                    pcm.write(sample & 0xff);
                    pcm.write((sample >> 8) & 0xff);
                }
            }
            byte[] data = pcm.toByteArray();
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(header(data.length));
                out.write(data);
            }
            return pool.load(file.getAbsolutePath(), 1);
        } catch (Exception error) {
            return 0;
        }
    }

    private static byte[] header(int dataLength) {
        java.nio.ByteBuffer buffer = java.nio.ByteBuffer.allocate(44)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        buffer.put("RIFF".getBytes()).putInt(36 + dataLength).put("WAVE".getBytes());
        buffer.put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1);
        buffer.putInt(RATE).putInt(RATE * 2).putShort((short) 2).putShort((short) 16);
        buffer.put("data".getBytes()).putInt(dataLength);
        return buffer.array();
    }
}
