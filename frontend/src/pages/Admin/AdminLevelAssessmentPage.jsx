import { useState, useEffect, useEffectEvent } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { toast } from 'react-hot-toast';
import {
  ClipboardCheck, ChevronRight, Plus, Trash2, Pencil, Settings2, BarChart3, FileText,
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
  updateAssessmentSettings,
  getEnabledAssessmentCategories,
  getEnabledAssessmentTypesByCategory,
} from '../../features/assessment/assessmentService';
import SectionManager from '../../features/assessment/SectionManager';
import { assessmentFormatSummary } from '../../features/assessment/sectionFormats';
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

  // Names every section's format; the old markup used sections[0] and hid the rest.
  const formatSummary = assessmentFormatSummary(assessment);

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

      {/* Assessment Sections */}
      {assessment && (
        <div className="mb-6">
          <SectionManager
            assessmentId={assessment.assessmentId}
            onUpdate={() => queryClient.invalidateQueries({ queryKey: ['admin-level-assessment', levelId] })}
          />
        </div>
      )}

      {/* Assessment Settings Summary */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden mb-6">
        <div className="px-6 py-4 border-b border-gray-100 flex items-center gap-2">
          <Settings2 className="h-5 w-5 text-indigo-500" />
          <h2 className="text-base font-semibold text-gray-900">Assessment Settings</h2>
        </div>
        <div className="p-6 grid grid-cols-2 sm:grid-cols-4 gap-4">
          <div className="rounded-xl border border-gray-100 bg-gray-50/60 p-4">
            <p className="text-2xl font-bold text-gray-900">{level.passMarks}%</p>
            <p className="text-xs text-gray-500 mt-1">Pass Marks</p>
          </div>
          <div className="rounded-xl border border-gray-100 bg-gray-50/60 p-4">
            <p className="text-2xl font-bold text-gray-900">{level.attemptLimit ?? '∞'}</p>
            <p className="text-xs text-gray-500 mt-1">Max Attempts</p>
          </div>
          <div className="rounded-xl border border-gray-100 bg-gray-50/60 p-4">
            <p className="text-2xl font-bold text-gray-900">
              {assessment ? (assessment.durationMinutes || '—') + ' min' : '—'}
            </p>
            <p className="text-xs text-gray-500 mt-1">Duration</p>
          </div>
        </div>
      </div>

      {/* Assessment Details */}
      {assessment ? (
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-100 flex items-center justify-between gap-3">
            <div className="min-w-0">
              <h2 className="text-base font-semibold text-gray-900 flex items-center gap-2">
                <ClipboardCheck className="h-5 w-5 text-indigo-500 shrink-0" />
                Assessment Details
              </h2>
              <p className="text-xs text-gray-500 mt-1">
                {assessment.title}{assessment.description ? ` — ${assessment.description}` : ''}
              </p>
            </div>
            <div className="flex items-center gap-2 shrink-0">
              <Badge variant={statusConfig?.variant || 'gray'}>{statusConfig?.label || assessment.status}</Badge>
              {/* Two distinct, explicit actions, pointed at the ADMIN-scoped results and
                  report routes (/admin/assessments/...). They previously shared one
                  unlabelled chart icon linking into /instructor/..., which the
                  INSTRUCTOR-only outer route gate rejects — so an admin clicking it was
                  redirected away instead of seeing the data. Both pages are the same
                  components; only the shell and URL differ. */}
              <Link
                to={`/admin/assessments/${assessment.encryptedId || assessment.assessmentId}/results`}
                className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-xs font-medium text-indigo-700 bg-indigo-50 hover:bg-indigo-100 transition-colors"
                title="View section-wise results and overall result for every graded student"
              >
                <BarChart3 className="h-3.5 w-3.5" />
                <span className="hidden sm:inline">View Section-wise Result</span>
                <span className="sm:hidden">Sections</span>
              </Link>
              <Link
                to={`/admin/assessments/${assessment.encryptedId || assessment.assessmentId}/results?view=reports`}
                className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-xs font-medium text-gray-700 bg-gray-100 hover:bg-gray-200 transition-colors"
                title="Open the student report, with answers grouped by section"
              >
                <FileText className="h-3.5 w-3.5" />
                <span className="hidden sm:inline">Student Report</span>
                <span className="sm:hidden">Reports</span>
              </Link>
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
            <dl className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-x-6 gap-y-5">
              <div className="min-w-0">
                <dt className="text-xs font-medium text-gray-500 uppercase tracking-wide">Course</dt>
                <dd className="text-sm font-medium text-gray-900 mt-1 truncate">
                  {assessment.course?.title || course.title}
                </dd>
              </div>
              <div className="min-w-0">
                <dt className="text-xs font-medium text-gray-500 uppercase tracking-wide">Level</dt>
                <dd className="text-sm font-medium text-gray-900 mt-1">
                  Level {assessment.level?.levelNumber ?? level.levelNumber}
                </dd>
              </div>
              <div className="min-w-0">
                <dt className="text-xs font-medium text-gray-500 uppercase tracking-wide">Category</dt>
                <dd className="text-sm font-medium text-gray-900 mt-1">
                  {assessment.category?.name || formatSummary?.label || '—'}
                </dd>
              </div>
              <div className="min-w-0">
                <dt className="text-xs font-medium text-gray-500 uppercase tracking-wide">Type</dt>
                <dd className="text-sm font-medium text-gray-900 mt-1">
                  {assessment.type?.name || formatSummary?.label || '—'}
                </dd>
              </div>
              <div className="min-w-0">
                <dt className="text-xs font-medium text-gray-500 uppercase tracking-wide">Instructor</dt>
                <dd className="text-sm font-medium text-gray-900 mt-1 truncate">
                  {assessment.instructor?.fullName || 'Unassigned'}
                </dd>
              </div>
              <div className="min-w-0">
                <dt className="text-xs font-medium text-gray-500 uppercase tracking-wide">Questions</dt>
                <dd className="text-sm font-medium text-gray-900 mt-1">
                  {assessment.questions?.length || 0}
                </dd>
              </div>
              <div className="min-w-0">
                <dt className="text-xs font-medium text-gray-500 uppercase tracking-wide">Scheduled At</dt>
                <dd className="text-sm font-medium text-gray-900 mt-1">
                  {formatISTDateTime(assessment.scheduledAt)}
                </dd>
              </div>
              {assessment.negativeMarking > 0 && (
                <div className="min-w-0">
                  <dt className="text-xs font-medium text-gray-500 uppercase tracking-wide">Negative Marking</dt>
                  <dd className="text-sm font-medium text-amber-600 mt-1">
                    {assessment.negativeMarking}%
                  </dd>
                </div>
              )}
              {assessment.questionCount && (
                <div className="min-w-0">
                  <dt className="text-xs font-medium text-gray-500 uppercase tracking-wide">Questions per Attempt</dt>
                  <dd className="text-sm font-medium text-gray-900 mt-1">
                    {assessment.questionCount}
                  </dd>
                </div>
              )}
            </dl>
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
          courseId={course?.encryptedId || courseId}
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
          onConfirm={() => deleteMutation.mutate(deleteTarget.encryptedId || deleteTarget.assessmentId)}
          onClose={() => setDeleteTarget(null)}
        />
      )}

      {editOpen && assessment && (
        <EditAssessmentModal
          assessment={assessment}
          level={level}
          onClose={() => setEditOpen(false)}
          onSave={(data) => updateMutation.mutate({ id: assessment.encryptedId || assessment.assessmentId, data })}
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
    categoryId: '',
    typeId: '',
    passMarks: level?.passMarks ?? 60,
  });
  const [categories, setCategories] = useState([]);
  const [types, setTypes] = useState([]);

  useEffect(() => {
    getEnabledAssessmentCategories().then((data) => setCategories(Array.isArray(data) ? data : [])).catch(() => setCategories([]));
  }, []);

  // When the category is cleared, reset the type list through an effect event so
  // the effect itself stays free of synchronous setState calls.
  const resetTypes = useEffectEvent(() => {
    setTypes([]);
    setForm((f) => ({ ...f, typeId: '' }));
  });
  useEffect(() => {
    if (!form.categoryId) {
      resetTypes();
      return;
    }
    getEnabledAssessmentTypesByCategory(form.categoryId)
      .then((data) => setTypes(Array.isArray(data) ? data : []))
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

    // Preserve IST: datetime-local value is already in IST, send as-is.
    const scheduledAtIst = form.scheduledAt.length === 16 ? `${form.scheduledAt}:00` : form.scheduledAt;
    createMutation.mutate({
      title: form.title.trim(),
      description: form.description.trim() || null,
      courseId,
      levelId,
      categoryId: form.categoryId ? Number(form.categoryId) : null,
      typeId: form.typeId ? Number(form.typeId) : null,
      scheduledAt: scheduledAtIst,
      durationMinutes: Number(form.durationMinutes),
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
    // Preserve IST: datetime-local value is already in IST, send as-is.
    const scheduledAtIst = form.scheduledAt ? (form.scheduledAt.length === 16 ? `${form.scheduledAt}:00` : form.scheduledAt) : null;
    onSave({
      title: form.title.trim(),
      description: form.description.trim() || null,
      scheduledAt: scheduledAtIst || assessment.scheduledAt,
      durationMinutes: Number(form.durationMinutes),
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
