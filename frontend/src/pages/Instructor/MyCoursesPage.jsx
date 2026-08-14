import { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { BookOpen, Edit, Trash2, Settings } from 'lucide-react';
import toast from 'react-hot-toast';
import api from '../../lib/axios';
import EmptyState from '../../components/ui/EmptyState';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import CourseCard from '../../components/common/CourseCard';
import PageHeader from '../../components/common/PageHeader';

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

  const deleteMutation = useMutation({
    mutationFn: async (courseId) => {
      await api.delete(`/courses/${courseId}`);
    },
    onSuccess: () => {
      toast.success('Course deleted');
      queryClient.invalidateQueries({ queryKey: ['instructor-courses'] });
      queryClient.invalidateQueries({ queryKey: ['instructor-dashboard-stats'] });
      setDeletingCourse(null);
    },
    onError: (error) => {
      toast.error(error.response?.data?.message || 'Failed to delete course');
    },
  });

  const handleDelete = async () => {
    deleteMutation.mutate(deletingCourse.courseId);
  };

  if (isLoading) {
    return <LoadingSpinner message="Loading courses..." className="h-64" />;
  }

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
        eyebrow="Curriculum"
        icon={BookOpen}
        title="My Courses"
        subtitle="Manage the curriculum and content of the courses assigned to you."
      />

      {courses?.length === 0 ? (
        <EmptyState
          icon={BookOpen}
          title="No courses assigned yet"
          description="Courses are created and assigned to you by an administrator. Once assigned, you can manage their content here."
        />
      ) : (
        <div className="grid grid-cols-1 gap-6 sm:grid-cols-2 xl:grid-cols-3">
          {courses?.map((course) => (
            <CourseCard
              key={course.courseId}
              course={course}
              meta={
                <div className="mt-3 text-xs text-gray-400">
                  Created {new Date(course.createdAt).toLocaleDateString()}
                </div>
              }
              footer={
                <div className="flex items-center justify-between w-full">
                  <Link
                    to={`/instructor/courses/${course.courseId}`}
                    className="inline-flex items-center text-sm font-medium text-indigo-600 hover:text-indigo-800 transition-colors"
                  >
                    <Settings className="h-3.5 w-3.5 mr-1.5" />
                    Manage
                  </Link>
                  <div className="flex items-center gap-2">
                    <Link
                      to={`/instructor/edit-course/${course.courseId}`}
                      className="p-2 rounded-lg text-gray-400 hover:text-indigo-600 hover:bg-indigo-50 transition-colors"
                      title="Edit Settings"
                    >
                      <Edit className="h-4 w-4" />
                    </Link>
                    <button
                      onClick={() => setDeletingCourse(course)}
                      className="p-2 rounded-lg text-gray-400 hover:text-red-600 hover:bg-red-50 transition-colors"
                      title="Delete Course"
                      disabled={deleteMutation.isPending}
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>
              }
            />
          ))}
        </div>
      )}

      {/* Delete Confirmation */}
      {deletingCourse && (
        <ConfirmDialog
          isOpen
          onClose={() => setDeletingCourse(null)}
          onConfirm={handleDelete}
          title="Delete Course"
          message={
            <p>
              Are you sure you want to delete &ldquo;<span className="font-semibold">{deletingCourse.title}</span>&rdquo;?
              This will remove all modules and lessons. This action cannot be undone.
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
