import { useState } from 'react';
import { Link, useParams, useNavigate, useSearchParams } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { toast } from 'react-hot-toast';
import {
  GraduationCap, ChevronRight, Layers, ShieldAlert, RefreshCw, Search,
  Users, CheckCircle2, Lock, AlertCircle, ArrowRight, BookOpen, Clock,
  ArrowLeft, History,
} from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import Button from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import {
  getAdminCourses,
  getStudents,
  getStudentDetail,
  getStudentCourses,
  getStudentCourseLevels,
  setStudentLevelStatus,
} from '../../features/admin/adminService';
import { formatISTDateTime } from '../../lib/utils';

// ─── Canonical progression status config ──────────────────
const PROGRESS_STATUS_CONFIG = {
  CLEARED: { variant: 'green', label: 'Cleared', icon: CheckCircle2 },
  NOT_CLEARED: { variant: 'gray', label: 'Not Cleared', icon: Clock },
  BLOCKED: { variant: 'red', label: 'Blocked', icon: ShieldAlert },
};

const LEVEL_STATUS_CONFIG = {
  LOCKED: { variant: 'gray', label: 'Locked', icon: Lock },
  AVAILABLE: { variant: 'blue', label: 'Available', icon: Clock },
  IN_PROGRESS: { variant: 'yellow', label: 'In Progress', icon: ArrowRight },
  COMPLETED: { variant: 'green', label: 'Completed', icon: CheckCircle2 },
  FAILED: { variant: 'red', label: 'Failed', icon: AlertCircle },
  REATTEMPT_REQUIRED: { variant: 'orange', label: 'Reattempt Required', icon: Clock },
};

const SOURCE_CONFIG = {
  ASSESSMENT: { variant: 'indigo', label: 'Assessment' },
  PROCTORING: { variant: 'red', label: 'Proctoring' },
  ADMIN: { variant: 'purple', label: 'Admin' },
  SYSTEM: { variant: 'gray', label: 'System' },
};

function Avatar({ name, className = 'h-8 w-8' }) {
  return (
    <div className={`${className} rounded-full bg-indigo-100 flex items-center justify-center text-indigo-700 text-xs font-semibold shrink-0`}>
      {name?.charAt(0).toUpperCase() || '?'}
    </div>
  );
}

function LevelStatusBadge({ progressStatus, levelStatus, locked }) {
  const canonical = PROGRESS_STATUS_CONFIG[progressStatus] || PROGRESS_STATUS_CONFIG.NOT_CLEARED;
  const operational = LEVEL_STATUS_CONFIG[levelStatus] || LEVEL_STATUS_CONFIG.LOCKED;
  return (
    <div className="flex items-center gap-1.5 flex-wrap">
      <Badge variant={canonical.variant}>{canonical.label}</Badge>
      {locked && <Badge variant="gray"><Lock className="h-3 w-3 mr-1" />Locked</Badge>}
      <span className="text-[11px] text-gray-400 normal-case font-normal">{operational.label}</span>
    </div>
  );
}

