import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQuery, useMutation } from '@tanstack/react-query';
import {
  Calendar, Clock, Save, Code2,
  Layers,
} from 'lucide-react';
import {
  createAssessment,
} from '../../features/assessment/assessmentService';
import { getCourseLevels } from '../../features/instructor/instructorService';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import PageHeader from '../../components/common/PageHeader';
import toast from 'react-hot-toast';

export default function CreateAssessmentPage() {
  const navigate = useNavigate();

  const [form, setForm] = useState({
    title: '',
    description: '',
    courseId: '',
    levelId: '',
    scheduledAt: '',
    durationMinutes: 60,
  });

  const { data: courses = [], isLoading: loadingCourses } = useQuery({
    queryKey: ['instructor-courses'],
    queryFn: async () => {
      const res = await api.get('/courses/mine');
      return res.data;
    },
  });

  // Levels of the currently selected course (level-wise assessment scoping).
  const { data: courseLevels = [] } = useQuery({
    queryKey: ['instructor-course-levels', form.courseId],
    queryFn: () => getCourseLevels(form.courseId),
    enabled: !!form.courseId,
  });

  const createMutation = useMutation({
    mutationFn: (data) => createAssessment(data),
    onSuccess: (result) => {
      toast.success('Assessment created! Now configure sections and questions.');
      // Redirect to the assessment management page where sections can be configured
      const assessmentId = result?.assessmentId;
      if (assessmentId) {
        navigate(`/instructor/courses/${form.courseId}/manage?tab=assessment&levelId=${form.levelId || ''}`);
      } else {
        navigate('/instructor/assessments');
      }
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to create assessment');
    },
  });

  const handleSubmit = (e) => {
    e.preventDefault();
    if (!form.title || !form.courseId || !form.scheduledAt) {
      toast.error('Please fill in all required fields');
      return;
    }

    // Create assessment without category/type — they are configured at the section level
    createMutation.mutate({
      title: form.title,
      description: form.description || '',
      courseId: Number(form.courseId),
      levelId: form.levelId ? Number(form.levelId) : null,
      scheduledAt: form.scheduledAt,
      durationMinutes: Number(form.durationMinutes),
      // category/type are NOT sent — they are derived from sections
    });
  };

  if (loadingCourses) {
    return <LoadingSpinner message="Loading courses..." className="h-64" />;
  }

  return (
    <div className="max-w-4xl mx-auto">
      <PageHeader
        title="Create Assessment"
        backTo="/instructor/assessments"
        backLabel="Back to Assessments"
        subtitle="Create an assessment shell, then configure sections and questions."
      />

      <form onSubmit={handleSubmit} className="space-y-8">
        {/* Assessment Details */}
        <div className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden">
          <div className="px-5 py-4 border-b border-gray-100">
            <h2 className="text-lg font-semibold text-gray-900 flex items-center gap-2">
              <Code2 className="h-5 w-5 text-indigo-500" />
              Assessment Details
            </h2>
            <p className="text-sm text-gray-500 mt-1">
              After creating the assessment, you will configure sections with their own category and type.
            </p>
          </div>
          <div className="p-5 grid grid-cols-1 md:grid-cols-2 gap-5">
            <div className="md:col-span-2">
              <label className="block text-sm font-medium text-gray-700 mb-1">Title *</label>
              <input
                type="text"
                value={form.title}
                onChange={(e) => setForm({ ...form, title: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                placeholder="e.g., Java Midterm Assessment"
                required
              />
            </div>
            <div className="md:col-span-2">
              <label className="block text-sm font-medium text-gray-700 mb-1">Description</label>
              <textarea
                value={form.description}
                onChange={(e) => setForm({ ...form, description: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent h-20 resize-none"
                placeholder="Brief description of the assessment"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Course *</label>
              <select
                value={form.courseId}
                onChange={(e) => setForm({ ...form, courseId: e.target.value, levelId: '' })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                required
              >
                <option value="">Select a course</option>
                {courses.map((c) => (
                  <option key={c.courseId} value={c.courseId}>{c.title}</option>
                ))}
              </select>
            </div>
            {form.courseId && courseLevels.length > 0 && (
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">
                  <Layers className="h-3.5 w-3.5 inline mr-1" />
                  Level
                </label>
                <select
                  value={form.levelId}
                  onChange={(e) => setForm({ ...form, levelId: e.target.value })}
                  className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                >
                  <option value="">Select a level</option>
                  {courseLevels
                    .slice()
                    .sort((a, b) => (a.levelNumber || 0) - (b.levelNumber || 0))
                    .map((lvl) => (
                      <option key={lvl.levelId} value={lvl.levelId}>
                        Level {lvl.levelNumber} — {lvl.title}
                      </option>
                    ))}
                </select>
                <p className="text-xs text-gray-400 mt-1">
                  Link this assessment to a level so it is managed independently per level.
                </p>
              </div>
            )}
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">
                <Calendar className="h-3.5 w-3.5 inline mr-1" />
                Date &amp; Time *
              </label>
              <input
                type="datetime-local"
                value={form.scheduledAt}
                onChange={(e) => setForm({ ...form, scheduledAt: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                required
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">
                <Clock className="h-3.5 w-3.5 inline mr-1" />
                Duration (minutes)
              </label>
              <input
                type="number"
                value={form.durationMinutes}
                onChange={(e) => setForm({ ...form, durationMinutes: Number(e.target.value) })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                min="15"
                max="300"
              />
            </div>
          </div>
        </div>

        {/* Info card about next steps */}
        <div className="bg-indigo-50 border border-indigo-200 rounded-xl p-5">
          <h3 className="text-sm font-semibold text-indigo-900 mb-2">Next Steps</h3>
          <p className="text-sm text-indigo-700">
            After creating the assessment, you will be redirected to the assessment management page where you can:
          </p>
          <ul className="mt-2 space-y-1 text-sm text-indigo-700">
            <li className="flex items-center gap-2">
              <span className="w-1.5 h-1.5 rounded-full bg-indigo-400" />
              Add sections with their own category and type
            </li>
            <li className="flex items-center gap-2">
              <span className="w-1.5 h-1.5 rounded-full bg-indigo-400" />
              Configure section navigation (Free or Sequential)
            </li>
            <li className="flex items-center gap-2">
              <span className="w-1.5 h-1.5 rounded-full bg-indigo-400" />
              Upload questions for each section
            </li>
            <li className="flex items-center gap-2">
              <span className="w-1.5 h-1.5 rounded-full bg-indigo-400" />
              Configure assessment settings and security
            </li>
          </ul>
        </div>

        {/* Submit */}
        <div className="flex justify-end gap-3">
          <button
            type="button"
            onClick={() => navigate('/instructor/assessments')}
            className="px-4 py-2 text-sm font-medium text-gray-700 bg-white border border-gray-300 rounded-lg hover:bg-gray-50"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={createMutation.isPending}
            className="inline-flex items-center gap-2 px-6 py-2 text-sm font-medium text-white bg-indigo-600 hover:bg-indigo-700 rounded-lg transition-colors disabled:opacity-50"
          >
            <Save className="h-4 w-4" />
            {createMutation.isPending ? 'Creating...' : 'Create Assessment'}
          </button>
        </div>
      </form>
    </div>
  );
}
