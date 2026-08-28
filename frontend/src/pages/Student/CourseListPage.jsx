import { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { Users, PlayCircle, UserPlus, UserMinus, CheckCircle2, BookOpen, ChevronRight } from 'lucide-react';
import api from '../../lib/axios';
import { toast } from 'react-hot-toast';
import EmptyState from '../../components/ui/EmptyState';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import CourseCard from '../../components/common/CourseCard';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import PageHeader from '../../components/common/PageHeader';
import Button, { buttonVariants } from '../../components/ui/Button';
import { cn } from '../../lib/utils';

export default function CourseListPage() {
  const [confirmUnenrollId, setConfirmUnenrollId] = useState(null);
  const queryClient = useQueryClient();

  const { data: courses, isLoading, isError } = useQuery({
    queryKey: ['available-courses'],
    queryFn: async () => { const res = await api.get('/student/available-courses'); return res.data; },
  });

  const enrollments = courses?.filter(c => c.enrolled) || [];

  const enrolledIds = new Set((enrollments || []).map(e => e.courseId || e.course?.courseId));

  const enrollMutation = useMutation({
    mutationFn: (courseId) => api.post(`/courses/${courseId}/enroll`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['available-courses'] });
      queryClient.invalidateQueries({ queryKey: ['my-courses'] });
      queryClient.invalidateQueries({ queryKey: ['my-enrollments'] });
      toast.success('Enrolled successfully!');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to enroll'),
  });

  const unenrollMutation = useMutation({
    mutationFn: (courseId) => api.delete(`/courses/${courseId}/enroll`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['available-courses'] });
      queryClient.invalidateQueries({ queryKey: ['my-courses'] });
      queryClient.invalidateQueries({ queryKey: ['my-enrollments'] });
      toast.success('Unenrolled');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to unenroll'),
  });

  if (isLoading) return <LoadingSpinner message="Loading courses..." className="h-64" />;

  if (isError) {
    return <div className="p-8 text-center text-red-500">Unable to load courses. Please try again later.</div>;
  }

  const courseList = courses ?? [];

  return (
    <div className="animate-fadeIn">
      <PageHeader
        variant="hero"
        eyebrow="Discover"
        icon={BookOpen}
        title="Available Courses"
        subtitle="Enroll in a course to start your learning journey."
        backTo="/student/dashboard"
        backLabel="Dashboard"
        actions={
          <Link
            to="/student/my-courses"
            className="inline-flex items-center gap-2 text-sm font-semibold text-white bg-white/15 hover:bg-white/25 px-4 py-2.5 rounded-xl backdrop-blur-sm ring-1 ring-white/20 transition-all"
          >
            My Courses <ChevronRight className="h-4 w-4" />
          </Link>
        }
      />

      {courseList.length === 0 ? (
        <EmptyState icon={BookOpen} title="No courses available" description="Courses will appear here once they are created." />
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-6">
          {courseList.map((course) => {
            const isEnrolled = enrolledIds.has(course.courseId);
            return (
              <CourseCard
                key={course.courseId}
                course={course}
                meta={
                  <div className="flex items-center gap-2 text-xs text-gray-400">
                    <Users className="h-3.5 w-3.5 text-gray-300" />
                    <span className="font-medium text-gray-500">By {course.instructorName || 'Instructor'}</span>
                    {course.totalLevels > 0 && (
                      <span className="text-gray-500">• {course.totalLevels} levels</span>
                    )}
                    {isEnrolled && (
                      <span className="flex items-center text-emerald-600 ml-auto font-medium">
                        <CheckCircle2 className="h-3.5 w-3.5 mr-1" /> Enrolled
                      </span>
                    )}
                  </div>
                }
                footer={
                  <div className="flex gap-2">
                    {isEnrolled ? (
                      <>
                        <Link
                          to={`/student/courses/${course.courseId}`}
                          className={cn(buttonVariants({ size: 'md' }), 'flex-1')}
                        >
                          <PlayCircle className="h-4 w-4" />
                          Continue
                        </Link>
                        <Button
                          variant="secondary"
                          onClick={() => setConfirmUnenrollId(course.courseId)}
                          aria-label="Unenroll"
                        >
                          <UserMinus className="h-4 w-4" />
                        </Button>
                      </>
                    ) : (
                      <Button
                        variant="success"
                        className="w-full"
                        onClick={() => enrollMutation.mutate(course.courseId)}
                        loading={enrollMutation.isPending}
                      >
                        <UserPlus className="h-4 w-4" />
                        Enroll Now
                      </Button>
                    )}
                  </div>
                }
              />
            );
          })}
        </div>
      )}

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
