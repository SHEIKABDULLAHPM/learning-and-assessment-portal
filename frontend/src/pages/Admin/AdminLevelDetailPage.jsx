import { useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { toast } from 'react-hot-toast';
import {
  BookOpen, HelpCircle, ClipboardCheck, ChevronRight, Layers,
  Pencil, Settings, CheckCircle2, Lock, AlertCircle, ExternalLink,
} from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Button from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import Modal from '../../components/ui/Modal';
import {
  getAdminCourse,
  getCourseLevels,
  updateLevel,
  updateLevelStatus,
} from '../../features/admin/adminService';

const LEVEL_STATUS_CONFIG = {
  DRAFT: { variant: 'gray', label: 'Draft', icon: Pencil },
  PUBLISHED: { variant: 'green', label: 'Published', icon: CheckCircle2 },
  ARCHIVED: { variant: 'red', label: 'Archived', icon: Lock },
};

export default function AdminLevelDetailPage() {
  const { courseId, levelId } = useParams();
  const queryClient = useQueryClient();
  const [editModal, setEditModal] = useState(false);

  const { data: course, isLoading: loadingCourse } = useQuery({
    queryKey: ['admin-course', courseId],
    queryFn: () => getAdminCourse(courseId),
  });

  const { data: levels = [], isLoading: loadingLevels } = useQuery({
    queryKey: ['admin-course-levels', courseId],
    queryFn: () => getCourseLevels(courseId),
  });

  const level = levels.find((l) => String(l.levelId) === String(levelId));

  const updateLevelMutation = useMutation({
    mutationFn: (data) => updateLevel(levelId, data),
    onSuccess: () => {
      toast.success('Level updated');
      setEditModal(false);
      queryClient.invalidateQueries({ queryKey: ['admin-course-levels', courseId] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update level'),
  });

  const statusMutation = useMutation({
    mutationFn: ({ status }) => updateLevelStatus(levelId, status),
    onSuccess: () => {
      toast.success('Level status updated');
      queryClient.invalidateQueries({ queryKey: ['admin-course-levels', courseId] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update status'),
  });

  if (loadingCourse || loadingLevels) return <LoadingSpinner message="Loading level..." className="h-64" />;
  if (!course || !level) return <div className="p-8 text-center text-red-500">Level not found.</div>;

  const statusConfig = LEVEL_STATUS_CONFIG[level.status] || LEVEL_STATUS_CONFIG.DRAFT;

  // Next level (if any)
  const sortedLevels = [...levels].sort((a, b) => (a.levelNumber || 0) - (b.levelNumber || 0));
  const currentIdx = sortedLevels.findIndex((l) => String(l.levelId) === String(levelId));
  const nextLevel = currentIdx >= 0 && currentIdx < sortedLevels.length - 1 ? sortedLevels[currentIdx + 1] : null;
  const prevLevel = currentIdx > 0 ? sortedLevels[currentIdx - 1] : null;

  return (
    <div>
      {/* Breadcrumbs */}
      <div className="flex items-center gap-2 text-sm text-gray-500 mb-4 flex-wrap">
        <Link to="/admin/courses" className="hover:text-indigo-600 transition-colors">Courses</Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <Link to={`/admin/courses/${courseId}`} className="hover:text-indigo-600 transition-colors truncate max-w-[200px]">
          {course.title}
        </Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <span className="text-gray-900 font-medium">Level {level.levelNumber}</span>
      </div>

      {/* Level Header */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6 mb-6">
        <div className="flex flex-col sm:flex-row items-start sm:items-center gap-4">
          <div className="h-12 w-12 rounded-xl bg-indigo-50 flex items-center justify-center shrink-0">
            <span className="text-lg font-bold text-indigo-600">
              {String(level.levelNumber).padStart(2, '0')}
            </span>
          </div>
          <div className="flex-1 min-w-0">
            <div className="flex items-center gap-2">
              <h1 className="text-2xl font-bold text-gray-900">{level.title}</h1>
              <Badge variant={statusConfig.variant}>{statusConfig.label}</Badge>
            </div>
            {level.description && (
              <p className="text-sm text-gray-500 mt-1">{level.description}</p>
            )}
            <div className="flex items-center gap-4 mt-2 text-sm text-gray-500">
              <span>Pass Marks: {level.passMarks}%</span>
              <span>Quiz Pass: {level.quizPassPercent}%</span>
              {level.attemptLimit != null && <span>Max Attempts: {level.attemptLimit}</span>}
              {level.requiresApproval && (
                <span className="flex items-center gap-1 text-amber-600">
                  <AlertCircle className="h-3.5 w-3.5" /> Approval Required
                </span>
              )}
            </div>
          </div>
          <div className="flex gap-2 shrink-0">
            {level.status === 'DRAFT' && (
              <Button
                variant="success"
                size="sm"
                onClick={() => statusMutation.mutate({ status: 'PUBLISHED' })}
                loading={statusMutation.isPending}
              >
                <CheckCircle2 className="h-3.5 w-3.5" /> Publish
              </Button>
            )}
            {level.status === 'PUBLISHED' && (
              <Button
                variant="warning"
                size="sm"
                onClick={() => statusMutation.mutate({ status: 'DRAFT' })}
                loading={statusMutation.isPending}
              >
                <Lock className="h-3.5 w-3.5" /> Unpublish
              </Button>
            )}
            <Button variant="secondary" size="sm" onClick={() => setEditModal(true)}>
              <Pencil className="h-3.5 w-3.5" /> Edit
            </Button>
          </div>
        </div>
      </div>

      {/* Level Navigation */}
      <div className="flex items-center justify-between mb-6">
        <div className="flex items-center gap-2">
          {prevLevel && (
            <Link
              to={`/admin/courses/${courseId}/levels/${prevLevel.levelId}`}
              className="text-sm text-gray-500 hover:text-indigo-600 transition-colors"
            >
              ← Level {prevLevel.levelNumber}
            </Link>
          )}
        </div>
        <div className="flex items-center gap-2">
          {nextLevel && (
            <Link
              to={`/admin/courses/${courseId}/levels/${nextLevel.levelId}`}
              className="text-sm text-gray-500 hover:text-indigo-600 transition-colors"
            >
              Level {nextLevel.levelNumber} →
            </Link>
          )}
        </div>
      </div>

      {/* Three Configuration Sections */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        {/* Learning Section */}
        <Link
          to={`/admin/courses/${courseId}/levels/${levelId}/learning`}
          className="group bg-white rounded-2xl border border-gray-200 shadow-sm p-6 hover:shadow-md hover:border-indigo-200 transition-all"
        >
          <div className="flex items-start gap-3 mb-4">
            <div className="h-10 w-10 rounded-xl bg-indigo-50 flex items-center justify-center shrink-0 group-hover:bg-indigo-100 transition-colors">
              <BookOpen className="h-5 w-5 text-indigo-600" />
            </div>
            <div className="min-w-0">
              <h3 className="text-base font-semibold text-gray-900 group-hover:text-indigo-600 transition-colors">Learning</h3>
              <p className="text-xs text-gray-500 mt-0.5">Lessons and learning content</p>
            </div>
          </div>
          <div className="space-y-2">
            <div className="flex items-center justify-between text-sm">
              <span className="text-gray-500">Content</span>
              <span className="text-gray-700 font-medium">Configure modules & lessons</span>
            </div>
            <div className="flex items-center justify-between text-sm">
              <span className="text-gray-500">Status</span>
              <Badge variant="gray">Linked to Module</Badge>
            </div>
          </div>
          <div className="mt-4 flex items-center text-xs text-indigo-600 font-medium group-hover:translate-x-0.5 transition-transform">
            Configure Learning <ExternalLink className="h-3 w-3 ml-1" />
          </div>
        </Link>

        {/* Quiz Section */}
        <Link
          to={`/admin/courses/${courseId}/levels/${levelId}/quiz`}
          className="group bg-white rounded-2xl border border-gray-200 shadow-sm p-6 hover:shadow-md hover:border-indigo-200 transition-all"
        >
          <div className="flex items-start gap-3 mb-4">
            <div className="h-10 w-10 rounded-xl bg-violet-50 flex items-center justify-center shrink-0 group-hover:bg-violet-100 transition-colors">
              <HelpCircle className="h-5 w-5 text-violet-600" />
            </div>
            <div className="min-w-0">
              <h3 className="text-base font-semibold text-gray-900 group-hover:text-indigo-600 transition-colors">Quiz</h3>
              <p className="text-xs text-gray-500 mt-0.5">Level quiz configuration</p>
            </div>
          </div>
          <div className="space-y-2">
            <div className="flex items-center justify-between text-sm">
              <span className="text-gray-500">Pass Mark</span>
              <span className="text-gray-700 font-medium">{level.quizPassPercent}%</span>
            </div>
            <div className="flex items-center justify-between text-sm">
              <span className="text-gray-500">Linked Quiz</span>
              <Badge variant="gray">Via Module</Badge>
            </div>
          </div>
          <div className="mt-4 flex items-center text-xs text-indigo-600 font-medium group-hover:translate-x-0.5 transition-transform">
            Configure Quiz <ExternalLink className="h-3 w-3 ml-1" />
          </div>
        </Link>

        {/* Assessment Section */}
        <Link
          to={`/admin/courses/${courseId}/levels/${levelId}/assessment`}
          className="group bg-white rounded-2xl border border-gray-200 shadow-sm p-6 hover:shadow-md hover:border-indigo-200 transition-all"
        >
          <div className="flex items-start gap-3 mb-4">
            <div className="h-10 w-10 rounded-xl bg-emerald-50 flex items-center justify-center shrink-0 group-hover:bg-emerald-100 transition-colors">
              <ClipboardCheck className="h-5 w-5 text-emerald-600" />
            </div>
            <div className="min-w-0">
              <h3 className="text-base font-semibold text-gray-900 group-hover:text-indigo-600 transition-colors">Assessment</h3>
              <p className="text-xs text-gray-500 mt-0.5">Assessment configuration</p>
            </div>
          </div>
          <div className="space-y-2">
            <div className="flex items-center justify-between text-sm">
              <span className="text-gray-500">Pass Marks</span>
              <span className="text-gray-700 font-medium">{level.passMarks}%</span>
            </div>
            <div className="flex items-center justify-between text-sm">
              <span className="text-gray-500">Attempts</span>
              <span className="text-gray-700 font-medium">{level.attemptLimit ?? 'Unlimited'}</span>
            </div>
          </div>
          <div className="mt-4 flex items-center text-xs text-indigo-600 font-medium group-hover:translate-x-0.5 transition-transform">
            Configure Assessment <ExternalLink className="h-3 w-3 ml-1" />
          </div>
        </Link>
      </div>

      {/* Edit Level Modal */}
      {editModal && (
        <EditLevelModal
          level={level}
          onSave={(data) => updateLevelMutation.mutate(data)}
          onClose={() => setEditModal(false)}
          loading={updateLevelMutation.isPending}
        />
      )}
    </div>
  );
}

// ─── Edit Level Modal ──────────────────────────────────────

function EditLevelModal({ level, onSave, onClose, loading }) {
  const [form, setForm] = useState({
    title: level?.title || '',
    description: level?.description || '',
    levelNumber: level?.levelNumber || 1,
    passMarks: level?.passMarks ?? 60,
    quizPassPercent: level?.quizPassPercent ?? 60,
    attemptLimit: level?.attemptLimit || '',
    requiresApproval: level?.requiresApproval || false,
  });

  const handleSubmit = (e) => {
    e.preventDefault();
    if (!form.title.trim()) {
      toast.error('Level title is required');
      return;
    }
    onSave({
      ...form,
      levelNumber: Number(form.levelNumber),
      passMarks: Number(form.passMarks),
      quizPassPercent: Number(form.quizPassPercent),
      attemptLimit: form.attemptLimit ? Number(form.attemptLimit) : null,
    });
  };

  return (
    <Modal
      isOpen
      onClose={onClose}
      title="Edit Level"
      subtitle={`Editing Level ${level.levelNumber} — ${level.title}`}
      icon={Pencil}
      size="lg"
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1.5">
            Level Title <span className="text-red-500">*</span>
          </label>
          <input
            required
            value={form.title}
            onChange={(e) => setForm({ ...form, title: e.target.value })}
            className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
          />
        </div>
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1.5">Description</label>
          <textarea
            value={form.description}
            onChange={(e) => setForm({ ...form, description: e.target.value })}
            className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all resize-none"
            rows={2}
          />
        </div>
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Pass Marks (%)</label>
            <input
              type="number"
              min={0}
              max={100}
              value={form.passMarks}
              onChange={(e) => setForm({ ...form, passMarks: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Quiz Pass (%)</label>
            <input
              type="number"
              min={0}
              max={100}
              value={form.quizPassPercent}
              onChange={(e) => setForm({ ...form, quizPassPercent: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Max Attempts</label>
            <input
              type="number"
              min={1}
              value={form.attemptLimit}
              onChange={(e) => setForm({ ...form, attemptLimit: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
              placeholder="Unlimited"
            />
          </div>
        </div>
        <label className="flex items-center gap-2 cursor-pointer">
          <input
            type="checkbox"
            checked={form.requiresApproval}
            onChange={(e) => setForm({ ...form, requiresApproval: e.target.checked })}
            className="h-4 w-4 text-indigo-600 rounded border-gray-300 focus:ring-indigo-500"
          />
          <span className="text-sm text-gray-700">Require instructor approval for reattempts</span>
        </label>
        <div className="flex justify-end gap-3 pt-2">
          <Button type="button" variant="ghost" onClick={onClose}>Cancel</Button>
          <Button type="submit" loading={loading}>Save Changes</Button>
        </div>
      </form>
    </Modal>
  );
}
