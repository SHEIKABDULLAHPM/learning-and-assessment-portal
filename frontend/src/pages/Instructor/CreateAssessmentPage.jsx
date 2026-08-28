import { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQuery, useMutation } from '@tanstack/react-query';
import {
  PlusCircle, Trash2, ChevronDown, ChevronUp,
  Calendar, Clock, MapPin, Users, Save, Code2,
  Layers, GitBranch, Monitor, FileText
} from 'lucide-react';
import CodeEditorField from '../../components/editor/CodeEditorField';
import {
  createAssessment,
  getEnabledAssessmentCategories,
  getEnabledAssessmentTypesByCategory,
} from '../../features/assessment/assessmentService';
import { getCourseLevels } from '../../features/instructor/instructorService';
import { POPULAR_COMPILERS } from '../../features/coding/codeService';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import PageHeader from '../../components/common/PageHeader';
import toast from 'react-hot-toast';

const emptyTestCase = { input: '', expectedOutput: '', isHidden: false };
const emptyQuestion = {
  title: '', description: '', difficulty: 'EASY',
  inputFormat: '', outputFormat: '', constraints: '',
  sampleInput: '', sampleOutput: '', starterCode: '',
  options: ['', '', '', ''],
  correctAnswer: '',
  multipleAnswer: false,
  marks: 1,
  testCases: [
    { ...emptyTestCase },
    { ...emptyTestCase },
    { ...emptyTestCase, isHidden: true },
    { ...emptyTestCase, isHidden: true },
    { ...emptyTestCase, isHidden: true },
    { ...emptyTestCase, isHidden: true },
  ],
};

// Maps the selected category/type to the question format shown in the editor.
const resolveFormatKind = (categoryName, typeName) => {
  const cat = (categoryName || '').toLowerCase();
  const type = (typeName || '').toLowerCase();
  if (
    cat.includes('mcq') || cat.includes('objective') || cat.includes('multiple choice') ||
    type.includes('mcq') || type.includes('objective') || type.includes('multiple choice')
  )
    return 'mcq';
  if (
    cat.includes('linux') ||
    type.includes('linux') || type.includes('command line') || type.includes('system administration')
  )
    return 'linux';
  return 'coding';
};

