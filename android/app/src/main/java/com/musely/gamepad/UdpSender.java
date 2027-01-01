package com.musely.gamepad;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;
import org.json.JSONException;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

final class UdpSender {
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private DatagramSocket socket;
    private InetAddress address;
    private static final byte[] MAGIC = {'M', 'G', '2'};
    // A single worker keeps packets in order and avoids a thread per packet.
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AtomicLong counter = new AtomicLong();
    private byte[] keyId;
    private SecretKeySpec key;

    void connect(String host) throws Exception {
        address = InetAddress.getByName(host);
        socket = new DatagramSocket();
    }

    void send(JSONObject packet) {
        if (socket == null || address == null) {
            return;
        }
        SecretKeySpec activeKey = key;
        byte[] activeId = keyId;
        if (activeKey == null || activeId == null) {
            return;
        }
        byte[] data;
        try {
            data = seal(activeKey, activeId, packet.toString().getBytes(
                    java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception error) {
            return;
        }
        DatagramSocket activeSocket = socket;
        InetAddress activeAddress = address;
        worker.execute(() -> {
            try {
                activeSocket.send(new DatagramPacket(data, data.length, activeAddress, 38127));
            } catch (Exception ignored) {
                mainHandler.post(() -> {});
            }
        });
    }

    private byte[] seal(SecretKeySpec activeKey, byte[] activeId, byte[] plaintext)
            throws Exception {
        long value = counter.incrementAndGet();
        ByteBuffer header = ByteBuffer.allocate(MAGIC.length + 8 + 8);
        header.put(MAGIC).put(activeId).putLong(value);
        byte[] aad = header.array();
        byte[] nonce = new byte[12];
        ByteBuffer.wrap(nonce, 4, 8).putLong(value);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, activeKey, new GCMParameterSpec(128, nonce));
        cipher.updateAAD(aad);
        byte[] sealed = cipher.doFinal(plaintext);
        byte[] out = new byte[aad.length + sealed.length];
        System.arraycopy(aad, 0, out, 0, aad.length);
        System.arraycopy(sealed, 0, out, aad.length, sealed.length);
        return out;
    }

    void sendAction(String action) {
        send(json(
                "type", "action",
                "action", action,
                "timestamp", System.currentTimeMillis() / 1000.0));
    }

    static JSONObject json(Object... values) {
        if (values.length % 2 != 0) {
            throw new IllegalArgumentException("JSON values must be key/value pairs");
        }
        JSONObject packet = new JSONObject();
        try {
            for (int index = 0; index < values.length; index += 2) {
                packet.put((String) values[index], values[index + 1]);
            }
        } catch (JSONException error) {
            throw new IllegalStateException("Unable to create packet", error);
        }
        return packet;
    }

    void close() {
        if (socket != null) {
            socket.close();
            socket = null;
        }
        address = null;
    }

    /** Keys come from pairing; the counter starts at the clock so it never repeats across runs. */
    void setKey(String keyIdHex, String keyHex) {
        if (keyIdHex == null || keyHex == null || keyIdHex.isEmpty() || keyHex.isEmpty()) {
            keyId = null;
            key = null;
            return;
        }
        keyId = fromHex(keyIdHex);
        key = new SecretKeySpec(fromHex(keyHex), "AES");
        counter.set(System.currentTimeMillis() << 20);
    }

    private static byte[] fromHex(String hex) {
        byte[] out = new byte[hex.length() / 2];
        for (int index = 0; index < out.length; index++) {
            out[index] = (byte) Integer.parseInt(hex.substring(index * 2, index * 2 + 2), 16);
        }
        return out;
    }
}
