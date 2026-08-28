import { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { BookOpen, Layers, ChevronRight } from 'lucide-react';
import toast from 'react-hot-toast';
import api from '../../lib/axios';
import EmptyState from '../../components/ui/EmptyState';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import PageHeader from '../../components/common/PageHeader';
import Badge from '../../components/ui/Badge';

export default function MyCoursesPage() {
  const queryClient = useQueryClient();
  const [deletingCourse, setDeletingCourse] = useState(null);

  const { data: courses, isLoading, isError } = useQuery({
    queryKey: ['instructor-courses'],
    queryFn: async () => {
      const response = await api.get('/courses/mine');
      return response.data;
    },
  });

  // Fetch level counts for each course
  const { data: levelCounts = {} } = useQuery({
    queryKey: ['instructor-course-level-counts', courses?.map(c => c.courseId).join(',')],
    queryFn: async () => {
      const counts = {};
      if (!courses) return counts;
      await Promise.all(
        courses.map(async (c) => {
          try {
            const res = await api.get(`/instructor/levels/courses/${c.courseId}`);
            counts[c.courseId] = Array.isArray(res.data) ? res.data.length : 0;
          } catch {
            counts[c.courseId] = 0;
          }
        })
      );
      return counts;
    },
    enabled: !!courses && courses.length > 0,
  });

  const deleteMutation = useMutation({
    mutationFn: async (courseId) => {
      await api.delete(`/courses/${courseId}`);
    },
    onSuccess: () => {
      toast.success('Course deleted');
      queryClient.invalidateQueries({ queryKey: ['instructor-courses'] });
      setDeletingCourse(null);
    },
    onError: (error) => {
      toast.error(error.response?.data?.message || 'Failed to delete course');
    },
  });

  if (isLoading) return <LoadingSpinner message="Loading courses..." className="h-64" />;

  if (isError) {
    return (
      <div className="text-center py-12">
        <p className="text-red-500">Failed to load courses. Please try again.</p>
      </div>
    );
  }

  return (
    <div className="space-y-8">
      <PageHeader
        variant="hero"
        eyebrow="Instructor Workspace"
        icon={BookOpen}
        title="My Courses"
        subtitle="Manage the courses assigned to you. Select a course to view its level structure and manage content."
      />

      {courses?.length === 0 ? (
        <EmptyState
          icon={BookOpen}
          title="No courses assigned yet"
          description="Courses are created and assigned to you by an administrator. Once assigned, you can manage their content here."
        />
      ) : (
        <div className="space-y-3">
          {courses?.map((course) => (
            <Link
              key={course.courseId}
              to={`/instructor/courses/${course.courseId}`}
              className="group block bg-white rounded-2xl border border-gray-200 shadow-sm hover:shadow-md hover:border-indigo-200 transition-all overflow-hidden"
            >
              <div className="flex items-center gap-4 p-5">
                <div className="h-12 w-12 rounded-xl bg-indigo-50 flex items-center justify-center shrink-0 group-hover:bg-indigo-100 transition-colors">
                  <BookOpen className="h-6 w-6 text-indigo-600" />
                </div>
                <div className="flex-1 min-w-0">
                  <h3 className="text-base font-semibold text-gray-900 group-hover:text-indigo-600 transition-colors">
                    {course.title}
                  </h3>
                  {course.description && (
                    <p className="text-xs text-gray-500 mt-0.5 truncate max-w-lg">{course.description}</p>
                  )}
                  <div className="flex items-center gap-3 mt-1.5">
                    {course.category && <Badge variant="blue">{course.category}</Badge>}
                    <span className="text-xs text-gray-400 flex items-center gap-1">
                      <Layers className="h-3 w-3" />
                      {levelCounts[course.courseId] ?? '—'} level{(levelCounts[course.courseId] ?? 0) !== 1 ? 's' : ''}
                    </span>
                    <span className="text-xs text-gray-400">
                      Created {new Date(course.createdAt).toLocaleDateString('en-US', { year: 'numeric', month: 'short', day: 'numeric', timeZone: 'Asia/Kolkata' })}
                    </span>
                  </div>
                </div>
                <ChevronRight className="h-5 w-5 text-gray-300 group-hover:text-indigo-500 transition-colors shrink-0" />
              </div>
            </Link>
          ))}
        </div>
      )}

      {deletingCourse && (
        <ConfirmDialog
          isOpen
          onClose={() => setDeletingCourse(null)}
          onConfirm={() => deleteMutation.mutate(deletingCourse.courseId)}
          title="Delete Course"
          message={
            <p>
              Are you sure you want to delete &ldquo;<span className="font-semibold">{deletingCourse.title}</span>&rdquo;?
              This will remove all modules, lessons, and levels. This action cannot be undone.
            </p>
          }
          confirmLabel="Delete Course"
          confirmingLabel="Deleting..."
          variant="danger"
        />
      )}
    </div>
  );
}
