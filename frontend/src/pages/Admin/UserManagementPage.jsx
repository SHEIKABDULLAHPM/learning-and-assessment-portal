import { useState, useEffect, useRef } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import axios from '../../lib/axios';
import { formatISTDateTime } from '../../lib/utils';
import { toast } from 'react-hot-toast';
import {
  Users, Mail, RefreshCw, Plus, Eye, Pencil, Trash2, ToggleRight, ToggleLeft,
  UserPlus, Search, ChevronLeft, ChevronRight, X, Building2, ArrowUpDown, Filter,
} from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import Modal from '../../components/ui/Modal';
import Button from '../../components/ui/Button';
import { useAuth } from '../../hooks/useAuth';

const ROLES = ['STUDENT', 'INSTRUCTOR', 'ADMIN'];
const STATUSES = ['ACTIVE', 'INACTIVE'];
const SORT_OPTIONS = [
  { value: 'newest', label: 'Newest first' },
  { value: 'oldest', label: 'Oldest first' },
  { value: 'name_asc', label: 'Name (A-Z)' },
  { value: 'name_desc', label: 'Name (Z-A)' },
  { value: 'email_asc', label: 'Email (A-Z)' },
  { value: 'email_desc', label: 'Email (Z-A)' },
];
const PAGE_SIZE = 25;

/**
 * Server-side paged user list with optimal multi-field filtering and bulk deletion.
 */
const fetchUsers = async ({ page, search, role, accountStatus, department, sort }) => {
  const res = await axios.get('/admin/users', {
    params: {
      page,
      size: PAGE_SIZE,
      search: search || undefined,
      role: role || undefined,
      accountStatus: accountStatus || undefined,
      department: department || undefined,
      sort: sort || undefined,
    },
  });
  // Spring Data Page shape: { content, totalElements, totalPages, number, size }
  if (Array.isArray(res.data)) {
    return { content: res.data, totalElements: res.data.length, totalPages: 1, page: 0 };
  }
  return {
    content: res.data.content || [],
    totalElements: res.data.totalElements ?? 0,
    totalPages: res.data.totalPages ?? 0,
    page: res.data.number ?? 0,
  };
};

