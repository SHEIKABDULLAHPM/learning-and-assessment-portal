import { useState, useMemo } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { toast } from 'react-hot-toast';
import {
  GraduationCap, UserPlus, RefreshCw, Trash2, ChevronRight, Layers,
  Users, CheckCircle2, Lock, AlertCircle, Clock, ArrowRight, Search,
} from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import Button from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import {
  getAdminCourses,
  getAllUsers,
  getCourseEnrollments,
  enrollStudent,
  unenrollStudent,
  getCourseLevels,
  getLevelWiseSummary,
  getLevelEnrollments,
} from '../../features/admin/adminService';
import { formatISTDateTime } from '../../lib/utils';

// ─── Level status config ──────────────────────────────────
const LEVEL_STATUS_CONFIG = {
  LOCKED: { variant: 'gray', label: 'Locked', icon: Lock, color: 'text-gray-400' },
  AVAILABLE: { variant: 'blue', label: 'Available', icon: Clock, color: 'text-blue-500' },
  IN_PROGRESS: { variant: 'yellow', label: 'In Progress', icon: ArrowRight, color: 'text-yellow-500' },
  COMPLETED: { variant: 'green', label: 'Completed', icon: CheckCircle2, color: 'text-emerald-500' },
  FAILED: { variant: 'red', label: 'Failed', icon: AlertCircle, color: 'text-red-500' },
  REATTEMPT_REQUIRED: { variant: 'orange', label: 'Reattempt Required', icon: Clock, color: 'text-orange-500' },
};

const LEARNING_STATUS_LABEL = {
  NOT_STARTED: { label: 'Not Started', color: 'text-gray-400' },
  IN_PROGRESS: { label: 'In Progress', color: 'text-yellow-600' },
  COMPLETED: { label: 'Completed', color: 'text-emerald-600' },
};

const QUIZ_STATUS_LABEL = {
  LOCKED: { label: 'Locked', color: 'text-gray-400' },
  AVAILABLE: { label: 'Available', color: 'text-blue-600' },
  IN_PROGRESS: { label: 'In Progress', color: 'text-yellow-600' },
  PASSED: { label: 'Passed', color: 'text-emerald-600' },
  FAILED: { label: 'Failed', color: 'text-red-600' },
  ATTEMPTS_EXHAUSTED: { label: 'Exhausted', color: 'text-red-600' },
};

const ASSESSMENT_STATUS_LABEL = {
  LOCKED: { label: 'Locked', color: 'text-gray-400' },
  ELIGIBLE: { label: 'Eligible', color: 'text-blue-600' },
  BOOKING_REQUIRED: { label: 'Booking Required', color: 'text-blue-600' },
  BOOKED: { label: 'Booked', color: 'text-indigo-600' },
  IN_PROGRESS: { label: 'In Progress', color: 'text-yellow-600' },
  SUBMITTED: { label: 'Submitted', color: 'text-orange-600' },
  EVALUATING: { label: 'Evaluating', color: 'text-orange-600' },
  PASSED: { label: 'Passed', color: 'text-emerald-600' },
  FAILED: { label: 'Failed', color: 'text-red-600' },
  TERMINATED: { label: 'Terminated', color: 'text-red-600' },
  EXPIRED: { label: 'Expired', color: 'text-orange-600' },
};

function StatusDot({ status, config }) {
  const cfg = config[status] || config.LOCKED;
  return (
    <span className={`inline-flex items-center gap-1 text-xs font-medium ${cfg.color}`}>
      {cfg.label}
    </span>
  );
}