// ─── STUDENT LIST VIEW ─────────────────────────────────────
function StudentsList({ onSelectStudent }) {
  const queryClient = useQueryClient();
  const [searchParams, setSearchParams] = useSearchParams();
  const [search, setSearch] = useState(searchParams.get('search') || '');
  const courseId = searchParams.get('courseId') || '';
  const levelId = searchParams.get('levelId') || '';
  const status = searchParams.get('status') || '';
  const page = Number(searchParams.get('page') || '0');
  const size = 25;

  const { data: courses = [] } = useQuery({
    queryKey: ['admin-courses'],
    queryFn: getAdminCourses,
  });

  const { data, isLoading, isFetching } = useQuery({
    queryKey: ['admin-students', { page, size, search, courseId, levelId, status }],
    queryFn: () =>
      getStudents({
        page,
        size,
        search: search || undefined,
        courseId: courseId || undefined,
        levelId: levelId || undefined,
        status: status || undefined,
      }),
  });

  const students = data?.content || [];
  const totalElements = data?.totalElements ?? 0;
  const totalPages = data?.totalPages ?? 0;

  const updateParams = (patch) => {
    const next = new URLSearchParams(searchParams);
    Object.entries(patch).forEach(([k, v]) => {
      if (v === '' || v === undefined || v === null) next.delete(k);
      else next.set(k, String(v));
    });
    setSearchParams(next);
  };

  const submitSearch = () => updateParams({ search, page: 0 });

  return (
    <>
      <PageHeader
        variant="hero"
        eyebrow="Student Management"
        icon={GraduationCap}
        title="Students"
        subtitle="Manage students, course enrollments, and level-wise progression"
        actions={
          <Button variant="secondary" onClick={() => {
            queryClient.invalidateQueries({ queryKey: ['admin-students'] });
            toast.success('Refreshed');
          }}>
            <RefreshCw className="h-4 w-4" /> Refresh
          </Button>
        }
      />

      {/* Filters */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-5 mb-6">
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3">
          <div className="relative lg:col-span-2">
            <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-gray-400" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              onKeyDown={(e) => e.key === 'Enter' && submitSearch()}
              placeholder="Search by name or email..."
              className="w-full pl-10 pr-4 py-2 text-sm border border-gray-200 rounded-xl bg-white focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            />
          </div>
          <select
            value={courseId}
            onChange={(e) => updateParams({ courseId: e.target.value, levelId: '', page: 0 })}
            className="w-full border border-gray-200 rounded-xl px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
          >
            <option value="">All courses</option>
            {courses.map((c) => <option key={c.courseId} value={c.courseId}>{c.title}</option>)}
          </select>
          <select
            value={status}
            onChange={(e) => updateParams({ status: e.target.value, page: 0 })}
            className="w-full border border-gray-200 rounded-xl px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
          >
            <option value="">All statuses</option>
            <option value="CLEARED">Cleared</option>
            <option value="NOT_CLEARED">Not Cleared</option>
            <option value="BLOCKED">Blocked</option>
          </select>
          <Button onClick={submitSearch}>
            <Search className="h-4 w-4" /> Search
          </Button>
        </div>
      </div>

      {/* Table */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
        <div className="px-6 py-4 border-b border-gray-100 flex items-center justify-between">
          <div>
            <h2 className="text-base font-semibold text-gray-900">Student Directory</h2>
            <p className="text-xs text-gray-500 mt-0.5">{totalElements} student{totalElements !== 1 ? 's' : ''}</p>
          </div>
          {isFetching && <span className="text-xs text-gray-400">Syncing…</span>}
        </div>

        {isLoading ? (
          <div className="p-8"><LoadingSpinner message="Loading students..." size="sm" /></div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full">
              <thead className="bg-gray-50 border-b border-gray-100">
                <tr>
                  <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Student</th>
                  <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Roll No</th>
                  <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Program</th>
                  <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Year / Sem</th>
                  <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Department</th>
                  <th className="text-right px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-50">
                {students.map((s) => (
                  <tr key={s.userId} className="hover:bg-gray-50/50 transition-colors">
                    <td className="px-6 py-3.5">
                      <div className="flex items-center gap-2.5">
                        <Avatar name={s.fullName} />
                        <div className="min-w-0">
                          <p className="text-sm font-medium text-gray-900 truncate">{s.fullName}</p>
                          <p className="text-xs text-gray-500 truncate">{s.email}</p>
                        </div>
                      </div>
                    </td>
                    <td className="px-6 py-3.5 text-sm text-gray-600">{s.rollNumber || '—'}</td>
                    <td className="px-6 py-3.5 text-sm text-gray-600">{s.program || '—'}</td>
                    <td className="px-6 py-3.5 text-sm text-gray-600">
                      {s.year ? `${s.year}${s.semester ? ` / Sem ${s.semester}` : ''}` : '—'}
                    </td>
                    <td className="px-6 py-3.5 text-sm text-gray-600">{s.department || '—'}</td>
                    <td className="px-6 py-3.5 text-right">
                      <Button size="sm" variant="secondary" onClick={() => onSelectStudent(s.userId)}>
                        View <ChevronRight className="h-3.5 w-3.5" />
                      </Button>
                    </td>
                  </tr>
                ))}
                {students.length === 0 && (
                  <tr>
                    <td colSpan={6} className="px-6 py-14 text-center">
                      <Users className="h-10 w-10 mx-auto text-gray-300 mb-3" />
                      <p className="text-sm font-medium text-gray-500">No students match your filters.</p>
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        )}

        {/* Pagination */}
        {totalPages > 1 && (
          <div className="px-6 py-3.5 border-t border-gray-100 flex items-center justify-between">
            <span className="text-xs text-gray-500">
              Page {page + 1} of {totalPages}
            </span>
            <div className="flex items-center gap-2">
              <Button variant="secondary" size="sm" disabled={page === 0} onClick={() => updateParams({ page: page - 1 })}>
                Prev
              </Button>
              <Button variant="secondary" size="sm" disabled={page + 1 >= totalPages} onClick={() => updateParams({ page: page + 1 })}>
                Next
              </Button>
            </div>
          </div>
        )}
      </div>
    </>
  );
}

// ─── STUDENT DETAIL + COURSES VIEW ─────────────────────────
function StudentCourses({ studentId, onBack, onSelectCourse }) {
  const { data: student, isLoading } = useQuery({
    queryKey: ['admin-student', studentId],
    queryFn: () => getStudentDetail(studentId),
  });
  const { data: courses = [], isLoading: loadingCourses } = useQuery({
    queryKey: ['admin-student-courses', studentId],
    queryFn: () => getStudentCourses(studentId),
  });

  if (isLoading) return <LoadingSpinner message="Loading student..." className="h-64" />;

  return (
    <>
      <PageHeader
        eyebrow="Student Management"
        icon={GraduationCap}
        title={student.fullName}
        subtitle={`${student.email}${student.rollNumber ? ` · ${student.rollNumber}` : ''}`}
        actions={
          <Button variant="secondary" onClick={onBack}>
            <ArrowLeft className="h-4 w-4" /> Back to Students
          </Button>
        }
      />

      {/* Student info cards */}
      <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-5 gap-3 mb-6">
        {[
          ['Program', student.program || '—'],
          ['Year', student.year ? `Year ${student.year}` : '—'],
          ['Semester', student.semester ? `Sem ${student.semester}` : '—'],
          ['Department', student.department || '—'],
          ['Designation', student.designation || '—'],
        ].map(([label, value]) => (
          <div key={label} className="rounded-xl border border-gray-100 bg-gray-50/60 p-4">
            <p className="text-xs text-gray-500 uppercase tracking-wide">{label}</p>
            <p className="text-sm font-semibold text-gray-900 mt-1 truncate">{value}</p>
          </div>
        ))}
      </div>

      {/* Enrolled courses */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
        <div className="px-6 py-4 border-b border-gray-100">
          <h2 className="text-base font-semibold text-gray-900 flex items-center gap-2">
            <BookOpen className="h-4 w-4 text-indigo-500" /> Enrolled Courses
          </h2>
          <p className="text-xs text-gray-500 mt-0.5">Select a course to view level-wise progression</p>
        </div>

        {loadingCourses ? (
          <div className="p-8"><LoadingSpinner message="Loading courses..." size="sm" /></div>
        ) : (
          <div className="divide-y divide-gray-50">
            {courses.map((c) => (
              <button
                key={c.courseId}
                onClick={() => onSelectCourse(c.courseId)}
                className="w-full flex items-center gap-4 px-6 py-4 hover:bg-gray-50/50 transition-colors text-left group"
              >
                <div className="h-10 w-10 rounded-xl bg-indigo-50 flex items-center justify-center shrink-0 group-hover:bg-indigo-100 transition-colors">
                  <BookOpen className="h-5 w-5 text-indigo-600" />
                </div>
                <div className="flex-1 min-w-0">
                  <div className="flex items-center gap-2">
                    <p className="text-sm font-semibold text-gray-900 group-hover:text-indigo-600 transition-colors">{c.courseTitle}</p>
                    <Badge variant={c.completed ? 'green' : 'blue'}>
                      {c.completed ? 'Completed' : 'Active'}
                    </Badge>
                  </div>
                  <div className="flex items-center gap-4 mt-1">
                    <span className="text-xs text-gray-500">
                      <Layers className="h-3 w-3 inline mr-1" />
                      {c.totalLevels ?? 0} levels
                    </span>
                    {c.clearedLevels > 0 && (
                      <span className="text-xs text-emerald-600">
                        <CheckCircle2 className="h-3 w-3 inline mr-1" />
                        {c.clearedLevels} cleared
                      </span>
                    )}
                    {c.blockedLevels > 0 && (
                      <span className="text-xs text-red-500">
                        <ShieldAlert className="h-3 w-3 inline mr-1" />
                        {c.blockedLevels} blocked
                      </span>
                    )}
                  </div>
                </div>
                <ChevronRight className="h-4 w-4 text-gray-300 group-hover:text-indigo-500 transition-colors shrink-0" />
              </button>
            ))}
            {courses.length === 0 && (
              <div className="p-12 text-center">
                <Users className="h-10 w-10 mx-auto text-gray-300 mb-3" />
                <p className="text-sm font-medium text-gray-500">This student is not enrolled in any course.</p>
              </div>
            )}
          </div>
        )}
      </div>
    </>
  );
}

// ─── COURSE LEVELS + OVERRIDE VIEW ─────────────────────────
function CourseLevels({ studentId, studentName, courseId, onBack }) {
  const queryClient = useQueryClient();
  const [overrideTarget, setOverrideTarget] = useState(null);
  const [overrideStatus, setOverrideStatus] = useState('CLEARED');
  const [overrideReason, setOverrideReason] = useState('');

  const { data: student } = useQuery({
    queryKey: ['admin-student', studentId],
    queryFn: () => getStudentDetail(studentId),
  });
  const { data, isLoading } = useQuery({
    queryKey: ['admin-student-levels', studentId, courseId],
    queryFn: () => getStudentCourseLevels(studentId, courseId),
  });

  const studentNameResolved = studentName || student?.fullName;
  const levels = data?.levels || [];
  const history = data?.history || [];

  const overrideMutation = useMutation({
    mutationFn: () =>
      setStudentLevelStatus(studentId, courseId, overrideTarget.levelId, {
        status: overrideStatus,
        reason: overrideReason,
      }),
    onSuccess: () => {
      toast.success('Level status updated');
      setOverrideStatus('CLEARED');
      setOverrideReason('');
      setOverrideTarget(null);
      queryClient.invalidateQueries({ queryKey: ['admin-student-levels', studentId, courseId] });
      queryClient.invalidateQueries({ queryKey: ['admin-student-courses', studentId] });
      // The list's status filter / badges were left stale by the override.
      queryClient.invalidateQueries({ queryKey: ['admin-students'] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to update level status'),
  });

  return (
    <>
      <PageHeader
        eyebrow="Student Management"
        icon={Layers}
        title={data?.courseTitle || 'Course Progression'}
        subtitle={`${studentNameResolved || student?.fullName || 'Student'} · level-wise progression & history`}
        actions={
          <Button variant="secondary" onClick={onBack}>
            <ArrowLeft className="h-4 w-4" /> Back to Courses
          </Button>
        }
      />

      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden mb-6">
        <div className="px-6 py-4 border-b border-gray-100">
          <h2 className="text-base font-semibold text-gray-900 flex items-center gap-2">
            <Layers className="h-4 w-4 text-indigo-500" /> Level Progression
          </h2>
          <p className="text-xs text-gray-500 mt-0.5">
            Canonical status (Cleared / Not Cleared / Blocked) drives access. Locked is an access state and cannot be written.
          </p>
        </div>

        {isLoading ? (
          <div className="p-8"><LoadingSpinner message="Loading levels..." size="sm" /></div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full">
              <thead className="bg-gray-50 border-b border-gray-100">
                <tr>
                  <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Level</th>
                  <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Status</th>
                  <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Attempts</th>
                  <th className="text-left px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Completed At</th>
                  <th className="text-right px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Override</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-50">
                {(levels || []).map((level) => (
                  <tr key={level.levelId} className="hover:bg-gray-50/50 transition-colors">
                    <td className="px-6 py-3.5">
                      <div className="flex items-center gap-3">
                        <div className="h-9 w-9 rounded-lg bg-indigo-50 flex items-center justify-center text-sm font-bold text-indigo-600 shrink-0">
                          {String(level.levelNumber).padStart(2, '0')}
                        </div>
                        <div className="min-w-0">
                          <p className="text-sm font-medium text-gray-900 truncate">{level.title}</p>
                          <p className="text-xs text-gray-500">Level {level.levelNumber}</p>
                        </div>
                      </div>
                    </td>
                    <td className="px-6 py-3.5">
                      <LevelStatusBadge
                        progressStatus={level.progressStatus}
                        levelStatus={level.levelStatus}
                        locked={level.locked}
                      />
                    </td>
                    <td className="px-6 py-3.5">
                      <span className="inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-semibold bg-gray-100 text-gray-800">
                        {level.totalAttemptCount ?? level.attemptCount ?? 0}
                      </span>
                    </td>
                    <td className="px-6 py-3.5 text-sm text-gray-500">
                      {level.completedAt ? formatISTDateTime(level.completedAt) : '—'}
                    </td>
                    <td className="px-6 py-3.5 text-right">
                      <Button
                        size="sm"
                        variant="secondary"
                        onClick={() => {
                          setOverrideTarget(level);
                          setOverrideStatus(level.progressStatus === 'BLOCKED' ? 'BLOCKED' : 'CLEARED');
                          setOverrideReason('');
                        }}
                      >
                        Set status
                      </Button>
                    </td>
                  </tr>
                ))}
                {levels.length === 0 && (
                  <tr>
                    <td colSpan={4} className="px-6 py-12 text-center">
                      <Layers className="h-10 w-10 mx-auto text-gray-300 mb-3" />
                      <p className="text-sm font-medium text-gray-500">No levels configured for this course.</p>
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Status history */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
        <div className="px-6 py-4 border-b border-gray-100 flex items-center gap-2">
          <History className="h-4 w-4 text-indigo-500" />
          <h2 className="text-base font-semibold text-gray-900">Status History</h2>
        </div>
        {history.length === 0 ? (
          <div className="p-8 text-center">
            <History className="h-8 w-8 mx-auto text-gray-300 mb-2" />
            <p className="text-sm text-gray-500">No status changes recorded yet.</p>
          </div>
        ) : (
          <div className="divide-y divide-gray-50">
            {history.map((h) => {
              const src = SOURCE_CONFIG[h.changeSource] || SOURCE_CONFIG.SYSTEM;
              return (
                <div key={h.historyId} className="px-6 py-3.5 flex items-start gap-3">
                  <div className="mt-0.5">
                    <Badge variant={src.variant}>{src.label}</Badge>
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="text-sm text-gray-800">
                      <span className="font-semibold">{h.newStatus}</span>
                      {h.previousStatus && h.previousStatus !== h.newStatus && (
                        <span className="text-gray-400"> (was {h.previousStatus})</span>
                      )}
                    </p>
                    {h.reason && <p className="text-xs text-gray-500 mt-0.5">{h.reason}</p>}
                    <p className="text-[11px] text-gray-400 mt-0.5">{formatISTDateTime(h.createdAt)}</p>
                  </div>
                  <span className="text-xs text-gray-400">{h.changedBy || 'System'}</span>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Override dialog */}
      <ConfirmDialog
        isOpen={!!overrideTarget}
        onClose={() => setOverrideTarget(null)}
        onConfirm={async () => {
          if (!overrideReason.trim()) {
            toast.error('A reason is required for the override');
            return;
          }
          await overrideMutation.mutateAsync();
        }}
        title={`Set status for "${overrideTarget?.title || ''}"`}
        message={
          <div className="space-y-3 pt-1">
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1.5">Canonical status</label>
              <select
                value={overrideStatus}
                onChange={(e) => setOverrideStatus(e.target.value)}
                className="w-full border border-gray-200 rounded-xl px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
              >
                <option value="CLEARED">Cleared</option>
                <option value="NOT_CLEARED">Not Cleared</option>
                <option value="BLOCKED">Blocked</option>
              </select>
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1.5">Reason (recorded in audit history)</label>
              <textarea
                value={overrideReason}
                onChange={(e) => setOverrideReason(e.target.value)}
                rows={2}
                className="w-full border border-gray-200 rounded-xl px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
                placeholder="e.g. Instructor confirmed a violation; manual clearing decision..."
              />
            </div>
            <p className="text-xs text-gray-500">
              This is a confirmed, audited decision. Raw proctoring violations never auto-block a level.
            </p>
          </div>
        }
        confirmLabel="Apply"
        variant="primary"
      />
    </>
  );
}

// ─── PAGE ENTRY ────────────────────────────────────────────
export default function StudentManagementPage() {
  const { studentId, courseId } = useParams();
  const navigate = useNavigate();

  const toStudent = (sid) => navigate(`/admin/student-management/${sid}`);
  const toLevels = (sid, cid) => navigate(`/admin/student-management/${sid}/courses/${cid}`);

  // Nested drill-down via URL params (list → student → course).
  if (courseId && studentId) {
    return (
      <div className="animate-fadeIn">
        <CourseLevels studentId={studentId} courseId={courseId} onBack={() => toStudent(studentId)} />
      </div>
    );
  }

  if (studentId) {
    return (
      <div className="animate-fadeIn">
        <StudentCourses
          studentId={studentId}
          onBack={() => navigate('/admin/student-management')}
          onSelectCourse={(cid) => toLevels(studentId, cid)}
        />
      </div>
    );
  }

  return (
    <div className="animate-fadeIn">
      <StudentsList onSelectStudent={toStudent} />
    </div>
  );
}