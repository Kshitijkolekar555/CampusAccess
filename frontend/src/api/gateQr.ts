import { api } from './axios';
import { ApiResponse, QrScanResponse, QrVerifyResponse } from '../types';

export const gateQrApi = {
  verifyQr: async (qrPayload: string) => {
    const res = await api.post<ApiResponse<QrVerifyResponse>>('/gate/qr/verify', { qrPayload });
    return res.data.data;
  },

  scanQr: async (data: {
    qrPayload: string;
    gateId: number;
    action?: 'OUT' | 'IN';
    notes?: string;
  }) => {
    const res = await api.post<ApiResponse<QrScanResponse>>('/gate/qr/scan', data);
    return res.data.data;
  },
};
