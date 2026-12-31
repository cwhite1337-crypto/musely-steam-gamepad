package com.musely.gamepad;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Finds and downloads new app builds from this project's GitHub releases.
 * The APK is checked against the SHA256SUMS.txt published next to it; Android
 * then refuses it unless it is signed with the same key as the installed app.
 */
final class AppUpdater {
    static final String REPO = "cwhite1337-crypto/musely-steam-gamepad";
    private static final String RELEASES_URL =
            "https://api.github.com/repos/" + REPO + "/releases?per_page=10";
    private static final String DOWNLOAD_PREFIX =
            "https://github.com/" + REPO + "/releases/download/";
    private static final int MAX_APK_BYTES = 60 * 1024 * 1024;

    static final class Release {
        String version = "";
        boolean prerelease;
        String notes = "";
        String pageUrl = "";
        String apkName = "";
        String apkUrl = "";
        String sumsUrl = "";
    }

    private AppUpdater() {
    }

    static int[] parseVersion(String value) {
        String[] parts = value.trim().replaceFirst("^v", "").split("-")[0].split("\\.");
        int[] numbers = new int[3];
        for (int i = 0; i < 3 && i < parts.length; i++) {
            try {
                numbers[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException ignored) {
                return new int[3];
            }
        }
        return numbers;
    }

    static boolean isNewer(String candidate, String current) {
        int[] a = parseVersion(candidate);
        int[] b = parseVersion(current);
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) {
                return a[i] > b[i];
            }
        }
        return false;
    }

    /** The newest published release that ships an APK, or null. */
    static Release latest() throws Exception {
        JSONArray releases = new JSONArray(new String(
                get(RELEASES_URL, 256 * 1024), StandardCharsets.UTF_8));
        Release best = null;
        for (int i = 0; i < releases.length(); i++) {
            JSONObject json = releases.getJSONObject(i);
            if (json.optBoolean("draft")) {
                continue;
            }
            Release release = new Release();
            release.version = json.optString("tag_name").replaceFirst("^v", "");
            release.prerelease = json.optBoolean("prerelease");
            release.notes = json.optString("body");
            release.pageUrl = json.optString("html_url");
            JSONArray assets = json.optJSONArray("assets");
            for (int j = 0; assets != null && j < assets.length(); j++) {
                JSONObject asset = assets.getJSONObject(j);
                String name = asset.optString("name");
                String url = asset.optString("browser_download_url");
                if (name.startsWith("MuselyCompanion-Android-") && name.endsWith(".apk")) {
                    release.apkName = name;
                    release.apkUrl = url;
                } else if (name.equals("SHA256SUMS.txt")) {
                    release.sumsUrl = url;
                }
            }
            if (!release.apkUrl.isEmpty()
                    && (best == null || isNewer(release.version, best.version))) {
                best = release;
            }
        }
        return best;
    }

    static String expectedSum(String sums, String name) {
        for (String line : sums.split("\n")) {
            String[] parts = line.trim().split("\\s+");
            if (parts.length == 2 && parts[1].replaceFirst("^\\*", "").equals(name)) {
                return parts[0].toLowerCase(java.util.Locale.ROOT);
            }
        }
        return null;
    }

    static String sha256(byte[] data) throws Exception {
        StringBuilder hex = new StringBuilder();
        for (byte value : MessageDigest.getInstance("SHA-256").digest(data)) {
            hex.append(String.format("%02x", value));
        }
        return hex.toString();
    }

    /** Downloads the APK into {@code directory} and returns it only if its checksum matches. */
    static File download(Release release, File directory) throws Exception {
        if (release.sumsUrl.isEmpty()) {
            throw new IOException("Release has no SHA256SUMS.txt, so it can't be verified");
        }
        byte[] apk = get(release.apkUrl, MAX_APK_BYTES);
        String sums = new String(get(release.sumsUrl, 64 * 1024), StandardCharsets.UTF_8);
        String expected = expectedSum(sums, release.apkName);
        if (expected == null || !expected.equals(sha256(apk))) {
            throw new IOException("Checksum mismatch; the download was discarded");
        }
        directory.mkdirs();
        File target = new File(directory, release.apkName);
        try (FileOutputStream output = new FileOutputStream(target)) {
            output.write(apk);
        }
        return target;
    }

    private static byte[] get(String url, int limit) throws IOException {
        if (!url.startsWith("https://api.github.com/") && !url.startsWith(DOWNLOAD_PREFIX)) {
            throw new IOException("Refusing to download from outside the project's releases");
        }
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent", "MuselyGamepad");
        connection.setRequestProperty("Accept", "application/vnd.github+json");
        try {
            if (connection.getResponseCode() >= 300) {
                throw new IOException("GitHub returned HTTP " + connection.getResponseCode());
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (InputStream input = connection.getInputStream()) {
                byte[] buffer = new byte[16384];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    bytes.write(buffer, 0, count);
                    if (bytes.size() > limit) {
                        throw new IOException("Download is larger than expected");
                    }
                }
            }
            return bytes.toByteArray();
        } finally {
            connection.disconnect();
        }
    }
}
