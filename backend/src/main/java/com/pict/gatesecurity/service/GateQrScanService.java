package com.pict.gatesecurity.service;

import com.pict.gatesecurity.dto.qr.QrScanRequest;
import com.pict.gatesecurity.dto.qr.QrScanResponse;
import com.pict.gatesecurity.dto.qr.QrVerifyRequest;
import com.pict.gatesecurity.dto.qr.QrVerifyResponse;

public interface GateQrScanService {

    QrVerifyResponse verifyQr(QrVerifyRequest request, String guardUsername);

    QrScanResponse scanQr(QrScanRequest request, String guardUsername);
}
