import React, { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { guardApi } from '../api/guards';
import { gateApi } from '../api/gates';
import { Guard } from '../types';
import { DataTable, Column } from '../components/ui/DataTable';
import { Pagination } from '../components/ui/Pagination';
import { Button } from '../components/ui/Button';
import { Badge } from '../components/ui/Badge';
import { Modal } from '../components/ui/Modal';
import { Input } from '../components/ui/Input';
import { Select } from '../components/ui/Select';
import { ShieldCheck, Plus, UserCheck } from 'lucide-react';
import { toast } from 'sonner';

export const Guards: React.FC = () => {
  const queryClient = useQueryClient();
  const [page, setPage] = useState(0);
  const [isCreateOpen, setIsCreateOpen] = useState(false);

  const [form, setForm] = useState({
    userId: 1,
    employeeCode: 'GUARD-001',
    assignedGateId: 1,
  });

  const { data: pageData, isLoading } = useQuery({
    queryKey: ['guards', page],
    queryFn: () => guardApi.getGuards({ page, size: 10 }),
  });

  const { data: gates } = useQuery({
    queryKey: ['gates'],
    queryFn: () => gateApi.getAllGates(true),
  });

  const createMutation = useMutation({
    mutationFn: guardApi.createGuard,
    onSuccess: () => {
      toast.success('Guard profile mapped successfully!');
      queryClient.invalidateQueries({ queryKey: ['guards'] });
      setIsCreateOpen(false);
    },
    onError: (err: any) => {
      toast.error(err.response?.data?.message || 'Failed to register guard profile');
    },
  });

  const columns: Column<Guard>[] = [
    {
      header: 'Employee Code',
      render: (g) => (
        <span className="font-mono text-indigo-600 font-bold">
          {g.employeeCode || g.badgeNumber}
        </span>
      ),
    },
    {
      header: 'Guard Name',
      render: (g) => (
        <div>
          <p className="font-semibold text-slate-900">{g.fullName || g.username}</p>
          <p className="text-xs text-slate-500">{g.phone || 'No phone'}</p>
        </div>
      ),
    },
    {
      header: 'Assigned Gate',
      render: (g) => (
        <span className="text-slate-900 font-medium">
          {g.assignedGateName || 'Unassigned'}
        </span>
      ),
    },
    {
      header: 'Status',
      render: (g) => <Badge variant={g.active ? 'success' : 'default'}>{g.active ? 'Active' : 'Inactive'}</Badge>,
    },
  ];

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h2 className="text-xl font-bold font-sans text-slate-900">
            Guard Staff
          </h2>
          <p className="text-xs text-slate-500">Security personnel badge registration and gate duty assignments.</p>
        </div>
        <Button variant="primary" leftIcon={<Plus className="w-4 h-4" />} onClick={() => setIsCreateOpen(true)}>
          Register Guard
        </Button>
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

      {/* Modal */}
      <Modal isOpen={isCreateOpen} onClose={() => setIsCreateOpen(false)} title="Register Guard Employee Profile">
        <form onSubmit={(e) => { e.preventDefault(); createMutation.mutate(form); }} className="space-y-4">
          <Input label="User ID (System Account)" type="number" required value={form.userId} onChange={(e) => setForm({ ...form, userId: Number(e.target.value) })} />
          <Input label="Security Employee Code" required value={form.employeeCode} onChange={(e) => setForm({ ...form, employeeCode: e.target.value })} />
          <Select
            label="Assigned Gate"
            value={form.assignedGateId}
            onChange={(e) => setForm({ ...form, assignedGateId: Number(e.target.value) })}
            options={gates?.map((g) => ({ label: g.name, value: g.id }))}
          />
          <div className="flex justify-end gap-3 pt-4 border-t border-slate-200">
            <Button type="button" variant="outline" onClick={() => setIsCreateOpen(false)}>Cancel</Button>
            <Button type="submit" variant="primary" isLoading={createMutation.isPending}>Register Guard</Button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
