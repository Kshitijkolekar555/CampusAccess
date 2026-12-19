import React, { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { notificationApi } from '../api/notifications';
import { NotificationItem } from '../types';
import { DataTable, Column } from '../components/ui/DataTable';
import { Pagination } from '../components/ui/Pagination';
import { Button } from '../components/ui/Button';
import { Badge } from '../components/ui/Badge';
import { Bell, RefreshCw, Trash2 } from 'lucide-react';
import { toast } from 'sonner';

export const Notifications: React.FC = () => {
  const queryClient = useQueryClient();
  const [page, setPage] = useState(0);

  const { data: pageData, isLoading } = useQuery({
    queryKey: ['notifications', page],
    queryFn: () => notificationApi.getNotifications({ page, size: 10 }),
  });

  const resendMutation = useMutation({
    mutationFn: notificationApi.resend,
    onSuccess: () => {
      toast.success('Notification resend triggered!');
      queryClient.invalidateQueries({ queryKey: ['notifications'] });
    },
    onError: (err: any) => {
      toast.error(err.response?.data?.message || 'Failed to resend notification');
    },
  });

  const deleteMutation = useMutation({
    mutationFn: notificationApi.deleteNotification,
    onSuccess: () => {
      toast.success('Notification removed');
      queryClient.invalidateQueries({ queryKey: ['notifications'] });
    },
    onError: (err: any) => {
      toast.error(err.response?.data?.message || 'Failed to remove notification');
    },
  });

  const columns: Column<NotificationItem>[] = [
    {
      header: 'Recipient',
      accessor: 'recipient',
      render: (n) => <span className="font-semibold text-slate-800">{n.recipient}</span>,
    },
    {
      header: 'Event Type',
      render: (n) => <Badge variant="purple">{n.eventType}</Badge>,
    },
    {
      header: 'Message',
      accessor: 'message',
      render: (n) => <span className="text-xs text-slate-600 max-w-xs truncate block">{n.message}</span>,
    },
    {
      header: 'Status',
      render: (n) => (
        <Badge variant={n.status === 'SENT' ? 'success' : n.status === 'FAILED' ? 'danger' : 'warning'}>
          {n.status}
        </Badge>
      ),
    },
    {
      header: 'Actions',
      render: (n) => (
        <div className="flex items-center gap-2">
          {n.status === 'FAILED' && (
            <Button variant="outline" size="sm" onClick={() => resendMutation.mutate(n.id)} leftIcon={<RefreshCw className="w-3.5 h-3.5" />}>
              Retry
            </Button>
          )}
          <Button variant="ghost" size="sm" onClick={() => deleteMutation.mutate(n.id)} className="text-rose-500">
            <Trash2 className="w-4 h-4" />
          </Button>
        </div>
      ),
    },
  ];

  return (
    <div className="space-y-6">
      <div>
        <h2 style={{ fontFamily: 'Inter, sans-serif', fontWeight: 600, fontSize: 22, color: 'var(--text)', margin: '0 0 4px 0', letterSpacing: '-0.01em' }}>
          Notifications
        </h2>
        <p style={{ fontFamily: 'Inter, sans-serif', fontSize: 12, color: 'var(--mute)', margin: 0 }}>Audit trail of automated email, SMS, and push notifications sent across campus.</p>
      </div>

      <DataTable columns={columns} data={pageData?.content || []} isLoading={isLoading} />
      {pageData && (
        <Pagination
          currentPage={pageData.page ?? pageData.pageNumber ?? page}
          totalPages={pageData.totalPages}
          totalElements={pageData.totalElements}
          pageSize={pageData.size ?? pageData.pageSize}
          onPageChange={setPage}
        />
      )}
    </div>
  );
};
