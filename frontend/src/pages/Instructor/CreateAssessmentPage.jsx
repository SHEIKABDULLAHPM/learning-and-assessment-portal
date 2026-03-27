import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQuery, useMutation } from '@tanstack/react-query';
import {
  PlusCircle, Trash2, ChevronDown, ChevronUp, ArrowLeft,
  Calendar, Clock, MapPin, Users, Save, Code2
} from 'lucide-react';
import { createAssessment } from '../../features/assessment/assessmentService';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import toast from 'react-hot-toast';

const emptyTestCase = { input: '', expectedOutput: '', isHidden: false };
const emptyQuestion = {
  title: '', description: '', difficulty: 'EASY',
  inputFormat: '', outputFormat: '', constraints: '',
  sampleInput: '', sampleOutput: '', starterCode: '',
  testCases: [
    { ...emptyTestCase },
    { ...emptyTestCase },
    { ...emptyTestCase, isHidden: true },
    { ...emptyTestCase, isHidden: true },
    { ...emptyTestCase, isHidden: true },
    { ...emptyTestCase, isHidden: true },
  ],
};

export default function CreateAssessmentPage() {
  const navigate = useNavigate();

  const [form, setForm] = useState({
    title: '',
    description: '',
    courseId: '',
    scheduledAt: '',
    durationMinutes: 60,
    venue: '',
    totalSlots: 30,
  });

  const [questions, setQuestions] = useState([
    { ...emptyQuestion, difficulty: 'EASY' },
    { ...emptyQuestion, difficulty: 'MEDIUM' },
  ]);

  const [expandedQ, setExpandedQ] = useState(0);

  const { data: courses = [], isLoading: loadingCourses } = useQuery({
    queryKey: ['instructor-courses'],
    queryFn: async () => {
      const res = await api.get('/courses/mine');
      return res.data;
    },
  });

  const createMutation = useMutation({
    mutationFn: (data) => createAssessment(data),
    onSuccess: () => {
      toast.success('Assessment created successfully!');
      navigate('/instructor/assessments');
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to create assessment');
    },
  });

  const updateQuestion = (qIndex, field, value) => {
    setQuestions((prev) => {
      const updated = [...prev];
      updated[qIndex] = { ...updated[qIndex], [field]: value };
      return updated;
    });
  };

  const updateTestCase = (qIndex, tcIndex, field, value) => {
    setQuestions((prev) => {
      const updated = [...prev];
      const testCases = [...updated[qIndex].testCases];
      testCases[tcIndex] = { ...testCases[tcIndex], [field]: value };
      updated[qIndex] = { ...updated[qIndex], testCases };
      return updated;
    });
  };

  const addTestCase = (qIndex, isHidden = false) => {
    setQuestions((prev) => {
      const updated = [...prev];
      updated[qIndex] = {
        ...updated[qIndex],
        testCases: [...updated[qIndex].testCases, { ...emptyTestCase, isHidden }],
      };
      return updated;
    });
  };

  const removeTestCase = (qIndex, tcIndex) => {
    setQuestions((prev) => {
      const updated = [...prev];
      updated[qIndex] = {
        ...updated[qIndex],
        testCases: updated[qIndex].testCases.filter((_, i) => i !== tcIndex),
      };
      return updated;
    });
  };

  const addQuestion = () => {
    setQuestions((prev) => [...prev, { ...emptyQuestion }]);
  };

  const removeQuestion = (index) => {
    if (questions.length <= 2) {
      toast.error('Minimum 2 questions required');
      return;
    }
    setQuestions((prev) => prev.filter((_, i) => i !== index));
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    if (!form.title || !form.courseId || !form.scheduledAt) {
      toast.error('Please fill in all required fields');
      return;
    }

    const hasEmptyQuestions = questions.some((q) => !q.title || !q.description);
    if (hasEmptyQuestions) {
      toast.error('Please fill in all question titles and descriptions');
      return;
    }

    createMutation.mutate({
      ...form,
      courseId: Number(form.courseId),
      questions,
    });
  };

  if (loadingCourses) {
    return <LoadingSpinner message="Loading courses..." className="h-64" />;
  }

  return (
    <div className="max-w-4xl mx-auto">
      {/* Header */}
      <div className="mb-8">
        <button
          onClick={() => navigate('/instructor/assessments')}
          className="inline-flex items-center text-sm text-gray-500 hover:text-gray-900 mb-4"
        >
          <ArrowLeft className="h-4 w-4 mr-1" /> Back to Assessments
        </button>
        <h1 className="text-3xl font-bold text-gray-900">Create Assessment</h1>
        <p className="mt-1 text-gray-500">Set up a secure coding assessment for your course.</p>
      </div>

      <form onSubmit={handleSubmit} className="space-y-8">
        {/* Assessment Details */}
        <div className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-100">
            <h2 className="text-lg font-semibold text-gray-900">Assessment Details</h2>
          </div>
          <div className="p-6 grid grid-cols-1 md:grid-cols-2 gap-6">
            <div className="md:col-span-2">
              <label className="block text-sm font-medium text-gray-700 mb-1">Title *</label>
              <input
                type="text"
                value={form.title}
                onChange={(e) => setForm({ ...form, title: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-blue-500 focus:border-transparent"
                placeholder="e.g., Java Midterm Assessment"
                required
              />
            </div>
            <div className="md:col-span-2">
              <label className="block text-sm font-medium text-gray-700 mb-1">Description</label>
              <textarea
                value={form.description}
                onChange={(e) => setForm({ ...form, description: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-blue-500 focus:border-transparent h-20 resize-none"
                placeholder="Brief description of the assessment"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Course *</label>
              <select
                value={form.courseId}
                onChange={(e) => setForm({ ...form, courseId: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-blue-500 focus:border-transparent"
                required
              >
                <option value="">Select a course</option>
                {courses.map((c) => (
                  <option key={c.courseId} value={c.courseId}>{c.title}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">
                <Calendar className="h-3.5 w-3.5 inline mr-1" />
                Date & Time *
              </label>
              <input
                type="datetime-local"
                value={form.scheduledAt}
                onChange={(e) => setForm({ ...form, scheduledAt: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-blue-500 focus:border-transparent"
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
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-blue-500 focus:border-transparent"
                min="15"
                max="300"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">
                <MapPin className="h-3.5 w-3.5 inline mr-1" />
                Venue / Lab
              </label>
              <input
                type="text"
                value={form.venue}
                onChange={(e) => setForm({ ...form, venue: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-blue-500 focus:border-transparent"
                placeholder="e.g., Lab 201"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">
                <Users className="h-3.5 w-3.5 inline mr-1" />
                Total Slots
              </label>
              <input
                type="number"
                value={form.totalSlots}
                onChange={(e) => setForm({ ...form, totalSlots: Number(e.target.value) })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-blue-500 focus:border-transparent"
                min="1"
                max="500"
              />
            </div>
          </div>
        </div>

        {/* Questions */}
        <div className="space-y-4">
          <div className="flex items-center justify-between">
            <h2 className="text-lg font-semibold text-gray-900 flex items-center gap-2">
              <Code2 className="h-5 w-5 text-gray-400" />
              Coding Questions ({questions.length})
            </h2>
            <button
              type="button"
              onClick={addQuestion}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 text-sm font-medium text-blue-600 bg-blue-50 hover:bg-blue-100 rounded-lg transition-colors"
            >
              <PlusCircle className="h-4 w-4" />
              Add Question
            </button>
          </div>

          {questions.map((q, qIdx) => (
            <div
              key={qIdx}
              className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden"
            >
              {/* Question header */}
              <div
                className="px-6 py-3 border-b border-gray-100 flex items-center justify-between cursor-pointer hover:bg-gray-50"
                onClick={() => setExpandedQ(expandedQ === qIdx ? -1 : qIdx)}
              >
                <div className="flex items-center gap-3">
                  <span className="text-sm font-bold text-gray-400">Q{qIdx + 1}</span>
                  <span className="text-sm font-medium text-gray-900">
                    {q.title || 'Untitled Question'}
                  </span>
                  <span className={`px-2 py-0.5 text-xs font-semibold rounded-full ${
                    q.difficulty === 'EASY' ? 'bg-green-100 text-green-700' :
                    q.difficulty === 'MEDIUM' ? 'bg-yellow-100 text-yellow-700' :
                    'bg-red-100 text-red-700'
                  }`}>
                    {q.difficulty}
                  </span>
                </div>
                <div className="flex items-center gap-2">
                  {questions.length > 2 && (
                    <button
                      type="button"
                      onClick={(e) => { e.stopPropagation(); removeQuestion(qIdx); }}
                      className="p-1 text-red-400 hover:text-red-600 hover:bg-red-50 rounded"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  )}
                  {expandedQ === qIdx ? (
                    <ChevronUp className="h-4 w-4 text-gray-400" />
                  ) : (
                    <ChevronDown className="h-4 w-4 text-gray-400" />
                  )}
                </div>
              </div>

              {/* Question body */}
              {expandedQ === qIdx && (
                <div className="p-6 space-y-4">
                  <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                    <div>
                      <label className="block text-sm font-medium text-gray-700 mb-1">Title *</label>
                      <input
                        type="text"
                        value={q.title}
                        onChange={(e) => updateQuestion(qIdx, 'title', e.target.value)}
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-blue-500 focus:border-transparent"
                        placeholder="e.g., Two Sum"
                      />
                    </div>
                    <div>
                      <label className="block text-sm font-medium text-gray-700 mb-1">Difficulty *</label>
                      <select
                        value={q.difficulty}
                        onChange={(e) => updateQuestion(qIdx, 'difficulty', e.target.value)}
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-blue-500 focus:border-transparent"
                      >
                        <option value="EASY">Easy</option>
                        <option value="MEDIUM">Medium</option>
                        <option value="HARD">Hard</option>
                      </select>
                    </div>
                  </div>

                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Description *</label>
                    <textarea
                      value={q.description}
                      onChange={(e) => updateQuestion(qIdx, 'description', e.target.value)}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-blue-500 focus:border-transparent h-24 resize-none"
                      placeholder="Describe the problem..."
                    />
                  </div>

                  <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                    <div>
                      <label className="block text-sm font-medium text-gray-700 mb-1">Input Format</label>
                      <textarea
                        value={q.inputFormat}
                        onChange={(e) => updateQuestion(qIdx, 'inputFormat', e.target.value)}
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-blue-500 focus:border-transparent h-16 resize-none"
                      />
                    </div>
                    <div>
                      <label className="block text-sm font-medium text-gray-700 mb-1">Output Format</label>
                      <textarea
                        value={q.outputFormat}
                        onChange={(e) => updateQuestion(qIdx, 'outputFormat', e.target.value)}
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-blue-500 focus:border-transparent h-16 resize-none"
                      />
                    </div>
                  </div>

                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Constraints</label>
                    <textarea
                      value={q.constraints}
                      onChange={(e) => updateQuestion(qIdx, 'constraints', e.target.value)}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-blue-500 focus:border-transparent h-16 resize-none"
                    />
                  </div>

                  <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                    <div>
                      <label className="block text-sm font-medium text-gray-700 mb-1">Sample Input</label>
                      <textarea
                        value={q.sampleInput}
                        onChange={(e) => updateQuestion(qIdx, 'sampleInput', e.target.value)}
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm font-mono focus:ring-2 focus:ring-blue-500 focus:border-transparent h-16 resize-none"
                      />
                    </div>
                    <div>
                      <label className="block text-sm font-medium text-gray-700 mb-1">Sample Output</label>
                      <textarea
                        value={q.sampleOutput}
                        onChange={(e) => updateQuestion(qIdx, 'sampleOutput', e.target.value)}
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm font-mono focus:ring-2 focus:ring-blue-500 focus:border-transparent h-16 resize-none"
                      />
                    </div>
                  </div>

                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Starter Code</label>
                    <textarea
                      value={q.starterCode}
                      onChange={(e) => updateQuestion(qIdx, 'starterCode', e.target.value)}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm font-mono focus:ring-2 focus:ring-blue-500 focus:border-transparent h-24 resize-none bg-gray-50"
                      placeholder="Optional: provide starter code template"
                    />
                  </div>

                  {/* Test Cases */}
                  <div>
                    <div className="flex items-center justify-between mb-3">
                      <h3 className="text-sm font-semibold text-gray-700">
                        Test Cases ({q.testCases.length})
                      </h3>
                      <div className="flex gap-2">
                        <button
                          type="button"
                          onClick={() => addTestCase(qIdx, false)}
                          className="text-xs text-green-600 hover:text-green-700 font-medium"
                        >
                          + Visible
                        </button>
                        <button
                          type="button"
                          onClick={() => addTestCase(qIdx, true)}
                          className="text-xs text-amber-600 hover:text-amber-700 font-medium"
                        >
                          + Hidden
                        </button>
                      </div>
                    </div>
                    <div className="space-y-3">
                      {q.testCases.map((tc, tcIdx) => (
                        <div
                          key={tcIdx}
                          className={`border rounded-lg p-3 ${
                            tc.isHidden ? 'border-amber-200 bg-amber-50/50' : 'border-gray-200'
                          }`}
                        >
                          <div className="flex items-center justify-between mb-2">
                            <span className={`text-xs font-semibold ${
                              tc.isHidden ? 'text-amber-600' : 'text-gray-500'
                            }`}>
                              {tc.isHidden ? '🔒 Hidden' : '👁️ Visible'} Test Case {tcIdx + 1}
                            </span>
                            <button
                              type="button"
                              onClick={() => removeTestCase(qIdx, tcIdx)}
                              className="p-0.5 text-red-400 hover:text-red-600"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                            </button>
                          </div>
                          <div className="grid grid-cols-2 gap-3">
                            <div>
                              <label className="block text-xs text-gray-500 mb-1">Input</label>
                              <textarea
                                value={tc.input}
                                onChange={(e) => updateTestCase(qIdx, tcIdx, 'input', e.target.value)}
                                className="w-full border border-gray-300 rounded px-2 py-1.5 text-xs font-mono focus:ring-1 focus:ring-blue-500 h-16 resize-none"
                              />
                            </div>
                            <div>
                              <label className="block text-xs text-gray-500 mb-1">Expected Output</label>
                              <textarea
                                value={tc.expectedOutput}
                                onChange={(e) => updateTestCase(qIdx, tcIdx, 'expectedOutput', e.target.value)}
                                className="w-full border border-gray-300 rounded px-2 py-1.5 text-xs font-mono focus:ring-1 focus:ring-blue-500 h-16 resize-none"
                              />
                            </div>
                          </div>
                        </div>
                      ))}
                    </div>
                  </div>
                </div>
              )}
            </div>
          ))}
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
            className="inline-flex items-center gap-2 px-6 py-2 text-sm font-medium text-white bg-blue-600 hover:bg-blue-700 rounded-lg transition-colors disabled:opacity-50"
          >
            <Save className="h-4 w-4" />
            {createMutation.isPending ? 'Creating...' : 'Create Assessment'}
          </button>
        </div>
      </form>
    </div>
  );
}
