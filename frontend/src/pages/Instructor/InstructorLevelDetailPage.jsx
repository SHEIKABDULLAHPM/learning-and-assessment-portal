import { useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { toast } from 'react-hot-toast';
import {
  BookOpen, HelpCircle, ClipboardCheck, ChevronRight,
  Pencil, CheckCircle2, Lock, AlertCircle, ExternalLink,
  Users, MessageSquare,
} from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Button from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import Modal from '../../components/ui/Modal';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import {
  getCourse,
  getCourseLevels,
  updateLevel,
  updateLevelStatus,
  getStudentProgress,
  getReattemptRequests,
  reviewReattemptRequest,
} from '../../features/instructor/instructorService';

const LEVEL_STATUS_CONFIG = {
  DRAFT: { variant: 'gray', label: 'Draft', icon: Pencil },
  PUBLISHED: { variant: 'green', label: 'Published', icon: CheckCircle2 },
  ARCHIVED: { variant: 'red', label: 'Archived', icon: Lock },
};

export default function InstructorLevelDetailPage() {
  const { courseId, levelId } = useParams();
  const queryClient = useQueryClient();
  const [editModal, setEditModal] = useState(false);
  const [reviewDialog, setReviewDialog] = useState(null);

  const { data: course, isLoading: loadingCourse } = useQuery({
    queryKey: ['instructor-course', courseId],
    queryFn: () => getCourse(courseId),
  });

  const { data: levels = [], isLoading: loadingLevels } = useQuery({
    queryKey: ['instructor-course-levels', courseId],
    queryFn: () => getCourseLevels(courseId),
  });

  const { data: studentProgress = [] } = useQuery({
    queryKey: ['instructor-student-progress', courseId],
    queryFn: () => getStudentProgress(courseId),
  });

  const { data: reattemptRequests = [] } = useQuery({
    queryKey: ['instructor-reattempt-requests', courseId],
    queryFn: () => getReattemptRequests(courseId),
  });

  const level = levels.find((l) => String(l.levelId) === String(levelId));

  const updateLevelMutation = useMutation({
    mutationFn: (data) => updateLevel(levelId, data),
    onSuccess: () => {
      toast.success('Level updated');
      setEditModal(false);
      queryClient.invalidateQueries({ queryKey: ['instructor-course-levels', courseId] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update level'),
  });

  const statusMutation = useMutation({
    mutationFn: ({ status }) => updateLevelStatus(levelId, status),
    onSuccess: () => {
      toast.success('Level status updated');
      queryClient.invalidateQueries({ queryKey: ['instructor-course-levels', courseId] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update status'),
  });

  const reviewMutation = useMutation({
    mutationFn: ({ requestId, approved, comment }) => reviewReattemptRequest(requestId, approved, comment),
    onSuccess: (data) => {
      toast.success(data.message);
      setReviewDialog(null);
      queryClient.invalidateQueries({ queryKey: ['instructor-reattempt-requests', courseId] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to review request'),
  });

  if (loadingCourse || loadingLevels) return <LoadingSpinner message="Loading level..." className="h-64" />;
  if (!course || !level) return <div className="p-8 text-center text-red-500">Level not found.</div>;

  const statusConfig = LEVEL_STATUS_CONFIG[level.status] || LEVEL_STATUS_CONFIG.DRAFT;
  const sortedLevels = [...levels].sort((a, b) => (a.levelNumber || 0) - (b.levelNumber || 0));
  const currentIdx = sortedLevels.findIndex((l) => String(l.levelId) === String(levelId));
  const nextLevel = currentIdx >= 0 && currentIdx < sortedLevels.length - 1 ? sortedLevels[currentIdx + 1] : null;
  const prevLevel = currentIdx > 0 ? sortedLevels[currentIdx - 1] : null;

  // Filter student progress for this level
  const levelStudents = studentProgress.filter((sp) =>
    sp.levels?.some((l) => String(l.levelId) === String(levelId))
  );

  // Filter reattempt requests for this level
  const levelReattempts = reattemptRequests.filter((r) =>
    r.level?.levelId === Number(levelId)
  );

  return (
    <div>
      {/* Breadcrumbs */}
      <div className="flex items-center gap-2 text-sm text-gray-500 mb-4 flex-wrap">
        <Link to="/instructor/courses" className="hover:text-indigo-600 transition-colors">My Courses</Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <Link to={`/instructor/courses/${courseId}`} className="hover:text-indigo-600 transition-colors truncate max-w-[200px]">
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
        <div>
          {prevLevel && (
            <Link
              to={`/instructor/courses/${courseId}/levels/${prevLevel.levelId}`}
              className="text-sm text-gray-500 hover:text-indigo-600 transition-colors"
            >
              ← Level {prevLevel.levelNumber}
            </Link>
          )}
        </div>
        <div>
          {nextLevel && (
            <Link
              to={`/instructor/courses/${courseId}/levels/${nextLevel.levelId}`}
              className="text-sm text-gray-500 hover:text-indigo-600 transition-colors"
            >
              Level {nextLevel.levelNumber} →
            </Link>
          )}
        </div>
      </div>

      {/* Three Configuration Sections */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4 mb-8">
        {/* Learning Section */}
        <Link
          to={`/instructor/courses/${courseId}/levels/${levelId}/learning`}
          className="group bg-white rounded-2xl border border-gray-200 shadow-sm p-6 hover:shadow-md hover:border-indigo-200 transition-all"
        >
          <div className="flex items-start gap-3 mb-4">
            <div className="h-10 w-10 rounded-xl bg-indigo-50 flex items-center justify-center shrink-0 group-hover:bg-indigo-100 transition-colors">
              <BookOpen className="h-5 w-5 text-indigo-600" />
            </div>
            <div className="min-w-0">
              <h3 className="text-base font-semibold text-gray-900 group-hover:text-indigo-600 transition-colors">Learning</h3>
              <p className="text-xs text-gray-500 mt-0.5">Modules, lessons, and content</p>
            </div>
          </div>
          <div className="mt-4 flex items-center text-xs text-indigo-600 font-medium group-hover:translate-x-0.5 transition-transform">
            Manage Learning <ExternalLink className="h-3 w-3 ml-1" />
          </div>
        </Link>

        {/* Quiz Section */}
        <Link
          to={`/instructor/courses/${courseId}/levels/${levelId}/quiz`}
          className="group bg-white rounded-2xl border border-gray-200 shadow-sm p-6 hover:shadow-md hover:border-indigo-200 transition-all"
        >
          <div className="flex items-start gap-3 mb-4">
            <div className="h-10 w-10 rounded-xl bg-violet-50 flex items-center justify-center shrink-0 group-hover:bg-violet-100 transition-colors">
              <HelpCircle className="h-5 w-5 text-violet-600" />
            </div>
            <div className="min-w-0">
              <h3 className="text-base font-semibold text-gray-900 group-hover:text-indigo-600 transition-colors">Quiz</h3>
              <p className="text-xs text-gray-500 mt-0.5">Quiz configuration and questions</p>
            </div>
          </div>
          <div className="mt-4 flex items-center text-xs text-indigo-600 font-medium group-hover:translate-x-0.5 transition-transform">
            Manage Quiz <ExternalLink className="h-3 w-3 ml-1" />
          </div>
        </Link>

        {/* Assessment Section */}
        <Link
          to={`/instructor/courses/${courseId}/levels/${levelId}/assessment`}
          className="group bg-white rounded-2xl border border-gray-200 shadow-sm p-6 hover:shadow-md hover:border-indigo-200 transition-all"
        >
          <div className="flex items-start gap-3 mb-4">
            <div className="h-10 w-10 rounded-xl bg-emerald-50 flex items-center justify-center shrink-0 group-hover:bg-emerald-100 transition-colors">
              <ClipboardCheck className="h-5 w-5 text-emerald-600" />
            </div>
            <div className="min-w-0">
              <h3 className="text-base font-semibold text-gray-900 group-hover:text-indigo-600 transition-colors">Assessment</h3>
              <p className="text-xs text-gray-500 mt-0.5">Questions, slots, bookings, results</p>
            </div>
          </div>
          <div className="mt-4 flex items-center text-xs text-indigo-600 font-medium group-hover:translate-x-0.5 transition-transform">
            Manage Assessment <ExternalLink className="h-3 w-3 ml-1" />
          </div>
        </Link>
      </div>

      {/* Student Progress Summary */}
      {levelStudents.length > 0 && (
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6 mb-6">
          <div className="flex items-center gap-2 mb-4">
            <Users className="h-5 w-5 text-indigo-600" />
            <h2 className="text-base font-semibold text-gray-900">Student Progress</h2>
            <Badge variant="indigo">{levelStudents.length} students</Badge>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full">
              <thead className="bg-gray-50 border-b border-gray-100">
                <tr>
                  <th className="text-left px-4 py-2.5 text-xs font-semibold text-gray-500 uppercase">Student</th>
                  <th className="text-left px-4 py-2.5 text-xs font-semibold text-gray-500 uppercase">Learning</th>
                  <th className="text-left px-4 py-2.5 text-xs font-semibold text-gray-500 uppercase">Quiz</th>
                  <th className="text-left px-4 py-2.5 text-xs font-semibold text-gray-500 uppercase">Assessment</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-50">
                {levelStudents.map((sp) => {
                  const levelData = sp.levels?.find((l) => String(l.levelId) === String(levelId));
                  return (
                    <tr key={sp.studentId} className="hover:bg-gray-50/50">
                      <td className="px-4 py-2.5 text-sm font-medium text-gray-900">{sp.studentName}</td>
                      <td className="px-4 py-2.5">
                        <Badge variant={levelData?.learningStatus === 'COMPLETED' ? 'green' : 'gray'}>
                          {levelData?.learningStatus || '—'}
                        </Badge>
                      </td>
                      <td className="px-4 py-2.5">
                        <Badge variant={levelData?.quizStatus === 'PASSED' ? 'green' : levelData?.quizStatus === 'FAILED' ? 'red' : 'gray'}>
                          {levelData?.quizStatus || '—'}
                        </Badge>
                      </td>
                      <td className="px-4 py-2.5">
                        <Badge variant={levelData?.assessmentStatus === 'PASSED' ? 'green' : levelData?.assessmentStatus === 'FAILED' ? 'red' : 'gray'}>
                          {levelData?.assessmentStatus || '—'}
                        </Badge>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Pending Reattempt Requests */}
      {levelReattempts.length > 0 && (
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6">
          <div className="flex items-center gap-2 mb-4">
            <MessageSquare className="h-5 w-5 text-amber-600" />
            <h2 className="text-base font-semibold text-gray-900">Pending Reattempt Requests</h2>
            <Badge variant="yellow">{levelReattempts.length}</Badge>
          </div>
          <div className="space-y-3">
            {levelReattempts.map((req) => (
              <div key={req.requestId} className="flex items-center justify-between p-3 rounded-xl bg-gray-50 border border-gray-100">
                <div>
                  <p className="text-sm font-medium text-gray-900">{req.student?.fullName || 'Student'}</p>
                  <p className="text-xs text-gray-500 mt-0.5">Reason: {req.reason}</p>
                </div>
                <div className="flex gap-2">
                  <Button
                    variant="success"
                    size="xs"
                    onClick={() => setReviewDialog({ requestId: req.requestId, approved: true, studentName: req.student?.fullName })}
                  >
                    Approve
                  </Button>
                  <Button
                    variant="danger"
                    size="xs"
                    onClick={() => setReviewDialog({ requestId: req.requestId, approved: false, studentName: req.student?.fullName })}
                  >
                    Reject
                  </Button>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Edit Level Modal */}
      {editModal && (
        <EditLevelModal
          level={level}
          onSave={(data) => updateLevelMutation.mutate(data)}
          onClose={() => setEditModal(false)}
          loading={updateLevelMutation.isPending}
        />
      )}

      {/* Review Dialog */}
      {reviewDialog && (
        <ConfirmDialog
          isOpen
          onClose={() => setReviewDialog(null)}
          onConfirm={() => {
            reviewMutation.mutate({
              requestId: reviewDialog.requestId,
              approved: reviewDialog.approved,
              comment: '',
            });
          }}
          title={reviewDialog.approved ? 'Approve Reattempt' : 'Reject Reattempt'}
          message={`Are you sure you want to ${reviewDialog.approved ? 'approve' : 'reject'} the reattempt request for ${reviewDialog.studentName}?`}
          confirmLabel={reviewDialog.approved ? 'Approve' : 'Reject'}
          variant={reviewDialog.approved ? 'primary' : 'danger'}
        />
      )}
    </div>
  );
}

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
