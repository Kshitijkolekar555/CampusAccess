package com.pict.gatesecurity.controller;

import com.pict.gatesecurity.common.ApiResponse;
import com.pict.gatesecurity.dto.qr.QrScanRequest;
import com.pict.gatesecurity.dto.qr.QrScanResponse;
import com.pict.gatesecurity.dto.qr.QrVerifyRequest;
import com.pict.gatesecurity.dto.qr.QrVerifyResponse;
import com.pict.gatesecurity.service.GateQrScanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/gate/qr")
@RequiredArgsConstructor
@Tag(name = "Guard QR Scanner", description = "Unified Gate QR verification and movement recording for SGP, HOP, FAC, and VIS passes")
public class GateQrScanController {

    private final GateQrScanService gateQrScanService;

    @PostMapping("/verify")
    @PreAuthorize("hasAnyRole('SECURITY_GUARD', 'GUARD', 'SECURITY_OFFICER', 'ADMIN')")
    @Operation(summary = "Verify QR Pass", description = "Verifies CAQR1 signature, expiry, token lookup, and returns preview without modifying state")
    public ResponseEntity<ApiResponse<QrVerifyResponse>> verifyQr(
            @Valid @RequestBody QrVerifyRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        QrVerifyResponse response = gateQrScanService.verifyQr(request, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success(response, "QR code verified successfully"));
    }

    @PostMapping("/scan")
    @PreAuthorize("hasAnyRole('SECURITY_GUARD', 'GUARD', 'SECURITY_OFFICER', 'ADMIN')")
    @Operation(summary = "Execute QR Gate Scan", description = "Transactionally verifies QR and records IN or OUT gate movement via the underlying pass service")
    public ResponseEntity<ApiResponse<QrScanResponse>> scanQr(
            @Valid @RequestBody QrScanRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        QrScanResponse response = gateQrScanService.scanQr(request, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success(response, response.getMessage()));
    }
}
