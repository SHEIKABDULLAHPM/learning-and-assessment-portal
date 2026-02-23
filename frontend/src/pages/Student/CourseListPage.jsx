import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { BookOpen, Users, PlayCircle } from 'lucide-react';
import api from '../../lib/axios';
import Badge from '../../components/ui/Badge';
import EmptyState from '../../components/ui/EmptyState';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import CourseCard from '../../components/common/CourseCard';

export default function CourseListPage() {
  const { data: courses, isLoading, isError } = useQuery({
    queryKey: ['all-courses'],
    queryFn: async () => {
      const res = await api.get('/courses');
      return res.data;
    },
  });

  if (isLoading) {
    return <LoadingSpinner message="Loading courses..." className="h-64" />;
  }

  if (isError) {
    return (
      <div className="p-8 text-center text-red-500">
        Unable to load courses. Please try again later.
      </div>
    );
  }

  const courseList = courses ?? [];

  return (
    <div className="min-h-screen bg-gray-50">
      {/* Header */}
      <header className="bg-white border-b border-gray-200">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8">
          <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-4">
            <div>
              <h1 className="text-3xl font-bold text-gray-900">Explore Courses</h1>
              <p className="mt-1 text-gray-500">Browse and start learning from our collection of courses.</p>
            </div>
            <Link
              to="/student/dashboard"
              className="text-sm text-blue-600 hover:text-blue-800 font-medium"
            >
              &larr; Dashboard
            </Link>
          </div>
        </div>
      </header>

      <main className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8">
        {courseList.length === 0 ? (
          <EmptyState
            icon={BookOpen}
            title="No courses available"
            description="Courses will appear here once instructors publish them."
          />
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
            {courseList.map((course) => (
              <CourseCard
                key={course.courseId}
                course={course}
                badge={<Badge variant="purple">{course.category || 'General'}</Badge>}
                meta={
                  <div className="mt-4 flex items-center gap-2 text-xs text-gray-400">
                    <Users className="h-3.5 w-3.5" />
                    <span>By {course.instructor?.fullName || 'Instructor'}</span>
                  </div>
                }
                footer={
                  <Link
                    to={`/student/courses/${course.courseId}/learn`}
                    className="w-full inline-flex items-center justify-center px-4 py-2.5 bg-blue-600 text-white rounded-lg hover:bg-blue-700 transition-colors text-sm font-medium"
                  >
                    <PlayCircle className="h-4 w-4 mr-2" />
                    Start Learning
                  </Link>
                }
              />
            ))}
          </div>
        )}
      </main>
    </div>
  );
}
