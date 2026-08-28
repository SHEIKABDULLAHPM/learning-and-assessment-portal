import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { toast } from 'react-hot-toast';
import { GraduationCap, UserPlus, RefreshCw, Trash2, ChevronRight, Layers } from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import Button from '../../components/ui/Button';

import { formatISTDateTime } from '../../lib/utils';
import {
  getAdminCourses,
  getAllUsers,
  getCourseEnrollments,
  enrollStudent,
  unenrollStudent,
  getCourseLevels,
} from '../../features/admin/adminService';

export default function EnrollmentManagementPage() {
  const queryClient = useQueryClient();
  const [selectedCourse, setSelectedCourse] = useState('');
  const [selectedLevel, setSelectedLevel] = useState('');
  const [selectedStudent, setSelectedStudent] = useState('');
  const [confirmDialog, setConfirmDialog] = useState(null);

  // Fetch levels when a course is selected
  const { data: levels = [], isLoading: loadingLevels } = useQuery({
    queryKey: ['admin-course-levels', selectedCourse],
    queryFn: () => getCourseLevels(selectedCourse),
    enabled: !!selectedCourse,
  });

  const { data: courses = [], isLoading: loadingCourses } = useQuery({
    queryKey: ['admin-courses'],
    queryFn: getAdminCourses,
  });

  const { data: usersData, isLoading: loadingUsers } = useQuery({
    queryKey: ['admin-users-for-enrollment'],
    queryFn: () => getAllUsers({ size: 1000 }),
  });

  const students = (usersData?.content || usersData || []).filter((u) => u.role === 'STUDENT');

  const { data: enrollments = [], isLoading: loadingEnrollments, refetch: refetchEnrollments } = useQuery({
    queryKey: ['admin-enrollments', selectedCourse],
    queryFn: () => getCourseEnrollments(selectedCourse),
    enabled: !!selectedCourse,
  });

  const enrollMutation = useMutation({
    mutationFn: () => enrollStudent(selectedCourse, selectedStudent),
    onSuccess: () => {
      toast.success('Student enrolled');
      setSelectedStudent('');
      refetchEnrollments();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to enroll'),
  });

  const unenrollMutation = useMutation({
    mutationFn: ({ courseId, studentId }) => unenrollStudent(courseId, studentId),
    onSuccess: () => {
      toast.success('Student unenrolled');
      refetchEnrollments();
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to unenroll'),
  });

  if (loadingCourses || loadingUsers) return <LoadingSpinner message="Loading enrollments..." className="h-64" />;

  const selectedCourseName = courses.find((c) => c.courseId === Number(selectedCourse))?.title;
  const selectedLevelName = levels.find((l) => String(l.levelId) === String(selectedLevel))?.title;

  return (
    <div>
      <PageHeader
        title="Enrollments"
        subtitle="Manage student enrollments in courses"
        variant="hero"
        eyebrow="Enrollment Management"
        icon={GraduationCap}
        actions={
          <Button variant="secondary" onClick={() => queryClient.invalidateQueries({ queryKey: ['admin-courses'] })}>
            <RefreshCw className="h-4 w-4" /> Refresh
          </Button>
        }
      />

      {/* Enroll Student Form */}
      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm p-6 mb-6">
        <h2 className="text-base font-semibold text-gray-900 mb-4">Enroll Student</h2>
        <div className="flex flex-col sm:flex-row gap-3 items-end">
          <div className="flex-1 w-full">
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Course</label>
            <select
              value={selectedCourse}
              onChange={(e) => {
                setSelectedCourse(e.target.value);
                setSelectedLevel('');
              }}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            >
              <option value="">Select course...</option>
              {courses.map((c) => (
                <option key={c.courseId} value={c.courseId}>{c.title}</option>
              ))}
            </select>
          </div>
          <div className="flex-1 w-full">
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Level</label>
            <select
              value={selectedLevel}
              onChange={(e) => setSelectedLevel(e.target.value)}
              disabled={!selectedCourse || loadingLevels}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all disabled:opacity-50"
            >
              <option value="">All levels</option>
              {levels.map((l) => (
                <option key={l.levelId} value={l.levelId}>Level {l.levelNumber} — {l.title}</option>
              ))}
            </select>
          </div>
          <div className="flex-1 w-full">
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Student</label>
            <select
              value={selectedStudent}
              onChange={(e) => setSelectedStudent(e.target.value)}
              className="w-full border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all"
            >
              <option value="">Select student...</option>
              {students.map((s) => (
                <option key={s.userId} value={s.userId}>{s.fullName} ({s.email})</option>
              ))}
            </select>
          </div>
          <Button
            onClick={() => enrollMutation.mutate()}
            disabled={!selectedCourse || !selectedStudent}
            loading={enrollMutation.isPending}
          >
            <UserPlus className="h-4 w-4" /> Enroll
          </Button>
        </div>
      </div>

      {/* Breadcrumb when course + level selected */}
      {selectedCourse && (
        <div className="flex items-center gap-2 text-sm text-gray-500 mb-4 flex-wrap">
          <Link to="/admin/courses" className="hover:text-indigo-600 transition-colors">Courses</Link>
          <ChevronRight className="h-3.5 w-3.5 shrink-0" />
          <span className="text-gray-900 font-medium">{selectedCourseName}</span>
          {selectedLevel && (
            <>
              <ChevronRight className="h-3.5 w-3.5 shrink-0" />
              <Layers className="h-3.5 w-3.5 text-gray-400" />
              <span className="text-gray-900 font-medium">Level {selectedLevelName}</span>
            </>
          )}
        </div>
      )}

      {/* Enrolled Students List */}
      {selectedCourse && (
        <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-100">
            <h2 className="text-base font-semibold text-gray-900">
              Enrolled Students — {selectedCourseName}{selectedLevelName ? ` / Level ${selectedLevelName}` : ''}
            </h2>
            <p className="text-xs text-gray-500 mt-0.5">
              {enrollments.length} student{enrollments.length !== 1 ? 's' : ''} enrolled
            </p>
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
                    <th className="text-right px-6 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wider">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-gray-50">
                  {enrollments.map((enrollment) => (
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
                      <td className="px-6 py-3.5 text-right">
                        <button
                          onClick={() => setConfirmDialog({
                            title: `Unenroll ${enrollment.student?.fullName}?`,
                            message: `This will remove the student from this course. Their progress data will be preserved.`,
                            courseId: selectedCourse,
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
                  {enrollments.length === 0 && (
                    <tr>
                      <td colSpan={4} className="px-6 py-12 text-center">
                        <GraduationCap className="h-10 w-10 mx-auto text-gray-300 mb-3" />
                        <p className="text-sm font-medium text-gray-500">No students enrolled in this course.</p>
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      {!selectedCourse && (
        <div className="bg-white rounded-2xl border border-gray-200 p-12 text-center">
          <GraduationCap className="h-12 w-12 mx-auto text-gray-300 mb-3" />
          <h3 className="text-base font-semibold text-gray-700">Select a course</h3>
          <p className="text-sm text-gray-500 mt-1">Choose a course above to view and manage enrollments.</p>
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
