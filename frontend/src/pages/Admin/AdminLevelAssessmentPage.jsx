import { useState, useEffect } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { toast } from 'react-hot-toast';
import {
  ClipboardCheck, ChevronRight, Plus, Trash2, Pencil,
} from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Button from '../../components/ui/Button';
import Modal from '../../components/ui/Modal';
import Badge from '../../components/ui/Badge';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import { getAdminCourse, getCourseLevels } from '../../features/admin/adminService';
import {
  createAssessment,
  deleteAssessment,
  getAssessment,
  updateAssessmentSettings,
  getEnabledAssessmentCategories,
  getEnabledAssessmentTypesByCategory,
} from '../../features/assessment/assessmentService';
import { formatISTDateTime } from '../../lib/utils';
import api from '../../lib/axios';

const ASSESSMENT_STATUS_CONFIG = {
  DRAFT: { variant: 'gray', label: 'Draft' },
  VALIDATED: { variant: 'gray', label: 'Validated' },
  PUBLISHED: { variant: 'green', label: 'Published' },
  SCHEDULED: { variant: 'blue', label: 'Scheduled' },
  OPEN: { variant: 'blue', label: 'Open' },
  IN_PROGRESS: { variant: 'yellow', label: 'In Progress' },
  CLOSED: { variant: 'orange', label: 'Closed' },
  COMPLETED: { variant: 'green', label: 'Completed' },
  CANCELLED: { variant: 'red', label: 'Cancelled' },
};