export default function CreateAssessmentPage() {
  const navigate = useNavigate();

  const [form, setForm] = useState({
    title: '',
    description: '',
    courseId: '',
    levelId: '',
    categoryId: '',
    typeId: '',
    allowedCompilers: '',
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
  // Per-option edit mode ("text" | "code") for MCQ options that contain code.
  // Keyed by `${questionIndex}:${optionIndex}`.
  const [optionModes, setOptionModes] = useState({});

  const toggleOptionMode = (qIdx, optIdx) => {
    const key = `${qIdx}:${optIdx}`;
    setOptionModes((prev) => ({ ...prev, [key]: prev[key] === 'code' ? 'text' : 'code' }));
  };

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

  const { data: categories = [], isLoading: loadingCategories } = useQuery({
    queryKey: ['assessment-categories-enabled'],
    queryFn: getEnabledAssessmentCategories,
  });

  const [types, setTypes] = useState([]);
  const [selectedCompilerIds, setSelectedCompilerIds] = useState([]);

  const {
    data: categoryTypes = [],
    isLoading: loadingTypes,
  } = useQuery({
    queryKey: ['assessment-types-by-category', form.categoryId],
    queryFn: () => getEnabledAssessmentTypesByCategory(form.categoryId),
    enabled: !!form.categoryId,
  });

  // Keep the type dropdown in sync with the selected category.
  useEffect(() => {
    setTypes(categoryTypes);
    if (form.categoryId && !categoryTypes.some((t) => t.typeId === form.typeId)) {
      setForm((prev) => ({ ...prev, typeId: '' }));
    }
  }, [categoryTypes, form.categoryId]);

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

  const selectedType = types.find((t) => t.typeId === form.typeId) || null;
  const selectedCategory = categories.find((c) => String(c.categoryId) === String(form.categoryId)) || null;
  const formatKind = resolveFormatKind(selectedCategory?.name, selectedType?.name);
  const typePermittedCompilers = selectedType?.allowedCompilers
    ? selectedType.allowedCompilers.split(',').map((s) => s.trim()).filter(Boolean)
    : null;
  const availableCompilers = typePermittedCompilers
    ? POPULAR_COMPILERS.filter((c) => typePermittedCompilers.includes(c.id))
    : POPULAR_COMPILERS;

  // When a type is chosen, pre-select the compilers the Admin permitted for it.
  useEffect(() => {
    if (form.typeId) {
      if (typePermittedCompilers) {
        setSelectedCompilerIds(typePermittedCompilers);
        setForm((prev) => ({ ...prev, allowedCompilers: typePermittedCompilers.join(',') }));
      } else {
        setSelectedCompilerIds([]);
        setForm((prev) => ({ ...prev, allowedCompilers: '' }));
      }
    }
  }, [form.typeId]);

  // Clear compilers when the type is deselected.
  useEffect(() => {
    if (!form.typeId) {
      setSelectedCompilerIds([]);
      setForm((prev) => ({ ...prev, allowedCompilers: '' }));
    }
  }, [form.typeId]);

  // Keep chips in sync with the submitted CSV value.
  useEffect(() => {
    if (form.allowedCompilers) {
      setSelectedCompilerIds(
        form.allowedCompilers.split(',').map((s) => s.trim()).filter(Boolean)
      );
    } else {
      setSelectedCompilerIds([]);
    }
  }, [form.allowedCompilers]);

  // When the Type is "Multiple Answer", default new questions to multi-select.
  useEffect(() => {
    const isMulti =
      formatKind === 'mcq' &&
      (selectedType?.name || '').toLowerCase().includes('multiple');
    if (isMulti) {
      setQuestions((prev) =>
        prev.map((q) => (q.multipleAnswer ? q : { ...q, multipleAnswer: true })),
      );
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [form.typeId]);

  const handleSubmit = (e) => {
    e.preventDefault();
    if (!form.title || !form.courseId || !form.scheduledAt) {
      toast.error('Please fill in all required fields');
      return;
    }

    const payload = questions.map((q) => {
      const base = { title: q.title, description: q.description, difficulty: q.difficulty };
      if (formatKind === 'mcq') {
        const options = (q.options || []).map((o) => (o || '').trim()).filter(Boolean);
        return {
          ...base,
          options,
          correctAnswer: q.correctAnswer || '',
          multipleAnswer: !!q.multipleAnswer,
          starterCode: q.starterCode || '',
        };
      }
      if (formatKind === 'linux') {
        return {
          ...base,
          sectionName: q.sectionName || null,
          marks: Number(q.marks) > 0 ? Number(q.marks) : 1,
        };
      }
      return {
        ...base,
        inputFormat: q.inputFormat,
        outputFormat: q.outputFormat,
        constraints: q.constraints,
        sampleInput: q.sampleInput,
        sampleOutput: q.sampleOutput,
        starterCode: q.starterCode,
        testCases: q.testCases || [],
      };
    });

    const hasEmptyQuestions = questions.some((q) => !q.title);
    if (hasEmptyQuestions) {
      toast.error('Please fill in all question titles');
      return;
    }
    if (formatKind === 'mcq') {
      const badMcq = payload.some(
        (q) => q.options.length < 2 || !q.correctAnswer.trim(),
      );
      if (badMcq) {
        toast.error('Each MCQ question needs at least two options and a correct answer');
        return;
      }
      const answerInOptions = payload.some(
        (q) => !q.options.includes(q.correctAnswer.trim()),
      );
      if (answerInOptions) {
        toast.error('The correct answer must match one of the options');
        return;
      }
    }

    createMutation.mutate({
      ...form,
      courseId: Number(form.courseId),
      levelId: form.levelId ? Number(form.levelId) : null,
      questions: payload,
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
        subtitle="Set up a secure assessment for your course."
      />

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
                <Layers className="h-3.5 w-3.5 inline mr-1" />
                Category *
              </label>
              <select
                value={form.categoryId}
                onChange={(e) => setForm({ ...form, categoryId: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                required
              >
                <option value="">Select a category</option>
                {categories.map((cat) => (
                  <option key={cat.categoryId} value={cat.categoryId}>{cat.name}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">
                <GitBranch className="h-3.5 w-3.5 inline mr-1" />
                Type *
              </label>
              <select
                value={form.typeId}
                onChange={(e) => setForm({ ...form, typeId: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                required
              >
                <option value="">Select a type</option>
                {types.map((type) => (
                  <option key={type.typeId} value={type.typeId}>{type.name}</option>
                ))}
              </select>
            </div>
            <div className="md:col-span-2">
              <label className="block text-sm font-medium text-gray-700 mb-1">
                <Monitor className="h-3.5 w-3.5 inline mr-1" />
                Compilers
              </label>
              {form.typeId ? (
                typePermittedCompilers && availableCompilers.length === 0 ? (
                  <p className="text-sm text-amber-600 bg-amber-50 border border-amber-200 rounded-lg px-3 py-2">
                    The Admin has not permitted any supported compilers for this Type.
                  </p>
                ) : (
                  <>
                    <div className="flex flex-wrap gap-2">
                      {availableCompilers.map((compiler) => (
                        <label
                          key={compiler.id}
                          className="inline-flex items-center gap-2 px-3 py-1.5 border rounded-lg cursor-pointer hover:bg-gray-50 transition-colors"
                        >
                          <input
                            type="checkbox"
                            checked={selectedCompilerIds.includes(compiler.id)}
                            onChange={(e) => {
                              const next = e.target.checked
                                ? [...selectedCompilerIds, compiler.id]
                                : selectedCompilerIds.filter((id) => id !== compiler.id);
                              setSelectedCompilerIds(next);
                              setForm((prev) => ({ ...prev, allowedCompilers: next.join(',') }));
                            }}
                            className="w-4 h-4 text-indigo-600 border-gray-300 rounded focus:ring-indigo-500"
                          />
                          <span className="text-sm font-medium text-gray-700">{compiler.name}</span>
                        </label>
                      ))}
                      {typePermittedCompilers && availableCompilers.length > 1 && (
                        <label className="inline-flex items-center gap-2 px-3 py-1.5 border rounded-lg cursor-pointer hover:bg-gray-50 transition-colors">
                          <input
                            type="checkbox"
                            checked={availableCompilers.length > 0 && availableCompilers.every((c) => selectedCompilerIds.includes(c.id))}
                            onChange={(e) => {
                              if (e.target.checked) {
                                const all = availableCompilers.map((c) => c.id);
                                setSelectedCompilerIds(all);
                                setForm((prev) => ({ ...prev, allowedCompilers: all.join(',') }));
                              } else {
                                setSelectedCompilerIds([]);
                                setForm((prev) => ({ ...prev, allowedCompilers: '' }));
                              }
                            }}
                            className="w-4 h-4 text-indigo-600 border-gray-300 rounded focus:ring-indigo-500"
                          />
                          <span className="text-sm font-medium text-gray-700">All</span>
                        </label>
                      )}
                      {!typePermittedCompilers && (
                        <label className="inline-flex items-center gap-2 px-3 py-1.5 border rounded-lg cursor-pointer hover:bg-gray-50 transition-colors">
                          <input
                            type="checkbox"
                            checked={selectedCompilerIds.length === 0}
                            onChange={(e) => {
                              if (e.target.checked) {
                                setSelectedCompilerIds([]);
                                setForm((prev) => ({ ...prev, allowedCompilers: '' }));
                              } else {
                                const all = availableCompilers.map((c) => c.id);
                                setSelectedCompilerIds(all);
                                setForm((prev) => ({ ...prev, allowedCompilers: all.join(',') }));
                              }
                            }}
                            className="w-4 h-4 text-indigo-600 border-gray-300 rounded focus:ring-indigo-500"
                          />
                          <span className="text-sm font-medium text-gray-700">All</span>
                        </label>
                      )}
                    </div>
                    {typePermittedCompilers && (
                      <p className="mt-1 text-xs text-amber-600">
                        Admin has restricted this Type to: {typePermittedCompilers.join(', ')}
                      </p>
                    )}
                    <p className="mt-1 text-xs text-gray-500">
                      Students may use only the compilers you select. Selecting none when the Admin allows all compilers grants access to every supported compiler.
                    </p>
                  </>
                )
              ) : (
                <p className="text-sm text-gray-400 py-2">
                  Select a Type to configure the permitted compilers.
                </p>
              )}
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
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">
                <MapPin className="h-3.5 w-3.5 inline mr-1" />
                Venue / Lab
              </label>
              <input
                type="text"
                value={form.venue}
                onChange={(e) => setForm({ ...form, venue: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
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
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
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
              {formatKind === 'mcq' ? `MCQ Questions (${questions.length})`
                : formatKind === 'linux' ? `Script Questions (${questions.length})`
                : `Coding Questions (${questions.length})`}
            </h2>
            <button
              type="button"
              onClick={addQuestion}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 text-sm font-medium text-indigo-600 bg-indigo-50 hover:bg-indigo-100 rounded-lg transition-colors"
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
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                        placeholder="e.g., Two Sum"
                      />
                    </div>
                    <div>
                      <label className="block text-sm font-medium text-gray-700 mb-1">Difficulty *</label>
                      <select
                        value={q.difficulty}
                        onChange={(e) => updateQuestion(qIdx, 'difficulty', e.target.value)}
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                      >
                        <option value="EASY">Easy</option>
                        <option value="MEDIUM">Medium</option>
                        <option value="HARD">Hard</option>
                      </select>
                    </div>
                  </div>

                  {formatKind === 'mcq' ? (
                    <CodeEditorField
                      label="Description *"
                      value={q.description}
                      onChange={(v) => updateQuestion(qIdx, 'description', v)}
                      rows={4}
                      placeholder="Describe the problem. Use Code mode for questions that involve code snippets."
                    />
                  ) : (
                    <div>
                      <label className="block text-sm font-medium text-gray-700 mb-1">Description *</label>
                      <textarea
                        value={q.description}
                        onChange={(e) => updateQuestion(qIdx, 'description', e.target.value)}
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent h-24 resize-none"
                        placeholder="Describe the problem..."
                      />
                    </div>
                  )}

                  {formatKind === 'mcq' && (
                    <>
                      <div>
                        <div className="flex items-center justify-between mb-1">
                          <label className="block text-sm font-medium text-gray-700">Options *</label>
                          <label className="inline-flex items-center gap-1.5 text-xs text-gray-500 cursor-pointer">
                            <input
                              type="checkbox"
                              checked={!!q.multipleAnswer}
                              onChange={(e) => updateQuestion(qIdx, 'multipleAnswer', e.target.checked)}
                              className="w-3.5 h-3.5 text-indigo-600 rounded focus:ring-indigo-500"
                            />
                            Multiple answers allowed
                          </label>
                        </div>
                        <div className="space-y-2">
                          {(q.options || []).map((opt, optIdx) => {
                            const isCodeOption = optionModes[`${qIdx}:${optIdx}`] === 'code';
                            return (
                              <div
                                key={optIdx}
                                className={`flex gap-2 ${isCodeOption ? 'items-start' : 'items-center'}`}
                              >
                                <span className={`text-xs font-bold text-gray-400 w-5 shrink-0 ${isCodeOption ? 'pt-2.5' : ''}`}>
                                  {String.fromCharCode(65 + optIdx)}.
                                </span>
                                <div className="flex-1 min-w-0">
                                  {isCodeOption ? (
                                    <CodeEditorField
                                      value={opt}
                                      onChange={(v) => {
                                        const options = [...q.options];
                                        options[optIdx] = v;
                                        updateQuestion(qIdx, 'options', options);
                                      }}
                                      placeholder={`Option ${optIdx + 1}`}
                                      showModeToggle={false}
                                      mode="code"
                                      minHeight={110}
                                      compact
                                    />
                                  ) : (
                                    <input
                                      type="text"
                                      value={opt}
                                      onChange={(e) => {
                                        const options = [...q.options];
                                        options[optIdx] = e.target.value;
                                        updateQuestion(qIdx, 'options', options);
                                      }}
                                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                                      placeholder={`Option ${optIdx + 1}`}
                                    />
                                  )}
                                </div>
                                <button
                                  type="button"
                                  onClick={() => toggleOptionMode(qIdx, optIdx)}
                                  className={`p-1.5 rounded-lg transition-colors shrink-0 ${isCodeOption ? 'text-indigo-600 bg-indigo-50' : 'text-gray-400 hover:text-indigo-600 hover:bg-indigo-50'}`}
                                  title={isCodeOption ? 'Switch to plain text' : 'Edit as code snippet'}
                                >
                                  {isCodeOption ? <FileText className="h-4 w-4" /> : <Code2 className="h-4 w-4" />}
                                </button>
                              </div>
                            );
                          })}
                        </div>
                      </div>
                      <div>
                        <label className="block text-sm font-medium text-gray-700 mb-1">Correct Answer *</label>
                        <select
                          value={q.correctAnswer}
                          onChange={(e) => updateQuestion(qIdx, 'correctAnswer', e.target.value)}
                          className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                        >
                          <option value="">Select the correct option</option>
                          {(q.options || [])
                            .map((o) => (o || '').trim())
                            .filter(Boolean)
                            .map((option) => (
                              <option key={option} value={option}>{option}</option>
                            ))}
                        </select>
                      </div>
                      <div>
                        <label className="block text-sm font-medium text-gray-700 mb-1">
                          Code <span className="font-normal text-gray-400">(optional)</span>
                        </label>
                        <CodeEditorField
                          value={q.starterCode}
                          onChange={(v) => updateQuestion(qIdx, 'starterCode', v)}
                          placeholder="Optional code snippet shown with the question"
                          mode="code"
                          showModeToggle={false}
                          minHeight={110}
                          compact
                        />
                        <p className="text-xs text-gray-400 mt-1">
                          Shown to students as a code block under the question (e.g. code to analyze).
                        </p>
                      </div>
                    </>
                  )}

                  {formatKind === 'linux' && (
                    <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                      <div>
                        <label className="block text-sm font-medium text-gray-700 mb-1">Marks</label>
                        <input
                          type="number"
                          value={q.marks}
                          onChange={(e) => updateQuestion(qIdx, 'marks', Number(e.target.value))}
                          className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                          min="1"
                        />
                      </div>
                      <div>
                        <label className="block text-sm font-medium text-gray-700 mb-1">Section</label>
                        <input
                          type="text"
                          value={q.sectionName || ''}
                          onChange={(e) => updateQuestion(qIdx, 'sectionName', e.target.value)}
                          className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                          placeholder="e.g., Command Line"
                        />
                      </div>
                    </div>
                  )}

                  {formatKind === 'coding' && (
                  <>
                  <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                    <div>
                      <label className="block text-sm font-medium text-gray-700 mb-1">Input Format</label>
                      <textarea
                        value={q.inputFormat}
                        onChange={(e) => updateQuestion(qIdx, 'inputFormat', e.target.value)}
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent h-16 resize-none"
                      />
                    </div>
                    <div>
                      <label className="block text-sm font-medium text-gray-700 mb-1">Output Format</label>
                      <textarea
                        value={q.outputFormat}
                        onChange={(e) => updateQuestion(qIdx, 'outputFormat', e.target.value)}
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent h-16 resize-none"
                      />
                    </div>
                  </div>

                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Constraints</label>
                    <textarea
                      value={q.constraints}
                      onChange={(e) => updateQuestion(qIdx, 'constraints', e.target.value)}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent h-16 resize-none"
                    />
                  </div>

                  <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                    <div>
                      <label className="block text-sm font-medium text-gray-700 mb-1">Sample Input</label>
                      <textarea
                        value={q.sampleInput}
                        onChange={(e) => updateQuestion(qIdx, 'sampleInput', e.target.value)}
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm font-mono focus:ring-2 focus:ring-indigo-500 focus:border-transparent h-16 resize-none"
                      />
                    </div>
                    <div>
                      <label className="block text-sm font-medium text-gray-700 mb-1">Sample Output</label>
                      <textarea
                        value={q.sampleOutput}
                        onChange={(e) => updateQuestion(qIdx, 'sampleOutput', e.target.value)}
                        className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm font-mono focus:ring-2 focus:ring-indigo-500 focus:border-transparent h-16 resize-none"
                      />
                    </div>
                  </div>

                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Starter Code</label>
                    <textarea
                      value={q.starterCode}
                      onChange={(e) => updateQuestion(qIdx, 'starterCode', e.target.value)}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm font-mono focus:ring-2 focus:ring-indigo-500 focus:border-transparent h-24 resize-none bg-gray-50"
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
                          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                            <div>
                              <label className="block text-xs text-gray-500 mb-1">Input</label>
                              <textarea
                                value={tc.input}
                                onChange={(e) => updateTestCase(qIdx, tcIdx, 'input', e.target.value)}
                                className="w-full border border-gray-300 rounded px-2 py-1.5 text-xs font-mono focus:ring-1 focus:ring-indigo-500 h-16 resize-none"
                              />
                            </div>
                            <div>
                              <label className="block text-xs text-gray-500 mb-1">Expected Output</label>
                              <textarea
                                value={tc.expectedOutput}
                                onChange={(e) => updateTestCase(qIdx, tcIdx, 'expectedOutput', e.target.value)}
                                className="w-full border border-gray-300 rounded px-2 py-1.5 text-xs font-mono focus:ring-1 focus:ring-indigo-500 h-16 resize-none"
                              />
                            </div>
                          </div>
                        </div>
                      ))}
                    </div>
                  </div>
                  </>
                  )}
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
