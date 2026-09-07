import { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import axios from '../../lib/axios';
import { formatISTDateTime } from '../../lib/utils';
import { toast } from 'react-hot-toast';
import { Users, Mail, RefreshCw, Plus, Eye, Pencil, Trash2, ToggleRight, ToggleLeft, UserPlus } from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import Modal from '../../components/ui/Modal';
import Button from '../../components/ui/Button';

const ROLES = ['STUDENT', 'INSTRUCTOR', 'ADMIN'];
const fetchUsers = async () => {
  const res = await axios.get('/admin/users', { params: { size: 1000 } });
  return res.data.content || res.data;
};

export default function UserManagementPage() {
  const queryClient = useQueryClient();
  const [modal, setModal] = useState(null); // null | { mode: 'create'|'view'|'edit', user? }
  const [confirmDialog, setConfirmDialog] = useState(null); // { action, title, message, userId?, role? }

  const { data: users = [], isLoading: loading } = useQuery({
    queryKey: ['admin-users'],
    queryFn: fetchUsers,
  });

  const invalidateUsers = () => {
    queryClient.invalidateQueries({ queryKey: ['admin-users'] });
    queryClient.invalidateQueries({ queryKey: ['admin-instructors'] });
    queryClient.invalidateQueries({ queryKey: ['admin-dashboard-stats'] });
  };

  // ─── Create ──────────────────────────────────────────────

  const createMutation = useMutation({
    mutationFn: (form) => axios.post('/admin/users', form),
    onSuccess: () => {
      toast.success('User created');
      setModal(null);
      invalidateUsers();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to create user'),
  });

  // ─── Update ──────────────────────────────────────────────

  const updateMutation = useMutation({
    mutationFn: ({ userId, data }) => axios.put(`/admin/users/${userId}`, data),
    onSuccess: () => {
      toast.success('User updated');
      setModal(null);
      invalidateUsers();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update user'),
  });

  // ─── Delete ──────────────────────────────────────────────

  const deleteMutation = useMutation({
    mutationFn: (userId) => axios.delete(`/admin/users/${userId}`),
    onSuccess: () => {
      toast.success('User deleted');
      invalidateUsers();
    },
    onError: () => toast.error('Failed to delete user'),
  });

  // ─── Toggle Status ───────────────────────────────────────

  const statusMutation = useMutation({
    mutationFn: ({ userId, accountStatus }) => axios.put(`/admin/users/${userId}`, { accountStatus }),
    onSuccess: (_, vars) => {
      const newStatus = vars.accountStatus;
      toast.success(`User ${newStatus === 'ACTIVE' ? 'activated' : 'deactivated'}`);
      invalidateUsers();
    },
    onError: () => toast.error('Failed to update status'),
  });

  // ─── Assign Role ─────────────────────────────────────────

  const roleMutation = useMutation({
    mutationFn: ({ userId, role }) => axios.put(`/admin/users/${userId}`, { role }),
    onSuccess: () => {
      toast.success('Role updated');
      invalidateUsers();
    },
    onError: () => toast.error('Failed to update role'),
  });

  if (loading) return <div className="text-center py-12 text-gray-500">Loading users...</div>;

  return (
    <div>
      <PageHeader
        title="Users"
        subtitle="Create, view, update, and manage all user accounts"
        variant="hero"
        eyebrow="User Management"
        icon={Users}
        actions={
          <>
            <Button variant="secondary" size="md" onClick={() => queryClient.invalidateQueries({ queryKey: ['admin-users'] })}>
              <RefreshCw className="h-4 w-4" /> Refresh
            </Button>
            <Button onClick={() => setModal({ mode: 'create' })}>
              <Plus className="h-4 w-4" /> New User
            </Button>
          </>
        }
      />

      <div className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full">
            <thead className="bg-gray-50 border-b">
              <tr>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">ID</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Name</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Email</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Role</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Status</th>
                <th className="text-right px-6 py-3 text-xs font-medium text-gray-500 uppercase">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-100">
              {users.map((user) => (
                <tr key={user.userId} className="hover:bg-gray-50">
                  <td className="px-6 py-4 text-sm text-gray-500">{user.userId}</td>
                  <td className="px-6 py-4 min-w-[160px]">
                    <div className="flex items-center">
                      <Users className="h-5 w-5 text-gray-400 mr-3 shrink-0" />
                      <span className="text-sm font-medium text-gray-900 leading-snug">{user.fullName}</span>
                    </div>
                  </td>
                  <td className="px-6 py-4 min-w-[220px]">
                    <div className="flex items-center">
                      <Mail className="h-4 w-4 text-gray-400 mr-2 shrink-0" />
                      <span className="text-sm text-gray-600 truncate">{user.email}</span>
                    </div>
                  </td>
                  <td className="px-6 py-4">
                    <select
                      value={user.role}
                      onChange={(e) => setConfirmDialog({
                        action: 'assignRole',
                        title: 'Change User Role',
                        message: `Are you sure you want to change ${user.fullName}'s role to ${e.target.value}?`,
                        userId: user.userId,
                        role: e.target.value,
                      })}
                      className="text-sm border border-gray-300 rounded-lg px-3 py-1.5 bg-white"
                    >
                      {ROLES.map((r) => <option key={r} value={r}>{r}</option>)}
                    </select>
                  </td>
                  <td className="px-6 py-4">
                    <span className={`inline-flex items-center gap-1.5 px-3 py-1 text-xs font-medium rounded-full ${
                      user.accountStatus === 'ACTIVE'
                        ? 'bg-green-50 text-green-700'
                        : 'bg-red-50 text-red-700'
                    }`}>
                      {user.accountStatus}
                    </span>
                  </td>
                  <td className="px-6 py-4 text-right whitespace-nowrap">
                    <button onClick={() => setModal({ mode: 'view', user })} className="text-gray-400 hover:text-gray-600 p-2" title="View">
                      <Eye className="h-4 w-4" />
                    </button>
                    <button onClick={() => setModal({ mode: 'edit', user })} className="text-blue-500 hover:text-blue-700 p-2" title="Edit">
                      <Pencil className="h-4 w-4" />
                    </button>
                    <button onClick={() => setConfirmDialog({
                      action: 'toggleStatus',
                      title: `${user.accountStatus === 'ACTIVE' ? 'Deactivate' : 'Activate'} User`,
                      message: `Are you sure you want to ${user.accountStatus === 'ACTIVE' ? 'deactivate' : 'activate'} ${user.fullName}?`,
                      user,
                    })} className="p-2" title={user.accountStatus === 'ACTIVE' ? 'Deactivate' : 'Activate'}>
                      {user.accountStatus === 'ACTIVE'
                        ? <ToggleRight className="h-4 w-4 text-green-500 hover:text-green-700" />
                        : <ToggleLeft className="h-4 w-4 text-red-400 hover:text-red-600" />
                      }
                    </button>
                    <button onClick={() => setConfirmDialog({
                      action: 'delete',
                      title: 'Delete User',
                      message: `Are you sure you want to delete ${user.fullName}? This cannot be undone.`,
                      userId: user.userId,
                    })} className="text-red-500 hover:text-red-700 p-2" title="Delete">
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </td>
                </tr>
              ))}
              {users.length === 0 && (
                <tr><td colSpan={6} className="text-center py-8 text-gray-500">No users found</td></tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* ─── Create / Edit Modal ──────────────────────────── */}
      {(modal?.mode === 'create' || modal?.mode === 'edit') && (
        <UserFormModal
          mode={modal.mode}
          user={modal.user}
          onSave={modal.mode === 'create' ? (data) => createMutation.mutate(data) : (data) => updateMutation.mutate({ userId: modal.user.userId, data })}
          onClose={() => setModal(null)}
        />
      )}

      {/* ─── View Modal ──────────────────────────────────── */}
      {modal?.mode === 'view' && (
        <UserViewModal user={modal.user} onClose={() => setModal(null)} />
      )}

      {/* ─── Confirmation Dialog ──────────────────────────── */}
      <ConfirmDialog
        isOpen={!!confirmDialog}
        onClose={() => setConfirmDialog(null)}
        onConfirm={async () => {
          const cd = confirmDialog;
          setConfirmDialog(null);
          if (cd.action === 'delete') deleteMutation.mutate(cd.userId);
          else if (cd.action === 'toggleStatus') statusMutation.mutate({ userId: cd.user.userId, accountStatus: cd.user.accountStatus === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE' });
          else if (cd.action === 'assignRole') roleMutation.mutate({ userId: cd.userId, role: cd.role });
        }}
        title={confirmDialog?.title || 'Confirm'}
        message={confirmDialog?.message}
        confirmLabel={confirmDialog?.action === 'delete' ? 'Delete' : 'Confirm'}
        variant={confirmDialog?.action === 'delete' ? 'danger' : 'primary'}
      />
    </div>
  );
}

// ─── User Form Modal (Create / Edit) ─────────────────────

function UserFormModal({ mode, user, onSave, onClose }) {
  const [form, setForm] = useState({
    fullName: user?.fullName || '',
    email: user?.email || '',
    password: '',
    role: user?.role || 'STUDENT',
    accountStatus: user?.accountStatus || 'ACTIVE',
  });

  const handleSubmit = (e) => {
    e.preventDefault();
    const data = { ...form };
    if (mode === 'edit' && !data.password) delete data.password;
    onSave(data);
  };

  return (
    <Modal
      isOpen
      onClose={onClose}
      title={mode === 'create' ? 'Create User' : 'Edit User'}
      subtitle={mode === 'create' ? 'Add a new user to the portal' : `Editing user #${user?.userId}`}
      icon={mode === 'create' ? UserPlus : Pencil}
      size="lg"
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1">Full Name *</label>
          <input required value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })}
            className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none" placeholder="John Doe" />
        </div>
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1">Email *</label>
          <input required type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })}
            className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none" placeholder="john@example.com" />
        </div>
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1">
            Password{mode === 'create' && <span className="text-red-500"> *</span>}
            {mode === 'edit' && <span className="text-gray-400 font-normal"> (leave blank to keep current)</span>}
          </label>
          <input type="password" value={form.password}
            onChange={(e) => setForm({ ...form, password: e.target.value })}
            required={mode === 'create'} minLength={8}
            className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none" placeholder="Min 8 chars, 1 uppercase, 1 digit" />
        </div>
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Role</label>
            <select value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value })}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none">
              {ROLES.map((r) => <option key={r} value={r}>{r}</option>)}
            </select>
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Status</label>
            <select value={form.accountStatus} onChange={(e) => setForm({ ...form, accountStatus: e.target.value })}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none">
              <option value="ACTIVE">ACTIVE</option>
              <option value="INACTIVE">INACTIVE</option>
            </select>
          </div>
        </div>
        <div className="flex justify-end gap-3 pt-2">
          <Button type="button" variant="secondary" onClick={onClose}>Cancel</Button>
          <Button type="submit">{mode === 'create' ? 'Create User' : 'Save Changes'}</Button>
        </div>
      </form>
    </Modal>
  );
}

