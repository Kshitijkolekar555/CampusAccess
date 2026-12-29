package com.pict.gatesecurity.util;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.pict.gatesecurity.dto.visitor.VisitorResponse;
import com.pict.gatesecurity.entity.Gate;
import com.pict.gatesecurity.entity.User;
import com.pict.gatesecurity.entity.Visitor;
import com.pict.gatesecurity.entity.enums.HostDepartment;
import com.pict.gatesecurity.entity.enums.HostType;
import com.pict.gatesecurity.entity.enums.PassStatus;
import com.pict.gatesecurity.entity.enums.UserRole;
import com.pict.gatesecurity.mapper.VisitorMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class VisitorQrUnitTest {

    private StudentQrTokenService tokenService;
    private VisitorMapper visitorMapper;

    @BeforeEach
    void setUp() {
        tokenService = new StudentQrTokenService("test-visitor-qr-signing-secret-with-32-chars");
        visitorMapper = new VisitorMapper(new QrCodeGenerator(), tokenService);
    }

    @Test
    void visitorMapper_shouldEmitSignedPiiFreeQrOnlyForEligibleApprovedAndActiveWithoutTimeOut() throws Exception {
        OffsetDateTime now = OffsetDateTime.now();
        User guard = User.builder().id(9L).username("Guard001").role(UserRole.GUARD).build();
        Gate gate = Gate.builder().id(1L).name("Main Gate").build();

        Visitor visitor = Visitor.builder()
                .id(77L)
                .name("Ramesh Kulkarni")
                .mobile("9876543210")
                .purpose("Project Review")
                .hostName("Dr. Joshi")
                .hostType(HostType.FACULTY)
                .hostDepartment(HostDepartment.CE)
                .gate(gate)
                .timeIn(now)
                .status(PassStatus.PENDING)
                .createdAt(now)
                .createdBy(guard)
                .build();

        // PENDING -> ineligible
        VisitorResponse pending = visitorMapper.toResponse(visitor);
        assertEquals("PICT-PASS-000077", pending.getPassNumber());
        assertFalse(Boolean.TRUE.equals(pending.getQrEligible()));
        assertNull(pending.getQrCodeDataUrl());
        assertNull(pending.getQrIssuedAt());

        // APPROVED without timeOut -> eligible, stable, CAQR1.VIS, no PII
        visitor.setStatus(PassStatus.APPROVED);
        visitor.setQrToken(tokenService.generateOpaqueToken());
        visitor.setQrIssuedAt(now);

        VisitorResponse approved1 = visitorMapper.toResponse(visitor);
        VisitorResponse approved2 = visitorMapper.toResponse(visitor);
        assertTrue(Boolean.TRUE.equals(approved1.getQrEligible()));
        assertNotNull(approved1.getQrCodeDataUrl());
        assertEquals(approved1.getQrCodeDataUrl(), approved2.getQrCodeDataUrl());
        assertEquals(now, approved1.getQrIssuedAt());

        String decoded = decodeQrPng(approved1.getQrCodeDataUrl());
        assertFalse(decoded.startsWith("PICT-VISITOR:"), "Legacy insecure payload must not be generated");
        assertFalse(decoded.contains("Ramesh"));
        assertFalse(decoded.contains("9876543210"));
        assertFalse(decoded.contains("PICT-PASS-000077"));
        assertFalse(decoded.contains("77"));

        Optional<StudentQrTokenService.ParsedQrPayload> parsed = tokenService.parseAndVerify(decoded);
        assertTrue(parsed.isPresent());
        assertEquals(StudentQrTokenService.TYPE_VISITOR, parsed.get().passType());
        assertEquals(visitor.getQrToken(), parsed.get().qrToken());

        // ACTIVE without timeOut -> also eligible
        visitor.setStatus(PassStatus.ACTIVE);
        VisitorResponse active = visitorMapper.toResponse(visitor);
        assertTrue(Boolean.TRUE.equals(active.getQrEligible()));
        assertNotNull(active.getQrCodeDataUrl());

        // Ineligible terminal/inactive states
        for (PassStatus ineligibleStatus : new PassStatus[]{
                PassStatus.REJECTED,
                PassStatus.COMPLETED,
                PassStatus.CANCELLED,
                PassStatus.EXPIRED,
                PassStatus.AUTO_CLOSED_EOD
        }) {
            visitor.setStatus(ineligibleStatus);
            VisitorResponse res = visitorMapper.toResponse(visitor);
            assertFalse(Boolean.TRUE.equals(res.getQrEligible()), "Status should be ineligible: " + ineligibleStatus);
            assertNull(res.getQrCodeDataUrl(), "QR image must be null for status: " + ineligibleStatus);
            assertNull(res.getQrIssuedAt(), "qrIssuedAt must be null for status: " + ineligibleStatus);
        }

        // APPROVED with non-null timeOut -> ineligible
        visitor.setStatus(PassStatus.APPROVED);
        visitor.setTimeOut(now.plusHours(1));
        VisitorResponse checkedOutEvenIfApproved = visitorMapper.toResponse(visitor);
        assertFalse(Boolean.TRUE.equals(checkedOutEvenIfApproved.getQrEligible()));
        assertNull(checkedOutEvenIfApproved.getQrCodeDataUrl());
        assertNull(checkedOutEvenIfApproved.getQrIssuedAt());
    }

    private String decodeQrPng(String dataUrl) throws Exception {
        String base64 = dataUrl.substring("data:image/png;base64,".length());
        byte[] bytes = Base64.getDecoder().decode(base64);
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image)));
        Result result = new MultiFormatReader().decode(bitmap);
        return result.getText();
    }
}
