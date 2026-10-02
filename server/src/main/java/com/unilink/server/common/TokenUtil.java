package com.unilink.server.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class TokenUtil {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final long DEFAULT_TTL_SECONDS = ChronoUnit.DAYS.getDuration().toSeconds() * 30;

    private TokenUtil() {
    }

    public static String generate(Long userId, String secret) {
        return generate(userId, secret, DEFAULT_TTL_SECONDS);
    }

    public static String generate(Long userId, String secret, long ttlSeconds) {
        long expiresAt = Instant.now().plusSeconds(ttlSeconds).getEpochSecond();
        String payload = userId + "." + expiresAt;
        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return encodedPayload + "." + sign(encodedPayload, secret);
    }

    public static Long parseUserId(String token, String secret) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String[] parts = token.split("\\.");
        if (parts.length != 2) {
            return null;
        }
        if (!signatureEquals(parts[0], parts[1], secret)) {
            return null;
        }
        try {
            String payload = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
            String[] fields = payload.split("\\.");
            if (fields.length != 2) {
                return null;
            }
            long expiresAt = Long.parseLong(fields[1]);
            if (Instant.now().getEpochSecond() >= expiresAt) {
                return null;
            }
            return Long.parseLong(fields[0]);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean signatureEquals(String payload, String signature, String secret) {
        String expected = sign(payload, secret);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
    }

    private static String sign(String data, String secret) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] signature = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
        } catch (Exception e) {
            throw new IllegalStateException("token sign failed", e);
        }
    }
}
