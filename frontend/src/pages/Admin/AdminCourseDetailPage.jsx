import { useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { toast } from 'react-hot-toast';
import {
  BookOpen, Layers, Plus, Pencil, Trash2, ChevronRight,
  AlertCircle, Settings, ListChecks, Upload, X, GraduationCap,
} from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import Button from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import Modal from '../../components/ui/Modal';
import ConceptsListEditor from '../../components/common/ConceptsListEditor';
import { getCourseThumbnail } from '../../lib/courseImages';
import {
  getAdminCourse,
  getCourseLevels,
  createLevel,
  updateLevel,
  updateLevelStatus,
  deleteLevel,
} from '../../features/admin/adminService';

const LEVEL_STATUS_CONFIG = {
  DRAFT: { variant: 'gray', label: 'Draft' },
  PUBLISHED: { variant: 'green', label: 'Published' },
  ARCHIVED: { variant: 'red', label: 'Archived' },
};

export default function AdminCourseDetailPage() {
  const { courseId } = useParams();
  const queryClient = useQueryClient();

  const [levelModal, setLevelModal] = useState(null); // null | { mode: 'create'|'edit', level? }
  const [confirmDialog, setConfirmDialog] = useState(null);

  const { data: course, isLoading: loadingCourse } = useQuery({
    queryKey: ['admin-course', courseId],
    queryFn: () => getAdminCourse(courseId),
  });

  const { data: levels = [], isLoading: loadingLevels } = useQuery({
    queryKey: ['admin-course-levels', courseId],
    queryFn: () => getCourseLevels(courseId),
  });

  const invalidateLevels = () => {
    queryClient.invalidateQueries({ queryKey: ['admin-course-levels', courseId] });
    queryClient.invalidateQueries({ queryKey: ['admin-course-level-counts'] });
  };

  const createLevelMutation = useMutation({
    mutationFn: (data) => createLevel(courseId, data),
    onSuccess: () => {
      toast.success('Level created');
      setLevelModal(null);
      invalidateLevels();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to create level'),
  });

  const updateLevelMutation = useMutation({
    mutationFn: ({ levelId, data }) => updateLevel(levelId, data),
    onSuccess: () => {
      toast.success('Level updated');
      setLevelModal(null);
      invalidateLevels();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update level'),
  });

  const deleteLevelMutation = useMutation({
    mutationFn: (levelId) => deleteLevel(levelId),
    onSuccess: () => {
      toast.success('Level deleted');
      invalidateLevels();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete level'),
  });

  const statusMutation = useMutation({
    mutationFn: ({ levelId, status }) => updateLevelStatus(levelId, status),
    onSuccess: () => {
      toast.success('Level status updated');
      invalidateLevels();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update status'),
  });

  if (loadingCourse || loadingLevels) return <LoadingSpinner message="Loading course..." className="h-64" />;
  if (!course) return <div className="p-8 text-center text-red-500">Course not found.</div>;

  const sortedLevels = [...levels].sort((a, b) => (a.levelNumber || 0) - (b.levelNumber || 0));

  return (
    <div>
      {/* Breadcrumbs */}
      <div className="flex items-center gap-2 text-sm text-gray-500 mb-4">
        <Link to="/admin/courses" className="hover:text-indigo-600 transition-colors">Courses</Link>
        <ChevronRight className="h-3.5 w-3.5" />
        <span className="text-gray-900 font-medium">{course.title}</span>
      </div>

      {/* Course Header */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden mb-6">
        <div className="flex flex-col-reverse md:flex-row">
          {/* Course Info — Left Side */}
          <div className="flex-1 p-6">
            <div className="flex items-start justify-between gap-4">
              <div className="flex-1 min-w-0">
                <h1 className="text-2xl font-bold text-gray-900">{course.title}</h1>
                {course.description && (
                  <p className="text-sm text-gray-500 mt-1.5 line-clamp-2">{course.description}</p>
                )}
                <div className="flex items-center gap-3 mt-3">
                  {course.category && <Badge variant="blue">{course.category}</Badge>}
                  {course.instructor?.fullName ? (
                    <Badge variant="indigo">{course.instructor.fullName}</Badge>
                  ) : (
                    <Badge variant="gray">No Instructor</Badge>
                  )}
                  <span className="text-xs text-gray-400">
                    {sortedLevels.length} level{sortedLevels.length !== 1 ? 's' : ''}
                  </span>
                </div>
              </div>
              <Link
                to={`/admin/enrollments?courseId=${courseId}`}
                className="shrink-0"
              >
                <Button variant="secondary" size="sm">
                  <Settings className="h-3.5 w-3.5" /> Manage Enrollments
                </Button>
              </Link>
            </div>
          </div>

          {/* Course Image — Right Side */}
          <div className="md:w-[290px] h-44 md:h-auto bg-gradient-to-br from-indigo-50 via-violet-50 to-indigo-100 shrink-0 overflow-hidden">
            {getCourseThumbnail(course) ? (
              <img
                src={getCourseThumbnail(course)}
                alt={course.title}
                onError={(e) => {
                  e.currentTarget.onerror = null;
                  e.currentTarget.src = '/courses/backend-architecture.svg';
                }}
                className="w-full h-full object-cover"
              />
            ) : (
              <div className="flex items-center justify-center h-full min-h-[174px]">
                <BookOpen className="h-16 w-16 text-indigo-200" />
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Course Structure */}
      <div className="flex items-center justify-between mb-4">
        <div>
          <h2 className="text-lg font-semibold text-gray-900">Course Structure</h2>
          <p className="text-sm text-gray-500 mt-0.5">Configure the level-wise academic structure</p>
        </div>
        <Button onClick={() => setLevelModal({ mode: 'create' })}>
          <Plus className="h-4 w-4" /> Add Level
        </Button>
      </div>

      {sortedLevels.length === 0 ? (
        <div className="bg-white rounded-2xl border border-gray-200 p-12 text-center">
          <Layers className="h-12 w-12 mx-auto text-gray-300 mb-3" />
          <h3 className="text-base font-semibold text-gray-700">No levels configured</h3>
          <p className="text-sm text-gray-500 mt-1 max-w-sm mx-auto">
            Add the first level to begin building the course structure.
          </p>
          <Button size="sm" className="mt-4" onClick={() => setLevelModal({ mode: 'create' })}>
            <Plus className="h-3.5 w-3.5" /> Add First Level
          </Button>
        </div>
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-3 gap-4">
          {sortedLevels.map((level, index) => {
            const statusConfig = LEVEL_STATUS_CONFIG[level.status] || LEVEL_STATUS_CONFIG.DRAFT;
            return (
              <div
                key={level.levelId}
                className="bg-white rounded-2xl border border-gray-200 shadow-sm hover:shadow-md transition-all overflow-hidden group flex flex-col"
              >
                <div className="p-5 pb-3 flex-1">
                  <div className="flex items-start justify-between gap-2 mb-3">
                    <div className="h-11 w-11 rounded-xl bg-indigo-50 flex items-center justify-center shrink-0">
                      <span className="text-sm font-bold text-indigo-600">
                        {String(level.levelNumber || index + 1).padStart(2, '0')}
                      </span>
                    </div>
                    <Badge variant={statusConfig.variant}>{statusConfig.label}</Badge>
                  </div>
                  <h3 className="text-sm font-semibold text-gray-900 line-clamp-1">{level.title}</h3>
                  {level.description && (
                    <p className="text-xs text-gray-500 mt-1 line-clamp-3">{level.description}</p>
                  )}
                  <div className="mt-3 grid grid-cols-2 gap-x-3 gap-y-1.5 text-xs text-gray-500">
                    <span>Pass: {level.passMarks}%</span>
                    {level.quizPassPercent != null && <span>Quiz Pass: {level.quizPassPercent}%</span>}
                    {level.attemptLimit != null && <span>Attempts: {level.attemptLimit}</span>}
                    {level.requiresApproval && (
                      <span className="flex items-center gap-1 text-amber-600">
                        <AlertCircle className="h-3 w-3" /> Approval Required
                      </span>
                    )}
                  </div>
                  {(() => {
                    let conceptList = [];
                    try {
                      if (level.concepts) {
                        const parsed = JSON.parse(level.concepts);
                        conceptList = Array.isArray(parsed) ? parsed.filter(Boolean) : [];
                      }
                    } catch { conceptList = []; }
                    if (!conceptList.length) return null;
                    return (
                      <div className="flex flex-wrap items-center gap-1.5 mt-3">
                        <span className="inline-flex items-center gap-1 text-[11px] font-medium text-indigo-500">
                          <ListChecks className="h-3.5 w-3.5" /> Concepts:
                        </span>
                        {conceptList.slice(0, 4).map((concept, i) => (
                          <span
                            key={i}
                            className="inline-flex items-center rounded-md bg-indigo-50 text-indigo-700 px-2 py-0.5 text-[11px] font-medium"
                          >
                            {concept}
                          </span>
                        ))}
                        {conceptList.length > 4 && (
                          <span className="text-[11px] text-gray-400">+{conceptList.length - 4}</span>
                        )}
                      </div>
                    );
                  })()}
                </div>

                {/* Actions */}
                <div className="mt-auto border-t border-gray-100 px-3 py-2.5 flex items-center justify-between gap-2 bg-gray-50/40">
                  <div className="shrink-0">
                    {level.status === 'DRAFT' && (
                      <Button
                        variant="success"
                        size="xs"
                        onClick={() => statusMutation.mutate({ levelId: level.levelId, status: 'PUBLISHED' })}
                        loading={statusMutation.isPending}
                      >
                        Publish
                      </Button>
                    )}
                    {level.status === 'PUBLISHED' && (
                      <Button
                        variant="warning"
                        size="xs"
                        onClick={() => statusMutation.mutate({ levelId: level.levelId, status: 'DRAFT' })}
                        loading={statusMutation.isPending}
                      >
                        Unpublish
                      </Button>
                    )}
                  </div>
                  <div className="flex items-center gap-1">
                    <Link
                      to={`/admin/courses/${courseId}/levels/${level.levelId}`}
                      className="p-2 rounded-lg text-gray-400 hover:text-indigo-600 hover:bg-indigo-50 transition-colors"
                      title="Configure Level"
                    >
                      <Settings className="h-4 w-4" />
                    </Link>
                    <button
                      onClick={() => setLevelModal({ mode: 'edit', level })}
                      className="p-2 rounded-lg text-gray-400 hover:text-indigo-600 hover:bg-indigo-50 transition-colors"
                      title="Edit Level"
                    >
                      <Pencil className="h-4 w-4" />
                    </button>
                    <button
                      onClick={() => setConfirmDialog({
                        action: 'deleteLevel',
                        title: `Delete Level ${level.levelNumber}?`,
                        message: `This will remove "${level.title}" from the course structure. This action cannot be undone.`,
                        levelId: level.levelId,
                      })}
                      className="p-2 rounded-lg text-gray-400 hover:text-red-600 hover:bg-red-50 transition-colors"
                      title="Delete Level"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* Create/Edit Level Modal */}
      {levelModal && (
        <LevelFormModal
          mode={levelModal.mode}
          level={levelModal.level}
          maxOrder={sortedLevels.length}
          onSave={(data) => {
            if (levelModal.mode === 'create') {
              createLevelMutation.mutate(data);
            } else {
              updateLevelMutation.mutate({ levelId: levelModal.level.levelId, data });
            }
          }}
          onClose={() => setLevelModal(null)}
          loading={createLevelMutation.isPending || updateLevelMutation.isPending}
        />
      )}

      {/* Delete Confirmation */}
      <ConfirmDialog
        isOpen={!!confirmDialog}
        onClose={() => setConfirmDialog(null)}
        onConfirm={async () => {
          const cd = confirmDialog;
          setConfirmDialog(null);
          if (cd.action === 'deleteLevel') await deleteLevelMutation.mutateAsync(cd.levelId);
        }}
        title={confirmDialog?.title}
        message={confirmDialog?.message}
        confirmLabel="Delete Level"
        variant="danger"
      />
    </div>
  );
}

// ─── Level Form Modal ──────────────────────────────────────

function LevelFormModal({ mode, level, maxOrder, onSave, onClose, loading }) {
  const [form, setForm] = useState({
    title: level?.title || '',
    description: level?.description || '',
    levelNumber: level?.levelNumber || maxOrder + 1,
    status: level?.status || 'DRAFT',
    passMarks: level?.passMarks ?? 60,
    quizPassPercent: level?.quizPassPercent ?? 60,
    attemptLimit: level?.attemptLimit || '',
    requiresApproval: level?.requiresApproval || false,
    concepts: level?.concepts || '[]',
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
      title={mode === 'create' ? 'Create Level' : 'Edit Level'}
      subtitle={mode === 'create' ? 'Add a new level to the course' : `Editing "${level?.title}"`}
      icon={Layers}
      size="lg"
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div className="sm:col-span-2">
            <label className="block text-sm font-medium text-gray-700 mb-1.5">
              Level Title <span className="text-red-500">*</span>
            </label>
            <input
              required
              value={form.title}
              onChange={(e) => setForm({ ...form, title: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
              placeholder="e.g. Beginner, Intermediate"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Level Number</label>
            <input
              type="number"
              min={1}
              value={form.levelNumber}
              onChange={(e) => setForm({ ...form, levelNumber: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Status</label>
            <select
              value={form.status}
              onChange={(e) => setForm({ ...form, status: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            >
              <option value="DRAFT">Draft</option>
              <option value="PUBLISHED">Published</option>
            </select>
          </div>
          <div className="sm:col-span-2">
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Description</label>
            <textarea
              value={form.description}
              onChange={(e) => setForm({ ...form, description: e.target.value })}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all resize-none"
              rows={2}
              placeholder="Brief level description"
            />
          </div>
        </div>

        {/* Configuration */}
        <div className="border-t border-gray-100 pt-4">
          <h4 className="text-sm font-semibold text-gray-900 mb-3">Level Configuration</h4>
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
          <label className="flex items-center gap-2 mt-3 cursor-pointer">
            <input
              type="checkbox"
              checked={form.requiresApproval}
              onChange={(e) => setForm({ ...form, requiresApproval: e.target.checked })}
              className="h-4 w-4 text-indigo-600 rounded border-gray-300 focus:ring-indigo-500"
            />
            <span className="text-sm text-gray-700">Require instructor approval for reattempts</span>
          </label>
        </div>

        <div className="border-t border-gray-100 pt-4">
          <ConceptsListEditor
            value={form.concepts}
            onChange={(concepts) => setForm({ ...form, concepts })}
          />
        </div>

        <div className="flex justify-end gap-3 pt-2">
          <Button type="button" variant="ghost" onClick={onClose}>Cancel</Button>
          <Button type="submit" loading={loading}>
            {mode === 'create' ? 'Create Level' : 'Save Changes'}
          </Button>
        </div>
      </form>
    </Modal>
  );
}
