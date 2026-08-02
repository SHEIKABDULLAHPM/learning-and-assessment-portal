import { useState, useEffect } from 'react';
import axios from '../../lib/axios';
import { toast } from 'react-hot-toast';
import { Users, Mail, Shield, RefreshCw, Plus, Eye, Pencil, Trash2, ToggleRight, ToggleLeft, X } from 'lucide-react';
import ConfirmDialog from '../../components/common/ConfirmDialog';

const ROLES = ['STUDENT', 'INSTRUCTOR', 'ADMIN'];
const STATUSES = ['ACTIVE', 'INACTIVE'];

export default function UserManagementPage() {
  const [users, setUsers] = useState([]);
  const [loading, setLoading] = useState(true);
  const [modal, setModal] = useState(null); // null | { mode: 'create'|'view'|'edit', user? }
  const [confirmDialog, setConfirmDialog] = useState(null); // { action, title, message, userId?, role? }

  useEffect(() => { fetchUsers(); }, []);

  const fetchUsers = async () => {
    try {
      setLoading(true);
      const res = await axios.get('/admin/users', { params: { size: 1000 } });
      setUsers(res.data.content || res.data);
    } catch {
      toast.error('Failed to load users');
    } finally {
      setLoading(false);
    }
  };

  // ─── Create ──────────────────────────────────────────────

  const handleCreate = async (form) => {
    try {
      await axios.post('/admin/users', form);
      toast.success('User created');
      setModal(null);
      fetchUsers();
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to create user');
    }
  };

  // ─── Update ──────────────────────────────────────────────

  const handleUpdate = async (userId, data) => {
    try {
      await axios.put(`/admin/users/${userId}`, data);
      toast.success('User updated');
      setModal(null);
      fetchUsers();
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to update user');
    }
  };

  // ─── Delete ──────────────────────────────────────────────

  const handleDelete = async (userId) => {
    try {
      await axios.delete(`/admin/users/${userId}`);
      toast.success('User deleted');
      fetchUsers();
    } catch {
      toast.error('Failed to delete user');
    }
  };

  // ─── Toggle Status ───────────────────────────────────────

  const toggleStatus = async (user) => {
    const newStatus = user.accountStatus === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE';
    try {
      await axios.put(`/admin/users/${user.userId}`, { accountStatus: newStatus });
      toast.success(`${user.fullName} ${newStatus === 'ACTIVE' ? 'activated' : 'deactivated'}`);
      fetchUsers();
    } catch {
      toast.error('Failed to update status');
    }
  };

  // ─── Assign Role ─────────────────────────────────────────

  const assignRole = async (userId, role) => {
    try {
      await axios.put(`/admin/users/${userId}`, { role });
      toast.success('Role updated');
      fetchUsers();
    } catch {
      toast.error('Failed to update role');
    }
  };

  if (loading) return <div className="text-center py-12 text-gray-500">Loading users...</div>;

  return (
    <div>
      <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-3 mb-6">
        <div>
          <h1 className="text-2xl font-bold text-gray-900">User Management</h1>
          <p className="text-gray-500 mt-1">Create, view, update, and manage all users</p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button onClick={fetchUsers} className="flex items-center px-3 py-2 text-sm bg-gray-100 rounded-lg hover:bg-gray-200">
            <RefreshCw className="h-4 w-4 mr-2" /> Refresh
          </button>
          <button onClick={() => setModal({ mode: 'create' })} className="flex items-center px-4 py-2 bg-purple-600 text-white rounded-lg hover:bg-purple-700">
            <Plus className="h-4 w-4 mr-2" /> New User
          </button>
        </div>
      </div>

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
                  <td className="px-6 py-4">
                    <div className="flex items-center">
                      <Users className="h-5 w-5 text-gray-400 mr-3" />
                      <span className="text-sm font-medium text-gray-900">{user.fullName}</span>
                    </div>
                  </td>
                  <td className="px-6 py-4">
                    <div className="flex items-center">
                      <Mail className="h-4 w-4 text-gray-400 mr-2" />
                      <span className="text-sm text-gray-600">{user.email}</span>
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
          onSave={modal.mode === 'create' ? handleCreate : (data) => handleUpdate(modal.user.userId, data)}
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
          if (cd.action === 'delete') await handleDelete(cd.userId);
          else if (cd.action === 'toggleStatus') await toggleStatus(cd.user);
          else if (cd.action === 'assignRole') await assignRole(cd.userId, cd.role);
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
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40" onClick={onClose}>
      <div className="bg-white rounded-xl shadow-xl w-full max-w-md mx-4 p-6" onClick={(e) => e.stopPropagation()}>
        <div className="flex items-center justify-between mb-4">
          <h2 className="text-lg font-semibold text-gray-900">{mode === 'create' ? 'Create User' : 'Edit User'}</h2>
          <button onClick={onClose} className="text-gray-400 hover:text-gray-600"><X className="h-5 w-5" /></button>
        </div>
        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Full Name *</label>
            <input required value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-purple-500 focus:border-purple-500 outline-none" placeholder="John Doe" />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Email *</label>
            <input required type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-purple-500 focus:border-purple-500 outline-none" placeholder="john@example.com" />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">
              Password {mode === 'edit' && <span className="text-gray-400 font-normal">(leave blank to keep current)</span>} *
            </label>
            <input type="password" value={form.password}
              onChange={(e) => setForm({ ...form, password: e.target.value })}
              required={mode === 'create'} minLength={6}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-purple-500 focus:border-purple-500 outline-none" placeholder="Min 6 characters" />
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Role</label>
              <select value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-purple-500 focus:border-purple-500 outline-none">
                {ROLES.map((r) => <option key={r} value={r}>{r}</option>)}
              </select>
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Status</label>
              <select value={form.accountStatus} onChange={(e) => setForm({ ...form, accountStatus: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-purple-500 focus:border-purple-500 outline-none">
                <option value="ACTIVE">ACTIVE</option>
                <option value="INACTIVE">INACTIVE</option>
              </select>
            </div>
          </div>
          <div className="flex justify-end gap-3 pt-2">
            <button type="button" onClick={onClose} className="px-4 py-2 text-sm text-gray-600 hover:bg-gray-100 rounded-lg">Cancel</button>
            <button type="submit" className="px-4 py-2 text-sm bg-purple-600 text-white rounded-lg hover:bg-purple-700">
              {mode === 'create' ? 'Create User' : 'Save Changes'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}

// ─── User View Modal ─────────────────────────────────────

function UserViewModal({ user, onClose }) {
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40" onClick={onClose}>
      <div className="bg-white rounded-xl shadow-xl w-full max-w-md mx-4 p-6" onClick={(e) => e.stopPropagation()}>
        <div className="flex items-center justify-between mb-4">
          <h2 className="text-lg font-semibold text-gray-900">User Details</h2>
          <button onClick={onClose} className="text-gray-400 hover:text-gray-600"><X className="h-5 w-5" /></button>
        </div>
        <div className="space-y-4">
          <div className="flex items-center gap-4 pb-4 border-b">
            <div className="h-14 w-14 rounded-full bg-purple-100 flex items-center justify-center text-purple-700 font-bold text-lg">
              {user.fullName?.charAt(0).toUpperCase()}
            </div>
            <div>
              <p className="text-lg font-semibold text-gray-900">{user.fullName}</p>
              <p className="text-sm text-gray-500">{user.email}</p>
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
              <p className="font-medium text-gray-900">{user.createdAt ? new Date(user.createdAt).toLocaleDateString() : '—'}</p>
            </div>
          </div>
        </div>
        <div className="flex justify-end mt-6">
          <button onClick={onClose} className="px-4 py-2 text-sm bg-gray-100 text-gray-700 rounded-lg hover:bg-gray-200">Close</button>
        </div>
      </div>
    </div>
  );
}
