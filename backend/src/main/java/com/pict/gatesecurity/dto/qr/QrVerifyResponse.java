package com.pict.gatesecurity.dto.qr;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QrVerifyResponse {

    private Boolean valid;
    private String passType;
    private String passTypeLabel;
    private Long passId;
    private String passReference;
    private String holderName;
    private String holderIdentifier;
    private String departmentOrHost;
    private String purpose;
    private String currentStatus;
    private String suggestedAction;
    private String actionLabel;
    private String resultingStatus;
    private OffsetDateTime gateExitAt;
    private OffsetDateTime expectedReturnTime;
    private OffsetDateTime expiresAt;
}
