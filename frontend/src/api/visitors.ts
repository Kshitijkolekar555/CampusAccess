import axios from 'axios';
import { api } from './axios';
import { ApiResponse, PageResponse, Visitor } from '../types';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api/v1';

export const visitorApi = {
  checkIn: async (data: any) => {
    const res = await api.post<ApiResponse<Visitor>>('/visitors/check-in', data);
    return res.data.data;
  },

  checkOut: async (data: { visitorId?: number; passNumber?: string; mobile?: string }) => {
    const res = await api.post<ApiResponse<Visitor>>('/visitors/check-out', data);
    return res.data.data;
  },

  getActiveInside: async () => {
    const res = await api.get<ApiResponse<Visitor[]>>('/visitors/inside');
    return res.data.data;
  },

  getById: async (id: number) => {
    const res = await api.get<ApiResponse<Visitor>>(`/visitors/${id}`);
    return res.data.data;
  },

  getVisitors: async (params?: Record<string, any>) => {
    const res = await api.get<ApiResponse<PageResponse<Visitor>>>('/visitors', { params });
    return res.data.data;
  },

  recognizeFace: async (photoBlob: Blob) => {
    const formData = new FormData();
    formData.append('photo', photoBlob, 'captured_visitor.jpg');
    const res = await api.post<any>('/visitors/recognize', formData);
    return res.data;
  },

  lookupByMobile: async (mobile: string) => {
    const res = await api.get<ApiResponse<Visitor>>('/visitors/lookup/mobile', {
      params: { mobile }
    });
    return res.data.data;
  },

  registerWithPhoto: async (photoBlob: Blob | null, data: any) => {
    const formData = new FormData();
    if (photoBlob) {
      formData.append('photo', photoBlob, 'visitor_photo.jpg');
    }
    formData.append(
      'data',
      new Blob([JSON.stringify(data)], { type: 'application/json' })
    );
    const res = await api.post<ApiResponse<Visitor>>('/visitors/register-with-photo', formData, {
      withCredentials: true,
    });
    return res.data.data;
  },

  deleteVisitor: async (id: number) => {
    const res = await api.delete<ApiResponse<void>>(`/visitors/${id}`);
    return res.data;
  },

  requestToken: async (data: any, photoBlob?: Blob | null) => {
    const formData = new FormData();
    if (photoBlob) {
      formData.append('photo', photoBlob, 'visitor_token_photo.jpg');
    }
    formData.append(
      'data',
      new Blob([JSON.stringify(data)], { type: 'application/json' })
    );
    const res = await api.post<ApiResponse<Visitor>>('/visitors/request-token', formData, {
      withCredentials: true,
    });
    return res.data.data;
  },

  getMyPortalPass: async (portalAccessToken?: string | null): Promise<Visitor | null> => {
    try {
      const headers = portalAccessToken ? { 'X-Visitor-Token': portalAccessToken } : undefined;
      const res = await axios.get<ApiResponse<Visitor>>(`${API_BASE_URL}/visitors/my-pass`, {
        withCredentials: true,
        headers,
      });
      return res.data.data;
    } catch (err: any) {
      if (err.response?.status === 401 || err.response?.status === 403 || err.response?.status === 404) {
        return null;
      }
      throw err;
    }
  },

  clearMyPortalPass: async (): Promise<void> => {
    await axios.post(`${API_BASE_URL}/visitors/my-pass/clear`, {}, {
      withCredentials: true,
    });
  },

  getMyActiveToken: async () => {
    const res = await api.get<ApiResponse<Visitor | null>>('/visitors/my-active-token');
    return res.data.data;
  },

  getPendingTokens: async () => {
    const res = await api.get<ApiResponse<Visitor[]>>('/visitors/pending-tokens');
    return res.data.data;
  },

  getMyPendingRequests: async () => {
    const res = await api.get<ApiResponse<Visitor[]>>('/visitors/my-pending-requests');
    return res.data.data;
  },

  approveToken: async (id: number) => {
    const res = await api.put<ApiResponse<Visitor>>(`/visitors/${id}/approve`);
    return res.data.data;
  },

  rejectToken: async (id: number) => {
    const res = await api.put<ApiResponse<Visitor>>(`/visitors/${id}/reject`);
    return res.data.data;
  },
};
