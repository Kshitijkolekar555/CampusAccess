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
public class QrScanResponse {

    private Boolean success;
    private String passType;
    private String passTypeLabel;
    private Long passId;
    private String passReference;
    private String holderName;
    private String direction;
    private String previousStatus;
    private String updatedStatus;
    private OffsetDateTime recordedAt;
    private Long gateId;
    private String gateName;
    private String processedBy;
    private Boolean isLateReturn;
    private String message;
}
