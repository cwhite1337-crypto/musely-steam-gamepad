package com.musely.gamepad;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/** HTTPS to the bridge, trusting only the certificate pinned when the phone paired. */
final class BridgeTls {
    static final int HTTP_PORT = 38129;
    static final int TLS_PORT = 38131;

    private static final HostnameVerifier ANY_HOST = (host, session) -> true;
    private static final AtomicReference<String> seenFingerprint = new AtomicReference<>("");
    private static SSLSocketFactory cachedFactory;
    private static String cachedPin;

    private BridgeTls() {
    }

    /** Maps the bridge's legacy plain URL to its encrypted port. */
    static String secureUrl(String url) {
        if (url.startsWith("http://") && url.contains(":" + HTTP_PORT + "/")) {
            return "https://" + url.substring(7).replace(":" + HTTP_PORT + "/", ":" + TLS_PORT + "/");
        }
        return url;
    }

    /**
     * Opens a connection that is only accepted if the server certificate matches the pin.
     * With an empty pin the certificate is accepted and remembered, which is only for pairing.
     */
    static HttpURLConnection open(String url, String pin) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(secureUrl(url)).openConnection();
        if (connection instanceof HttpsURLConnection) {
            HttpsURLConnection secure = (HttpsURLConnection) connection;
            secure.setSSLSocketFactory(factory(pin));
            secure.setHostnameVerifier(ANY_HOST);
        }
        return connection;
    }

    static String lastSeenFingerprint() {
        return seenFingerprint.get();
    }

    // One factory per pin keeps TLS sessions and pooled connections reusable.
    private static synchronized SSLSocketFactory factory(String pin) throws IOException {
        String wanted = pin == null ? "" : pin;
        if (cachedFactory != null && wanted.equals(cachedPin)) {
            return cachedFactory;
        }
        try {
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, new TrustManager[] {new PinnedTrust(wanted)}, null);
            cachedFactory = context.getSocketFactory();
            cachedPin = wanted;
            return cachedFactory;
        } catch (Exception error) {
            throw new IOException("TLS setup failed", error);
        }
    }

    private static String fingerprint(X509Certificate certificate) throws CertificateException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded());
            StringBuilder hex = new StringBuilder();
            for (byte value : digest) {
                hex.append(String.format("%02x", value));
            }
            return hex.toString();
        } catch (Exception error) {
            throw new CertificateException(error);
        }
    }

    private static final class PinnedTrust implements X509TrustManager {
        private final String pin;

        PinnedTrust(String pin) {
            this.pin = pin;
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType)
                throws CertificateException {
            if (chain == null || chain.length == 0) {
                throw new CertificateException("No certificate");
            }
            String actual = fingerprint(chain[0]);
            seenFingerprint.set(actual);
            if (!pin.isEmpty() && !MessageDigest.isEqual(pin.getBytes(), actual.getBytes())) {
                throw new CertificateException("Bridge identity changed. Pair again if you trust this PC.");
            }
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType)
                throws CertificateException {
            throw new CertificateException("Not supported");
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }
}
