package com.pict.gatesecurity.dto.qr;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QrVerifyRequest {

    @NotBlank(message = "QR payload is required")
    private String qrPayload;
}