export default function EnrollmentManagementPage() {
  const queryClient = useQueryClient();
  const [searchParams, setSearchParams] = useSearchParams();

  // Drill-down state from URL params
  const selectedCourseId = searchParams.get('courseId') || '';
  const selectedLevelId = searchParams.get('levelId') || '';

  const [confirmDialog, setConfirmDialog] = useState(null);
  const [enrollStudentId, setEnrollStudentId] = useState('');
  const [search, setSearch] = useState('');

  // ─── Data fetching ──────────────────────────────────────

  const { data: courses = [], isLoading: loadingCourses } = useQuery({
    queryKey: ['admin-courses'],
    queryFn: getAdminCourses,
  });

  const { data: usersData, isLoading: loadingUsers } = useQuery({
    queryKey: ['admin-users-for-enrollment'],
    queryFn: () => getAllUsers({ size: 1000 }),
  });

  const students = useMemo(() => {
    const list = usersData?.content || usersData || [];
    return list.filter((u) => u.role === 'STUDENT');
  }, [usersData]);

  // Course enrollments (when course selected, no level)
  const { data: courseEnrollments = [], isLoading: loadingEnrollments, refetch: refetchCourseEnrollments } = useQuery({
    queryKey: ['admin-enrollments', selectedCourseId],
    queryFn: () => getCourseEnrollments(selectedCourseId),
    enabled: !!selectedCourseId && !selectedLevelId,
  });

  // Level summary (when course selected, no level)
  const { data: levelSummary = [], isLoading: loadingLevelSummary } = useQuery({
    queryKey: ['admin-level-summary', selectedCourseId],
    queryFn: () => getLevelWiseSummary(selectedCourseId),
    enabled: !!selectedCourseId && !selectedLevelId,
  });

  // Level enrollments (when both course and level selected)
  const { data: levelEnrollments = [], isLoading: loadingLevelEnrollments, refetch: refetchLevelEnrollments } = useQuery({
    queryKey: ['admin-level-enrollments', selectedCourseId, selectedLevelId],
    queryFn: () => getLevelEnrollments(selectedCourseId, selectedLevelId),
    enabled: !!selectedCourseId && !!selectedLevelId,
  });

  // Levels for the course (needed for breadcrumb)
  const { data: levels = [] } = useQuery({
    queryKey: ['admin-course-levels', selectedCourseId],
    queryFn: () => getCourseLevels(selectedCourseId),
    enabled: !!selectedCourseId,
  });

  // ─── Mutations ──────────────────────────────────────────

  const enrollMutation = useMutation({
    mutationFn: () => enrollStudent(selectedCourseId, enrollStudentId),
    onSuccess: () => {
      toast.success('Student enrolled');
      setEnrollStudentId('');
      refetchCourseEnrollments();
      queryClient.invalidateQueries({ queryKey: ['admin-level-summary', selectedCourseId] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to enroll'),
  });

  const unenrollMutation = useMutation({
    mutationFn: ({ courseId, studentId }) => unenrollStudent(courseId, studentId),
    onSuccess: () => {
      toast.success('Student unenrolled');
      refetchCourseEnrollments();
      queryClient.invalidateQueries({ queryKey: ['admin-level-summary', selectedCourseId] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to unenroll'),
  });

  // ─── Navigation helpers ─────────────────────────────────

  const selectCourse = (courseId) => {
    if (courseId) {
      setSearchParams({ courseId });
    } else {
      setSearchParams({});
    }
    setSearch('');
  };

  const selectLevel = (levelId) => {
    setSearchParams({ courseId: selectedCourseId, levelId });
    setSearch('');
  };

  const goToCourse = () => {
    setSearchParams({ courseId: selectedCourseId });
    setSearch('');
  };

  // ─── Derived data ───────────────────────────────────────

  const selectedCourseName = courses.find((c) => c.courseId === Number(selectedCourseId))?.title;
  const selectedLevel = levels.find((l) => String(l.levelId) === String(selectedLevelId));
  const selectedLevelName = selectedLevel ? `Level ${selectedLevel.levelNumber}: ${selectedLevel.title}` : '';

  // Filter students for the enroll dropdown (exclude already-enrolled)
  const enrolledIds = useMemo(() => new Set(courseEnrollments.map((e) => e.student?.userId)), [courseEnrollments]);
  const availableStudents = useMemo(() => students.filter((s) => !enrolledIds.has(s.userId)), [students, enrolledIds]);

  // Search filter for the students table
  const filteredCourseEnrollments = useMemo(() => {
    if (!search.trim()) return courseEnrollments;
    const q = search.toLowerCase();
    return courseEnrollments.filter(
      (e) => e.student?.fullName?.toLowerCase().includes(q) || e.student?.email?.toLowerCase().includes(q)
    );
  }, [courseEnrollments, search]);

  const filteredLevelEnrollments = useMemo(() => {
    if (!search.trim()) return levelEnrollments;
    const q = search.toLowerCase();
    return levelEnrollments.filter(
      (e) => e.fullName?.toLowerCase().includes(q) || e.email?.toLowerCase().includes(q)
    );
  }, [levelEnrollments, search]);

  // ─── Loading state ──────────────────────────────────────

  if (loadingCourses || loadingUsers) {
    return <LoadingSpinner message="Loading enrollments..." className="h-64" />;
  }

  // ═══════════════════════════════════════════════════════════
  // LEVEL VIEW: Show students at a specific level with progress
  // ═══════════════════════════════════════════════════════════

  if (selectedCourseId && selectedLevelId) {
    return (
      <div className="animate-fadeIn">
        <PageHeader
          variant="hero"
          eyebrow="Level Enrollment"
          icon={Layers}
          title={selectedLevelName}
          subtitle={`Students and progress for this level in ${selectedCourseName}`}
          actions={
            <Button variant="secondary" onClick={() => queryClient.invalidateQueries({ queryKey: ['admin-level-enrollments', selectedCourseId, selectedLevelId] })}>
              <RefreshCw className="h-4 w-4" /> Refresh
            </Button>
          }
        />

        {/* Breadcrumb */}
        <div className="flex items-center gap-2 text-sm text-gray-500 mb-6 flex-wrap">
          <Link to="/admin/enrollments" className="hover:text-indigo-600 transition-colors">Enrollments</Link>
          <ChevronRight className="h-3.5 w-3.5 shrink-0" />
          <button onClick={goToCourse} className="hover:text-indigo-600 transition-colors">{selectedCourseName}</button>
          <ChevronRight className="h-3.5 w-3.5 shrink-0" />
          <span className="text-gray-900 font-medium">{selectedLevelName}</span>
        </div>

        {/* Search */}
        <div className="mb-4">
          <div className="relative max-w-sm">
            <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-gray-400" />
            <input
              type="text"
              placeholder="Search students..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              className="w-full pl-10 pr-4 py-2 text-sm border border-gray-200 rounded-xl bg-white focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            />
          </div>
        </div>

        {/* Students table with level progress */}
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-100 flex items-center justify-between">
            <div>
              <h2 className="text-base font-semibold text-gray-900">Students at This Level</h2>
              <p className="text-xs text-gray-500 mt-0.5">
                {levelEnrollments.length} student{levelEnrollments.length !== 1 ? 's' : ''} with level progress
              </p>
            </div>
          </div>

          {loadingLevelEnrollments ? (
            <div className="p-8"><LoadingSpinner message="Loading student progress..." size="sm" /></div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full">
                <thead className="bg-gray-50 border-b border-gray-100">
                  <tr>
                    <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Student</th>
                    <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Level Status</th>
                    <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Learning</th>
                    <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Quiz</th>
                    <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Assessment</th>
                    <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Last Updated</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-gray-50">
                  {filteredLevelEnrollments.map((entry) => {
                    const statusConfig = LEVEL_STATUS_CONFIG[entry.levelStatus] || LEVEL_STATUS_CONFIG.LOCKED;
                    return (
                      <tr key={entry.userId} className="hover:bg-gray-50/50 transition-colors">
                        <td className="px-6 py-3.5">
                          <div className="flex items-center gap-2.5">
                            <div className="h-8 w-8 rounded-full bg-indigo-100 flex items-center justify-center text-indigo-700 text-xs font-semibold shrink-0">
                              {entry.fullName?.charAt(0).toUpperCase()}
                            </div>
                            <div>
                              <p className="text-sm font-medium text-gray-900">{entry.fullName}</p>
                              <p className="text-xs text-gray-500">{entry.email}</p>
                            </div>
                          </div>
                        </td>
                        <td className="px-6 py-3.5">
                          <Badge variant={statusConfig.variant}>{statusConfig.label}</Badge>
                        </td>
                        <td className="px-6 py-3.5">
                          <StatusDot status={entry.learningStatus} config={LEARNING_STATUS_LABEL} />
                        </td>
                        <td className="px-6 py-3.5">
                          <StatusDot status={entry.quizStatus} config={QUIZ_STATUS_LABEL} />
                        </td>
                        <td className="px-6 py-3.5">
                          <StatusDot status={entry.assessmentStatus} config={ASSESSMENT_STATUS_LABEL} />
                        </td>
                        <td className="px-6 py-3.5 text-sm text-gray-500">
                          {entry.updatedAt ? formatISTDateTime(entry.updatedAt) : '—'}
                        </td>
                      </tr>
                    );
                  })}
                  {filteredLevelEnrollments.length === 0 && (
                    <tr>
                      <td colSpan={6} className="px-6 py-12 text-center">
                        <Users className="h-10 w-10 mx-auto text-gray-300 mb-3" />
                        <p className="text-sm font-medium text-gray-500">
                          {search ? 'No students match your search.' : 'No students have reached this level yet.'}
                        </p>
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>
    );
  }

  // ═══════════════════════════════════════════════════════════
  // COURSE VIEW: Enroll students + level-wise summary
  // ═══════════════════════════════════════════════════════════

  return (
    <div className="animate-fadeIn">
      <PageHeader
        variant="hero"
        eyebrow="Enrollment Management"
        icon={GraduationCap}
        title="Enrollments"
        subtitle="Manage student enrollments course-wise and level-wise"
        actions={
          <Button variant="secondary" onClick={() => queryClient.invalidateQueries({ queryKey: ['admin-courses'] })}>
            <RefreshCw className="h-4 w-4" /> Refresh
          </Button>
        }
      />

      {/* Course Selector + Enroll Form */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6 mb-6">
        <h2 className="text-base font-semibold text-gray-900 mb-4">Enroll Student in Course</h2>
        <div className="flex flex-col sm:flex-row gap-3 items-end">
          <div className="flex-1 w-full">
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Course</label>
            <select
              value={selectedCourseId}
              onChange={(e) => selectCourse(e.target.value)}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            >
              <option value="">Select course...</option>
              {courses.map((c) => (
                <option key={c.courseId} value={c.courseId}>{c.title}</option>
              ))}
            </select>
          </div>

          {selectedCourseId && (
            <div className="flex-1 w-full">
              <label className="block text-sm font-medium text-gray-700 mb-1.5">Student</label>
              <select
                value={enrollStudentId}
                onChange={(e) => setEnrollStudentId(e.target.value)}
                className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
              >
                <option value="">Select student...</option>
                {availableStudents.map((s) => (
                  <option key={s.userId} value={s.userId}>{s.fullName} ({s.email})</option>
                ))}
              </select>
            </div>
          )}

          {selectedCourseId && (
            <Button
              onClick={() => enrollMutation.mutate()}
              disabled={!enrollStudentId}
              loading={enrollMutation.isPending}
            >
              <UserPlus className="h-4 w-4" /> Enroll
            </Button>
          )}
        </div>
      </div>

      {/* Breadcrumb when course selected */}
      {selectedCourseId && (
        <div className="flex items-center gap-2 text-sm text-gray-500 mb-4 flex-wrap">
          <Link to="/admin/enrollments" className="hover:text-indigo-600 transition-colors">Enrollments</Link>
          <ChevronRight className="h-3.5 w-3.5 shrink-0" />
          <span className="text-gray-900 font-medium">{selectedCourseName}</span>
        </div>
      )}

      {/* Level-wise Progress Summary */}
      {selectedCourseId && levelSummary.length > 0 && (
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden mb-6">
          <div className="px-6 py-4 border-b border-gray-100">
            <h2 className="text-base font-semibold text-gray-900 flex items-center gap-2">
              <Layers className="h-4 w-4 text-indigo-500" />
              Level-wise Progress
            </h2>
            <p className="text-xs text-gray-500 mt-0.5">Click a level to see its student details</p>
          </div>

          {loadingLevelSummary ? (
            <div className="p-8"><LoadingSpinner message="Loading level summary..." size="sm" /></div>
          ) : (
            <div className="divide-y divide-gray-50">
              {levelSummary.map((level) => {
                const hasStudents = level.totalStudents > 0;
                return (
                  <button
                    key={level.levelId}
                    onClick={() => selectLevel(level.levelId)}
                    className="w-full flex items-center gap-4 px-6 py-4 hover:bg-gray-50/50 transition-colors text-left group"
                  >
                    {/* Level number */}
                    <div className="h-10 w-10 rounded-xl bg-indigo-50 flex items-center justify-center shrink-0 group-hover:bg-indigo-100 transition-colors">
                      <span className="text-sm font-bold text-indigo-600">
                        {String(level.levelNumber).padStart(2, '0')}
                      </span>
                    </div>

                    {/* Level info + progress bars */}
                    <div className="flex-1 min-w-0">
                      <div className="flex items-center gap-2">
                        <p className="text-sm font-semibold text-gray-900 group-hover:text-indigo-600 transition-colors">{level.title}</p>
                        <Badge variant={level.status === 'PUBLISHED' ? 'green' : 'gray'}>{level.status}</Badge>
                      </div>
                      <div className="flex items-center gap-4 mt-1.5">
                        <span className="text-xs text-gray-500">
                          <Users className="h-3 w-3 inline mr-1" />
                          {level.totalStudents} student{level.totalStudents !== 1 ? 's' : ''}
                        </span>
                        {level.completed > 0 && (
                          <span className="text-xs text-emerald-600">
                            <CheckCircle2 className="h-3 w-3 inline mr-1" />
                            {level.completed} completed
                          </span>
                        )}
                        {level.inProgress > 0 && (
                          <span className="text-xs text-yellow-600">
                            <ArrowRight className="h-3 w-3 inline mr-1" />
                            {level.inProgress} in progress
                          </span>
                        )}
                        {level.locked > 0 && (
                          <span className="text-xs text-gray-400">
                            <Lock className="h-3 w-3 inline mr-1" />
                            {level.locked} locked
                          </span>
                        )}
                        {level.failed > 0 && (
                          <span className="text-xs text-red-500">
                            <AlertCircle className="h-3 w-3 inline mr-1" />
                            {level.failed} failed
                          </span>
                        )}
                      </div>
                      {/* Progress bar */}
                      {level.totalStudents > 0 && (
                        <div className="mt-2 flex items-center gap-1">
                          <div className="flex-1 h-1.5 bg-gray-100 rounded-full overflow-hidden flex">
                            {level.completed > 0 && (
                              <div
                                className="h-full bg-emerald-500 transition-all"
                                style={{ width: `${(level.completed / level.totalStudents) * 100}%` }}
                              />
                            )}
                            {level.inProgress > 0 && (
                              <div
                                className="h-full bg-yellow-400 transition-all"
                                style={{ width: `${(level.inProgress / level.totalStudents) * 100}%` }}
                              />
                            )}
                            {level.failed > 0 && (
                              <div
                                className="h-full bg-red-400 transition-all"
                                style={{ width: `${(level.failed / level.totalStudents) * 100}%` }}
                              />
                            )}
                          </div>
                          <span className="text-xs text-gray-400 ml-1">
                            {level.totalStudents > 0 ? Math.round((level.completed / level.totalStudents) * 100) : 0}%
                          </span>
                        </div>
                      )}
                    </div>

                    <ChevronRight className="h-4 w-4 text-gray-300 group-hover:text-indigo-500 transition-colors shrink-0" />
                  </button>
                );
              })}
            </div>
          )}
        </div>
      )}

      {/* Enrolled Students List */}
      {selectedCourseId && (
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-100 flex items-center justify-between">
            <div>
              <h2 className="text-base font-semibold text-gray-900">
                Enrolled Students — {selectedCourseName}
              </h2>
              <p className="text-xs text-gray-500 mt-0.5">
                {courseEnrollments.length} student{courseEnrollments.length !== 1 ? 's' : ''} enrolled
              </p>
            </div>
            <div className="relative">
              <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-gray-400" />
              <input
                type="text"
                placeholder="Search students..."
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                className="pl-10 pr-4 py-2 text-sm border border-gray-200 rounded-xl bg-white focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
              />
            </div>
          </div>

          {loadingEnrollments ? (
            <div className="p-8"><LoadingSpinner message="Loading enrollments..." size="sm" /></div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full">
                <thead className="bg-gray-50 border-b border-gray-100">
                  <tr>
                    <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Student</th>
                    <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Email</th>
                    <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Enrolled At</th>
                    <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Status</th>
                    <th className="text-right px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-gray-50">
                  {filteredCourseEnrollments.map((enrollment) => (
                    <tr key={enrollment.enrollmentId} className="hover:bg-gray-50/50 transition-colors">
                      <td className="px-6 py-3.5">
                        <div className="flex items-center gap-2.5">
                          <div className="h-8 w-8 rounded-full bg-indigo-100 flex items-center justify-center text-indigo-700 text-xs font-semibold shrink-0">
                            {enrollment.student?.fullName?.charAt(0).toUpperCase()}
                          </div>
                          <span className="text-sm font-medium text-gray-900">{enrollment.student?.fullName}</span>
                        </div>
                      </td>
                      <td className="px-6 py-3.5 text-sm text-gray-600">{enrollment.student?.email}</td>
                      <td className="px-6 py-3.5 text-sm text-gray-600">
                        {enrollment.enrolledAt ? formatISTDateTime(enrollment.enrolledAt) : '—'}
                      </td>
                      <td className="px-6 py-3.5">
                        <Badge variant={enrollment.completed ? 'green' : 'blue'}>
                          {enrollment.completed ? 'Completed' : 'Active'}
                        </Badge>
                      </td>
                      <td className="px-6 py-3.5 text-right">
                        <button
                          onClick={() => setConfirmDialog({
                            title: `Unenroll ${enrollment.student?.fullName}?`,
                            message: `This will remove the student from this course. Their progress data will be preserved.`,
                            courseId: selectedCourseId,
                            studentId: enrollment.student?.userId,
                          })}
                          className="p-1.5 rounded-lg text-gray-400 hover:text-red-600 hover:bg-red-50 transition-colors"
                          title="Unenroll"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      </td>
                    </tr>
                  ))}
                  {filteredCourseEnrollments.length === 0 && (
                    <tr>
                      <td colSpan={5} className="px-6 py-12 text-center">
                        <GraduationCap className="h-10 w-10 mx-auto text-gray-300 mb-3" />
                        <p className="text-sm font-medium text-gray-500">
                          {search ? 'No students match your search.' : 'No students enrolled in this course.'}
                        </p>
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      {/* Empty state when no course selected */}
      {!selectedCourseId && (
        <div className="bg-white rounded-2xl border border-gray-200 p-12 text-center">
          <GraduationCap className="h-12 w-12 mx-auto text-gray-300 mb-3" />
          <h3 className="text-base font-semibold text-gray-700">Select a course</h3>
          <p className="text-sm text-gray-500 mt-1 max-w-md mx-auto">
            Choose a course above to view enrollments, manage level-wise student progress, and enroll or unenroll students.
          </p>
        </div>
      )}

      <ConfirmDialog
        isOpen={!!confirmDialog}
        onClose={() => setConfirmDialog(null)}
        onConfirm={async () => {
          const cd = confirmDialog;
          setConfirmDialog(null);
          await unenrollMutation.mutateAsync({ courseId: cd.courseId, studentId: cd.studentId });
        }}
        title={confirmDialog?.title}
        message={confirmDialog?.message}
        confirmLabel="Unenroll"
        variant="danger"
      />
    </div>
  );
}
