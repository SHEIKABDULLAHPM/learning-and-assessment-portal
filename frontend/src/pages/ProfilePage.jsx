import { useState, useRef, useEffect } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  User, Mail, Shield, Calendar, Key, Camera, Phone, BookOpen, Award,
  GraduationCap, BarChart3, Github, Code2, BookMarked,
  ExternalLink, RefreshCw, Trophy, Star, Brain, Flame, Zap, Book, ShieldCheck,
  CheckCircle, XCircle, AlertTriangle, Clock, TrendingUp, Target,
  LogOut, Settings, Bell, Monitor, Hash, Briefcase, Users, MapPin,
  PenLine, X, Save, ChevronRight, Trash2,
  Plus, ChevronDown, Check, Sparkles, CalendarDays
} from 'lucide-react';
import { useAuth } from '../hooks/useAuth';
import {
  getProfile, updateProfile, changePassword, removeAvatar,
  getCodingProfile, updateCodingProfile, refreshLeetCode, refreshGitHub,
  getLearningDashboard, getAssessmentDashboard, getProctoringDashboard, getAchievements
} from '../features/user/userService';
import api from '../lib/axios';
import { SkeletonCard, SkeletonStatsGrid } from '../components/common/SkeletonCard';
import EmptyState from '../components/common/EmptyState';
import LoadingSpinner from '../components/common/LoadingSpinner';
import Modal from '../components/ui/Modal';
import { toast } from 'react-hot-toast';
import ConfirmDialog from '../components/common/ConfirmDialog';

const TABS = [
  { id: 'info', label: 'Basic Info', roles: ['STUDENT', 'INSTRUCTOR', 'ADMIN'], icon: User },
  { id: 'coding', label: 'Coding Profiles', roles: ['STUDENT', 'INSTRUCTOR', 'ADMIN'], icon: Code2 },
  { id: 'learning', label: 'Learning', roles: ['STUDENT'], icon: BookOpen },
  { id: 'assessment', label: 'Assessments', roles: ['STUDENT'], icon: ShieldCheck },
  { id: 'proctoring', label: 'AI Proctoring', roles: ['STUDENT'], icon: Monitor },
  { id: 'achievements', label: 'Achievements', roles: ['STUDENT'], icon: Trophy },
  { id: 'settings', label: 'Settings', roles: ['STUDENT', 'INSTRUCTOR', 'ADMIN'], icon: Settings },
];

