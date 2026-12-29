package com.pict.gatesecurity.mapper;

import com.pict.gatesecurity.dto.visitor.VisitorResponse;
import com.pict.gatesecurity.entity.Visitor;
import com.pict.gatesecurity.entity.enums.PassStatus;
import com.pict.gatesecurity.util.QrCodeGenerator;
import com.pict.gatesecurity.util.StudentQrTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

@Component
@RequiredArgsConstructor
public class VisitorMapper {

    private final QrCodeGenerator qrCodeGenerator;
    private final StudentQrTokenService studentQrTokenService;

    public VisitorResponse toResponse(Visitor visitor) {
        if (visitor == null) {
            return null;
        }

        String passNumber = "PICT-PASS-" + String.format("%06d", visitor.getId());
        PassStatus effectiveStatus = visitor.getStatus() != null
                ? visitor.getStatus()
                : PassStatus.APPROVED;

        boolean qrEligible = studentQrTokenService.isVisitorQrEligible(effectiveStatus, visitor.getTimeOut());
        String qrCodeDataUrl = null;
        OffsetDateTime qrIssuedAt = null;
        if (qrEligible) {
            String token = studentQrTokenService.resolveToken(
                    StudentQrTokenService.TYPE_VISITOR,
                    visitor.getQrToken(),
                    visitor.getId(),
                    visitor.getCreatedAt()
            );
            OffsetDateTime expiresAt = visitor.getTimeIn() != null
                    ? visitor.getTimeIn().plusHours(4)
                    : (visitor.getCreatedAt() != null ? visitor.getCreatedAt().plusHours(4) : null);
            String qrPayload = studentQrTokenService.buildSignedPayload(
                    StudentQrTokenService.TYPE_VISITOR,
                    token,
                    expiresAt
            );
            qrCodeDataUrl = qrCodeGenerator.generateQrCodeBase64(qrPayload, 250, 250);
            qrIssuedAt = visitor.getQrIssuedAt() != null ? visitor.getQrIssuedAt() : visitor.getTimeIn();
        }

        return VisitorResponse.builder()
                .id(visitor.getId())
                .name(visitor.getName())
                .mobile(visitor.getMobile())
                .purpose(visitor.getPurpose())
                .hostName(visitor.getHostName())
                .hostType(visitor.getHostType())
                .hostDepartment(visitor.getHostDepartment())
                .studentPrn(visitor.getStudentPrn())
                .gateId(visitor.getGate() != null ? visitor.getGate().getId() : null)
                .gateName(visitor.getGate() != null ? visitor.getGate().getName() : null)
                .vehicleNumber(visitor.getVehicleNumber())
                .timeIn(visitor.getTimeIn())
                .timeOut(visitor.getTimeOut())
                .idProofType(visitor.getIdProofType())
                .idProofNumber(visitor.getIdProofNumber())
                .photoUrl(visitor.getPhotoUrl() != null && !visitor.getPhotoUrl().isBlank() ? visitor.getPhotoUrl() : visitor.getPhotoPath())
                .faceId(visitor.getFaceId())
                .isBlacklistedMatch(visitor.getIsBlacklistedMatch())
                .notes(visitor.getNotes())
                .createdAt(visitor.getCreatedAt())
                .createdByUsername(visitor.getCreatedBy() != null ? visitor.getCreatedBy().getUsername() : null)
                .passNumber(passNumber)
                .qrEligible(qrEligible)
                .qrCodeDataUrl(qrCodeDataUrl)
                .qrIssuedAt(qrIssuedAt)
                .faceEnrolled(visitor.getFaceId() != null && !visitor.getFaceId().isBlank())
                .status(effectiveStatus)
                .build();
    }
}
