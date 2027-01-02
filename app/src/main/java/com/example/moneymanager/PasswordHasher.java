package com.example.moneymanager;

import android.annotation.SuppressLint;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Salted PBKDF2-HMAC-SHA256 password hashing (RFC 2898) implemented directly with HmacSHA256
 * so behavior is identical across Android API 24+ and JVM tests.
 */
public final class PasswordHasher {
    private static final int SALT_BYTES = 16;
    private static final int ITERATIONS = 120_000;
    private static final int KEY_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordHasher() {}

    public static String generateSalt() {
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        return encodeBase64(salt);
    }

    public static String hash(String password, String base64Salt) {
        if (password == null || base64Salt == null) {
            throw new IllegalArgumentException("Password and salt are required.");
        }
        byte[] salt = decodeBase64(base64Salt);
        byte[] passwordBytes = password.getBytes(StandardCharsets.UTF_8);
        try {
            byte[] derived = pbkdf2HmacSha256(passwordBytes, salt, ITERATIONS, KEY_BYTES);
            return encodeBase64(derived);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Password hashing failed.", e);
        }
    }

    public static boolean verify(String password, String base64Salt, String expectedHash) {
        if (password == null || base64Salt == null || expectedHash == null || expectedHash.isEmpty()) {
            return false;
        }
        byte[] actual = decodeBase64(hash(password, base64Salt));
        byte[] expected = decodeBase64(expectedHash);
        return MessageDigest.isEqual(actual, expected);
    }

    public static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return encodeBase64(hashed);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Digest unavailable.", e);
        }
    }

    private static byte[] pbkdf2HmacSha256(byte[] password, byte[] salt, int iterations, int dkLen)
            throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(password, "HmacSHA256"));
        int hLen = mac.getMacLength();
        int blocks = (dkLen + hLen - 1) / hLen;
        byte[] out = new byte[dkLen];
        byte[] blockInput = new byte[salt.length + 4];
        System.arraycopy(salt, 0, blockInput, 0, salt.length);
        int offset = 0;
        for (int i = 1; i <= blocks; i++) {
            blockInput[salt.length] = (byte) (i >>> 24);
            blockInput[salt.length + 1] = (byte) (i >>> 16);
            blockInput[salt.length + 2] = (byte) (i >>> 8);
            blockInput[salt.length + 3] = (byte) i;
            byte[] u = mac.doFinal(blockInput);
            byte[] t = u.clone();
            for (int c = 2; c <= iterations; c++) {
                u = mac.doFinal(u);
                for (int j = 0; j < t.length; j++) {
                    t[j] ^= u[j];
                }
            }
            int copy = Math.min(hLen, dkLen - offset);
            System.arraycopy(t, 0, out, offset, copy);
            offset += copy;
        }
        return out;
    }

    private static String encodeBase64(byte[] bytes) {
        return androidBase64OrJvm(bytes);
    }

    private static byte[] decodeBase64(String value) {
        return androidBase64DecodeOrJvm(value);
    }

    @SuppressLint("NewApi")
    private static String androidBase64OrJvm(byte[] bytes) {
        // java.util.Base64 was added in Android API 26; SDK_INT is 0 in local JVM unit tests.
        int sdk = android.os.Build.VERSION.SDK_INT;
        if (sdk == 0 || sdk >= 26) {
            return Base64.getEncoder().encodeToString(bytes);
        }
        return android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP);
    }

    @SuppressLint("NewApi")
    private static byte[] androidBase64DecodeOrJvm(String value) {
        int sdk = android.os.Build.VERSION.SDK_INT;
        if (sdk == 0 || sdk >= 26) {
            return Base64.getDecoder().decode(value);
        }
        return android.util.Base64.decode(value, android.util.Base64.NO_WRAP);
    }
}
