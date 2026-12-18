package com.pict.gatesecurity.util;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.pict.gatesecurity.exception.BadRequestException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

@Component
@Slf4j
public class QrCodeGenerator {

    private static final String DEFAULT_HMAC_KEY = "local-dev-secret-key-at-least-256-bits-long-pad-if-needed";

    @Value("${app.jwt.secret:local-dev-secret-key-at-least-256-bits-long-pad-if-needed}")
    private String hmacSecret = DEFAULT_HMAC_KEY;

    public String generateQrCodeBase64(String content, int width, int height) {
        try {
            QRCodeWriter qrCodeWriter = new QRCodeWriter();
            BitMatrix bitMatrix = qrCodeWriter.encode(content, BarcodeFormat.QR_CODE, width, height);

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(bitMatrix, "PNG", outputStream);
            byte[] pngData = outputStream.toByteArray();
            String base64Image = Base64.getEncoder().encodeToString(pngData);
            return "data:image/png;base64," + base64Image;
        } catch (Exception e) {
            log.error("Failed to generate QR code for content: {}", content, e);
            return null;
        }
    }

    public String signVisitorQrPayload(Long visitorId, String mobile, String passNumber) {
        String corePayload = visitorId + ":" + (mobile != null ? mobile : "") + ":" + passNumber;
        String sig = computeHmacPrefix(corePayload);
        return "PICT-VISITOR:" + corePayload + ":" + sig;
    }

    public Long verifyAndExtractVisitorId(String passCodeOrQr) {
        if (passCodeOrQr == null || passCodeOrQr.isBlank()) {
            throw new BadRequestException("Pass code or QR payload is required");
        }
        String trimmed = passCodeOrQr.trim();

        if (trimmed.startsWith("PICT-VISITOR:")) {
            String[] parts = trimmed.split(":");
            if (parts.length < 4 || parts.length > 5) {
                throw new BadRequestException("Invalid visitor QR code format");
            }
            Long visitorId;
            try {
                visitorId = Long.parseLong(parts[1].trim());
            } catch (NumberFormatException e) {
                throw new BadRequestException("Invalid visitor ID inside QR code");
            }

            if (parts.length == 5) {
                String expectedSig = computeHmacPrefix(parts[1].trim() + ":" + parts[2].trim() + ":" + parts[3].trim());
                byte[] expectedBytes = expectedSig.getBytes(StandardCharsets.UTF_8);
                byte[] providedBytes = parts[4].trim().getBytes(StandardCharsets.UTF_8);
                if (!MessageDigest.isEqual(expectedBytes, providedBytes)) {
                    throw new BadRequestException("Visitor QR code signature verification failed");
                }
            }
            return visitorId;
        }

        try {
            String idStr = trimmed.replace("PICT-PASS-", "").trim();
            return Long.parseLong(idStr);
        } catch (NumberFormatException e) {
            throw new BadRequestException("Invalid pass code format: " + passCodeOrQr);
        }
    }

    private String computeHmacPrefix(String data) {
        try {
            String keyMaterial = (hmacSecret != null && !hmacSecret.isBlank()) ? hmacSecret : DEFAULT_HMAC_KEY;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(keyMaterial.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
            return encoded.substring(0, Math.min(16, encoded.length()));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sign visitor QR payload", e);
        }
    }
}
