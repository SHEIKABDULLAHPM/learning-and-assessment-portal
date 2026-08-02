import { useState, useEffect } from 'react';
import axios from '../../lib/axios';
import { toast } from 'react-hot-toast';
import { GraduationCap, UserPlus, RefreshCw, Trash2 } from 'lucide-react';

export default function EnrollmentManagementPage() {
  const [courses, setCourses] = useState([]);
  const [students, setStudents] = useState([]);
  const [enrollments, setEnrollments] = useState({});
  const [selectedCourse, setSelectedCourse] = useState('');
  const [selectedStudent, setSelectedStudent] = useState('');
  const [loading, setLoading] = useState(true);

  useEffect(() => { fetchData(); }, []);

  const fetchData = async () => {
    try {
      setLoading(true);
      const [coursesRes, usersRes] = await Promise.all([
        axios.get('/courses'),
        axios.get('/admin/users'),
      ]);
      setCourses(coursesRes.data);
      setStudents((usersRes.data.content || usersRes.data).filter(u => u.role === 'STUDENT'));
    } catch {
      toast.error('Failed to load data');
    } finally {
      setLoading(false);
    }
  };

  const fetchEnrollments = async (courseId) => {
    try {
      const res = await axios.get(`/admin/courses/${courseId}/enrollments`);
      setEnrollments(prev => ({ ...prev, [courseId]: res.data }));
    } catch {
      toast.error('Failed to load enrollments');
    }
  };

  useEffect(() => {
    if (selectedCourse) fetchEnrollments(selectedCourse);
  }, [selectedCourse]);

  const handleEnroll = async () => {
    if (!selectedCourse || !selectedStudent) {
      toast.error('Select both a course and a student');
      return;
    }
    try {
      await axios.post(`/admin/courses/${selectedCourse}/enroll/${selectedStudent}`);
      toast.success('Student enrolled successfully');
      fetchEnrollments(selectedCourse);
      setSelectedStudent('');
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to enroll');
    }
  };

  const handleUnenroll = async (courseId, studentId) => {
    try {
      await axios.delete(`/admin/courses/${courseId}/enroll/${studentId}`);
      toast.success('Student unenrolled');
      fetchEnrollments(courseId);
    } catch {
      toast.error('Failed to unenroll');
    }
  };

  if (loading) return <div className="text-center py-12 text-gray-500">Loading...</div>;

  return (
    <div>
      <div className="flex items-center justify-between mb-6">
        <div>
          <h1 className="text-2xl font-bold text-gray-900">Enrollment Management</h1>
          <p className="text-gray-500 mt-1">Enroll students in courses</p>
        </div>
        <button onClick={fetchData} className="flex items-center px-3 py-2 text-sm bg-gray-100 rounded-lg hover:bg-gray-200">
          <RefreshCw className="h-4 w-4 mr-2" /> Refresh
        </button>
      </div>

      <div className="bg-white rounded-xl shadow-sm border border-gray-200 p-6 mb-6">
        <h2 className="text-lg font-semibold text-gray-900 mb-4">Enroll Student</h2>
        <div className="flex gap-4 items-end">
          <div className="flex-1">
            <label className="block text-sm font-medium text-gray-700 mb-1">Course</label>
            <select
              value={selectedCourse}
              onChange={(e) => setSelectedCourse(e.target.value)}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
            >
              <option value="">Select course...</option>
              {courses.map((c) => (
                <option key={c.courseId} value={c.courseId}>{c.title}</option>
              ))}
            </select>
          </div>
          <div className="flex-1">
            <label className="block text-sm font-medium text-gray-700 mb-1">Student</label>
            <select
              value={selectedStudent}
              onChange={(e) => setSelectedStudent(e.target.value)}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
            >
              <option value="">Select student...</option>
              {students.map((s) => (
                <option key={s.userId} value={s.userId}>{s.fullName} ({s.email})</option>
              ))}
            </select>
          </div>
          <button
            onClick={handleEnroll}
            className="px-4 py-2 bg-purple-600 text-white rounded-lg hover:bg-purple-700 flex items-center"
          >
            <UserPlus className="h-4 w-4 mr-2" /> Enroll
          </button>
        </div>
      </div>

      {selectedCourse && (
        <div className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-x-auto">
          <div className="px-6 py-4 border-b border-gray-100">
            <h2 className="text-lg font-semibold text-gray-900">
              Enrolled Students — {courses.find(c => c.courseId === Number(selectedCourse))?.title}
            </h2>
          </div>
          <table className="w-full min-w-[640px]">
            <thead className="bg-gray-50 border-b">
              <tr>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Name</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Email</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Enrolled At</th>
                <th className="text-right px-6 py-3 text-xs font-medium text-gray-500 uppercase">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-100">
              {(enrollments[selectedCourse] || []).map((enrollment) => (
                <tr key={enrollment.enrollmentId} className="hover:bg-gray-50">
                  <td className="px-6 py-4">
                    <span className="text-sm font-medium text-gray-900">{enrollment.student?.fullName}</span>
                  </td>
                  <td className="px-6 py-4 text-sm text-gray-600">{enrollment.student?.email}</td>
                  <td className="px-6 py-4 text-sm text-gray-600">
                    {new Date(enrollment.enrolledAt).toLocaleDateString()}
                  </td>
                  <td className="px-6 py-4 text-right">
                    <button
                      onClick={() => handleUnenroll(selectedCourse, enrollment.student?.userId)}
                      className="text-red-500 hover:text-red-700 p-2"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </td>
                </tr>
              ))}
              {(enrollments[selectedCourse] || []).length === 0 && (
                <tr><td colSpan={4} className="text-center py-8 text-gray-500">No enrollments</td></tr>
              )}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
