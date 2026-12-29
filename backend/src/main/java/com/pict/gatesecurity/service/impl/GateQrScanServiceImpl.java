package com.pict.gatesecurity.service.impl;

import com.pict.gatesecurity.config.CacheConfig;
import com.pict.gatesecurity.dto.faculty.FacultyOutpassResponse;
import com.pict.gatesecurity.dto.faculty.FacultyReturnConfirmRequest;
import com.pict.gatesecurity.dto.outpass.HostelOutpassResponse;
import com.pict.gatesecurity.dto.qr.QrScanRequest;
import com.pict.gatesecurity.dto.qr.QrScanResponse;
import com.pict.gatesecurity.dto.qr.QrVerifyRequest;
import com.pict.gatesecurity.dto.qr.QrVerifyResponse;
import com.pict.gatesecurity.dto.studentpass.StudentGatePassResponse;
import com.pict.gatesecurity.dto.visitor.VisitorCheckOutRequest;
import com.pict.gatesecurity.dto.visitor.VisitorResponse;
import com.pict.gatesecurity.entity.FacultyOutpass;
import com.pict.gatesecurity.entity.Gate;
import com.pict.gatesecurity.entity.HostelOutpass;
import com.pict.gatesecurity.entity.StudentGatePass;
import com.pict.gatesecurity.entity.User;
import com.pict.gatesecurity.entity.Visitor;
import com.pict.gatesecurity.entity.enums.FacultyOutpassStatus;
import com.pict.gatesecurity.entity.enums.OutpassStatus;
import com.pict.gatesecurity.entity.enums.PassStatus;
import com.pict.gatesecurity.entity.enums.UserRole;
import com.pict.gatesecurity.exception.BadRequestException;
import com.pict.gatesecurity.exception.DuplicateResourceException;
import com.pict.gatesecurity.exception.ForbiddenException;
import com.pict.gatesecurity.exception.ResourceNotFoundException;
import com.pict.gatesecurity.repository.FacultyOutpassRepository;
import com.pict.gatesecurity.repository.GateRepository;
import com.pict.gatesecurity.repository.HostelOutpassRepository;
import com.pict.gatesecurity.repository.StudentGatePassRepository;
import com.pict.gatesecurity.repository.UserRepository;
import com.pict.gatesecurity.repository.VisitorRepository;
import com.pict.gatesecurity.service.AuditLogService;
import com.pict.gatesecurity.service.FacultyOutpassService;
import com.pict.gatesecurity.service.GateQrScanService;
import com.pict.gatesecurity.service.HostelOutpassService;
import com.pict.gatesecurity.service.StudentGatePassService;
import com.pict.gatesecurity.service.VisitorService;
import com.pict.gatesecurity.util.StudentQrTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class GateQrScanServiceImpl implements GateQrScanService {

    private static final String ACTION_OUT = "OUT";
    private static final String ACTION_IN = "IN";

    private final StudentQrTokenService studentQrTokenService;
    private final StudentGatePassRepository studentGatePassRepository;
    private final HostelOutpassRepository hostelOutpassRepository;
    private final FacultyOutpassRepository facultyOutpassRepository;
    private final VisitorRepository visitorRepository;
    private final GateRepository gateRepository;
    private final UserRepository userRepository;
    private final StudentGatePassService studentGatePassService;
    private final HostelOutpassService hostelOutpassService;
    private final FacultyOutpassService facultyOutpassService;
    private final VisitorService visitorService;
    private final AuditLogService auditLogService;

    @Override
    @Transactional(readOnly = true)
    public QrVerifyResponse verifyQr(QrVerifyRequest request, String guardUsername) {
        requireAuthorizedGuard(guardUsername);
        StudentQrTokenService.ParsedQrPayload parsed = parseAndCheckExpiry(request != null ? request.getQrPayload() : null);
        OffsetDateTime expiresAt = parsed.expiresAtEpochSeconds() > 0
                ? OffsetDateTime.ofInstant(Instant.ofEpochSecond(parsed.expiresAtEpochSeconds()), ZoneOffset.UTC)
                : null;

        return switch (parsed.passType()) {
            case StudentQrTokenService.TYPE_STUDENT_GATE_PASS -> verifyStudentGatePass(parsed.qrToken(), expiresAt);
            case StudentQrTokenService.TYPE_HOSTEL_OUTPASS -> verifyHostelOutpass(parsed.qrToken(), expiresAt);
            case StudentQrTokenService.TYPE_FACULTY_OUTPASS -> verifyFacultyOutpass(parsed.qrToken(), expiresAt);
            case StudentQrTokenService.TYPE_VISITOR -> verifyVisitorPass(parsed.qrToken(), expiresAt);
            default -> throw new BadRequestException("Unsupported pass type in QR payload");
        };
    }

    @Override
    @Transactional
    @CacheEvict(value = {CacheConfig.CACHE_ADMIN_DASHBOARD, CacheConfig.CACHE_GUARD_DASHBOARD}, allEntries = true)
    public QrScanResponse scanQr(QrScanRequest request, String guardUsername) {
        User guard = requireAuthorizedGuard(guardUsername);
        if (request == null) {
            throw new BadRequestException("Scan request is required");
        }
        if (request.getGateId() == null) {
            throw new BadRequestException("Gate ID is required");
        }
        Gate gate = gateRepository.findById(request.getGateId())
                .orElseThrow(() -> new ResourceNotFoundException("Gate", "id", request.getGateId()));
        if (!Boolean.TRUE.equals(gate.getActive())) {
            throw new BadRequestException("Selected gate is inactive: " + gate.getName());
        }

        String requestedAction = normalizeRequestedAction(request.getAction());
        StudentQrTokenService.ParsedQrPayload parsed = parseAndCheckExpiry(request.getQrPayload());

        QrScanResponse response = switch (parsed.passType()) {
            case StudentQrTokenService.TYPE_STUDENT_GATE_PASS -> scanStudentGatePass(parsed.qrToken(), gate, guard, requestedAction);
            case StudentQrTokenService.TYPE_HOSTEL_OUTPASS -> scanHostelOutpass(parsed.qrToken(), gate, guard, requestedAction);
            case StudentQrTokenService.TYPE_FACULTY_OUTPASS -> scanFacultyOutpass(parsed.qrToken(), gate, guard, requestedAction, request.getNotes());
            case StudentQrTokenService.TYPE_VISITOR -> scanVisitorPass(parsed.qrToken(), gate, guard, requestedAction, request.getNotes());
            default -> throw new BadRequestException("Unsupported pass type in QR payload");
        };

        auditLogService.logAction(
                guard,
                "QR_SCAN_" + response.getDirection(),
                response.getPassTypeLabel(),
                response.getPassId(),
                Map.of("status", response.getPreviousStatus()),
                Map.of(
                        "passType", response.getPassType(),
                        "direction", response.getDirection(),
                        "status", response.getUpdatedStatus(),
                        "gateId", gate.getId(),
                        "gateName", gate.getName()
                )
        );

        return response;
    }

    private User requireAuthorizedGuard(String username) {
        User guard = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));
        UserRole role = guard.getRole();
        boolean allowed = role == UserRole.SECURITY_GUARD
                || role == UserRole.GUARD
                || role == UserRole.SECURITY_OFFICER
                || role == UserRole.ADMIN;
        if (!allowed) {
            throw new ForbiddenException("Only authorized gate security personnel can scan QR passes");
        }
        return guard;
    }

    private StudentQrTokenService.ParsedQrPayload parseAndCheckExpiry(String rawPayload) {
        String trimmed = rawPayload != null ? rawPayload.trim() : null;
        if (!StringUtils.hasText(trimmed)) {
            throw new BadRequestException("QR payload is required");
        }
        StudentQrTokenService.ParsedQrPayload parsed = studentQrTokenService.parseAndVerify(trimmed)
                .orElseThrow(() -> new BadRequestException("Invalid or forged QR code"));

        long expEpoch = parsed.expiresAtEpochSeconds();
        if (expEpoch > 0 && Instant.now().getEpochSecond() > expEpoch) {
            throw new BadRequestException("QR code has expired");
        }
        return parsed;
    }

    private String normalizeRequestedAction(String action) {
        if (!StringUtils.hasText(action)) {
            return null;
        }
        String normalized = action.trim().toUpperCase();
        if (!ACTION_OUT.equals(normalized) && !ACTION_IN.equals(normalized)) {
            throw new BadRequestException("Invalid movement action: " + action + ". Expected OUT or IN.");
        }
        return normalized;
    }

    private void assertRequestedActionMatches(String requestedAction, String serverDirection, String currentStatus) {
        if (requestedAction != null && !requestedAction.equals(serverDirection)) {
            throw new DuplicateResourceException(
                    "Duplicate or stale scan rejected: requested " + requestedAction
                            + ", but pass status " + currentStatus + " is only eligible for " + serverDirection);
        }
    }

    // =========================================================================
    // 1. STUDENT GATE PASS (SGP)
    // =========================================================================

    private QrVerifyResponse verifyStudentGatePass(String qrToken, OffsetDateTime expiresAt) {
        StudentGatePass pass = studentGatePassRepository.findByQrToken(qrToken)
                .orElseThrow(() -> new ResourceNotFoundException("Student Gate Pass not found for scanned QR token"));
        String action = resolveStudentGatePassAction(pass);
        String resultingStatus = ACTION_OUT.equals(action) ? PassStatus.ACTIVE.name() : PassStatus.COMPLETED.name();

        return QrVerifyResponse.builder()
                .valid(true)
                .passType(StudentQrTokenService.TYPE_STUDENT_GATE_PASS)
                .passTypeLabel("Student Gate Pass")
                .passId(pass.getId())
                .passReference("SGP-" + String.format("%06d", pass.getId()))
                .holderName(pass.getStudentName())
                .holderIdentifier(pass.getStudentPrn())
                .departmentOrHost(pass.getStudentDepartment())
                .purpose(pass.getPurpose())
                .currentStatus(pass.getStatus().name())
                .suggestedAction(action)
                .actionLabel(ACTION_OUT.equals(action) ? "Record Gate Exit (OUT)" : "Record Gate Return (IN)")
                .resultingStatus(resultingStatus)
                .gateExitAt(pass.getGateExitAt())
                .expectedReturnTime(pass.getExpectedReturnTime())
                .expiresAt(expiresAt)
                .build();
    }

    private QrScanResponse scanStudentGatePass(String qrToken, Gate gate, User guard, String requestedAction) {
        StudentGatePass pass = studentGatePassRepository.findByQrTokenForUpdate(qrToken)
                .orElseThrow(() -> new ResourceNotFoundException("Student Gate Pass not found for scanned QR token"));
        String previousStatus = pass.getStatus().name();
        String direction = resolveStudentGatePassAction(pass);
        assertRequestedActionMatches(requestedAction, direction, previousStatus);

        StudentGatePassResponse updated = ACTION_OUT.equals(direction)
                ? studentGatePassService.recordGateExit(pass.getId(), gate.getId(), guard.getUsername())
                : studentGatePassService.recordGateEntry(pass.getId(), guard.getUsername());

        OffsetDateTime recordedAt = ACTION_OUT.equals(direction) ? updated.getGateExitAt() : updated.getGateEntryAt();
        return QrScanResponse.builder()
                .success(true)
                .passType(StudentQrTokenService.TYPE_STUDENT_GATE_PASS)
                .passTypeLabel("Student Gate Pass")
                .passId(pass.getId())
                .passReference("SGP-" + String.format("%06d", pass.getId()))
                .holderName(pass.getStudentName())
                .direction(direction)
                .previousStatus(previousStatus)
                .updatedStatus(updated.getStatus().name())
                .recordedAt(recordedAt != null ? recordedAt : OffsetDateTime.now())
                .gateId(gate.getId())
                .gateName(gate.getName())
                .processedBy(guard.getUsername())
                .message("Student Gate Pass " + direction + " recorded at " + gate.getName())
                .build();
    }

    private String resolveStudentGatePassAction(StudentGatePass pass) {
        if (pass.getStatus() == PassStatus.APPROVED) {
            return ACTION_OUT;
        }
        if (pass.getStatus() == PassStatus.ACTIVE) {
            return ACTION_IN;
        }
        if (pass.getStatus() == PassStatus.COMPLETED) {
            throw new DuplicateResourceException("Student Gate Pass #" + pass.getId() + " has already been completed");
        }
        throw new BadRequestException("Student Gate Pass #" + pass.getId() + " is not eligible for QR scan (status: " + pass.getStatus() + ")");
    }

    // =========================================================================
    // 2. HOSTEL OUTPASS (HOP)
    // =========================================================================

    private QrVerifyResponse verifyHostelOutpass(String qrToken, OffsetDateTime expiresAt) {
        HostelOutpass outpass = hostelOutpassRepository.findByQrToken(qrToken)
                .orElseThrow(() -> new ResourceNotFoundException("Hostel Outpass not found for scanned QR token"));
        String action = resolveHostelOutpassAction(outpass);
        String resultingStatus = ACTION_OUT.equals(action) ? OutpassStatus.EXITED.name() : OutpassStatus.RETURNED.name();

        return QrVerifyResponse.builder()
                .valid(true)
                .passType(StudentQrTokenService.TYPE_HOSTEL_OUTPASS)
                .passTypeLabel("Hostel Outpass")
                .passId(outpass.getId())
                .passReference("HOP-" + String.format("%06d", outpass.getId()))
                .holderName(outpass.getStudentName())
                .holderIdentifier(outpass.getStudentPrn())
                .departmentOrHost(outpass.getStudentHostel() != null
                        ? "Hostel " + outpass.getStudentHostel()
                        : "Hostel Resident")
                .purpose(outpass.getReason())
                .currentStatus(outpass.getStatus().name())
                .suggestedAction(action)
                .actionLabel(ACTION_OUT.equals(action) ? "Record Hostel Exit (OUT)" : "Record Hostel Return (IN)")
                .resultingStatus(resultingStatus)
                .gateExitAt(outpass.getGateExitAt())
                .expectedReturnTime(outpass.getExpectedReturnTime())
                .expiresAt(expiresAt)
                .build();
    }

    private QrScanResponse scanHostelOutpass(String qrToken, Gate gate, User guard, String requestedAction) {
        HostelOutpass outpass = hostelOutpassRepository.findByQrTokenForUpdate(qrToken)
                .orElseThrow(() -> new ResourceNotFoundException("Hostel Outpass not found for scanned QR token"));
        String previousStatus = outpass.getStatus().name();
        String direction = resolveHostelOutpassAction(outpass);
        assertRequestedActionMatches(requestedAction, direction, previousStatus);

        HostelOutpassResponse updated = ACTION_OUT.equals(direction)
                ? hostelOutpassService.recordGateExit(outpass.getId(), gate.getId(), guard.getUsername())
                : hostelOutpassService.recordGateEntry(outpass.getId(), guard.getUsername());

        OffsetDateTime recordedAt = ACTION_OUT.equals(direction) ? updated.getGateExitAt() : updated.getGateEntryAt();
        return QrScanResponse.builder()
                .success(true)
                .passType(StudentQrTokenService.TYPE_HOSTEL_OUTPASS)
                .passTypeLabel("Hostel Outpass")
                .passId(outpass.getId())
                .passReference("HOP-" + String.format("%06d", outpass.getId()))
                .holderName(outpass.getStudentName())
                .direction(direction)
                .previousStatus(previousStatus)
                .updatedStatus(updated.getStatus().name())
                .recordedAt(recordedAt != null ? recordedAt : OffsetDateTime.now())
                .gateId(gate.getId())
                .gateName(gate.getName())
                .processedBy(guard.getUsername())
                .isLateReturn(updated.getIsLateReturn())
                .message("Hostel Outpass " + direction + " recorded at " + gate.getName())
                .build();
    }

    private String resolveHostelOutpassAction(HostelOutpass outpass) {
        if (outpass.getStatus() == OutpassStatus.APPROVED) {
            return ACTION_OUT;
        }
        if (outpass.getStatus() == OutpassStatus.EXITED) {
            return ACTION_IN;
        }
        if (outpass.getStatus() == OutpassStatus.RETURNED) {
            throw new DuplicateResourceException("Hostel Outpass #" + outpass.getId() + " has already returned");
        }
        throw new BadRequestException("Hostel Outpass #" + outpass.getId() + " is not eligible for QR scan (status: " + outpass.getStatus() + ")");
    }

    // =========================================================================
    // 3. FACULTY OUTPASS (FAC)
    // =========================================================================

    private QrVerifyResponse verifyFacultyOutpass(String qrToken, OffsetDateTime expiresAt) {
        FacultyOutpass pass = facultyOutpassRepository.findByQrToken(qrToken)
                .orElseThrow(() -> new ResourceNotFoundException("Faculty Outpass not found for scanned QR token"));
        resolveFacultyOutpassAction(pass);

        return QrVerifyResponse.builder()
                .valid(true)
                .passType(StudentQrTokenService.TYPE_FACULTY_OUTPASS)
                .passTypeLabel("Faculty Outpass")
                .passId(pass.getId())
                .passReference(pass.getPassNumber())
                .holderName(pass.getFacultyName())
                .holderIdentifier(pass.getFacultyEmpNo())
                .departmentOrHost(pass.getDepartment())
                .purpose(pass.getReason())
                .currentStatus(pass.getStatus().name())
                .suggestedAction(ACTION_IN)
                .actionLabel("Confirm Faculty Re-Entry (IN Only)")
                .resultingStatus(FacultyOutpassStatus.RETURNED_TO_CAMPUS.name())
                .gateExitAt(pass.getDepartureTime())
                .expiresAt(expiresAt)
                .build();
    }

    private QrScanResponse scanFacultyOutpass(String qrToken, Gate gate, User guard, String requestedAction, String notes) {
        FacultyOutpass pass = facultyOutpassRepository.findByQrTokenForUpdate(qrToken)
                .orElseThrow(() -> new ResourceNotFoundException("Faculty Outpass not found for scanned QR token"));
        String previousStatus = pass.getStatus().name();
        String direction = resolveFacultyOutpassAction(pass);

        if (ACTION_OUT.equals(requestedAction)) {
            throw new BadRequestException("Faculty outpass QR scanning is permitted for campus return (IN) only");
        }
        assertRequestedActionMatches(requestedAction, direction, previousStatus);

        FacultyReturnConfirmRequest returnReq = FacultyReturnConfirmRequest.builder()
                .gateId(gate.getId())
                .guardNotes(StringUtils.hasText(notes) ? notes.trim() : "Confirmed via QR Scanner")
                .build();
        FacultyOutpassResponse updated = facultyOutpassService.confirmFacultyReturn(pass.getId(), returnReq, guard.getUsername());
        OffsetDateTime recordedAt = updated.getActualReturnTime();

        return QrScanResponse.builder()
                .success(true)
                .passType(StudentQrTokenService.TYPE_FACULTY_OUTPASS)
                .passTypeLabel("Faculty Outpass")
                .passId(pass.getId())
                .passReference(pass.getPassNumber())
                .holderName(pass.getFacultyName())
                .direction(direction)
                .previousStatus(previousStatus)
                .updatedStatus(updated.getStatus().name())
                .recordedAt(recordedAt != null ? recordedAt : OffsetDateTime.now())
                .gateId(gate.getId())
                .gateName(gate.getName())
                .processedBy(guard.getUsername())
                .message("Faculty Outpass IN recorded at " + gate.getName())
                .build();
    }

    private String resolveFacultyOutpassAction(FacultyOutpass pass) {
        if (pass.getStatus() == FacultyOutpassStatus.RETURNED_TO_CAMPUS) {
            throw new DuplicateResourceException("Faculty Outpass " + pass.getPassNumber() + " has already returned to campus");
        }
        if (pass.getStatus() != FacultyOutpassStatus.OUTPASS_GENERATED) {
            throw new BadRequestException("Faculty Outpass " + pass.getPassNumber() + " is not eligible for QR scan (status: " + pass.getStatus() + ")");
        }
        return ACTION_IN;
    }

    // =========================================================================
    // 4. VISITOR PASS (VIS)
    // =========================================================================

    private QrVerifyResponse verifyVisitorPass(String qrToken, OffsetDateTime expiresAt) {
        Visitor visitor = visitorRepository.findByQrToken(qrToken)
                .orElseThrow(() -> new ResourceNotFoundException("Visitor pass not found for scanned QR token"));
        validateVisitorEligibleForCheckout(visitor);

        String passNumber = "PICT-PASS-" + String.format("%06d", visitor.getId());
        PassStatus effectiveStatus = visitor.getStatus() != null ? visitor.getStatus() : PassStatus.APPROVED;

        return QrVerifyResponse.builder()
                .valid(true)
                .passType(StudentQrTokenService.TYPE_VISITOR)
                .passTypeLabel("Visitor Pass")
                .passId(visitor.getId())
                .passReference(passNumber)
                .holderName(visitor.getName())
                .holderIdentifier(maskMobile(visitor.getMobile()))
                .departmentOrHost("Host: " + (visitor.getHostName() != null ? visitor.getHostName() : "Campus Visit"))
                .purpose(visitor.getPurpose())
                .currentStatus(effectiveStatus.name())
                .suggestedAction(ACTION_OUT)
                .actionLabel("Record Visitor Check-Out (OUT)")
                .resultingStatus(PassStatus.COMPLETED.name())
                .gateExitAt(visitor.getTimeIn())
                .expiresAt(expiresAt)
                .build();
    }

    private QrScanResponse scanVisitorPass(String qrToken, Gate gate, User guard, String requestedAction, String notes) {
        Visitor visitor = visitorRepository.findByQrTokenForUpdate(qrToken)
                .orElseThrow(() -> new ResourceNotFoundException("Visitor pass not found for scanned QR token"));
        validateVisitorEligibleForCheckout(visitor);

        PassStatus effectiveStatus = visitor.getStatus() != null ? visitor.getStatus() : PassStatus.APPROVED;
        String previousStatus = effectiveStatus.name();
        assertRequestedActionMatches(requestedAction, ACTION_OUT, previousStatus);

        String checkoutNotes = StringUtils.hasText(notes)
                ? notes.trim() + " (QR Checkout at " + gate.getName() + ")"
                : "QR Checkout at " + gate.getName();

        VisitorResponse updated = visitorService.checkOut(
                VisitorCheckOutRequest.builder()
                        .visitorId(visitor.getId())
                        .notes(checkoutNotes)
                        .build(),
                guard.getUsername()
        );

        String passNumber = "PICT-PASS-" + String.format("%06d", visitor.getId());
        return QrScanResponse.builder()
                .success(true)
                .passType(StudentQrTokenService.TYPE_VISITOR)
                .passTypeLabel("Visitor Pass")
                .passId(visitor.getId())
                .passReference(passNumber)
                .holderName(visitor.getName())
                .direction(ACTION_OUT)
                .previousStatus(previousStatus)
                .updatedStatus(updated.getStatus() != null ? updated.getStatus().name() : PassStatus.COMPLETED.name())
                .recordedAt(updated.getTimeOut() != null ? updated.getTimeOut() : OffsetDateTime.now())
                .gateId(gate.getId())
                .gateName(gate.getName())
                .processedBy(guard.getUsername())
                .message("Visitor Check-Out recorded at " + gate.getName())
                .build();
    }

    private void validateVisitorEligibleForCheckout(Visitor visitor) {
        PassStatus effectiveStatus = visitor.getStatus() != null ? visitor.getStatus() : PassStatus.APPROVED;
        if (visitor.getTimeOut() != null
                || effectiveStatus == PassStatus.COMPLETED
                || effectiveStatus == PassStatus.AUTO_CLOSED_EOD) {
            throw new DuplicateResourceException("Visitor Pass #" + visitor.getId() + " has already checked out/closed");
        }
        if (!studentQrTokenService.isVisitorQrEligible(effectiveStatus, visitor.getTimeOut())) {
            throw new BadRequestException("Visitor Pass #" + visitor.getId() + " is not eligible for QR scan (status: " + effectiveStatus + ")");
        }
    }

    private String maskMobile(String mobile) {
        if (!StringUtils.hasText(mobile) || mobile.length() < 4) {
            return "****";
        }
        return "*".repeat(mobile.length() - 4) + mobile.substring(mobile.length() - 4);
    }
}
