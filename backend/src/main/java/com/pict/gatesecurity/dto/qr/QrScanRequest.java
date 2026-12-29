package com.pict.gatesecurity.dto.qr;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QrScanRequest {

    @NotBlank(message = "QR payload is required")
    private String qrPayload;

    @NotNull(message = "Gate ID is required")
    private Long gateId;

    /**
     * Optional expected movement direction ("OUT" or "IN") confirmed by the guard.
     * When provided, mismatching server-derived direction is rejected as stale/duplicate.
     */
    private String action;

    private String notes;
}
