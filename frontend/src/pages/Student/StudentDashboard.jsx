import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { BookOpen, GraduationCap, Award, Clock } from 'lucide-react';
import StatCard from '../../components/common/StatCard';
import api from '../../lib/axios';

export default function StudentDashboard() {
  const { data: enrollments } = useQuery({
    queryKey: ['my-enrollments'],
    queryFn: () => api.get('/courses/my-enrollments').then(r => r.data),
  });
  const enrollmentList = Array.isArray(enrollments) ? enrollments : [];
  const enrolledCourseIds = enrollmentList.map(e => e.course?.courseId || e.courseId).filter(Boolean);

  const { data: slots } = useQuery({
    queryKey: ['my-slots'],
    queryFn: () => api.get('/assessments/my-slots').then(r => r.data),
  });
  const slotList = Array.isArray(slots) ? slots : [];
  const completedAssessments = slotList.filter(s => s.status === 'COMPLETED').length;

  const stats = [
    { label: 'Enrolled Courses', value: String(enrolledCourseIds.length), icon: BookOpen, color: 'bg-blue-500' },
    { label: 'Completed', value: String(completedAssessments), icon: GraduationCap, color: 'bg-green-500' },
    { label: 'Assessments Scheduled', value: String(slotList.length), icon: Clock, color: 'bg-yellow-500' },
    { label: 'Certificates', value: '0', icon: Award, color: 'bg-purple-500' },
  ];

  return (
    <div>
      {/* Page Header */}
      <div className="mb-8">
        <h1 className="text-3xl font-bold text-gray-900">Welcome back!</h1>
        <p className="mt-1 text-gray-500">Here's what's happening with your learning journey</p>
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
              to="/student/courses"
              className="inline-flex items-center px-4 py-2.5 text-sm font-medium rounded-lg text-white bg-green-600 hover:bg-green-700 transition-colors"
            >
              <BookOpen className="h-4 w-4 mr-2" />
              Browse Courses
            </Link>
          </div>
        </div>
      </div>

      {/* Continue Learning */}
      <div className="bg-white rounded-xl shadow-sm border border-gray-200">
        <div className="px-6 py-4 border-b border-gray-100">
          <h2 className="text-lg font-semibold text-gray-900">My Courses</h2>
        </div>
        <div className="p-6">
          {enrolledCourseIds.length === 0 ? (
            <div className="text-center py-8 text-gray-500">
              <GraduationCap className="h-12 w-12 mx-auto text-gray-400 mb-4" />
              <p>You haven't enrolled in any courses yet.</p>
              <Link
                to="/student/courses"
                className="inline-block mt-4 text-green-600 hover:text-green-500 font-medium"
              >
                Explore Courses →
              </Link>
            </div>
          ) : (
            <ul className="divide-y divide-gray-100">
              {enrollmentList.slice(0, 5).map(enr => (
                <li key={enr.enrollmentId || enr.course?.courseId} className="py-3 flex items-center justify-between">
                  <div>
                    <p className="font-medium text-gray-900">{enr.course?.title || `Course #${enr.courseId}`}</p>
                    <p className="text-sm text-gray-500">Enrolled</p>
                  </div>
                  <Link
                    to={`/student/courses/${enr.course?.courseId || enr.courseId}/learn`}
                    className="text-sm text-green-600 hover:text-green-500"
                  >
                    Continue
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
