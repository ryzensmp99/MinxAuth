package dev.minx.auth.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

public final class PasswordHasher {

    private static final String ALGORITHM = "SHA-256";
    private static final int SALT_BYTES = 16;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordHasher() {
    }

    public static String generateSalt() {
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt);
    }

    public static String hashPassword(String password, String base64Salt) {
        try {
            byte[] salt = Base64.getDecoder().decode(base64Salt);
            MessageDigest digest = MessageDigest.getInstance(ALGORITHM);
            digest.update(salt);
            byte[] hashed = digest.digest(password.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable on this JVM", ex);
        }
    }

    public static boolean verifyPassword(String password, String base64Salt, String expectedBase64Hash) {
        if (password == null || base64Salt == null || expectedBase64Hash == null) {
            return false;
        }
        try {
            String actualHash = hashPassword(password, base64Salt);
            byte[] actualBytes = Base64.getDecoder().decode(actualHash);
            byte[] expectedBytes = Base64.getDecoder().decode(expectedBase64Hash);
            return MessageDigest.isEqual(actualBytes, expectedBytes);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
