import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { BookOpen, Users, TrendingUp, PlusCircle } from 'lucide-react';
import StatCard from '../../components/common/StatCard';
import api from '../../lib/axios';

export default function InstructorDashboard() {
  const { data: courses } = useQuery({
    queryKey: ['my-courses'],
    queryFn: () => api.get('/courses/mine').then(r => r.data),
  });
  const courseList = Array.isArray(courses) ? courses : [];
  const published = courseList.filter(c => c.status === 'PUBLISHED').length;
  const drafts = courseList.filter(c => c.status === 'DRAFT').length;

  const { data: instructorStats } = useQuery({
    queryKey: ['instructor-dashboard-stats'],
    queryFn: () => api.get('/instructor/dashboard/stats').then(r => r.data),
  });

  const stats = [
    { label: 'Total Courses', value: String(courseList.length), icon: BookOpen, color: 'bg-blue-500' },
    { label: 'Total Students', value: String(instructorStats?.totalStudents ?? '—'), icon: Users, color: 'bg-green-500' },
    { label: 'Published', value: String(published), icon: TrendingUp, color: 'bg-purple-500' },
    { label: 'Drafts', value: String(drafts), icon: BookOpen, color: 'bg-yellow-500' },
  ];

  return (
    <div>
      {/* Page Header */}
      <div className="mb-8">
        <h1 className="text-3xl font-bold text-gray-900">Dashboard</h1>
        <p className="mt-1 text-gray-500">Welcome back! Here's an overview of your courses.</p>
      </div>

      {/* Stats Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-6 mb-8">
        {stats.map((stat, index) => (
          <StatCard key={index} label={stat.label} value={stat.value} icon={stat.icon} color={stat.color} />
        ))}
      </div>

      {/* Quick Actions */}
      <div className="bg-white rounded-xl shadow-sm border border-gray-200 mb-8">
        <div className="px-6 py-4 border-b border-gray-100">
          <h2 className="text-lg font-semibold text-gray-900">Quick Actions</h2>
        </div>
        <div className="p-6">
          <div className="flex flex-wrap gap-4">
            <Link
              to="/instructor/create-course"
              className="inline-flex items-center px-4 py-2.5 text-sm font-medium rounded-lg text-white bg-blue-600 hover:bg-blue-700 transition-colors"
            >
              <PlusCircle className="h-4 w-4 mr-2" />
              Create New Course
            </Link>
            <Link
              to="/instructor/courses"
              className="inline-flex items-center px-4 py-2.5 text-sm font-medium rounded-lg text-gray-700 border border-gray-300 bg-white hover:bg-gray-50 transition-colors"
            >
              <BookOpen className="h-4 w-4 mr-2" />
              View My Courses
            </Link>
          </div>
        </div>
      </div>

      {/* Recent Courses */}
      <div className="bg-white rounded-xl shadow-sm border border-gray-200">
        <div className="px-6 py-4 border-b border-gray-100">
          <h2 className="text-lg font-semibold text-gray-900">Recent Courses</h2>
        </div>
        <div className="p-6">
          {courseList.length === 0 ? (
            <div className="text-center py-8 text-gray-500">
              <BookOpen className="h-12 w-12 mx-auto text-gray-400 mb-4" />
              <p>You haven't created any courses yet.</p>
              <Link
                to="/instructor/create-course"
                className="inline-block mt-4 text-blue-600 hover:text-blue-500 font-medium"
              >
                Create Your First Course →
              </Link>
            </div>
          ) : (
            <ul className="divide-y divide-gray-100">
              {courseList.slice(0, 5).map(course => (
                <li key={course.courseId} className="py-3 flex items-center justify-between">
                  <div>
                    <p className="font-medium text-gray-900">{course.title}</p>
                    <p className="text-sm text-gray-500">{course.status}</p>
                  </div>
                  <Link
                    to={`/instructor/courses/${course.courseId}`}
                    className="text-sm text-blue-600 hover:text-blue-500"
                  >
                    Manage
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>
    </div>
  );
}
