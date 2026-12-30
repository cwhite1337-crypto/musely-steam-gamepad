package com.musely.gamepad;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;
import org.json.JSONException;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;

final class UdpSender {
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private DatagramSocket socket;
    private InetAddress address;
    private String token = "";

    void connect(String host) throws Exception {
        address = InetAddress.getByName(host);
        socket = new DatagramSocket();
    }

    void send(JSONObject packet) {
        if (socket == null || address == null) {
            return;
        }
        if (!token.isEmpty()) {
            try {
                packet.put("token", token);
            } catch (JSONException error) {
                return;
            }
        }

        byte[] data = packet.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        new Thread(() -> {
            try {
                socket.send(new DatagramPacket(data, data.length, address, 38127));
            } catch (Exception ignored) {
                mainHandler.post(() -> {});
            }
        }).start();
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

    void setToken(String value) {
        token = value == null ? "" : value;
    }
}
