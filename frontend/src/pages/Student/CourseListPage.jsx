import { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { BookOpen, Users, PlayCircle, UserPlus, UserMinus, CheckCircle } from 'lucide-react';
import api from '../../lib/axios';
import { toast } from 'react-hot-toast';
import EmptyState from '../../components/ui/EmptyState';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import CourseCard from '../../components/common/CourseCard';
import ConfirmDialog from '../../components/common/ConfirmDialog';

export default function CourseListPage() {
  const [confirmUnenrollId, setConfirmUnenrollId] = useState(null);
  const queryClient = useQueryClient();

  const { data: courses, isLoading, isError } = useQuery({
    queryKey: ['all-courses'],
    queryFn: async () => { const res = await api.get('/courses'); return res.data; },
  });

  const { data: enrollments } = useQuery({
    queryKey: ['my-enrollments'],
    queryFn: async () => { const res = await api.get('/courses/my-enrollments'); return res.data; },
  });

  const enrolledIds = new Set((enrollments || []).map(e => e.course?.courseId));

  const enrollMutation = useMutation({
    mutationFn: (courseId) => api.post(`/courses/${courseId}/enroll`),
    onSuccess: () => { queryClient.invalidateQueries({ queryKey: ['my-enrollments'] }); toast.success('Enrolled successfully!'); },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to enroll'),
  });

  const unenrollMutation = useMutation({
    mutationFn: (courseId) => api.delete(`/courses/${courseId}/enroll`),
    onSuccess: () => { queryClient.invalidateQueries({ queryKey: ['my-enrollments'] }); toast.success('Unenrolled'); },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to unenroll'),
  });

  if (isLoading) return <LoadingSpinner message="Loading courses..." className="h-64" />;

  if (isError) {
    return <div className="p-8 text-center text-red-500">Unable to load courses. Please try again later.</div>;
  }

  const courseList = courses ?? [];

  return (
    <div className="min-h-screen bg-gray-50">
      <header className="bg-white border-b border-gray-200">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8">
          <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-4">
            <div>
              <h1 className="text-3xl font-bold text-gray-900">Explore Courses</h1>
              <p className="mt-1 text-gray-500">Enroll in a course to start learning.</p>
            </div>
            <Link to="/student/dashboard" className="text-sm text-blue-600 hover:text-blue-800 font-medium">
              &larr; Dashboard
            </Link>
          </div>
        </div>
      </header>

      <main className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8">
        {courseList.length === 0 ? (
          <EmptyState icon={BookOpen} title="No courses available" description="Courses will appear here once they are created." />
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
            {courseList.map((course) => {
              const isEnrolled = enrolledIds.has(course.courseId);
              return (
                <CourseCard
                  key={course.courseId}
                  course={course}
                  meta={
                    <div className="mt-4 flex items-center gap-2 text-xs text-gray-400">
                      <Users className="h-3.5 w-3.5" />
                      <span>By {course.instructor?.fullName || 'Instructor'}</span>
                      {isEnrolled && (
                        <span className="flex items-center text-green-600 ml-2">
                          <CheckCircle className="h-3.5 w-3.5 mr-1" /> Enrolled
                        </span>
                      )}
                    </div>
                  }
                  footer={
                    <div className="flex gap-2">
                      {isEnrolled ? (
                        <>
                          <Link
                            to={`/student/courses/${course.courseId}/learn`}
                            className="flex-1 inline-flex items-center justify-center px-4 py-2.5 bg-blue-600 text-white rounded-lg hover:bg-blue-700 transition-colors text-sm font-medium"
                          >
                            <PlayCircle className="h-4 w-4 mr-2" />
                            Start Learning
                          </Link>
                          <button
                            onClick={() => setConfirmUnenrollId(course.courseId)}
                            className="inline-flex items-center px-3 py-2.5 border border-gray-300 text-gray-600 rounded-lg hover:bg-gray-50 transition-colors text-sm"
                          >
                            <UserMinus className="h-4 w-4" />
                          </button>
                        </>
                      ) : (
                        <button
                          onClick={() => enrollMutation.mutate(course.courseId)}
                          className="w-full inline-flex items-center justify-center px-4 py-2.5 bg-green-600 text-white rounded-lg hover:bg-green-700 transition-colors text-sm font-medium"
                        >
                          <UserPlus className="h-4 w-4 mr-2" />
                          Enroll Now
                        </button>
                      )}
                    </div>
                  }
                />
              );
            })}
          </div>
        )}
      </main>

      <ConfirmDialog
        isOpen={!!confirmUnenrollId}
        onClose={() => setConfirmUnenrollId(null)}
        onConfirm={async () => {
          const id = confirmUnenrollId;
          setConfirmUnenrollId(null);
          unenrollMutation.mutate(id);
        }}
        title="Unenroll from Course"
        message="Are you sure you want to unenroll from this course? You can re-enroll later."
        confirmLabel="Unenroll"
        variant="danger"
      />
    </div>
  );
}
