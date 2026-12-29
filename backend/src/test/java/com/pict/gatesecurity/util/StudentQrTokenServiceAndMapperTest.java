package com.pict.gatesecurity.util;

import com.pict.gatesecurity.dto.outpass.HostelOutpassResponse;
import com.pict.gatesecurity.dto.studentpass.StudentGatePassResponse;
import com.pict.gatesecurity.entity.HostelOutpass;
import com.pict.gatesecurity.entity.StudentGatePass;
import com.pict.gatesecurity.entity.User;
import com.pict.gatesecurity.entity.enums.OutpassStatus;
import com.pict.gatesecurity.entity.enums.PassStatus;
import com.pict.gatesecurity.entity.enums.UserRole;
import com.pict.gatesecurity.mapper.HostelOutpassMapper;
import com.pict.gatesecurity.mapper.StudentGatePassMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class StudentQrTokenServiceAndMapperTest {

    private StudentQrTokenService tokenService;
    private QrCodeGenerator qrCodeGenerator;
    private StudentGatePassMapper gatePassMapper;
    private HostelOutpassMapper hostelOutpassMapper;

    @BeforeEach
    void setUp() {
        tokenService = new StudentQrTokenService("test-qr-signing-secret-with-32-plus-characters");
        qrCodeGenerator = new QrCodeGenerator();
        gatePassMapper = new StudentGatePassMapper(qrCodeGenerator, tokenService);
        hostelOutpassMapper = new HostelOutpassMapper(qrCodeGenerator, tokenService);
    }

    @Test
    void opaqueToken_shouldBeUniqueAndUrlSafe() {
        String t1 = tokenService.generateOpaqueToken();
        String t2 = tokenService.generateOpaqueToken();

        assertNotNull(t1);
        assertNotNull(t2);
        assertNotEquals(t1, t2);
        assertTrue(t1.matches("^[A-Za-z0-9_-]{32}$"));
    }

    @Test
    void signedPayload_shouldVerifyAndContainNoPii() {
        OffsetDateTime expiry = OffsetDateTime.now().plusHours(4);
        String token = tokenService.generateOpaqueToken();
        String payload = tokenService.buildSignedPayload(StudentQrTokenService.TYPE_STUDENT_GATE_PASS, token, expiry);

        assertFalse(payload.contains("Shanaya"));
        assertFalse(payload.contains("F260164"));
        assertFalse(payload.contains("9822012345"));

        Optional<StudentQrTokenService.ParsedQrPayload> parsed = tokenService.parseAndVerify(payload);
        assertTrue(parsed.isPresent());
        assertEquals(StudentQrTokenService.TYPE_STUDENT_GATE_PASS, parsed.get().passType());
        assertEquals(token, parsed.get().qrToken());
        assertEquals(expiry.toEpochSecond(), parsed.get().expiresAtEpochSeconds());

        String tampered = payload.substring(0, payload.length() - 2) + "XX";
        assertTrue(tokenService.parseAndVerify(tampered).isEmpty());
    }

    @Test
    void studentGatePassMapper_shouldEmitStableQrOnlyForApprovedAndActive() {
        OffsetDateTime now = OffsetDateTime.now();
        User creator = User.builder().id(1L).username("F260164").role(UserRole.STUDENT).build();
        StudentGatePass pass = StudentGatePass.builder()
                .id(42L)
                .studentName("Test Student")
                .studentPrn("F260164")
                .purpose("Library")
                .destination("City")
                .departureTime(now.plusMinutes(30))
                .expectedReturnTime(now.plusHours(5))
                .status(PassStatus.PENDING)
                .createdAt(now)
                .createdBy(creator)
                .build();

        // Pending -> no QR
        StudentGatePassResponse pendingRes = gatePassMapper.toResponse(pass);
        assertFalse(Boolean.TRUE.equals(pendingRes.getQrEligible()));
        assertNull(pendingRes.getQrCodeDataUrl());

        // Approved with persisted token -> QR generated and stable on reopen
        pass.setStatus(PassStatus.APPROVED);
        pass.setQrToken("PersistedRandomTokenValue12345678");
        pass.setQrIssuedAt(now);

        StudentGatePassResponse approvedRes1 = gatePassMapper.toResponse(pass);
        StudentGatePassResponse approvedRes2 = gatePassMapper.toResponse(pass);
        assertTrue(Boolean.TRUE.equals(approvedRes1.getQrEligible()));
        assertNotNull(approvedRes1.getQrCodeDataUrl());
        assertTrue(approvedRes1.getQrCodeDataUrl().startsWith("data:image/png;base64,"));
        assertEquals(approvedRes1.getQrCodeDataUrl(), approvedRes2.getQrCodeDataUrl());

        // Active (exited campus) -> still eligible and identical QR
        pass.setStatus(PassStatus.ACTIVE);
        StudentGatePassResponse activeRes = gatePassMapper.toResponse(pass);
        assertTrue(Boolean.TRUE.equals(activeRes.getQrEligible()));
        assertEquals(approvedRes1.getQrCodeDataUrl(), activeRes.getQrCodeDataUrl());

        // Rejected, Cancelled, Expired, Completed -> no usable QR
        for (PassStatus invalidStatus : new PassStatus[]{
                PassStatus.REJECTED, PassStatus.CANCELLED, PassStatus.EXPIRED, PassStatus.COMPLETED, PassStatus.AUTO_CLOSED_EOD
        }) {
            pass.setStatus(invalidStatus);
            StudentGatePassResponse res = gatePassMapper.toResponse(pass);
            assertFalse(Boolean.TRUE.equals(res.getQrEligible()), "Status should not be QR eligible: " + invalidStatus);
            assertNull(res.getQrCodeDataUrl(), "Status should not return QR image: " + invalidStatus);
        }
    }

    @Test
    void hostelOutpassMapper_shouldEmitStableQrOnlyForApprovedAndExited() {
        OffsetDateTime now = OffsetDateTime.now();
        User creator = User.builder().id(2L).username("F260165").role(UserRole.STUDENT).build();
        HostelOutpass outpass = HostelOutpass.builder()
                .id(77L)
                .studentName("Hostel Student")
                .studentPrn("F260165")
                .reason("Home visit")
                .destination("Mumbai")
                .departureTime(now.plusHours(1))
                .expectedReturnTime(now.plusDays(2))
                .status(OutpassStatus.PENDING)
                .isLateReturn(false)
                .createdAt(now)
                .createdBy(creator)
                .build();

        HostelOutpassResponse pendingRes = hostelOutpassMapper.toResponse(outpass);
        assertFalse(Boolean.TRUE.equals(pendingRes.getQrEligible()));
        assertNull(pendingRes.getQrCodeDataUrl());

        outpass.setStatus(OutpassStatus.APPROVED);
        outpass.setQrToken("HostelPersistedTokenValue9876543");
        outpass.setQrIssuedAt(now);

        HostelOutpassResponse approvedRes1 = hostelOutpassMapper.toResponse(outpass);
        HostelOutpassResponse approvedRes2 = hostelOutpassMapper.toResponse(outpass);
        assertTrue(Boolean.TRUE.equals(approvedRes1.getQrEligible()));
        assertNotNull(approvedRes1.getQrCodeDataUrl());
        assertTrue(approvedRes1.getQrCodeDataUrl().startsWith("data:image/png;base64,"));
        assertEquals(approvedRes1.getQrCodeDataUrl(), approvedRes2.getQrCodeDataUrl());

        outpass.setStatus(OutpassStatus.EXITED);
        HostelOutpassResponse exitedRes = hostelOutpassMapper.toResponse(outpass);
        assertTrue(Boolean.TRUE.equals(exitedRes.getQrEligible()));
        assertEquals(approvedRes1.getQrCodeDataUrl(), exitedRes.getQrCodeDataUrl());

        for (OutpassStatus invalidStatus : new OutpassStatus[]{
                OutpassStatus.REJECTED, OutpassStatus.EXPIRED, OutpassStatus.RETURNED
        }) {
            outpass.setStatus(invalidStatus);
            HostelOutpassResponse res = hostelOutpassMapper.toResponse(outpass);
            assertFalse(Boolean.TRUE.equals(res.getQrEligible()), "Status should not be QR eligible: " + invalidStatus);
            assertNull(res.getQrCodeDataUrl(), "Status should not return QR image: " + invalidStatus);
        }
    }
}
