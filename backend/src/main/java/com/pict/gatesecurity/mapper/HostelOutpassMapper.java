package com.pict.gatesecurity.mapper;

import com.pict.gatesecurity.dto.outpass.HostelOutpassResponse;
import com.pict.gatesecurity.entity.HostelOutpass;
import com.pict.gatesecurity.util.QrCodeGenerator;
import com.pict.gatesecurity.util.StudentQrTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class HostelOutpassMapper {

    private static final int QR_SIZE_PX = 240;

    private final QrCodeGenerator qrCodeGenerator;
    private final StudentQrTokenService studentQrTokenService;

    public HostelOutpassResponse toResponse(HostelOutpass outpass) {
        if (outpass == null) {
            return null;
        }

        boolean qrEligible = studentQrTokenService.isHostelOutpassEligible(outpass.getStatus());
        String qrCodeDataUrl = null;
        if (qrEligible) {
            String effectiveToken = studentQrTokenService.resolveToken(
                    StudentQrTokenService.TYPE_HOSTEL_OUTPASS,
                    outpass.getQrToken(),
                    outpass.getId(),
                    outpass.getCreatedAt()
            );
            String payload = studentQrTokenService.buildSignedPayload(
                    StudentQrTokenService.TYPE_HOSTEL_OUTPASS,
                    effectiveToken,
                    outpass.getExpectedReturnTime()
            );
            qrCodeDataUrl = qrCodeGenerator.generateQrCodeBase64(payload, QR_SIZE_PX, QR_SIZE_PX);
        }

        return HostelOutpassResponse.builder()
                .id(outpass.getId())
                .studentUserId(outpass.getStudentUser() != null ? outpass.getStudentUser().getId() : null)
                .studentUsername(outpass.getStudentUser() != null ? outpass.getStudentUser().getUsername() : null)
                .studentName(outpass.getStudentName())
                .studentPrn(outpass.getStudentPrn())
                .studentMobile(outpass.getStudentMobile())
                .studentRoom(outpass.getStudentRoom())
                .studentHostel(outpass.getStudentHostel())
                .studentClass(outpass.getStudentClass())
                .studentDivision(outpass.getStudentDivision())
                .reason(outpass.getReason())
                .studentNote(outpass.getStudentNote())
                .destination(outpass.getDestination())
                .departureTime(outpass.getDepartureTime())
                .expectedReturnTime(outpass.getExpectedReturnTime())
                .actualReturnTime(outpass.getActualReturnTime())
                .parentContact(outpass.getParentContact())
                .emergencyContact(outpass.getEmergencyContact())
                .status(outpass.getStatus())
                .wardenId(outpass.getWarden() != null ? outpass.getWarden().getId() : null)
                .wardenUsername(outpass.getWarden() != null ? outpass.getWarden().getUsername() : null)
                .wardenRemarks(outpass.getWardenRemarks())
                .rejectionReason(outpass.getRejectionReason())
                .wardenActedAt(outpass.getWardenActedAt())
                .gateExitAt(outpass.getGateExitAt())
                .gateEntryAt(outpass.getGateEntryAt())
                .gateId(outpass.getGate() != null ? outpass.getGate().getId() : null)
                .gateName(outpass.getGate() != null ? outpass.getGate().getName() : null)
                .isLateReturn(outpass.getIsLateReturn())
                .createdAt(outpass.getCreatedAt())
                .createdByUsername(outpass.getCreatedBy() != null ? outpass.getCreatedBy().getUsername() : null)
                .qrEligible(qrEligible)
                .qrCodeDataUrl(qrCodeDataUrl)
                .qrIssuedAt(qrEligible ? outpass.getQrIssuedAt() : null)
                .build();
    }
}