export default function ProfilePage() {
  const { user: authUser, refresh: refreshAuth } = useAuth();
  const queryClient = useQueryClient();
  const fileInputRef = useRef(null);
  const [activeTab, setActiveTab] = useState('info');
  const [avatarError, setAvatarError] = useState(false);
  const [editModal, setEditModal] = useState(null);
  const [form, setForm] = useState({});
  const [passwordForm, setPasswordForm] = useState({ currentPassword: '', newPassword: '', confirmPassword: '' });
  const [showPasswordModal, setShowPasswordModal] = useState(false);
  const [showPasswordConfirm, setShowPasswordConfirm] = useState(false);
  const [showCodingEdit, setShowCodingEdit] = useState(false);
  const [codingForm, setCodingForm] = useState({ leetcodeUsername: '', githubUsername: '' });
  const [avatarUploading, setAvatarUploading] = useState(false);
  const [avatarRemoving, setAvatarRemoving] = useState(false);
  const [previewFile, setPreviewFile] = useState(null);
  const [previewDataUrl, setPreviewDataUrl] = useState(null);
  const [showRemoveConfirm, setShowRemoveConfirm] = useState(false);

  const { data: profile, isLoading } = useQuery({ queryKey: ['profile'], queryFn: getProfile });
  useEffect(() => { setAvatarError(false); }, [profile?.avatarUrl]);
  const { data: coding, isLoading: codingLoading } = useQuery({ queryKey: ['coding-profile'], queryFn: getCodingProfile, enabled: !!profile });
  const { data: learningDash, isLoading: learningLoading } = useQuery({ queryKey: ['learning-dash'], queryFn: getLearningDashboard, enabled: activeTab === 'learning' && profile?.role === 'STUDENT' });
  const { data: assessmentDash, isLoading: assessmentLoading } = useQuery({ queryKey: ['assessment-dash'], queryFn: getAssessmentDashboard, enabled: activeTab === 'assessment' && profile?.role === 'STUDENT' });
  const { data: proctoringDash, isLoading: proctoringLoading } = useQuery({ queryKey: ['proctoring-dash'], queryFn: getProctoringDashboard, enabled: activeTab === 'proctoring' && profile?.role === 'STUDENT' });
  const { data: achievements, isLoading: achievementsLoading } = useQuery({ queryKey: ['achievements'], queryFn: getAchievements, enabled: activeTab === 'achievements' && profile?.role === 'STUDENT' });

  const role = profile?.role || authUser?.role || '';
  const isStudent = role === 'STUDENT';
  const isInstructor = role === 'INSTRUCTOR';
  const isAdmin = role === 'ADMIN';
  const availableTabs = TABS.filter(t => t.roles.includes(role));

  const roleColors = {
    STUDENT: { badge: 'bg-emerald-100 text-emerald-700', border: 'border-emerald-200', gradient: 'from-emerald-500 to-emerald-600', light: 'bg-emerald-50 text-emerald-600' },
    INSTRUCTOR: { badge: 'bg-blue-100 text-blue-700', border: 'border-blue-200', gradient: 'from-blue-500 to-blue-600', light: 'bg-blue-50 text-blue-600' },
    ADMIN: { badge: 'bg-purple-100 text-purple-700', border: 'border-purple-200', gradient: 'from-purple-500 to-purple-600', light: 'bg-purple-50 text-purple-600' },
  }[role] || { badge: 'bg-gray-100 text-gray-700', border: 'border-gray-200', gradient: 'from-gray-500 to-gray-600', light: 'bg-gray-50 text-gray-600' };

  const updateMutation = useMutation({
    mutationFn: updateProfile,
    onSuccess: (data) => {
      toast.success('Profile updated');
      queryClient.invalidateQueries({ queryKey: ['profile'] });
      if (data.fullName && data.fullName !== authUser?.fullName) refreshAuth();
      setEditModal(null);
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Update failed'),
  });

  const passwordMutation = useMutation({
    mutationFn: (d) => changePassword(d.currentPassword, d.newPassword),
    onSuccess: () => {
      toast.success('Password changed');
      setShowPasswordModal(false);
      setPasswordForm({ currentPassword: '', newPassword: '', confirmPassword: '' });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to change password'),
  });

  const codingUpdateMutation = useMutation({
    mutationFn: updateCodingProfile,
    onSuccess: () => {
      toast.success('Coding profiles updated');
      queryClient.invalidateQueries({ queryKey: ['coding-profile'] });
      setShowCodingEdit(false);
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Update failed'),
  });

  const leetcodeRefreshMutation = useMutation({
    mutationFn: refreshLeetCode,
    onSuccess: () => { toast.success('LeetCode data refreshed'); queryClient.invalidateQueries({ queryKey: ['coding-profile'] }); },
    onError: (err) => toast.error(err.response?.data?.message || 'Refresh failed'),
  });

  const githubRefreshMutation = useMutation({
    mutationFn: refreshGitHub,
    onSuccess: () => { toast.success('GitHub data refreshed'); queryClient.invalidateQueries({ queryKey: ['coding-profile'] }); },
    onError: (err) => toast.error(err.response?.data?.message || 'Refresh failed'),
  });

  const openEditModal = (section) => {
    setForm({
      fullName: profile?.fullName || '', phone: profile?.phone || '', bio: profile?.bio || '',
      department: profile?.department || '', avatarUrl: profile?.avatarUrl || '',
      rollNumber: profile?.rollNumber || '', employeeId: profile?.employeeId || '',
      program: profile?.program || '', year: profile?.year || '', semester: profile?.semester || '',
      designation: profile?.designation || '',
    });
    setEditModal(section);
  };

  const handleSave = () => {
    const payload = {};
    const fields = ['fullName', 'phone', 'bio', 'department', 'avatarUrl', 'rollNumber', 'employeeId', 'program', 'year', 'semester', 'designation'];
    fields.forEach(f => { if (form[f] !== (profile?.[f] || '')) payload[f] = form[f]; });
    if (Object.keys(payload).length === 0) { setEditModal(null); return; }
    updateMutation.mutate(payload);
  };

  const handleFileSelect = (e) => {
    const file = e.target?.files?.[0];
    if (!file) return;
    if (!file.type.startsWith('image/')) {
      toast.error('Please select an image file');
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      toast.error('Image must be under 5MB');
      return;
    }
    const reader = new FileReader();
    reader.onload = (ev) => {
      setPreviewDataUrl(ev.target.result);
      setPreviewFile(file);
    };
    reader.readAsDataURL(file);
    if (fileInputRef.current) fileInputRef.current.value = '';
  };

  const handleConfirmUpload = async () => {
    if (!previewFile) return;
    setAvatarUploading(true);
    try {
      const fd = new FormData();
      fd.append('file', previewFile);
      await api.post('/profile/me/avatar', fd, { headers: { 'Content-Type': 'multipart/form-data' } });
      queryClient.invalidateQueries({ queryKey: ['profile'] });
      toast.success('Photo updated');
      setPreviewFile(null);
      setPreviewDataUrl(null);
    } catch (err) { toast.error(err.response?.data?.message || 'Upload failed'); }
    finally { setAvatarUploading(false); }
  };

  const cancelPreview = () => {
    setPreviewFile(null);
    setPreviewDataUrl(null);
  };

  const handleRemoveAvatar = async () => {
    setAvatarRemoving(true);
    try {
      await removeAvatar();
      queryClient.invalidateQueries({ queryKey: ['profile'] });
      toast.success('Photo removed');
    } catch (err) { toast.error(err.response?.data?.message || 'Failed to remove photo'); }
    finally { setAvatarRemoving(false); setShowRemoveConfirm(false); }
  };

  const validatePassword = (pw) => {
    if (pw.length < 8) return 'Password must be at least 8 characters';
    if (!/[A-Z]/.test(pw)) return 'Must contain at least one uppercase letter';
    if (!/\d/.test(pw)) return 'Must contain at least one digit';
    return null;
  };

  const handlePasswordChange = () => {
    if (passwordForm.newPassword !== passwordForm.confirmPassword) { toast.error('Passwords do not match'); return; }
    const err = validatePassword(passwordForm.newPassword);
    if (err) { toast.error(err); return; }
    setShowPasswordConfirm(true);
  };

  const openCodingEdit = () => {
    setCodingForm({ leetcodeUsername: coding?.leetcodeUsername || '', githubUsername: coding?.githubUsername || '' });
    setShowCodingEdit(true);
  };

  if (isLoading) return <LoadingSpinner message="Loading profile..." className="h-64" />;

  // ── Shared components ──────────────────────────────────────────

  const StatCard = ({ label, value, icon:Icon, color = 'from-blue-500 to-blue-600', progress }) => (
    <div className="bg-white rounded-xl border border-gray-200 p-5 hover:shadow-lg hover:-translate-y-0.5 transition-all duration-200">
      <div className="flex items-start justify-between mb-3">
        <div className={`h-10 w-10 rounded-lg bg-gradient-to-br ${color} flex items-center justify-center shadow-sm`}>
          <Icon className="h-5 w-5 text-white" />
        </div>
      </div>
      <p className="text-2xl font-bold text-gray-900 tracking-tight">{value ?? '—'}</p>
      <p className="text-xs text-gray-500 mt-0.5">{label}</p>
      {progress !== undefined && (
        <div className="mt-3">
          <div className="h-1.5 bg-gray-100 rounded-full overflow-hidden">
            <div className={`h-full rounded-full bg-gradient-to-r ${color} transition-all duration-500`}
              style={{ width: `${Math.min(100, Math.max(0, progress))}%` }} />
          </div>
        </div>
      )}
    </div>
  );

  const InfoRow = ({ label, value, icon:Icon }) => (
    <div className="flex items-center gap-3 py-2.5 border-b border-gray-50 last:border-0">
      {Icon && <Icon className="h-4 w-4 text-gray-400 shrink-0" />}
      <span className="text-xs font-medium text-gray-500 w-28 shrink-0">{label}</span>
      <span className="text-sm text-gray-900">{value || '—'}</span>
    </div>
  );

  const BadgeIcon = ({ icon }) => {
    const icons = {
      graduation: <GraduationCap className="h-5 w-5" />, trophy: <Trophy className="h-5 w-5" />,
      star: <Star className="h-5 w-5" />, brain: <Brain className="h-5 w-5" />,
      book: <Book className="h-5 w-5" />, flame: <Flame className="h-5 w-5" />,
      zap: <Zap className="h-5 w-5" />, shield: <ShieldCheck className="h-5 w-5" />, award: <Award className="h-5 w-5" />,
    };
    return icons[icon] || <Award className="h-5 w-5" />;
  };

  // ── Tab Navigation ─────────────────────────────────────────────

  const renderTabNav = () => (
    <div className="bg-white rounded-xl border border-gray-200 shadow-sm p-1.5 flex overflow-x-auto gap-1 mb-6" style={{ scrollbarWidth: 'none' }}>
      {availableTabs.map(tab => {
        const active = activeTab === tab.id;
        return (
          <button key={tab.id} onClick={() => setActiveTab(tab.id)}
            className={`flex items-center gap-2 px-4 py-2.5 text-sm font-medium rounded-lg whitespace-nowrap transition-all duration-150 ${
              active ? 'bg-gray-900 text-white shadow-md' : 'text-gray-600 hover:bg-gray-50'
            }`}>
            <tab.icon className="h-4 w-4" />
            <span>{tab.label}</span>
          </button>
        );
      })}
    </div>
  );

  // ── Basic Info ──────────────────────────────────────────────────

  const renderBasicInfo = () => (
    <div className="animate-fadeIn">
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* LEFT: Avatar & Key Info */}
        <div className="space-y-6">
          <div className="bg-white rounded-2xl border border-gray-200 p-6 text-center shadow-sm relative group">
            <div className="relative mx-auto h-28 w-28 mb-4">
              <div className={`h-28 w-28 rounded-full bg-gradient-to-br ${roleColors.gradient} p-0.5`}>
                {profile?.avatarUrl && !avatarError ? (
                  <img src={profile.avatarUrl} key={profile.avatarUrl} onError={() => setAvatarError(true)}
                    alt="" className="h-full w-full rounded-full object-cover border-2 border-white" />
                ) : (
                  <div className="h-full w-full rounded-full bg-white flex items-center justify-center">
                    <span className={`text-4xl font-bold bg-gradient-to-br ${roleColors.gradient} bg-clip-text text-transparent`}>
                      {(profile?.fullName || '?').charAt(0).toUpperCase()}
                    </span>
                  </div>
                )}
              </div>
              {/* Hover overlay */}
              <div className="absolute inset-0 rounded-full bg-black/0 group-hover:bg-black/40 transition-all duration-200 flex items-center justify-center gap-1 opacity-0 group-hover:opacity-100">
                <button onClick={() => fileInputRef.current?.click()}
                  className="h-8 w-8 rounded-full bg-white/90 flex items-center justify-center hover:bg-white shadow-sm transition-transform hover:scale-110"
                  title="Change photo">
                  <Camera className="h-4 w-4 text-gray-700" />
                </button>
                {profile?.avatarUrl && (
                  <button onClick={() => setShowRemoveConfirm(true)}
                    className="h-8 w-8 rounded-full bg-white/90 flex items-center justify-center hover:bg-white shadow-sm transition-transform hover:scale-110"
                    title="Remove photo">
                    <Trash2 className="h-4 w-4 text-red-500" />
                  </button>
                )}
              </div>
              <input ref={fileInputRef} type="file" accept="image/*" onChange={handleFileSelect} className="hidden" />
              {avatarUploading && (
                <div className="absolute inset-0 rounded-full bg-black/50 flex items-center justify-center">
                  <span className="h-6 w-6 border-2 border-white border-t-transparent rounded-full animate-spin" />
                </div>
              )}
            </div>
            <h2 className="text-xl font-bold text-gray-900">{profile?.fullName}</h2>
            <div className="flex items-center justify-center gap-2 mt-2">
              <span className={`inline-flex items-center gap-1 px-3 py-1 text-xs font-semibold rounded-full ${roleColors.badge}`}>{role}</span>
              {profile?.accountStatus === 'ACTIVE' && (
                <span className="inline-flex items-center gap-1 px-3 py-1 text-xs font-semibold rounded-full bg-emerald-50 text-emerald-700">
                  <CheckCircle className="h-3 w-3" /> Active
                </span>
              )}
            </div>
            <div className="mt-4 pt-4 border-t border-gray-100 space-y-2 text-left">
              <div className="flex items-center gap-2 text-sm">
                <Mail className="h-3.5 w-3.5 text-gray-400 shrink-0" />
                <span className="text-gray-600 truncate">{profile?.email}</span>
              </div>
              {profile?.department && (
                <div className="flex items-center gap-2 text-sm">
                  <MapPin className="h-3.5 w-3.5 text-gray-400 shrink-0" />
                  <span className="text-gray-600">{profile.department}</span>
                </div>
              )}
              {profile?.authId && (
                <div className="flex items-center gap-2 text-sm">
                  <Hash className="h-3.5 w-3.5 text-gray-400 shrink-0" />
                  <span className="text-gray-600 font-mono text-xs">{profile.authId}</span>
                </div>
              )}
            </div>
          </div>

          <div className="bg-white rounded-2xl border border-gray-200 p-6 shadow-sm">
            <h3 className="text-sm font-semibold text-gray-900 mb-4 flex items-center gap-2">
              <Shield className="h-4 w-4 text-gray-400" /> Account Info
            </h3>
            <InfoRow label="User ID" value={`#${profile?.userId}`} icon={User} />
            <InfoRow label="Joined" value={profile?.createdAt ? new Date(profile.createdAt).toLocaleDateString('en-US', { year: 'numeric', month: 'long', day: 'numeric' }) : '—'} icon={Calendar} />
            {isStudent && profile?.rollNumber && <InfoRow label="Roll Number" value={profile.rollNumber} icon={Hash} />}
            {!isStudent && profile?.employeeId && <InfoRow label="Employee ID" value={profile.employeeId} icon={Hash} />}
            {isStudent && profile?.program && <InfoRow label="Program" value={profile.program} icon={GraduationCap} />}
            {isStudent && profile?.year && <InfoRow label="Year" value={profile.year} icon={Calendar} />}
            {!isStudent && profile?.designation && <InfoRow label="Designation" value={profile.designation} icon={Briefcase} />}
          </div>
        </div>

        {/* RIGHT: Details + Stats */}
        <div className="lg:col-span-2 space-y-6">
          <div className="bg-white rounded-2xl border border-gray-200 p-6 shadow-sm">
            <div className="flex items-center justify-between mb-5">
              <h3 className="text-sm font-semibold text-gray-900">Personal Details</h3>
              <button onClick={() => openEditModal('personal')}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium bg-gray-900 text-white rounded-lg hover:bg-gray-800 transition-colors">
                <PenLine className="h-3.5 w-3.5" /> Edit
              </button>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-x-8 gap-y-1">
              <InfoRow label="Full Name" value={profile?.fullName} icon={User} />
              <InfoRow label="Email" value={profile?.email} icon={Mail} />
              <InfoRow label="Phone" value={profile?.phone} icon={Phone} />
              <InfoRow label="Department" value={profile?.department} icon={MapPin} />
              {isStudent && <InfoRow label="Roll Number" value={profile?.rollNumber} icon={Hash} />}
              {isStudent && <InfoRow label="Program" value={profile?.program} icon={GraduationCap} />}
              {isStudent && <InfoRow label="Year / Semester" value={profile?.year && profile?.semester ? `${profile.year} / ${profile.semester}` : profile?.year || profile?.semester} icon={Calendar} />}
              {!isStudent && <InfoRow label="Employee ID" value={profile?.employeeId} icon={Hash} />}
              {!isStudent && <InfoRow label="Designation" value={profile?.designation} icon={Briefcase} />}
            </div>
            {profile?.bio && (
              <div className="mt-4 pt-4 border-t border-gray-100">
                <p className="text-xs font-medium text-gray-500 mb-1.5">Bio</p>
                <p className="text-sm text-gray-700 leading-relaxed">{profile.bio}</p>
              </div>
            )}
          </div>

          <div className="bg-white rounded-2xl border border-gray-200 p-6 shadow-sm">
            <h3 className="text-sm font-semibold text-gray-900 mb-4 flex items-center gap-2">
              <BarChart3 className="h-4 w-4 text-gray-400" />
              {isStudent ? 'Learning Overview' : isInstructor ? 'Teaching Overview' : 'System Overview'}
            </h3>
            <div className="grid grid-cols-2 sm:grid-cols-3 gap-4">
              {getStatCards().map((stat, i) => (
                <StatCard key={i} label={stat.label} value={stat.value} icon={stat.icon} color={stat.color} />
              ))}
            </div>
          </div>
        </div>
      </div>
    </div>
  );

  const getStatCards = () => {
    const cards = [];
    if (isStudent) {
      cards.push({ label: 'Courses Enrolled', value: profile?.enrolledCoursesCount ?? 0, icon: BookOpen, color: 'from-blue-500 to-blue-600' });
      cards.push({ label: 'Assessments Done', value: profile?.completedAssessmentsCount ?? 0, icon: ShieldCheck, color: 'from-emerald-500 to-emerald-600' });
      cards.push({ label: 'Quiz Attempts', value: profile?.quizAttemptsCount ?? 0, icon: Brain, color: 'from-purple-500 to-purple-600' });
    } else if (isInstructor) {
      cards.push({ label: 'Courses Taught', value: profile?.coursesTaughtCount ?? 0, icon: BookMarked, color: 'from-blue-500 to-blue-600' });
      cards.push({ label: 'Assessments Created', value: profile?.assessmentsCreatedCount ?? 0, icon: Shield, color: 'from-orange-500 to-orange-600' });
    } else if (isAdmin) {
      cards.push({ label: 'Total Users', value: profile?.totalUsersCount ?? 0, icon: Users, color: 'from-purple-500 to-purple-600' });
      cards.push({ label: 'Total Courses', value: profile?.totalCoursesCount ?? 0, icon: BookOpen, color: 'from-blue-500 to-blue-600' });
      cards.push({ label: 'Total Assessments', value: profile?.totalAssessmentsCount ?? 0, icon: Shield, color: 'from-emerald-500 to-emerald-600' });
    }
    return cards;
  };

  // ── Coding Profiles ─────────────────────────────────────────────

  const renderLeetCodeDashboard = () => {
    const lc = coding;
    const username = lc?.leetcodeUsername;
    const totalSolved = lc?.leetcodeProblemsSolved ?? 0;
    const easy = lc?.leetcodeEasySolved ?? 0;
    const medium = lc?.leetcodeMediumSolved ?? 0;
    const hard = lc?.leetcodeHardSolved ?? 0;
    const rank = lc?.leetcodeGlobalRank;
    const contestRating = lc?.leetcodeContestRating;

    return (
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden h-full">
        <div className="bg-gradient-to-r from-orange-500 to-yellow-500 px-5 py-3.5 flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="h-9 w-9 rounded-xl bg-white/20 flex items-center justify-center backdrop-blur-sm">
              <Code2 className="h-4 w-4 text-white" />
            </div>
            <div>
              <h3 className="font-semibold text-white text-sm">LeetCode</h3>
              {username && <p className="text-xs text-white/70">{username}</p>}
            </div>
          </div>
          <div className="flex items-center gap-1.5">
            {username && (
              <a href={`https://leetcode.com/${username}/`} target="_blank" rel="noopener noreferrer"
                className="h-7 w-7 rounded-lg bg-white/20 flex items-center justify-center hover:bg-white/30 transition-colors">
                <ExternalLink className="h-3.5 w-3.5 text-white" />
              </a>
            )}
            <button onClick={openCodingEdit}
              className="text-[11px] px-2.5 py-1.5 rounded-lg bg-white/20 text-white hover:bg-white/30 transition-colors font-medium">
              {username ? 'Edit' : 'Connect'}
            </button>
          </div>
        </div>

        {codingLoading ? <SkeletonCard lines={5} className="m-5" /> : username ? (
          <div className="p-5 space-y-5">
            {/* Total Solved Hero */}
            <div className="flex items-center justify-between">
              <div>
                <p className="text-4xl font-bold text-gray-900 tracking-tight">{totalSolved}</p>
                <p className="text-xs text-gray-500 mt-0.5">Problems Solved</p>
              </div>
              <div className="flex gap-4">
                <div className="text-center">
                  <p className="text-lg font-bold text-emerald-600">{easy}</p>
                  <p className="text-[10px] uppercase tracking-wider text-gray-400">Easy</p>
                </div>
                <div className="text-center">
                  <p className="text-lg font-bold text-amber-600">{medium}</p>
                  <p className="text-[10px] uppercase tracking-wider text-gray-400">Medium</p>
                </div>
                <div className="text-center">
                  <p className="text-lg font-bold text-red-600">{hard}</p>
                  <p className="text-[10px] uppercase tracking-wider text-gray-400">Hard</p>
                </div>
              </div>
            </div>

            {/* Progress Bars */}
            {totalSolved > 0 && (
              <div className="space-y-1.5">
                {[
                  { label: 'Easy', count: easy, color: 'bg-emerald-500' },
                  { label: 'Medium', count: medium, color: 'bg-amber-500' },
                  { label: 'Hard', count: hard, color: 'bg-red-500' },
                ].map((d) => (
                  <div key={d.label} className="flex items-center gap-2.5">
                    <span className="text-[11px] font-medium text-gray-500 w-12 shrink-0">{d.label}</span>
                    <div className="flex-1 h-2 bg-gray-100 rounded-full overflow-hidden">
                      <div className={`h-full rounded-full ${d.color} transition-all duration-500`}
                        style={{ width: `${(d.count / totalSolved) * 100}%` }} />
                    </div>
                    <span className="text-xs font-semibold text-gray-900 w-8 text-right">
                      {Math.round((d.count / totalSolved) * 100)}%
                    </span>
                  </div>
                ))}
              </div>
            )}

            {/* Stats Row */}
            {(rank || contestRating) && (
              <div className={`grid gap-3 ${rank && contestRating ? 'grid-cols-2' : 'grid-cols-1'}`}>
                {rank && (
                  <div className="bg-gradient-to-br from-orange-50 to-white rounded-xl border border-orange-100 p-3.5">
                    <p className="text-[10px] uppercase tracking-wider text-gray-500 mb-0.5">Global Rank</p>
                    <div className="flex items-center gap-1.5">
                      <Award className="h-4 w-4 text-orange-500" />
                      <span className="text-lg font-bold text-gray-900">#{rank}</span>
                    </div>
                  </div>
                )}
                {contestRating && (
                  <div className="bg-gradient-to-br from-purple-50 to-white rounded-xl border border-purple-100 p-3.5">
                    <p className="text-[10px] uppercase tracking-wider text-gray-500 mb-0.5">Contest Rating</p>
                    <div className="flex items-center gap-1.5">
                      <Trophy className="h-4 w-4 text-purple-500" />
                      <span className="text-lg font-bold text-gray-900">{contestRating}</span>
                    </div>
                  </div>
                )}
              </div>
            )}

            {/* 52-Week Submission Heatmap */}
            {lc?.leetcodeSubmissionCalendar && <SubmissionHeatmap calendarJson={lc.leetcodeSubmissionCalendar} />}

            {/* Recent Contest History */}
            {lc?.leetcodeContestHistory && renderContestHistory(lc.leetcodeContestHistory)}

            {/* Refresh */}
            <div className="flex justify-end pt-2 border-t border-gray-100">
              <button onClick={() => leetcodeRefreshMutation.mutate()} disabled={leetcodeRefreshMutation.isPending}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-medium text-gray-600 bg-gray-100 hover:bg-gray-200 rounded-lg disabled:opacity-50 transition-colors">
                <RefreshCw className={`h-3.5 w-3.5 ${leetcodeRefreshMutation.isPending ? 'animate-spin' : ''}`} />
                {leetcodeRefreshMutation.isPending ? 'Refreshing...' : 'Refresh'}
              </button>
            </div>
          </div>
        ) : (
          <div className="p-6">
            <EmptyState icon={Code2} title="No LeetCode profile"
              message="Connect your LeetCode account to display your problem-solving stats here."
              action={<button onClick={openCodingEdit}
                className="inline-flex items-center gap-1.5 px-4 py-2 text-sm font-medium bg-gray-900 text-white rounded-lg hover:bg-gray-800 transition-colors">
                <Plus className="h-4 w-4" /> Connect LeetCode</button>} />
          </div>
        )}
      </div>
    );
  };

  const SubmissionHeatmap = ({ calendarJson }) => {
    try {
      const calendar = JSON.parse(calendarJson);
      if (!calendar || typeof calendar !== 'object') return null;
      const today = new Date();
      const days = [];
      for (let i = 364; i >= 0; i--) {
        const d = new Date(today);
        d.setDate(d.getDate() - i);
        const ts = Math.floor(d.getTime() / 1000);
        const count = calendar[String(ts)] || 0;
        days.push({ date: d, count });
      }
      const weeks = [];
      for (let w = 0; w < days.length; w += 7) weeks.push(days.slice(w, w + 7));
      const colors = ['bg-gray-100', 'bg-emerald-200', 'bg-emerald-300', 'bg-emerald-500', 'bg-emerald-700'];
      const getColor = (count) => {
        if (count === 0) return colors[0];
        if (count <= 3) return colors[1];
        if (count <= 8) return colors[2];
        if (count <= 15) return colors[3];
        return colors[4];
      };
      const months = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
      return (
        <div className="bg-gray-50/50 rounded-xl p-4 border border-gray-100">
          <p className="text-[10px] font-semibold text-gray-500 mb-2.5 uppercase tracking-wider">52-Week Activity</p>
          <div className="overflow-x-auto">
            <div className="inline-flex flex-col gap-0.5" style={{ minWidth: weeks.length * 12 + 24 }}>
              <div className="flex gap-[2px] ml-6 mb-0.5">
                {weeks.map((week, wi) => {
                  const d = week[6] || week[week.length - 1];
                  const m = months[d.getMonth()];
                  const pm = wi > 0 ? months[new Date(weeks[wi - 1][6] || weeks[wi - 1][weeks[wi - 1].length - 1]).getMonth()] : '';
                  return m !== pm ? (
                    <span key={wi} className="text-[8px] text-gray-400 w-3 text-center shrink-0">{m}</span>
                  ) : <span key={wi} className="w-3 shrink-0" />;
                })}
              </div>
              {[0, 1, 2, 3, 4, 5, 6].map((dayIdx) => (
                <div key={dayIdx} className="flex gap-[2px] items-center">
                  <span className="text-[8px] text-gray-400 w-6 text-right shrink-0">
                    {dayIdx === 1 ? 'Mon' : dayIdx === 3 ? 'Wed' : dayIdx === 5 ? 'Fri' : ''}
                  </span>
                  {weeks.map((week, wi) => {
                    const day = week[dayIdx];
                    if (!day) return <div key={wi} className="w-[10px] h-[10px] shrink-0" />;
                    return (
                      <div key={wi}
                        title={`${day.date.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' })}: ${day.count} submissions`}
                        className={`w-[10px] h-[10px] rounded-sm shrink-0 ${getColor(day.count)}`} />
                    );
                  })}
                </div>
              ))}
            </div>
          </div>
          <div className="flex items-center justify-end gap-1 mt-2">
            <span className="text-[9px] text-gray-400">Less</span>
            {colors.map((c, i) => <div key={i} className={`w-2.5 h-2.5 rounded-sm ${c}`} />)}
            <span className="text-[9px] text-gray-400">More</span>
          </div>
        </div>
      );
    } catch { return null; }
  };

  const renderContestHistory = (historyJson) => {
    try {
      const history = JSON.parse(historyJson);
      if (!history?.length) return null;
      return (
        <div className="bg-gray-50 rounded-xl p-4">
          <p className="text-xs font-semibold text-gray-500 mb-3 uppercase tracking-wider">Recent Contests</p>
          <div className="space-y-2">
            {history.slice(0, 5).map((c, i) => {
              const rating = c.rating ? c.rating : null;
              const pct = c.totalProblems > 0 ? Math.round((c.problemsSolved / c.totalProblems) * 100) : 0;
              return (
                <div key={i} className="flex items-center justify-between text-xs py-2.5 px-3 bg-white rounded-lg border border-gray-100">
                  <span className="font-medium text-gray-700">Contest #{history.length - i}</span>
                  <div className="flex items-center gap-4">
                    {rating && <span className="text-gray-500">Rating: <strong className="text-gray-800">{rating.toFixed(0)}</strong></span>}
                    <span className="text-gray-500">{c.problemsSolved}/{c.totalProblems}</span>
                    <span className={`px-2 py-0.5 rounded-full text-[10px] font-medium ${
                      pct >= 75 ? 'bg-emerald-100 text-emerald-700' : pct >= 50 ? 'bg-amber-100 text-amber-700' : 'bg-red-100 text-red-700'
                    }`}>{pct}%</span>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      );
    } catch { return null; }
  };

  const renderGitHubDashboard = () => {
    const gh = coding;
    const username = gh?.githubUsername;

    return (
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
        {/* Header */}
        <div className="bg-gradient-to-r from-gray-800 to-gray-900 px-6 py-4 flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="h-10 w-10 rounded-xl bg-white/10 flex items-center justify-center backdrop-blur-sm">
              <Github className="h-5 w-5 text-white" />
            </div>
            <div>
              <h3 className="font-semibold text-white">GitHub</h3>
              {username && <p className="text-sm text-white/80">@{username}</p>}
            </div>
          </div>
          <div className="flex items-center gap-2">
            {username && (
              <a href={`https://github.com/${username}`} target="_blank" rel="noopener noreferrer"
                className="h-8 w-8 rounded-lg bg-white/10 flex items-center justify-center hover:bg-white/20 transition-colors">
                <ExternalLink className="h-4 w-4 text-white" />
              </a>
            )}
            <button onClick={openCodingEdit}
              className="text-xs px-3 py-1.5 rounded-lg bg-white/10 text-white hover:bg-white/20 transition-colors font-medium">
              {username ? 'Edit' : 'Connect'}
            </button>
          </div>
        </div>

        {codingLoading ? <SkeletonCard lines={6} className="m-6" /> : username ? (
          <div className="p-6 space-y-5">
            {/* Stats Grid */}
            <div className="grid grid-cols-2 sm:grid-cols-3 gap-3">
              <div className="bg-gray-50 rounded-xl p-4 text-center">
                <p className="text-2xl font-bold text-gray-900">{gh?.githubPublicRepos ?? 0}</p>
                <p className="text-xs text-gray-500 mt-0.5">Public Repos</p>
              </div>
              <div className="bg-gray-50 rounded-xl p-4 text-center">
                <p className="text-2xl font-bold text-gray-900">{gh?.githubFollowers ?? 0}</p>
                <p className="text-xs text-gray-500 mt-0.5">Followers</p>
              </div>
              <div className="bg-gray-50 rounded-xl p-4 text-center">
                <p className="text-2xl font-bold text-gray-900">{gh?.githubFollowing ?? 0}</p>
                <p className="text-xs text-gray-500 mt-0.5">Following</p>
              </div>
              <div className="bg-gray-50 rounded-xl p-4 text-center">
                <p className="text-2xl font-bold text-gray-900">{gh?.githubTotalStars ?? 0}</p>
                <p className="text-xs text-gray-500 mt-0.5">Total Stars</p>
              </div>
              <div className="bg-gray-50 rounded-xl p-4 text-center">
                <p className="text-2xl font-bold text-gray-900">{gh?.githubTotalForks ?? 0}</p>
                <p className="text-xs text-gray-500 mt-0.5">Total Forks</p>
              </div>
              <div className="bg-gradient-to-b from-emerald-50 to-white rounded-xl border border-emerald-100 p-4 text-center">
                <p className="text-2xl font-bold text-emerald-600">{gh?.githubContributions ?? 0}</p>
                <p className="text-xs text-gray-500 mt-0.5">Contributions</p>
              </div>
            </div>

            {/* Contribution Graph */}
            {renderContributionGraph(gh)}

            {/* Last Updated + Refresh */}
            <div className="flex items-center justify-between pt-3 border-t border-gray-100">
              <span className="text-xs text-gray-400">
                {gh?.githubLastFetched ? `Updated ${new Date(gh.githubLastFetched).toLocaleDateString('en-US', { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' })}` : ''}
              </span>
              <button onClick={() => githubRefreshMutation.mutate()} disabled={githubRefreshMutation.isPending}
                className="inline-flex items-center gap-1.5 px-4 py-2 text-xs font-medium text-gray-700 bg-gray-100 hover:bg-gray-200 rounded-lg disabled:opacity-50 transition-colors">
                <RefreshCw className={`h-3.5 w-3.5 ${githubRefreshMutation.isPending ? 'animate-spin' : ''}`} />
                {githubRefreshMutation.isPending ? 'Refreshing...' : 'Refresh Statistics'}
              </button>
            </div>
          </div>
        ) : (
          <div className="p-6">
            <EmptyState icon={Github} title="No GitHub profile"
              message="Connect your GitHub account to display your coding stats here."
              action={<button onClick={openCodingEdit}
                className="inline-flex items-center gap-1.5 px-4 py-2 text-sm font-medium bg-gray-900 text-white rounded-lg hover:bg-gray-800 transition-colors">
                <Plus className="h-4 w-4" /> Connect GitHub</button>} />
          </div>
        )}
      </div>
    );
  };

  const renderContributionGraph = (gh) => {
    const activityJson = gh?.githubRecentActivity;
    if (!activityJson) return null;

    try {
      const activity = JSON.parse(activityJson);
      if (!activity?.length) return null;

      // Build day-level counts from events for last ~90 days
      const dayCounts = {};
      const now = new Date();
      activity.forEach(a => {
        if (a.createdAt) {
          const d = new Date(a.createdAt).toISOString().slice(0, 10);
          dayCounts[d] = (dayCounts[d] || 0) + 1;
        }
      });

      // Generate last 90 days grid
      const days = [];
      const maxCount = Math.max(1, ...Object.values(dayCounts));
      for (let i = 89; i >= 0; i--) {
        const d = new Date(now);
        d.setDate(d.getDate() - i);
        const key = d.toISOString().slice(0, 10);
        const count = dayCounts[key] || 0;
        const level = count === 0 ? 0 : Math.min(4, Math.ceil((count / maxCount) * 4));
        days.push({ key, count, level });
      }

      const weeks = [];
      for (let i = 0; i < days.length; i += 7) {
        weeks.push(days.slice(i, i + 7));
      }

      const levelColors = [
        'bg-gray-100',
        'bg-emerald-200',
        'bg-emerald-300',
        'bg-emerald-400',
        'bg-emerald-500',
      ];

      return (
        <div className="bg-gray-50 rounded-xl p-4">
          <p className="text-xs font-semibold text-gray-500 mb-3 uppercase tracking-wider">
            <CalendarDays className="h-3.5 w-3.5 inline mr-1 -mt-0.5" />
            Activity (Last 90 Days)
          </p>
          <div className="overflow-x-auto pb-1">
            <div className="flex gap-0.5" style={{ minWidth: Math.max(weeks.length * 8, 200) }}>
              {weeks.map((week, wi) => (
                <div key={wi} className="flex flex-col gap-0.5">
                  {week.map(day => (
                    <div key={day.key}
                      className={`h-2.5 w-2.5 rounded-sm ${levelColors[day.level]} ${day.count > 0 ? 'hover:ring-1 hover:ring-gray-400' : ''}`}
                      title={`${day.key}: ${day.count} events`} />
                  ))}
                </div>
              ))}
            </div>
          </div>
          <div className="flex items-center gap-1 mt-2 justify-end">
            <span className="text-[10px] text-gray-400">Less</span>
            {levelColors.map((c, i) => (
              <div key={i} className={`h-2.5 w-2.5 rounded-sm ${c}`} />
            ))}
            <span className="text-[10px] text-gray-400">More</span>
          </div>
        </div>
      );
    } catch { return null; }
  };



  const renderCodingProfiles = () => (
    <div className="animate-fadeIn">
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {renderLeetCodeDashboard()}
        {renderGitHubDashboard()}
      </div>
    </div>
  );

  // ── Learning Dashboard ──────────────────────────────────────────

  const renderLearningDashboard = () => (
    <div className="animate-fadeIn space-y-6">
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
        {learningLoading ? <SkeletonStatsGrid count={5} /> : (
          <>
            <StatCard label="Courses Enrolled" value={learningDash?.coursesEnrolled ?? 0} icon={BookOpen} color="from-blue-500 to-blue-600" />
            <StatCard label="Courses Completed" value={learningDash?.coursesCompleted ?? 0} icon={GraduationCap} color="from-emerald-500 to-emerald-600" />
            <StatCard label="Progress" value={`${learningDash?.learningProgress ?? 0}%`} icon={TrendingUp} color="from-purple-500 to-purple-600" progress={learningDash?.learningProgress ?? 0} />
            <StatCard label="Practice Sessions" value={learningDash?.practiceSessions ?? 0} icon={Code2} color="from-orange-500 to-orange-600" />
            <StatCard label="Certificates" value={learningDash?.certificatesEarned ?? 0} icon={Award} color="from-cyan-500 to-cyan-600" />
          </>
        )}
      </div>
      <div className="bg-white rounded-2xl border border-gray-200 p-6 shadow-sm">
        <h3 className="text-sm font-semibold text-gray-900 mb-3">Course Completion</h3>
        {learningLoading ? <div className="h-4 bg-gray-200 rounded-full animate-pulse" /> : (
          <>
            <div className="flex justify-between text-sm mb-2">
              <span className="text-gray-600">{learningDash?.coursesCompleted ?? 0} of {learningDash?.coursesEnrolled ?? 0} completed</span>
              <span className="font-semibold text-blue-600">{learningDash?.learningProgress ?? 0}%</span>
            </div>
            <div className="h-3 bg-gray-100 rounded-full overflow-hidden">
              <div className="h-full rounded-full bg-gradient-to-r from-blue-500 to-blue-400 transition-all duration-700" style={{ width: `${Math.min(100, Math.max(0, learningDash?.learningProgress ?? 0))}%` }} />
            </div>
          </>
        )}
      </div>
    </div>
  );

  // ── Assessment Dashboard ────────────────────────────────────────

  const renderAssessmentDashboard = () => (
    <div className="animate-fadeIn grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
      {assessmentLoading ? <SkeletonStatsGrid count={6} /> : (
        <>
          <StatCard label="Assessments Taken" value={assessmentDash?.assessmentsTaken ?? 0} icon={ShieldCheck} color="from-blue-500 to-blue-600" />
          <StatCard label="Upcoming" value={assessmentDash?.upcomingAssessments ?? 0} icon={Clock} color="from-indigo-500 to-indigo-600" />
          <StatCard label="Average Score" value={`${assessmentDash?.averageScore ?? 0}%`} icon={BarChart3} color="from-cyan-500 to-cyan-600" />
          <StatCard label="Highest Score" value={`${assessmentDash?.highestScore ?? 0}%`} icon={Trophy} color="from-amber-500 to-amber-600" />
          <StatCard label="Pass Rate" value={`${assessmentDash?.passRate ?? 0}%`} icon={Target} color="from-emerald-500 to-emerald-600" progress={assessmentDash?.passRate ?? 0} />
          <StatCard label="Total Attempts" value={assessmentDash?.totalAttempts ?? 0} icon={Hash} color="from-purple-500 to-purple-600" />
        </>
      )}
    </div>
  );

  // ── Proctoring Dashboard ────────────────────────────────────────

  const renderProctoringDashboard = () => (
    <div className="animate-fadeIn">
      {proctoringLoading ? <SkeletonStatsGrid count={6} /> : proctoringDash && proctoringDash.totalProctored > 0 ? (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
          <StatCard label="AI-Proctored" value={proctoringDash.totalProctored} icon={Monitor} color="from-blue-500 to-blue-600" />
          <StatCard label="Clean Assessments" value={proctoringDash.cleanAssessments} icon={CheckCircle} color="from-emerald-500 to-emerald-600" />
          <StatCard label="Violations" value={proctoringDash.violationsDetected} icon={AlertTriangle} color="from-red-500 to-red-600" />
          <StatCard label="Suspicious" value={proctoringDash.suspiciousAssessments} icon={XCircle} color="from-orange-500 to-orange-600" />
          <StatCard label="Compliance Score" value={`${proctoringDash.complianceScore}%`} icon={ShieldCheck} color="from-purple-500 to-purple-600" progress={proctoringDash.complianceScore ?? 0} />
          <StatCard label="Last Proctored" value={proctoringDash.lastProctored ? new Date(proctoringDash.lastProctored).toLocaleDateString() : '—'} icon={Clock} color="from-gray-500 to-gray-600" />
        </div>
      ) : (
        <div className="bg-white rounded-2xl border border-gray-200 p-10 shadow-sm">
          <EmptyState icon={Monitor} title="No AI-Proctored Assessments"
            message="You haven't taken any AI-proctored assessments yet. When you do, your monitoring stats will appear here." />
        </div>
      )}
    </div>
  );

  // ── Achievements ────────────────────────────────────────────────

  const renderAchievements = () => (
    <div className="animate-fadeIn space-y-6">
      {achievementsLoading ? <SkeletonStatsGrid count={3} /> : achievements ? (
        <>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <StatCard label="Learning Streak" value={`${achievements.learningStreak ?? 0} days`} icon={Flame} color="from-orange-500 to-orange-600" />
            <StatCard label="Courses Completed" value={achievements.completedCourses ?? 0} icon={GraduationCap} color="from-emerald-500 to-emerald-600" />
            <StatCard label="Quizzes Taken" value={achievements.totalQuizzes ?? 0} icon={Brain} color="from-purple-500 to-purple-600" />
          </div>
          <div className="bg-white rounded-2xl border border-gray-200 p-6 shadow-sm">
            <h3 className="text-sm font-semibold text-gray-900 mb-5 flex items-center gap-2">
              <Sparkles className="h-4 w-4 text-amber-500" /> Badges & Achievements
            </h3>
            {achievements.badges?.length > 0 ? (
              <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 gap-4">
                {achievements.badges.map((badge, i) => (
                  <div key={i} className={`flex flex-col items-center p-5 rounded-2xl border text-center transition-all duration-200 ${
                    badge.earned ? 'bg-gradient-to-b from-amber-50 to-white border-amber-200 hover:shadow-md hover:-translate-y-0.5' : 'bg-gray-50 border-gray-200 opacity-50'
                  }`}>
                    <div className={`h-12 w-12 rounded-full flex items-center justify-center mb-3 transition-transform ${
                      badge.earned ? 'bg-gradient-to-br from-amber-400 to-orange-500 text-white shadow-md' : 'bg-gray-300 text-gray-500'
                    }`}>
                      <BadgeIcon icon={badge.icon} />
                    </div>
                    <p className="text-xs font-semibold text-gray-800">{badge.name}</p>
                    {badge.earned ? (
                      <span className="text-[10px] text-amber-600 mt-1 flex items-center gap-0.5"><Check className="h-3 w-3" /> Earned</span>
                    ) : (
                      <span className="text-[10px] text-gray-400 mt-1">Locked</span>
                    )}
                  </div>
                ))}
              </div>
            ) : (
              <EmptyState icon={Award} title="No badges yet" message="Complete courses, quizzes, and maintain streaks to earn badges." />
            )}
          </div>
        </>
      ) : (
        <EmptyState icon={Trophy} title="No achievements data" message="Your achievements will appear here as you progress." />
      )}
    </div>
  );

  // ── Account Settings ────────────────────────────────────────────

  const renderAccountSettings = () => (
    <div className="animate-fadeIn grid grid-cols-1 lg:grid-cols-2 gap-6">
      <div className="bg-white rounded-2xl border border-gray-200 p-6 shadow-sm">
        <div className="flex items-center gap-2 mb-5">
          <div className="h-8 w-8 rounded-lg bg-gradient-to-br from-blue-500 to-blue-600 flex items-center justify-center"><Key className="h-4 w-4 text-white" /></div>
          <h3 className="font-semibold text-gray-900">Change Password</h3>
        </div>
        <button onClick={() => setShowPasswordModal(true)}
          className="w-full flex items-center justify-center gap-2 px-4 py-3 border border-gray-200 rounded-xl hover:bg-gray-50 text-sm font-medium text-gray-700 transition-colors">
          <Key className="h-4 w-4" /> Change Password
        </button>
      </div>
      <div className="bg-white rounded-2xl border border-gray-200 p-6 shadow-sm">
        <div className="flex items-center gap-2 mb-5">
          <div className="h-8 w-8 rounded-lg bg-gradient-to-br from-purple-500 to-purple-600 flex items-center justify-center"><Bell className="h-4 w-4 text-white" /></div>
          <h3 className="font-semibold text-gray-900">Notifications</h3>
        </div>
        <div className="space-y-3">
          {['Email notifications', 'Assessment reminders', 'Course updates'].map((label, i) => (
            <label key={i} className="flex items-center justify-between text-sm py-1">
              <span className="text-gray-700">{label}</span>
              <input type="checkbox" defaultChecked={i < 2} className="rounded border-gray-300 text-blue-600 focus:ring-blue-500" />
            </label>
          ))}
        </div>
      </div>
      <div className="lg:col-span-2 bg-white rounded-2xl border border-gray-200 p-6 shadow-sm">
        <div className="flex items-center gap-2 mb-5">
          <div className="h-8 w-8 rounded-lg bg-gradient-to-br from-gray-500 to-gray-600 flex items-center justify-center"><Monitor className="h-4 w-4 text-white" /></div>
          <h3 className="font-semibold text-gray-900">Active Sessions</h3>
        </div>
        <div className="flex items-center justify-between p-4 bg-gray-50 rounded-xl mb-4">
          <div className="flex items-center gap-3">
            <Monitor className="h-5 w-5 text-gray-400" />
            <div><p className="text-sm font-medium text-gray-900">Current Session</p><p className="text-xs text-gray-500">Active now</p></div>
          </div>
          <span className="text-xs bg-emerald-100 text-emerald-700 px-2.5 py-1 rounded-full font-medium">Active</span>
        </div>
        <button className="w-full flex items-center justify-center gap-2 px-4 py-3 border border-red-200 text-red-600 rounded-xl hover:bg-red-50 text-sm font-medium transition-colors">
          <LogOut className="h-4 w-4" /> Logout From All Devices
        </button>
      </div>
    </div>
  );

  // ── Edit Profile Modal ─────────────────────────────────────────

  const renderEditModal = () => {
    if (!editModal) return null;
    return (
      <Modal isOpen={!!editModal} onClose={() => setEditModal(null)} title="Edit Profile" size="2xl">
        <div className="space-y-5">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-xs font-medium text-gray-500 mb-1.5">Full Name</label>
              <input value={form.fullName} onChange={v => setForm({...form, fullName: v.target.value})}
                className="w-full border border-gray-300 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-blue-500 outline-none transition-shadow" />
            </div>
            <div>
              <label className="block text-xs font-medium text-gray-500 mb-1.5">Phone</label>
              <input value={form.phone} onChange={v => setForm({...form, phone: v.target.value})}
                className="w-full border border-gray-300 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-blue-500 outline-none transition-shadow" />
            </div>
            <div>
              <label className="block text-xs font-medium text-gray-500 mb-1.5">Department</label>
              <input value={form.department} onChange={v => setForm({...form, department: v.target.value})}
                className="w-full border border-gray-300 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-blue-500 outline-none transition-shadow" />
            </div>
            {isStudent && (
              <>
                <div>
                  <label className="block text-xs font-medium text-gray-500 mb-1.5">Roll Number</label>
                  <input value={form.rollNumber} onChange={v => setForm({...form, rollNumber: v.target.value})}
                    className="w-full border border-gray-300 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-blue-500 outline-none transition-shadow" />
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-500 mb-1.5">Program</label>
                  <input value={form.program} onChange={v => setForm({...form, program: v.target.value})}
                    className="w-full border border-gray-300 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-blue-500 outline-none transition-shadow" />
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-500 mb-1.5">Year</label>
                  <input value={form.year} onChange={v => setForm({...form, year: v.target.value})}
                    className="w-full border border-gray-300 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-blue-500 outline-none transition-shadow" />
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-500 mb-1.5">Semester</label>
                  <input value={form.semester} onChange={v => setForm({...form, semester: v.target.value})}
                    className="w-full border border-gray-300 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-blue-500 outline-none transition-shadow" />
                </div>
              </>
            )}
            {!isStudent && (
              <>
                <div>
                  <label className="block text-xs font-medium text-gray-500 mb-1.5">Employee ID</label>
                  <input value={form.employeeId} onChange={v => setForm({...form, employeeId: v.target.value})}
                    className="w-full border border-gray-300 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-blue-500 outline-none transition-shadow" />
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-500 mb-1.5">Designation</label>
                  <input value={form.designation} onChange={v => setForm({...form, designation: v.target.value})}
                    className="w-full border border-gray-300 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-blue-500 outline-none transition-shadow" />
                </div>
              </>
            )}
          </div>
          <div>
            <label className="block text-xs font-medium text-gray-500 mb-1.5">Bio</label>
            <textarea value={form.bio} onChange={e => setForm({...form, bio: e.target.value})} rows={3}
              className="w-full border border-gray-300 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-blue-500 outline-none resize-none transition-shadow" />
          </div>
          <div className="flex justify-end gap-3 pt-3 border-t border-gray-100">
            <button onClick={() => setEditModal(null)}
              className="px-5 py-2.5 text-sm font-medium text-gray-700 hover:bg-gray-100 rounded-xl transition-colors">Cancel</button>
            <button onClick={handleSave} disabled={updateMutation.isPending}
              className="inline-flex items-center gap-1.5 px-5 py-2.5 text-sm font-medium bg-gray-900 text-white rounded-xl hover:bg-gray-800 disabled:opacity-50 transition-colors shadow-sm">
              {updateMutation.isPending ? (
                <><span className="h-4 w-4 border-2 border-white border-t-transparent rounded-full animate-spin" /> Saving...</>
              ) : <><Save className="h-4 w-4" /> Save Changes</>}
            </button>
          </div>
        </div>
      </Modal>
    );
  };

  // ── Password Modal ─────────────────────────────────────────────

  const renderPasswordModal = () => (
    <Modal isOpen={showPasswordModal} onClose={() => setShowPasswordModal(false)} title="Change Password" size="md">
      <div className="space-y-4">
        <div>
          <label className="block text-xs font-medium text-gray-500 mb-1.5">Current Password</label>
          <input type="password" value={passwordForm.currentPassword}
            onChange={e => setPasswordForm({...passwordForm, currentPassword: e.target.value})}
            className="w-full border border-gray-300 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-blue-500 outline-none transition-shadow" />
        </div>
        <div>
          <label className="block text-xs font-medium text-gray-500 mb-1.5">New Password</label>
          <input type="password" value={passwordForm.newPassword}
            onChange={e => setPasswordForm({...passwordForm, newPassword: e.target.value})}
            className="w-full border border-gray-300 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-blue-500 outline-none transition-shadow" />
          <p className="text-[10px] text-gray-400 mt-1">Min 8 characters, 1 uppercase, 1 digit</p>
        </div>
        <div>
          <label className="block text-xs font-medium text-gray-500 mb-1.5">Confirm New Password</label>
          <input type="password" value={passwordForm.confirmPassword}
            onChange={e => setPasswordForm({...passwordForm, confirmPassword: e.target.value})}
            className="w-full border border-gray-300 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-blue-500 outline-none transition-shadow" />
        </div>
        <div className="flex justify-end gap-3 pt-3 border-t border-gray-100">
          <button onClick={() => setShowPasswordModal(false)}
            className="px-5 py-2.5 text-sm font-medium text-gray-700 hover:bg-gray-100 rounded-xl transition-colors">Cancel</button>
          <button onClick={handlePasswordChange} disabled={passwordMutation.isPending}
            className="px-5 py-2.5 text-sm font-medium bg-blue-600 text-white rounded-xl hover:bg-blue-700 disabled:opacity-50 transition-colors shadow-sm">
            {passwordMutation.isPending ? 'Changing...' : 'Change Password'}
          </button>
        </div>
      </div>
    </Modal>
  );

  // ── Coding Edit Modal ──────────────────────────────────────────

  const renderCodingEditModal = () => (
    <Modal isOpen={showCodingEdit} onClose={() => setShowCodingEdit(false)} title="Connect Coding Profiles" size="lg">
      <div className="space-y-5">
        <div className="bg-gradient-to-r from-orange-50 to-yellow-50 rounded-xl p-4 border border-orange-100">
          <label className="block text-xs font-semibold text-gray-700 mb-1.5 flex items-center gap-1.5">
            <Code2 className="h-3.5 w-3.5 text-orange-500" /> LeetCode Username
          </label>
          <input value={codingForm.leetcodeUsername} onChange={e => setCodingForm({...codingForm, leetcodeUsername: e.target.value})}
            className="w-full border border-gray-300 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-orange-500 outline-none transition-shadow"
            placeholder="your_leetcode_username" />
        </div>
        <div className="bg-gradient-to-r from-gray-50 to-gray-100 rounded-xl p-4 border border-gray-200">
          <label className="block text-xs font-semibold text-gray-700 mb-1.5 flex items-center gap-1.5">
            <Github className="h-3.5 w-3.5" /> GitHub Username
          </label>
          <input value={codingForm.githubUsername} onChange={e => setCodingForm({...codingForm, githubUsername: e.target.value})}
            className="w-full border border-gray-300 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-gray-700 outline-none transition-shadow"
            placeholder="your_github_username" />
        </div>
        <div className="flex justify-end gap-3 pt-3 border-t border-gray-100">
          <button onClick={() => setShowCodingEdit(false)}
            className="px-5 py-2.5 text-sm font-medium text-gray-700 hover:bg-gray-100 rounded-xl transition-colors">Cancel</button>
          <button onClick={() => codingUpdateMutation.mutate(codingForm)} disabled={codingUpdateMutation.isPending}
            className="inline-flex items-center gap-1.5 px-5 py-2.5 text-sm font-medium bg-gray-900 text-white rounded-xl hover:bg-gray-800 disabled:opacity-50 transition-colors shadow-sm">
            {codingUpdateMutation.isPending ? (
              <><span className="h-4 w-4 border-2 border-white border-t-transparent rounded-full animate-spin" /> Saving...</>
            ) : <><Save className="h-4 w-4" /> Save Profiles</>}
          </button>
        </div>
      </div>
    </Modal>
  );

  // ── Avatar Preview Modal ───────────────────────────────────────

  const renderAvatarPreviewModal = () => (
    <Modal isOpen={!!previewDataUrl} onClose={cancelPreview} title="Preview Photo" size="sm">
      {previewDataUrl && (
        <div className="space-y-5">
          <div className="flex justify-center">
            <div className={`h-48 w-48 rounded-full bg-gradient-to-br ${roleColors.gradient} p-1`}>
              <img src={previewDataUrl} alt="Preview" className="h-full w-full rounded-full object-cover border-2 border-white" />
            </div>
          </div>
          <p className="text-center text-sm text-gray-500">Is this photo okay?</p>
          <div className="flex justify-end gap-3 pt-3 border-t border-gray-100">
            <button onClick={cancelPreview}
              className="px-5 py-2.5 text-sm font-medium text-gray-700 hover:bg-gray-100 rounded-xl transition-colors">Cancel</button>
            <button onClick={handleConfirmUpload} disabled={avatarUploading}
              className="inline-flex items-center gap-1.5 px-5 py-2.5 text-sm font-medium bg-gray-900 text-white rounded-xl hover:bg-gray-800 disabled:opacity-50 transition-colors shadow-sm">
              {avatarUploading ? (
                <><span className="h-4 w-4 border-2 border-white border-t-transparent rounded-full animate-spin" /> Uploading...</>
              ) : <><Check className="h-4 w-4" /> Use This Photo</>}
            </button>
          </div>
        </div>
      )}
    </Modal>
  );

  // ── Main Render ────────────────────────────────────────────────

  return (
    <div className="max-w-6xl mx-auto space-y-6 pb-8">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold text-gray-900 tracking-tight">My Profile</h1>
          <p className="text-gray-500 mt-0.5 text-sm">Manage your information and track your progress</p>
        </div>
      </div>

      {renderTabNav()}

      <div className="transition-opacity duration-200">
        {activeTab === 'info' && renderBasicInfo()}
        {activeTab === 'coding' && renderCodingProfiles()}
        {activeTab === 'learning' && renderLearningDashboard()}
        {activeTab === 'assessment' && renderAssessmentDashboard()}
        {activeTab === 'proctoring' && renderProctoringDashboard()}
        {activeTab === 'achievements' && renderAchievements()}
        {activeTab === 'settings' && renderAccountSettings()}
      </div>

      {renderEditModal()}
      {renderPasswordModal()}
      {renderCodingEditModal()}
      {renderAvatarPreviewModal()}

      <ConfirmDialog isOpen={showPasswordConfirm} onClose={() => setShowPasswordConfirm(false)}
        onConfirm={async () => { setShowPasswordConfirm(false); passwordMutation.mutate({ currentPassword: passwordForm.currentPassword, newPassword: passwordForm.newPassword }); }}
        title="Change Password" message="Are you sure you want to change your password? You'll need to use the new password on your next login."
        confirmLabel="Change Password" variant="primary" />

      <ConfirmDialog isOpen={showRemoveConfirm} onClose={() => setShowRemoveConfirm(false)}
        onConfirm={handleRemoveAvatar}
        title="Remove Photo" message="Are you sure you want to remove your profile photo? This action can be undone by uploading a new photo."
        confirmLabel={avatarRemoving ? 'Removing...' : 'Remove'} variant="danger" />
    </div>
  );
}