export default function UserManagementPage() {
  const queryClient = useQueryClient();
  const { user: currentUser } = useAuth();
  const [modal, setModal] = useState(null); // null | { mode: 'create'|'view'|'edit', user? }
  const [confirmDialog, setConfirmDialog] = useState(null); // { action, title, message, userId?, userIds?, role? }

  const [page, setPage] = useState(0);
  const [searchInput, setSearchInput] = useState('');
  const [search, setSearch] = useState('');
  const [roleFilter, setRoleFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [departmentFilter, setDepartmentFilter] = useState('');
  const [sortOption, setSortOption] = useState('newest');
  const [selectedUserIds, setSelectedUserIds] = useState([]);

  const masterCheckboxRef = useRef(null);

  // Fetch distinct departments for the department filter dropdown
  const { data: departments = [] } = useQuery({
    queryKey: ['admin-user-departments'],
    queryFn: async () => {
      const res = await axios.get('/admin/users/departments');
      return Array.isArray(res.data) ? res.data : [];
    },
  });

  const { data: pageData, isLoading: loading, isError, error, refetch, isFetching } = useQuery({
    queryKey: ['admin-users', { page, search, role: roleFilter, accountStatus: statusFilter, department: departmentFilter, sort: sortOption }],
    queryFn: () => fetchUsers({ page, search, role: roleFilter, accountStatus: statusFilter, department: departmentFilter, sort: sortOption }),
    placeholderData: (previous) => previous,
  });

  const users = pageData?.content ?? [];
  const totalElements = pageData?.totalElements ?? 0;
  const totalPages = pageData?.totalPages ?? 0;

  // Filter out the current logged-in admin from selection actions
  const selectableUsersOnPage = users.filter((u) => currentUser?.userId == null || u.userId !== currentUser.userId);
  const selectableIdsOnPage = selectableUsersOnPage.map((u) => u.userId);
  const allPageSelected = selectableIdsOnPage.length > 0 && selectableIdsOnPage.every((id) => selectedUserIds.includes(id));
  const somePageSelected = selectableIdsOnPage.some((id) => selectedUserIds.includes(id));

  useEffect(() => {
    if (masterCheckboxRef.current) {
      masterCheckboxRef.current.indeterminate = somePageSelected && !allPageSelected;
    }
  }, [somePageSelected, allPageSelected]);

  const invalidateUsers = () => {
    queryClient.invalidateQueries({ queryKey: ['admin-users'] });
    queryClient.invalidateQueries({ queryKey: ['admin-user-departments'] });
    queryClient.invalidateQueries({ queryKey: ['admin-instructors'] });
    queryClient.invalidateQueries({ queryKey: ['admin-dashboard-stats'] });
  };

  /** Any filter change resets to page 0 */
  const applyFilter = (updater) => {
    updater();
    setPage(0);
  };

  const submitSearch = (event) => {
    if (event) event.preventDefault();
    applyFilter(() => setSearch(searchInput.trim()));
  };

  const clearSearch = () => {
    setSearchInput('');
    applyFilter(() => setSearch(''));
  };

  const clearFilters = () => {
    setSearchInput('');
    applyFilter(() => {
      setSearch('');
      setRoleFilter('');
      setStatusFilter('');
      setDepartmentFilter('');
      setSortOption('newest');
    });
  };

  const toggleSelectAllPage = () => {
    if (allPageSelected) {
      setSelectedUserIds((prev) => prev.filter((id) => !selectableIdsOnPage.includes(id)));
    } else {
      setSelectedUserIds((prev) => Array.from(new Set([...prev, ...selectableIdsOnPage])));
    }
  };

  const toggleSelectUser = (userId) => {
    setSelectedUserIds((prev) =>
      prev.includes(userId) ? prev.filter((id) => id !== userId) : [...prev, userId]
    );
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

  // ─── Delete Single ───────────────────────────────────────

  const deleteMutation = useMutation({
    mutationFn: (userId) => axios.delete(`/admin/users/${userId}`),
    onSuccess: (_, userId) => {
      toast.success('User deleted');
      setSelectedUserIds((prev) => prev.filter((id) => id !== userId));
      invalidateUsers();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete user', { duration: 8000 }),
  });

  // ─── Bulk Delete ─────────────────────────────────────────

  const bulkDeleteMutation = useMutation({
    mutationFn: (userIds) => axios.post('/admin/users/bulk-delete', { userIds }),
    onSuccess: (res) => {
      const { deletedCount = 0, failedCount = 0, failed = [], message } = res.data || {};
      if (deletedCount > 0) {
        toast.success(message || `Successfully deleted ${deletedCount} user(s)`);
        setSelectedUserIds((prev) => prev.filter((id) => !res.data.deletedUserIds?.includes(id)));
        invalidateUsers();
      } else if (failedCount > 0) {
        toast.error(message || 'Failed to delete selected users', { duration: 6000 });
      } else {
        toast.success('Users deleted');
        setSelectedUserIds([]);
        invalidateUsers();
      }
      if (failedCount > 0 && deletedCount > 0) {
        const reasons = failed.map((f) => `User #${f.userId}: ${f.reason}`).slice(0, 2).join('; ');
        toast.error(`${failedCount} user(s) could not be deleted (${reasons})`, { duration: 8000 });
      }
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete selected users', { duration: 8000 }),
  });

  // ─── Toggle Status ───────────────────────────────────────

  const statusMutation = useMutation({
    mutationFn: ({ userId, accountStatus }) => axios.put(`/admin/users/${userId}`, { accountStatus }),
    onSuccess: (_, vars) => {
      const newStatus = vars.accountStatus;
      toast.success(`User ${newStatus === 'ACTIVE' ? 'activated' : 'deactivated'}`);
      invalidateUsers();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update status', { duration: 8000 }),
  });

  // ─── Assign Role ─────────────────────────────────────────

  const roleMutation = useMutation({
    mutationFn: ({ userId, role }) => axios.put(`/admin/users/${userId}`, { role }),
    onSuccess: () => {
      toast.success('Role updated');
      invalidateUsers();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update role', { duration: 8000 }),
  });

  // "Delete All" header button handler
  const handleDeleteAllClick = () => {
    if (selectedUserIds.length > 0) {
      setConfirmDialog({
        action: 'bulkDelete',
        title: 'Delete Selected Users',
        message: `Are you sure you want to permanently delete ${selectedUserIds.length} selected user(s)? This will cascade all their attempts, enrollments, and submissions. This action cannot be undone.`,
        userIds: [...selectedUserIds],
      });
    } else {
      if (selectableIdsOnPage.length === 0) {
        toast.error('No users available on this page to delete');
        return;
      }
      setSelectedUserIds(selectableIdsOnPage);
      setConfirmDialog({
        action: 'bulkDelete',
        title: 'Delete All Users on Page',
        message: `Are you sure you want to permanently delete all ${selectableIdsOnPage.length} user(s) on this page? This will cascade all their attempts, enrollments, and submissions. This action cannot be undone.`,
        userIds: selectableIdsOnPage,
      });
    }
  };

  const filtersActive = Boolean(search || roleFilter || statusFilter || departmentFilter || sortOption !== 'newest');

  return (
    <div>
      <PageHeader
        title="Users"
        subtitle="Create, view, update, filter, and manage all user accounts in bulk"
        variant="hero"
        eyebrow="User Management"
        icon={Users}
        actions={
          <>
            <Button variant="secondary" size="md" onClick={() => refetch()} disabled={isFetching}>
              <RefreshCw className={`h-4 w-4 ${isFetching ? 'animate-spin' : ''}`} /> Refresh
            </Button>
            <Button
              variant={selectedUserIds.length > 0 ? 'danger' : 'secondary'}
              size="md"
              onClick={handleDeleteAllClick}
              className={selectedUserIds.length > 0 ? '' : 'text-red-600 hover:text-red-700 hover:bg-red-50 border-red-200'}
              title={selectedUserIds.length > 0 ? `Delete ${selectedUserIds.length} selected users` : 'Select and delete all users on this page'}
            >
              <Trash2 className="h-4 w-4" /> {selectedUserIds.length > 0 ? `Delete Selected (${selectedUserIds.length})` : 'Delete All'}
            </Button>
            <Button onClick={() => setModal({ mode: 'create' })}>
              <Plus className="h-4 w-4" /> New User
            </Button>
          </>
        }
      />

      {/* ─── Filters & Search ─────────────────────────────── */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-4 mb-4">
        <div className="flex flex-col lg:flex-row lg:items-center gap-3">
          <form onSubmit={submitSearch} className="relative flex-1 min-w-0">
            <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-gray-400" />
            <input
              value={searchInput}
              onChange={(event) => setSearchInput(event.target.value)}
              placeholder="Search by name, email, auth ID, or department…"
              aria-label="Search users by name, email, auth ID, or department"
              className="w-full border border-gray-300 rounded-lg pl-9 pr-9 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none"
            />
            {searchInput && (
              <button
                type="button"
                onClick={clearSearch}
                aria-label="Clear search input"
                className="absolute right-3 top-1/2 -translate-y-1/2 text-gray-400 hover:text-gray-600 p-0.5"
              >
                <X className="h-4 w-4" />
              </button>
            )}
          </form>

          <div className="flex flex-wrap items-center gap-2.5">
            {/* Role Filter */}
            <select
              value={roleFilter}
              onChange={(event) => applyFilter(() => setRoleFilter(event.target.value))}
              aria-label="Filter by role"
              className="border border-gray-300 rounded-lg px-3 py-2 text-sm bg-white hover:border-gray-400 focus:ring-2 focus:ring-indigo-500 outline-none"
            >
              <option value="">All roles</option>
              {ROLES.map((role) => <option key={role} value={role}>{role}</option>)}
            </select>

            {/* Status Filter */}
            <select
              value={statusFilter}
              onChange={(event) => applyFilter(() => setStatusFilter(event.target.value))}
              aria-label="Filter by status"
              className="border border-gray-300 rounded-lg px-3 py-2 text-sm bg-white hover:border-gray-400 focus:ring-2 focus:ring-indigo-500 outline-none"
            >
              <option value="">All statuses</option>
              {STATUSES.map((status) => <option key={status} value={status}>{status}</option>)}
            </select>

            {/* Department Filter */}
            {departments.length > 0 && (
              <select
                value={departmentFilter}
                onChange={(event) => applyFilter(() => setDepartmentFilter(event.target.value))}
                aria-label="Filter by department"
                className="border border-gray-300 rounded-lg px-3 py-2 text-sm bg-white hover:border-gray-400 focus:ring-2 focus:ring-indigo-500 outline-none"
              >
                <option value="">All departments</option>
                {departments.map((dept) => <option key={dept} value={dept}>{dept}</option>)}
              </select>
            )}

            {/* Sort Dropdown */}
            <select
              value={sortOption}
              onChange={(event) => applyFilter(() => setSortOption(event.target.value))}
              aria-label="Sort users"
              className="border border-gray-300 rounded-lg px-3 py-2 text-sm bg-white hover:border-gray-400 focus:ring-2 focus:ring-indigo-500 outline-none"
            >
              {SORT_OPTIONS.map((opt) => <option key={opt.value} value={opt.value}>{opt.label}</option>)}
            </select>

            <Button type="button" variant="secondary" size="md" onClick={submitSearch}>Search</Button>
          </div>
        </div>

        {/* Active Filter Chips */}
        {filtersActive && (
          <div className="flex flex-wrap items-center gap-2 mt-3 pt-3 border-t border-gray-100">
            <span className="text-xs font-medium text-gray-500 flex items-center gap-1">
              <Filter className="h-3 w-3" /> Filters:
            </span>

            {search && (
              <span className="inline-flex items-center gap-1 px-2.5 py-1 text-xs font-medium rounded-full bg-indigo-50 text-indigo-700 border border-indigo-100">
                Search: &ldquo;{search}&rdquo;
                <button type="button" onClick={clearSearch} className="hover:text-indigo-900 ml-0.5">
                  <X className="h-3 w-3" />
                </button>
              </span>
            )}

            {roleFilter && (
              <span className="inline-flex items-center gap-1 px-2.5 py-1 text-xs font-medium rounded-full bg-blue-50 text-blue-700 border border-blue-100">
                Role: {roleFilter}
                <button type="button" onClick={() => applyFilter(() => setRoleFilter(''))} className="hover:text-blue-900 ml-0.5">
                  <X className="h-3 w-3" />
                </button>
              </span>
            )}

            {statusFilter && (
              <span className="inline-flex items-center gap-1 px-2.5 py-1 text-xs font-medium rounded-full bg-purple-50 text-purple-700 border border-purple-100">
                Status: {statusFilter}
                <button type="button" onClick={() => applyFilter(() => setStatusFilter(''))} className="hover:text-purple-900 ml-0.5">
                  <X className="h-3 w-3" />
                </button>
              </span>
            )}

            {departmentFilter && (
              <span className="inline-flex items-center gap-1 px-2.5 py-1 text-xs font-medium rounded-full bg-teal-50 text-teal-700 border border-teal-100">
                Dept: {departmentFilter}
                <button type="button" onClick={() => applyFilter(() => setDepartmentFilter(''))} className="hover:text-teal-900 ml-0.5">
                  <X className="h-3 w-3" />
                </button>
              </span>
            )}

            {sortOption !== 'newest' && (
              <span className="inline-flex items-center gap-1 px-2.5 py-1 text-xs font-medium rounded-full bg-amber-50 text-amber-700 border border-amber-100">
                Sort: {SORT_OPTIONS.find((s) => s.value === sortOption)?.label}
                <button type="button" onClick={() => applyFilter(() => setSortOption('newest'))} className="hover:text-amber-900 ml-0.5">
                  <X className="h-3 w-3" />
                </button>
              </span>
            )}

            <button
              type="button"
              onClick={clearFilters}
              className="text-xs font-medium text-indigo-600 hover:text-indigo-800 ml-1 underline"
            >
              Clear all
            </button>
          </div>
        )}

        <p className="mt-3 text-xs text-gray-500">
          {loading
            ? 'Loading users…'
            : `${totalElements} user${totalElements === 1 ? '' : 's'}${filtersActive ? ' match the current filters' : ' in total'}`}
        </p>
      </div>

      {/* ─── Bulk Selection Banner ────────────────────────── */}
      {selectedUserIds.length > 0 && (
        <div className="bg-indigo-50 border border-indigo-200 rounded-xl px-4 py-3 mb-4 flex flex-wrap items-center justify-between gap-3 shadow-sm animate-in fade-in duration-150">
          <div className="flex items-center gap-3">
            <span className="text-sm font-semibold text-indigo-900">
              {selectedUserIds.length} user{selectedUserIds.length === 1 ? '' : 's'} selected
            </span>
            {!allPageSelected && selectableIdsOnPage.length > 0 && (
              <button
                type="button"
                onClick={() => setSelectedUserIds((prev) => Array.from(new Set([...prev, ...selectableIdsOnPage])))}
                className="text-xs text-indigo-600 hover:text-indigo-800 font-medium underline"
              >
                Select all {selectableIdsOnPage.length} on this page
              </button>
            )}
            <button
              type="button"
              onClick={() => setSelectedUserIds([])}
              className="text-xs text-gray-500 hover:text-gray-700 font-medium underline"
            >
              Deselect all
            </button>
          </div>
          <div className="flex items-center gap-2">
            <Button
              variant="danger"
              size="sm"
              onClick={() => setConfirmDialog({
                action: 'bulkDelete',
                title: 'Delete Selected Users',
                message: `Are you sure you want to permanently delete ${selectedUserIds.length} user(s)? This will cascade all their attempts, enrollments, and submissions. This action cannot be undone.`,
                userIds: [...selectedUserIds],
              })}
            >
              <Trash2 className="h-4 w-4 mr-1.5" /> Delete Selected ({selectedUserIds.length})
            </Button>
          </div>
        </div>
      )}

      {/* ─── Table ────────────────────────────────────────── */}
      <div className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden">
        {isError ? (
          <div className="p-8 text-center">
            <p className="text-sm font-medium text-red-600">
              {error?.response?.data?.message || 'Could not load users.'}
            </p>
            <Button variant="secondary" size="md" className="mt-4" onClick={() => refetch()}>
              <RefreshCw className="h-4 w-4" /> Retry
            </Button>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full">
              <thead className="bg-gray-50 border-b">
                <tr>
                  <th className="w-10 px-4 py-3 text-left">
                    <input
                      type="checkbox"
                      ref={masterCheckboxRef}
                      checked={allPageSelected}
                      onChange={toggleSelectAllPage}
                      disabled={selectableIdsOnPage.length === 0}
                      aria-label="Select all users on current page"
                      className="rounded border-gray-300 text-indigo-600 focus:ring-indigo-500 h-4 w-4 cursor-pointer"
                    />
                  </th>
                  <th className="text-left px-4 py-3 text-xs font-medium text-gray-500 uppercase">ID</th>
                  <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Name</th>
                  <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Email</th>
                  <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Role</th>
                  <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Status</th>
                  <th className="text-right px-6 py-3 text-xs font-medium text-gray-500 uppercase">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-100">
                {users.map((user) => {
                  const isSelf = currentUser?.userId != null && currentUser.userId === user.userId;
                  const isSelected = selectedUserIds.includes(user.userId);
                  return (
                    <tr key={user.userId} className={`hover:bg-gray-50 transition-colors ${isSelected ? 'bg-indigo-50/40' : ''}`}>
                      <td className="w-10 px-4 py-4">
                        <input
                          type="checkbox"
                          checked={isSelected}
                          onChange={() => toggleSelectUser(user.userId)}
                          disabled={isSelf}
                          title={isSelf ? 'You cannot select your own account' : `Select ${user.fullName}`}
                          aria-label={`Select ${user.fullName}`}
                          className={`rounded border-gray-300 text-indigo-600 focus:ring-indigo-500 h-4 w-4 ${
                            isSelf ? 'opacity-30 cursor-not-allowed' : 'cursor-pointer'
                          }`}
                        />
                      </td>
                      <td className="px-4 py-4 text-sm text-gray-500">#{user.userId}</td>
                      <td className="px-6 py-4 min-w-[160px]">
                        <div className="flex items-center">
                          <Users className="h-5 w-5 text-gray-400 mr-3 shrink-0" />
                          <div className="min-w-0">
                            <span className="text-sm font-medium text-gray-900 leading-snug">{user.fullName}</span>
                            {isSelf && (
                              <span className="ml-2 inline-flex px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide rounded-full bg-indigo-50 text-indigo-700">
                                You
                              </span>
                            )}
                            {user.department && (
                              <span className="text-xs text-gray-400 block truncate">{user.department}</span>
                            )}
                          </div>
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
                        {/* ADM-02: the server refuses self-deletion; do not offer it. */}
                        <button
                          onClick={() => setConfirmDialog({
                            action: 'delete',
                            title: 'Delete User',
                            message: `Are you sure you want to delete ${user.fullName}? This cannot be undone.`,
                            userId: user.userId,
                          })}
                          disabled={isSelf}
                          title={isSelf ? 'You cannot delete your own account' : 'Delete'}
                          className={isSelf
                            ? 'text-gray-300 p-2 cursor-not-allowed'
                            : 'text-red-500 hover:text-red-700 p-2'}
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      </td>
                    </tr>
                  );
                })}
                {!loading && users.length === 0 && (
                  <tr>
                    <td colSpan={7} className="text-center py-8 text-gray-500">
                      {filtersActive ? 'No users match these filters' : 'No users found'}
                    </td>
                  </tr>
                )}
                {loading && (
                  <tr>
                    <td colSpan={7} className="text-center py-8 text-gray-500">Loading users…</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        )}

        {/* ─── Pagination ──────────────────────────────────── */}
        {!isError && totalPages > 1 && (
          <div className="flex items-center justify-between px-6 py-3 border-t border-gray-100 bg-gray-50">
            <p className="text-xs text-gray-500">
              Page {page + 1} of {totalPages}
            </p>
            <div className="flex items-center gap-2">
              <Button
                variant="secondary"
                size="sm"
                onClick={() => setPage((current) => Math.max(0, current - 1))}
                disabled={page <= 0 || isFetching}
              >
                <ChevronLeft className="h-4 w-4" /> Previous
              </Button>
              <Button
                variant="secondary"
                size="sm"
                onClick={() => setPage((current) => Math.min(totalPages - 1, current + 1))}
                disabled={page >= totalPages - 1 || isFetching}
              >
                Next <ChevronRight className="h-4 w-4" />
              </Button>
            </div>
          </div>
        )}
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
          else if (cd.action === 'bulkDelete') bulkDeleteMutation.mutate(cd.userIds);
          else if (cd.action === 'toggleStatus') statusMutation.mutate({ userId: cd.user.userId, accountStatus: cd.user.accountStatus === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE' });
          else if (cd.action === 'assignRole') roleMutation.mutate({ userId: cd.userId, role: cd.role });
        }}
        title={confirmDialog?.title || 'Confirm'}
        message={confirmDialog?.message}
        confirmLabel={confirmDialog?.action === 'delete' || confirmDialog?.action === 'bulkDelete' ? 'Delete' : 'Confirm'}
        variant={confirmDialog?.action === 'delete' || confirmDialog?.action === 'bulkDelete' ? 'danger' : 'primary'}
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
    if (mode === 'create') delete data.accountStatus;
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
            {mode === 'create' ? (
              <div className="w-full border border-gray-200 bg-gray-50 rounded-lg px-3 py-2 text-sm text-gray-500">
                ACTIVE — new accounts always start active
              </div>
            ) : (
              <select value={form.accountStatus} onChange={(e) => setForm({ ...form, accountStatus: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 outline-none">
                <option value="ACTIVE">ACTIVE</option>
                <option value="INACTIVE">INACTIVE</option>
              </select>
            )}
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
          {user.department && (
            <div>
              <span className="text-gray-500">Department</span>
              <p className="font-medium text-gray-900">{user.department}</p>
            </div>
          )}
          {user.authId && (
            <div>
              <span className="text-gray-500">Auth ID</span>
              <p className="font-medium text-gray-900">{user.authId}</p>
            </div>
          )}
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
