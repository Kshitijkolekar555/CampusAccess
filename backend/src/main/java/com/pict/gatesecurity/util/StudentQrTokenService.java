package com.pict.gatesecurity.util;

import com.pict.gatesecurity.entity.enums.FacultyOutpassStatus;
import com.pict.gatesecurity.entity.enums.OutpassStatus;
import com.pict.gatesecurity.entity.enums.PassStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;

/**
 * Generates opaque QR tokens and HMAC-SHA256 signed versioned payloads
 * for Student Gate Passes (SGP) and Hostel Outpasses (HOP).
 * No PII or raw database IDs are embedded into the QR payload.
 */
@Component
public class StudentQrTokenService {

    public static final String PAYLOAD_VERSION = "CAQR1";
    public static final String TYPE_STUDENT_GATE_PASS = "SGP";
    public static final String TYPE_HOSTEL_OUTPASS = "HOP";
    public static final String TYPE_FACULTY_OUTPASS = "FAC";
    public static final String TYPE_VISITOR = "VIS";

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String DOMAIN_PREFIX = "CampusAccess-QR-v1|";
    private static final int TOKEN_BYTE_LENGTH = 24;
    private static final int PORTAL_TOKEN_BYTE_LENGTH = 32;
    private static final int SIGNATURE_BYTE_LENGTH = 16;

    private final byte[] secretKeyBytes;
    private final SecureRandom secureRandom = new SecureRandom();

    public StudentQrTokenService(@Value("${app.qr.signing-secret}") String signingSecret) {
        if (signingSecret == null || signingSecret.isBlank()) {
            throw new IllegalStateException("app.qr.signing-secret must be configured");
        }
        this.secretKeyBytes = (DOMAIN_PREFIX + signingSecret).getBytes(StandardCharsets.UTF_8);
    }

    public String generateOpaqueToken() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String generatePortalAccessToken() {
        byte[] bytes = new byte[PORTAL_TOKEN_BYTE_LENGTH];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String hashPortalAccessToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("rawToken must not be blank");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.trim().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to hash portal access token", e);
        }
    }

    public boolean isStudentGatePassEligible(PassStatus status) {
        return status == PassStatus.APPROVED || status == PassStatus.ACTIVE;
    }

    public boolean isHostelOutpassEligible(OutpassStatus status) {
        return status == OutpassStatus.APPROVED || status == OutpassStatus.EXITED;
    }

    public boolean isFacultyOutpassEligible(FacultyOutpassStatus status) {
        return status == FacultyOutpassStatus.OUTPASS_GENERATED;
    }

    public boolean isVisitorQrEligible(PassStatus status, OffsetDateTime timeOut) {
        PassStatus effectiveStatus = status != null ? status : PassStatus.APPROVED;
        return (effectiveStatus == PassStatus.APPROVED || effectiveStatus == PassStatus.ACTIVE)
                && timeOut == null;
    }

    /**
     * Returns persisted token when present, or a deterministic keyed digest for
     * legacy pre-migration approved rows so read-only queries stay stable and PII-free.
     */
    public String resolveToken(String passType, String persistedToken, Long recordId, OffsetDateTime createdAt) {
        if (persistedToken != null && !persistedToken.isBlank()) {
            return persistedToken;
        }
        long createdMillis = createdAt != null ? createdAt.toInstant().toEpochMilli() : 0L;
        String input = "LEGACY|" + passType + "|" + recordId + "|" + createdMillis;
        return computeHmacBase64Url(input, TOKEN_BYTE_LENGTH);
    }

    public String buildSignedPayload(String passType, String qrToken, OffsetDateTime expiresAt) {
        if (qrToken == null || qrToken.isBlank()) {
            throw new IllegalArgumentException("qrToken must not be blank");
        }
        long expEpoch = expiresAt != null ? expiresAt.toEpochSecond() : 0L;
        String body = PAYLOAD_VERSION + "." + passType + "." + qrToken + "." + expEpoch;
        String signature = computeHmacBase64Url(body, SIGNATURE_BYTE_LENGTH);
        return body + "." + signature;
    }

    public Optional<ParsedQrPayload> parseAndVerify(String payload) {
        if (payload == null || payload.isBlank()) {
            return Optional.empty();
        }
        String[] parts = payload.split("\\.");
        if (parts.length != 5 || !PAYLOAD_VERSION.equals(parts[0])) {
            return Optional.empty();
        }
        String passType = parts[1];
        if (!TYPE_STUDENT_GATE_PASS.equals(passType)
                && !TYPE_HOSTEL_OUTPASS.equals(passType)
                && !TYPE_FACULTY_OUTPASS.equals(passType)
                && !TYPE_VISITOR.equals(passType)) {
            return Optional.empty();
        }
        String token = parts[2];
        if (token.isBlank()) {
            return Optional.empty();
        }
        long expEpoch;
        try {
            expEpoch = Long.parseLong(parts[3]);
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
        String body = parts[0] + "." + parts[1] + "." + parts[2] + "." + parts[3];
        String expectedSig = computeHmacBase64Url(body, SIGNATURE_BYTE_LENGTH);
        if (!MessageDigest.isEqual(
                expectedSig.getBytes(StandardCharsets.UTF_8),
                parts[4].getBytes(StandardCharsets.UTF_8))) {
            return Optional.empty();
        }
        return Optional.of(new ParsedQrPayload(passType, token, expEpoch));
    }

    private String computeHmacBase64Url(String message, int truncatedLength) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secretKeyBytes, HMAC_ALGORITHM));
            byte[] fullDigest = mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
            byte[] truncated = Arrays.copyOf(fullDigest, Math.min(truncatedLength, fullDigest.length));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(truncated);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to compute QR HMAC signature", e);
        }
    }

    public record ParsedQrPayload(String passType, String qrToken, long expiresAtEpochSeconds) {
    }
}