// ─── User View Modal ─────────────────────────────────────

function UserViewModal({ user, onClose }) {
  return (
    <Modal
      isOpen
      onClose={onClose}
      title="User Details"
      subtitle="Account information"
      icon={Eye}
      size="lg"
    >
      <div className="space-y-4">
        <div className="flex items-center gap-4 pb-4 border-b border-gray-100">
          <div className="h-14 w-14 rounded-full bg-indigo-100 flex items-center justify-center text-indigo-700 font-bold text-lg shrink-0">
            {user.fullName?.charAt(0).toUpperCase()}
          </div>
          <div className="min-w-0">
            <p className="text-lg font-semibold text-gray-900 truncate">{user.fullName}</p>
            <p className="text-sm text-gray-500 truncate">{user.email}</p>
          </div>
        </div>
        <div className="grid grid-cols-2 gap-4 text-sm">
          <div>
            <span className="text-gray-500">User ID</span>
            <p className="font-medium text-gray-900">#{user.userId}</p>
          </div>
          <div>
            <span className="text-gray-500">Role</span>
            <p className="font-medium text-gray-900">{user.role}</p>
          </div>
          <div>
            <span className="text-gray-500">Status</span>
            <span className={`inline-flex ml-1 px-2 py-0.5 text-xs font-medium rounded-full ${
              user.accountStatus === 'ACTIVE' ? 'bg-green-50 text-green-700' : 'bg-red-50 text-red-700'
            }`}>{user.accountStatus}</span>
          </div>
          <div>
            <span className="text-gray-500">Account Created</span>
            <p className="font-medium text-gray-900">{formatISTDateTime(user.createdAt, { dateOnly: true })}</p>
          </div>
        </div>
      </div>
      <div className="flex justify-end mt-6">
        <Button variant="secondary" onClick={onClose}>Close</Button>
      </div>
    </Modal>
  );
}