export default function AdminLevelAssessmentPage() {
  const { courseId, levelId } = useParams();
  const queryClient = useQueryClient();
  const [createOpen, setCreateOpen] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState(null);

  const { data: course, isLoading: loadingCourse } = useQuery({
    queryKey: ['admin-course', courseId],
    queryFn: () => getAdminCourse(courseId),
  });

  const { data: levels = [], isLoading: loadingLevels } = useQuery({
    queryKey: ['admin-course-levels', courseId],
    queryFn: () => getCourseLevels(courseId),
  });

  const assessmentQuery = useQuery({
    queryKey: ['admin-level-assessment', levelId],
    queryFn: async () => {
      try {
        const res = await api.get(`/assessments/by-level/${levelId}`);
        return res.data;
      } catch {
        try {
          const allRes = await api.get('/assessments');
          const assessments = allRes.data || [];
          return assessments.find((a) => a.level?.levelId === Number(levelId)) || null;
        } catch {
          return null;
        }
      }
    },
  });

  const { data: assessment, isLoading: loadingAssessment } = assessmentQuery;

  const deleteMutation = useMutation({
    mutationFn: (id) => deleteAssessment(id),
    onSuccess: () => {
      toast.success('Assessment deleted');
      setDeleteTarget(null);
      queryClient.invalidateQueries({ queryKey: ['admin-level-assessment', levelId] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete assessment'),
  });

  const [editOpen, setEditOpen] = useState(false);

  const updateMutation = useMutation({
    mutationFn: ({ id, data }) => updateAssessmentSettings(id, data),
    onSuccess: () => {
      toast.success('Assessment updated');
      setEditOpen(false);
      queryClient.invalidateQueries({ queryKey: ['admin-level-assessment', levelId] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update assessment'),
  });

  const level = levels.find((l) => String(l.levelId) === String(levelId));

  if (loadingCourse || loadingLevels || loadingAssessment) return <LoadingSpinner message="Loading assessment..." className="h-64" />;
  if (!course || !level) return <div className="p-8 text-center text-red-500">Level not found.</div>;

  const statusConfig = assessment
    ? ASSESSMENT_STATUS_CONFIG[assessment.status] || ASSESSMENT_STATUS_CONFIG.DRAFT
    : null;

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
        <Link to={`/admin/courses/${courseId}/levels/${levelId}`} className="hover:text-indigo-600 transition-colors">
          Level {level.levelNumber}
        </Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <span className="text-gray-900 font-medium">Assessment</span>
      </div>

      <PageHeader
        variant="hero"
        eyebrow="Level Assessment"
        title={`Level ${level.levelNumber} — Assessment`}
        subtitle={`Assessment for "${level.title}" in "${course.title}"`}
        backTo={`/admin/courses/${courseId}/levels/${levelId}`}
        backLabel="Back to Level"
        icon={ClipboardCheck}
        actions={
          <Button
            size="sm"
            onClick={() => setCreateOpen(true)}
            className="bg-white text-indigo-700 hover:bg-indigo-50 ring-white/25 border-0 shadow-sm"
          >
            <Plus className="h-3.5 w-3.5" />
            {assessment ? 'Create New Assessment' : 'Create Assessment'}
          </Button>
        }
      />

      {/* Assessment Settings Summary */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6 mb-6">
        <h2 className="text-base font-semibold text-gray-900 mb-4">Assessment Settings</h2>
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
          <div className="text-center p-3 rounded-xl bg-gray-50">
            <p className="text-lg font-bold text-gray-900">{level.passMarks}%</p>
            <p className="text-xs text-gray-500 mt-0.5">Pass Marks</p>
          </div>
          <div className="text-center p-3 rounded-xl bg-gray-50">
            <p className="text-lg font-bold text-gray-900">{level.attemptLimit ?? '∞'}</p>
            <p className="text-xs text-gray-500 mt-0.5">Max Attempts</p>
          </div>
          <div className="text-center p-3 rounded-xl bg-gray-50">
            <p className="text-lg font-bold text-gray-900">
              {level.requiresApproval ? 'Yes' : 'No'}
            </p>
            <p className="text-xs text-gray-500 mt-0.5">Requires Approval</p>
          </div>
          <div className="text-center p-3 rounded-xl bg-gray-50">
            <p className="text-lg font-bold text-gray-900">
              {assessment ? (assessment.durationMinutes || '—') + ' min' : '—'}
            </p>
            <p className="text-xs text-gray-500 mt-0.5">Duration</p>
          </div>
        </div>
      </div>

      {/* Assessment Details */}
      {assessment ? (
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-100 flex items-center justify-between gap-3">
            <div className="min-w-0">
              <h2 className="text-base font-semibold text-gray-900">{assessment.title}</h2>
              {assessment.description && (
                <p className="text-xs text-gray-500 mt-0.5">{assessment.description}</p>
              )}
            </div>
            <div className="flex items-center gap-2 shrink-0">
              <Badge variant={statusConfig?.variant || 'gray'}>{statusConfig?.label || assessment.status}</Badge>
              <button
                type="button"
                onClick={() => setEditOpen(true)}
                className="p-2 rounded-lg text-gray-400 hover:text-indigo-600 hover:bg-indigo-50 transition-colors"
                title="Edit assessment"
              >
                <Pencil className="h-4 w-4" />
              </button>
              <button
                type="button"
                onClick={() => setDeleteTarget(assessment)}
                className="p-2 rounded-lg text-gray-400 hover:text-red-600 hover:bg-red-50 transition-colors"
                title="Delete assessment"
              >
                <Trash2 className="h-4 w-4" />
              </button>
            </div>
          </div>
          <div className="p-6">
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
              <div>
                <p className="text-xs text-gray-500">Course</p>
                <p className="text-sm font-medium text-gray-900 mt-0.5">
                  {assessment.course?.title || course.title}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500">Level</p>
                <p className="text-sm font-medium text-gray-900 mt-0.5">
                  Level {assessment.level?.levelNumber ?? level.levelNumber}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500">Category</p>
                <p className="text-sm font-medium text-gray-900 mt-0.5">
                  {assessment.category?.name || '—'}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500">Type</p>
                <p className="text-sm font-medium text-gray-900 mt-0.5">
                  {assessment.type?.name || '—'}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500">Instructor</p>
                <p className="text-sm font-medium text-gray-900 mt-0.5">
                  {assessment.instructor?.fullName || 'Unassigned'}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500">Total Slots</p>
                <p className="text-sm font-medium text-gray-900 mt-0.5">
                  {assessment.totalSlots ?? '—'}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500">Booked Slots</p>
                <p className="text-sm font-medium text-gray-900 mt-0.5">
                  {assessment.bookedSlots ?? 0}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500">Questions</p>
                <p className="text-sm font-medium text-gray-900 mt-0.5">
                  {assessment.questions?.length || 0}
                </p>
              </div>
              <div>
                <p className="text-xs text-gray-500">Scheduled At</p>
                <p className="text-sm font-medium text-gray-900 mt-0.5">
                  {formatISTDateTime(assessment.scheduledAt)}
                </p>
              </div>
              {assessment.negativeMarking > 0 && (
                <div>
                  <p className="text-xs text-gray-500">Negative Marking</p>
                  <p className="text-sm font-medium text-amber-600 mt-0.5">
                    {assessment.negativeMarking}%
                  </p>
                </div>
              )}
              {assessment.questionCount && (
                <div>
                  <p className="text-xs text-gray-500">Questions per Attempt</p>
                  <p className="text-sm font-medium text-gray-900 mt-0.5">
                    {assessment.questionCount}
                  </p>
                </div>
              )}
            </div>
          </div>
        </div>
      ) : (
        <div className="bg-white rounded-2xl border border-gray-200 p-12 text-center">
          <ClipboardCheck className="h-12 w-12 mx-auto text-gray-300 mb-3" />
          <h3 className="text-base font-semibold text-gray-700">No assessment linked to this level</h3>
          <p className="text-sm text-gray-500 mt-1 max-w-sm mx-auto">
            Create an assessment for Level {level.levelNumber}. It will be associated with this
            course and level only, and will not affect assessments of other courses or levels.
          </p>
          <Button className="mt-6" onClick={() => setCreateOpen(true)}>
            <Plus className="h-4 w-4" /> Create Assessment
          </Button>
        </div>
      )}

      {/* Info Banner */}
      <div className="mt-6 bg-emerald-50 border border-emerald-100 rounded-xl p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <p className="text-sm text-emerald-800">
          <strong>Isolated by design:</strong> This assessment is bound to this course and level.
          Creating or editing it never changes assessments of other courses or levels.
        </p>
        <div className="flex items-center gap-2 shrink-0">
          <Button size="sm" variant="secondary" onClick={() => setCreateOpen(true)}>
            <Plus className="h-3.5 w-3.5" /> New Assessment
          </Button>
        </div>
      </div>

      {createOpen && (
        <CreateAssessmentModal
          courseId={Number(courseId)}
          levelId={Number(levelId)}
          level={level}
          onClose={() => setCreateOpen(false)}
          onCreated={() => {
            setCreateOpen(false);
            queryClient.invalidateQueries({ queryKey: ['admin-level-assessment', levelId] });
          }}
        />
      )}

      {deleteTarget && (
        <ConfirmDialog
          isOpen
          title="Delete assessment?"
          message={`This permanently deletes "${deleteTarget.title}" for Level ${level.levelNumber}. This action cannot be undone.`}
          confirmLabel="Delete"
          onConfirm={() => deleteMutation.mutate(deleteTarget.assessmentId)}
          onCancel={() => setDeleteTarget(null)}
        />
      )}

      {editOpen && assessment && (
        <EditAssessmentModal
          assessment={assessment}
          level={level}
          onClose={() => setEditOpen(false)}
          onSave={(data) => updateMutation.mutate({ id: assessment.assessmentId, data })}
          loading={updateMutation.isPending}
        />
      )}
    </div>
  );
}

// ─── Create Assessment Modal ──────────────────────────────

function CreateAssessmentModal({ courseId, levelId, level, onClose, onCreated }) {
  const [form, setForm] = useState({
    title: '',
    description: '',
    scheduledAt: '',
    durationMinutes: 60,
    totalSlots: 30,
    slotStartHour: 9,
    slotEndHour: 18,
    categoryId: '',
    typeId: '',
    passMarks: level?.passMarks ?? 60,
  });
  const [categories, setCategories] = useState([]);
  const [types, setTypes] = useState([]);

  useEffect(() => {
    getEnabledAssessmentCategories().then((data) => setCategories(data || [])).catch(() => setCategories([]));
  }, []);

  useEffect(() => {
    if (!form.categoryId) {
      setTypes([]);
      setForm((f) => ({ ...f, typeId: '' }));
      return;
    }
    getEnabledAssessmentTypesByCategory(form.categoryId)
      .then((data) => setTypes(data || []))
      .catch(() => setTypes([]));
  }, [form.categoryId]);

  const createMutation = useMutation({
    mutationFn: (data) => createAssessment(data),
    onSuccess: () => {
      toast.success('Assessment created for this level');
      onCreated();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to create assessment'),
  });

  const handleSubmit = (e) => {
    e.preventDefault();
    if (!form.title.trim()) {
      toast.error('Assessment title is required');
      return;
    }
    if (!form.scheduledAt) {
      toast.error('Scheduled date is required');
      return;
    }
    if (!form.durationMinutes || form.durationMinutes <= 0) {
      toast.error('Duration must be a positive number');
      return;
    }
    if (!form.totalSlots || form.totalSlots <= 0) {
      toast.error('Total slots must be a positive number');
      return;
    }
    const scheduled = new Date(form.scheduledAt);
    createMutation.mutate({
      title: form.title.trim(),
      description: form.description.trim() || null,
      courseId,
      levelId,
      categoryId: form.categoryId ? Number(form.categoryId) : null,
      typeId: form.typeId ? Number(form.typeId) : null,
      scheduledAt: scheduled.toISOString(),
      durationMinutes: Number(form.durationMinutes),
      totalSlots: Number(form.totalSlots),
      slotStartHour: Number(form.slotStartHour),
      slotEndHour: Number(form.slotEndHour),
      passMarks: form.passMarks != null ? Number(form.passMarks) : null,
      negativeMarking: 0,
    });
  };

  return (
    <Modal
      isOpen
      onClose={onClose}
      title="Create Assessment"
      subtitle={`Create an assessment for Level ${level.levelNumber} — ${level.title} in this course. It will be isolated to this course and level.`}
      icon={ClipboardCheck}
      size="lg"
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1.5">
            Assessment Title <span className="text-red-500">*</span>
          </label>
          <input
            required
            value={form.title}
            onChange={(e) => setForm({ ...form, title: e.target.value })}
            placeholder="e.g. Level 1 Final Assessment"
            className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
          />
        </div>
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1.5">Description</label>
          <textarea
            value={form.description}
            onChange={(e) => setForm({ ...form, description: e.target.value })}
            rows={2}
            className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all resize-none"
          />
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">
              Scheduled Date & Time <span className="text-red-500">*</span>
            </label>
            <input
              type="datetime-local"
              required
              value={form.scheduledAt}
              onChange={(e) => setForm({ ...form, scheduledAt: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">
              Duration (minutes) <span className="text-red-500">*</span>
            </label>
            <input
              type="number"
              min={1}
              required
              value={form.durationMinutes}
              onChange={(e) => setForm({ ...form, durationMinutes: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">
              Total Slots <span className="text-red-500">*</span>
            </label>
            <input
              type="number"
              min={1}
              required
              value={form.totalSlots}
              onChange={(e) => setForm({ ...form, totalSlots: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            />
          </div>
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
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Category</label>
            <select
              value={form.categoryId}
              onChange={(e) => setForm({ ...form, categoryId: e.target.value, typeId: '' })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            >
              <option value="">No category</option>
              {categories.map((c) => (
                <option key={c.categoryId} value={c.categoryId}>{c.name}</option>
              ))}
            </select>
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Type</label>
            <select
              value={form.typeId}
              onChange={(e) => setForm({ ...form, typeId: e.target.value })}
              disabled={!form.categoryId}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all disabled:opacity-50"
            >
              <option value="">No type</option>
              {types.map((t) => (
                <option key={t.typeId} value={t.typeId}>{t.name}</option>
              ))}
            </select>
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Slot Start Hour</label>
            <input
              type="number"
              min={0}
              max={23}
              value={form.slotStartHour}
              onChange={(e) => setForm({ ...form, slotStartHour: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Slot End Hour</label>
            <input
              type="number"
              min={0}
              max={23}
              value={form.slotEndHour}
              onChange={(e) => setForm({ ...form, slotEndHour: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            />
          </div>
        </div>

        <div className="flex justify-end gap-3 pt-2">
          <Button type="button" variant="ghost" onClick={onClose}>Cancel</Button>
          <Button type="submit" loading={createMutation.isPending}>
            <Plus className="h-4 w-4" /> Create Assessment
          </Button>
        </div>
      </form>
    </Modal>
  );
}

// ─── Edit Assessment Modal ───────────────────────────────

function EditAssessmentModal({ assessment, level, onClose, onSave, loading }) {
  const [form, setForm] = useState({
    title: assessment?.title || '',
    description: assessment?.description || '',
    scheduledAt: assessment?.scheduledAt ? assessment.scheduledAt.slice(0, 16) : '',
    durationMinutes: assessment?.durationMinutes || 60,
    totalSlots: assessment?.totalSlots || 30,
    slotStartHour: assessment?.slotStartHour ?? 9,
    slotEndHour: assessment?.slotEndHour ?? 18,
    passMarks: assessment?.passMarks ?? level?.passMarks ?? 60,
    negativeMarking: assessment?.negativeMarking ?? 0,
    questionCount: assessment?.questionCount || '',
  });

  const handleSubmit = (e) => {
    e.preventDefault();
    if (!form.title.trim()) {
      toast.error('Assessment title is required');
      return;
    }
    const scheduled = form.scheduledAt ? new Date(form.scheduledAt) : null;
    onSave({
      title: form.title.trim(),
      description: form.description.trim() || null,
      scheduledAt: scheduled ? scheduled.toISOString() : assessment.scheduledAt,
      durationMinutes: Number(form.durationMinutes),
      totalSlots: Number(form.totalSlots),
      slotStartHour: Number(form.slotStartHour),
      slotEndHour: Number(form.slotEndHour),
      passMarks: form.passMarks != null ? Number(form.passMarks) : null,
      negativeMarking: Number(form.negativeMarking) || 0,
      questionCount: form.questionCount ? Number(form.questionCount) : null,
    });
  };

  return (
    <Modal
      isOpen
      onClose={onClose}
      title="Edit Assessment"
      subtitle={`Editing assessment for Level ${level.levelNumber} — ${level.title}`}
      icon={Pencil}
      size="lg"
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1.5">
            Assessment Title <span className="text-red-500">*</span>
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
            rows={2}
            className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all resize-none"
          />
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Scheduled Date & Time</label>
            <input
              type="datetime-local"
              value={form.scheduledAt}
              onChange={(e) => setForm({ ...form, scheduledAt: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Duration (minutes)</label>
            <input
              type="number"
              min={1}
              value={form.durationMinutes}
              onChange={(e) => setForm({ ...form, durationMinutes: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Total Slots</label>
            <input
              type="number"
              min={1}
              value={form.totalSlots}
              onChange={(e) => setForm({ ...form, totalSlots: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            />
          </div>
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
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Slot Start Hour</label>
            <input
              type="number"
              min={0}
              max={23}
              value={form.slotStartHour}
              onChange={(e) => setForm({ ...form, slotStartHour: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Slot End Hour</label>
            <input
              type="number"
              min={0}
              max={23}
              value={form.slotEndHour}
              onChange={(e) => setForm({ ...form, slotEndHour: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Negative Marking (%)</label>
            <input
              type="number"
              min={0}
              max={100}
              value={form.negativeMarking}
              onChange={(e) => setForm({ ...form, negativeMarking: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            />
          </div>
        </div>

        <div className="flex justify-end gap-3 pt-2">
          <Button type="button" variant="ghost" onClick={onClose}>Cancel</Button>
          <Button type="submit" loading={loading}>
            <Pencil className="h-4 w-4" /> Save Changes
          </Button>
        </div>
      </form>
    </Modal>
  );
}
