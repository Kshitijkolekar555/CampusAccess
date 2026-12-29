package com.pict.gatesecurity.mapper;

import com.pict.gatesecurity.dto.studentpass.StudentGatePassResponse;
import com.pict.gatesecurity.entity.StudentGatePass;
import com.pict.gatesecurity.util.QrCodeGenerator;
import com.pict.gatesecurity.util.StudentQrTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StudentGatePassMapper {

    private static final int QR_SIZE_PX = 240;

    private final QrCodeGenerator qrCodeGenerator;
    private final StudentQrTokenService studentQrTokenService;

    public StudentGatePassResponse toResponse(StudentGatePass pass) {
        if (pass == null) {
            return null;
        }

        boolean qrEligible = studentQrTokenService.isStudentGatePassEligible(pass.getStatus());
        String qrCodeDataUrl = null;
        if (qrEligible) {
            String effectiveToken = studentQrTokenService.resolveToken(
                    StudentQrTokenService.TYPE_STUDENT_GATE_PASS,
                    pass.getQrToken(),
                    pass.getId(),
                    pass.getCreatedAt()
            );
            String payload = studentQrTokenService.buildSignedPayload(
                    StudentQrTokenService.TYPE_STUDENT_GATE_PASS,
                    effectiveToken,
                    pass.getExpectedReturnTime()
            );
            qrCodeDataUrl = qrCodeGenerator.generateQrCodeBase64(payload, QR_SIZE_PX, QR_SIZE_PX);
        }

        return StudentGatePassResponse.builder()
                .id(pass.getId())
                .studentUserId(pass.getStudentUser() != null ? pass.getStudentUser().getId() : null)
                .studentUsername(pass.getStudentUser() != null ? pass.getStudentUser().getUsername() : null)
                .studentName(pass.getStudentName())
                .studentPrn(pass.getStudentPrn())
                .studentMobile(pass.getStudentMobile())
                .studentClass(pass.getStudentClass())
                .studentDivision(pass.getStudentDivision())
                .studentDepartment(pass.getStudentDepartment())
                .purpose(pass.getPurpose())
                .destination(pass.getDestination())
                .departureTime(pass.getDepartureTime())
                .expectedReturnTime(pass.getExpectedReturnTime())
                .actualReturnTime(pass.getActualReturnTime())
                .status(pass.getStatus())
                .approvedById(pass.getApprovedBy() != null ? pass.getApprovedBy().getId() : null)
                .approvedByName(pass.getApprovedBy() != null ? pass.getApprovedBy().getUsername() : null)
                .approvalNotes(pass.getApprovalNotes())
                .rejectionReason(pass.getRejectionReason())
                .wardenApprovedAt(pass.getWardenApprovedAt())
                .gateExitAt(pass.getGateExitAt())
                .gateEntryAt(pass.getGateEntryAt())
                .gateId(pass.getGate() != null ? pass.getGate().getId() : null)
                .gateName(pass.getGate() != null ? pass.getGate().getName() : null)
                .createdAt(pass.getCreatedAt())
                .createdByUsername(pass.getCreatedBy() != null ? pass.getCreatedBy().getUsername() : null)
                .qrEligible(qrEligible)
                .qrCodeDataUrl(qrCodeDataUrl)
                .qrIssuedAt(qrEligible ? pass.getQrIssuedAt() : null)
                .build();
    }
}
