import { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { Users, BookOpen, ShieldCheck, Settings, TrendingUp, GraduationCap } from 'lucide-react';
import StatCard from '../../components/common/StatCard';
import api from '../../lib/axios';
import { toast } from 'react-hot-toast';

export default function AdminDashboard() {
  const [stats, setStats] = useState([
    { label: 'Total Users', value: '—', icon: Users, color: 'bg-purple-500' },
    { label: 'Total Courses', value: '—', icon: BookOpen, color: 'bg-blue-500' },
    { label: 'Total Assessments', value: '—', icon: ShieldCheck, color: 'bg-green-500' },
    { label: 'Total Enrollments', value: '—', icon: GraduationCap, color: 'bg-orange-500' },
  ]);

  useEffect(() => {
    api.get('/admin/dashboard/stats')
      .then(res => {
        const d = res.data;
        if (d) {
          setStats([
            { label: 'Total Users', value: String(d.totalUsers ?? '—'), icon: Users, color: 'bg-purple-500' },
            { label: 'Total Courses', value: String(d.totalCourses ?? '—'), icon: BookOpen, color: 'bg-blue-500' },
            { label: 'Total Assessments', value: String(d.totalAssessments ?? '—'), icon: ShieldCheck, color: 'bg-green-500' },
            { label: 'Total Enrollments', value: String(d.totalEnrollments ?? '—'), icon: GraduationCap, color: 'bg-orange-500' },
          ]);
        }
      })
      .catch(() => toast.error('Failed to load dashboard stats'));
  }, []);

  return (
    <div>
      <div className="mb-8">
        <h1 className="text-3xl font-bold text-gray-900">Admin Dashboard</h1>
        <p className="mt-1 text-gray-500">Complete control over the entire system</p>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-6 mb-8">
        {stats.map((stat, index) => (
          <StatCard key={index} label={stat.label} value={stat.value} icon={stat.icon} color={stat.color} />
        ))}
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
        <div className="bg-white rounded-xl shadow-sm border border-gray-200">
          <div className="px-6 py-4 border-b border-gray-100">
            <h2 className="text-lg font-semibold text-gray-900">Quick Actions</h2>
          </div>
          <div className="p-6 space-y-3">
            <Link to="/admin/courses-assessments" className="flex items-center px-4 py-3 bg-blue-50 text-blue-700 rounded-lg hover:bg-blue-100 transition-colors">
              <BookOpen className="h-5 w-5 mr-3" />
              <span className="font-medium">Assign Courses &amp; Assessments</span>
            </Link>
            <Link to="/admin/users" className="flex items-center px-4 py-3 bg-purple-50 text-purple-700 rounded-lg hover:bg-purple-100 transition-colors">
              <Users className="h-5 w-5 mr-3" />
              <span className="font-medium">User Management</span>
            </Link>
            <Link to="/admin/enrollments" className="flex items-center px-4 py-3 bg-orange-50 text-orange-700 rounded-lg hover:bg-orange-100 transition-colors">
              <GraduationCap className="h-5 w-5 mr-3" />
              <span className="font-medium">Manage Enrollments</span>
            </Link>
            <Link to="/admin/settings" className="flex items-center px-4 py-3 bg-gray-50 text-gray-700 rounded-lg hover:bg-gray-100 transition-colors">
              <Settings className="h-5 w-5 mr-3" />
              <span className="font-medium">System Settings</span>
            </Link>
          </div>
        </div>
      </div>
    </div>
  );
}
