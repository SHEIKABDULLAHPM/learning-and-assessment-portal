import { useState, useEffect } from 'react';
import { useParams, Link, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Save, BookOpen,
  Eye, ShieldCheck, ListOrdered, FileSearch
} from 'lucide-react';
import {
  getAssessment, updateAssessmentSettings, ASSESSMENT_STATUS,
  getAssessmentResultSettings, updateAssessmentResultSettings,
} from '../../features/assessment/assessmentService';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import PageHeader from '../../components/common/PageHeader';
import toast from 'react-hot-toast';

export default function AssessmentSettingsPage() {
  const { assessmentId } = useParams();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const { data: assessment, isLoading } = useQuery({
    queryKey: ['assessment', assessmentId],
    queryFn: () => getAssessment(assessmentId),
  });

  const [resultSettings, setResultSettings] = useState({
    passMarksRaw: 0,
    negativeMarking: 0,
    totalMarks: 100,
    marksPerQuestion: 1,
    partialCredit: 0,
    questionCount: '',
    attemptLimit: '',
    resultVisibility: 'IMMEDIATE',
    showProctoringInfo: true,
    showDetailedResult: true,
  });

  const { data: loadedResultSettings } = useQuery({
    queryKey: ['assessment-result-settings', assessmentId],
    queryFn: () => getAssessmentResultSettings(assessmentId),
    enabled: !!assessmentId,
  });

  const assessmentKind = (() => {
    const cat = (assessment?.category?.name || '').toLowerCase();
    const typ = (assessment?.type?.name || '').toLowerCase();
    if (cat.includes('mcq') || cat.includes('objective') || cat.includes('multiple choice')
        || typ.includes('mcq') || typ.includes('objective') || typ.includes('multiple choice')) return 'mcq';
    if (cat.includes('linux') || typ.includes('linux')
        || typ.includes('command line') || typ.includes('system administration')) return 'linux';
    return 'coding';
  })();

  const totalMarks = loadedResultSettings?.totalMarks ?? 0;
  const bankSize = assessment?.questions?.length || 0;

  // Coding: Marks per Question is auto-derived from the instructor's Total Marks
  // ÷ Questions per Attempt (capped at the question bank), so the configuration
  // can never be inconsistent — the same formula the backend applies at save time.
  const codingEffectiveCount = (() => {
    if (assessmentKind !== 'coding') return 0;
    const q = Number(resultSettings.questionCount);
    if (Number.isFinite(q) && q > 0) return bankSize > 0 ? Math.min(q, bankSize) : q;
    return bankSize > 0 ? bankSize : 1;
  })();
  const codingMarksPerQuestion = assessmentKind === 'coding' && codingEffectiveCount > 0
    ? Math.max(1, Math.ceil((Number(resultSettings.totalMarks) || 100) / codingEffectiveCount))
    : null;
  const codingDerivedTotal = assessmentKind === 'coding' && codingMarksPerQuestion != null
    ? codingEffectiveCount * codingMarksPerQuestion
    : 0;

  useEffect(() => {
    if (loadedResultSettings) {
      const tm = loadedResultSettings.totalMarks ?? 0;
      setResultSettings({
        passMarksRaw: tm > 0
          ? Math.round(((loadedResultSettings.passMarks ?? 100) / 100) * tm)
          : 0,
        negativeMarking: loadedResultSettings.negativeMarking ?? 0,
        totalMarks: loadedResultSettings.totalMarks ?? 100,
        marksPerQuestion: loadedResultSettings.marksPerQuestion
          ?? (assessmentKind === 'linux' ? 10 : 1),
        partialCredit: loadedResultSettings.partialCredit
          ?? (assessmentKind === 'linux' ? 5 : 0),
        questionCount: loadedResultSettings.questionCount ?? '',
        attemptLimit: loadedResultSettings.attemptLimit ?? '',
        resultVisibility: loadedResultSettings.resultVisibility || 'IMMEDIATE',
        showProctoringInfo: loadedResultSettings.showProctoringInfo !== false,
        showDetailedResult: loadedResultSettings.showDetailedResult !== false,
      });
    }
  }, [loadedResultSettings, assessmentKind]);

  const [form, setForm] = useState({
    title: '',
    description: '',
  });

  useEffect(() => {
    if (assessment) {
      const timer = window.setTimeout(() => {
        setForm({
          title: assessment.title || '',
          description: assessment.description || '',
        });
      }, 0);
      return () => window.clearTimeout(timer);
    }
  }, [assessment]);

  const saveMutation = useMutation({
    mutationFn: (data) => updateAssessmentSettings(assessmentId, data),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['assessment', assessmentId] });
      queryClient.invalidateQueries({ queryKey: ['instructor-assessments'] });
      toast.success('Assessment settings saved!');
      navigate('/instructor/assessments');
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to save settings');
    },
  });

  const saveResultSettingsMutation = useMutation({
    mutationFn: (data) => updateAssessmentResultSettings(assessmentId, data),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['assessment-result-settings', assessmentId] });
      toast.success('Result settings saved!');
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to save result settings');
    },
  });

  const handleResultSettingsSubmit = (e) => {
    e.preventDefault();
    const tm = totalMarks || 0;
    // Coding: passing marks are stored as a percentage of the derived per-attempt
    // total (Questions per Attempt × Marks per Question), never as a raw number.
    const codingPassPct = codingDerivedTotal > 0
      ? Math.round((Math.min(Number(resultSettings.passMarksRaw) || 0, codingDerivedTotal) / codingDerivedTotal) * 100)
      : 100;
    const payload = {
      passMarks: assessmentKind === 'coding'
        ? codingPassPct
        : (tm > 0 ? Math.round((resultSettings.passMarksRaw / tm) * 100) : 100),
      negativeMarking: Number(resultSettings.negativeMarking) || 0,
      totalMarks: assessmentKind === 'coding'
        ? (Number(resultSettings.totalMarks) > 0 ? Number(resultSettings.totalMarks) : null)
        : null,
      marksPerQuestion: (assessmentKind === 'mcq' || assessmentKind === 'linux')
        ? (Number(resultSettings.marksPerQuestion) || null)
        : null,
      partialCredit: assessmentKind === 'linux'
        ? (Number(resultSettings.partialCredit) || null)
        : null,
      questionCount: resultSettings.questionCount === '' || resultSettings.questionCount == null
        ? null
        : Number(resultSettings.questionCount),
      attemptLimit: resultSettings.attemptLimit === '' || resultSettings.attemptLimit == null
        ? null
        : Number(resultSettings.attemptLimit),
      resultVisibility: resultSettings.resultVisibility,
      showProctoringInfo: resultSettings.showProctoringInfo,
      showDetailedResult: resultSettings.showDetailedResult,
    };
    saveResultSettingsMutation.mutate(payload);
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    if (!form.title) {
      toast.error('Please fill in the title');
      return;
    }
    saveMutation.mutate({
      title: form.title,
      description: form.description,
    });
  };

  if (isLoading) {
    return <LoadingSpinner message="Loading assessment settings..." className="h-64" />;
  }

  return (
    <div className="pb-6">
      <PageHeader
        title="Assessment Settings"
        backTo="/instructor/assessments"
        backLabel="Back to Assessments"
        actions={
          assessment?.status && (
            <span className={`px-2.5 py-1 text-xs font-semibold rounded-full ${
              assessment.status === 'DRAFT' ? 'bg-gray-100 text-gray-600' :
              assessment.status === 'SCHEDULED' ? 'bg-blue-100 text-blue-700' :
              'bg-green-100 text-green-700'
            }`}>
              {ASSESSMENT_STATUS[assessment.status]?.label || assessment.status}
            </span>
          )
        }
      >
        <div className="flex items-center gap-2">
          <BookOpen className="h-4 w-4 text-indigo-500" />
          <span className="text-gray-600">{assessment?.course?.title}</span>
        </div>
      </PageHeader>

<form onSubmit={handleSubmit} className="space-y-6">
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6 items-start">

          {/* ── Left column: Assessment Details + Scoring ── */}
          <div className="lg:col-span-2 space-y-6">
            <section className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden">
              <header className="px-5 py-3.5 border-b border-gray-100 flex items-center gap-2">
                <BookOpen className="h-4 w-4 text-indigo-500" />
                <h2 className="text-sm font-semibold text-gray-900">Assessment Details</h2>
              </header>
              <div className="p-5 space-y-4">
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Title *</label>
                  <input
                    type="text"
                    value={form.title}
                    onChange={(e) => setForm({ ...form, title: e.target.value })}
                    className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                    required
                  />
                </div>
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Description</label>
                  <textarea
                    value={form.description}
                    onChange={(e) => setForm({ ...form, description: e.target.value })}
                    className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent h-20 resize-none"
                  />
                </div>
                <p className="text-xs text-gray-500">
                  Schedule, duration, booking capacity and time windows are managed by the
                  Administrator via Booking Management. Instructors do not configure
                  booking slots.
                </p>
              </div>
            </section>

            <section className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden">
              <header className="px-5 py-3.5 border-b border-gray-100 flex items-center justify-between">
                <div>
                  <h2 className="text-sm font-semibold text-gray-900">Scoring</h2>
                  <p className="text-xs text-gray-500 mt-0.5">Marking, pass criteria and negative marking</p>
                </div>
                <span className={`px-2.5 py-1 text-xs font-semibold rounded-full ${
                  assessmentKind === 'mcq' ? 'bg-purple-100 text-purple-700' :
                  assessmentKind === 'linux' ? 'bg-emerald-100 text-emerald-700' :
                  'bg-blue-100 text-blue-700'
                }`}>
                  {assessmentKind === 'mcq' ? 'MCQ' : assessmentKind === 'linux' ? 'Linux' : 'Coding'}
                </span>
              </header>
              <div className="p-5">
                            {/* ── Coding: Marks ── */}
            {assessmentKind === 'coding' && (
              <div className="space-y-4">
                <h3 className="text-sm font-semibold text-gray-700 uppercase tracking-wide">Marks</h3>
                <div className="grid grid-cols-2 gap-4">
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Total Marks</label>
                    <input
                      type="number" min="1"
                      value={resultSettings.totalMarks}
                      onChange={(e) => setResultSettings({
                        ...resultSettings,
                        totalMarks: Math.max(1, Number(e.target.value) || 1),
                      })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                    />
                    <p className="text-xs text-gray-500 mt-1">Marks available for a full attempt</p>
                  </div>
                  <div className="bg-gray-50 rounded-lg p-3">
                    <p className="text-xs text-gray-500 mb-1">Marks per Question (auto)</p>
                    <p className="text-lg font-bold text-gray-900">
                      {codingMarksPerQuestion != null ? codingMarksPerQuestion : '—'}
                    </p>
                    <p className="text-[11px] text-gray-400 mt-0.5">
                      Total Marks ÷ Questions per Attempt
                    </p>
                  </div>
                </div>
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Passing Marks *</label>
                  <input
                    type="number" min="0" max={codingDerivedTotal || 100}
                    value={resultSettings.passMarksRaw}
                    onChange={(e) => setResultSettings({
                      ...resultSettings,
                      passMarksRaw: Math.max(0, Math.min(Number(e.target.value), codingDerivedTotal || 100)),
                    })}
                    className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                  />
                  <p className="text-xs text-gray-500 mt-1">
                    Student needs {resultSettings.passMarksRaw} out of {codingDerivedTotal || 100} marks to pass
                  </p>
                </div>
              </div>
            )}

            {/* ── MCQ: Scoring ── */}
            {assessmentKind === 'mcq' && (
              <div className="space-y-4">
                <h3 className="text-sm font-semibold text-gray-700 uppercase tracking-wide">MCQ Scoring</h3>
                <div className="grid grid-cols-2 gap-4">
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Marks per Question</label>
                    <input
                      type="number" min="1"
                      value={resultSettings.marksPerQuestion}
                      onChange={(e) => setResultSettings({
                        ...resultSettings,
                        marksPerQuestion: Math.max(1, Number(e.target.value) || 1),
                      })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                    />
                    <p className="text-xs text-gray-500 mt-1">Points awarded for each correct answer</p>
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Negative Marking</label>
                    <input
                      type="number" min="0" max="100" step="0.25"
                      value={resultSettings.negativeMarking}
                      onChange={(e) => setResultSettings({
                        ...resultSettings,
                        negativeMarking: Math.max(0, Math.min(Number(e.target.value), 100)),
                      })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                    />
                    <p className="text-xs text-gray-500 mt-1">
                      % of a question's marks deducted for each wrong answer (0 = no negative marking)
                    </p>
                  </div>
                </div>
                <div className="grid grid-cols-2 gap-4">
                  <div className="bg-gray-50 rounded-lg p-3">
                    <p className="text-xs text-gray-500 mb-1">Total Marks</p>
                    <p className="text-lg font-bold text-gray-900">
                      {totalMarks > 0 ? totalMarks : '—'}
                    </p>
                    <p className="text-[11px] text-gray-400 mt-0.5">Questions per attempt × marks per question</p>
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Passing Marks *</label>
                    <input
                      type="number" min="0" max={totalMarks || 100}
                      value={resultSettings.passMarksRaw}
                      onChange={(e) => setResultSettings({
                        ...resultSettings,
                        passMarksRaw: Math.max(0, Math.min(Number(e.target.value), totalMarks || 100)),
                      })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                    />
                    <p className="text-xs text-gray-500 mt-1">
                      {totalMarks > 0
                        ? `Student needs ${resultSettings.passMarksRaw} out of ${totalMarks} marks to pass`
                        : 'Add questions to set the total marks'}
                    </p>
                  </div>
                </div>
              </div>
            )}


            {/* ── MCQ: Scoring ── */}
            {assessmentKind === 'mcq' && (
              <div className="space-y-4">
                <h3 className="text-sm font-semibold text-gray-700 uppercase tracking-wide">MCQ Scoring</h3>
                <div className="grid grid-cols-2 gap-4">
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Marks per Question</label>
                    <input
                      type="number" min="1"
                      value={resultSettings.marksPerQuestion}
                      onChange={(e) => setResultSettings({
                        ...resultSettings,
                        marksPerQuestion: Math.max(1, Number(e.target.value) || 1),
                      })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                    />
                    <p className="text-xs text-gray-500 mt-1">Points awarded for each correct answer</p>
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Negative Marking</label>
                    <input
                      type="number" min="0" max="100" step="0.25"
                      value={resultSettings.negativeMarking}
                      onChange={(e) => setResultSettings({
                        ...resultSettings,
                        negativeMarking: Math.max(0, Math.min(Number(e.target.value), 100)),
                      })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                    />
                    <p className="text-xs text-gray-500 mt-1">
                      % of a question's marks deducted for each wrong answer (0 = no negative marking)
                    </p>
                  </div>
                </div>
                <div className="grid grid-cols-2 gap-4">
                  <div className="bg-gray-50 rounded-lg p-3">
                    <p className="text-xs text-gray-500 mb-1">Total Marks</p>
                    <p className="text-lg font-bold text-gray-900">
                      {totalMarks > 0 ? totalMarks : '—'}
                    </p>
                    <p className="text-[11px] text-gray-400 mt-0.5">Questions per attempt × marks per question</p>
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Passing Marks *</label>
                    <input
                      type="number" min="0" max={totalMarks || 100}
                      value={resultSettings.passMarksRaw}
                      onChange={(e) => setResultSettings({
                        ...resultSettings,
                        passMarksRaw: Math.max(0, Math.min(Number(e.target.value), totalMarks || 100)),
                      })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                    />
                    <p className="text-xs text-gray-500 mt-1">
                      {totalMarks > 0
                        ? `Student needs ${resultSettings.passMarksRaw} out of ${totalMarks} marks to pass`
                        : 'Add questions to set the total marks'}
                    </p>
                  </div>
                </div>
              </div>
            )}


            {/* ── Linux: Scoring ── */}
            {assessmentKind === 'linux' && (
              <div className="space-y-4">
                <h3 className="text-sm font-semibold text-gray-700 uppercase tracking-wide">Linux Scoring</h3>
                <div className="grid grid-cols-2 gap-4">
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Marks per Question</label>
                    <input
                      type="number" min="1"
                      value={resultSettings.marksPerQuestion}
                      onChange={(e) => setResultSettings({
                        ...resultSettings,
                        marksPerQuestion: Math.max(1, Number(e.target.value) || 1),
                      })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                    />
                    <p className="text-xs text-gray-500 mt-1">Points for a fully PASSED task</p>
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Partial Credit</label>
                    <input
                      type="number" min="0"
                      value={resultSettings.partialCredit}
                      onChange={(e) => setResultSettings({
                        ...resultSettings,
                        partialCredit: Math.max(0, Number(e.target.value) || 0),
                      })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                    />
                    <p className="text-xs text-gray-500 mt-1">Marks awarded for a PARTIAL result (0 = no partial credit)</p>
                  </div>
                </div>
                <div className="grid grid-cols-2 gap-4">
                  <div className="bg-gray-50 rounded-lg p-3">
                    <p className="text-xs text-gray-500 mb-1">Total Marks</p>
                    <p className="text-lg font-bold text-gray-900">
                      {totalMarks > 0 ? totalMarks : '—'}
                    </p>
                    <p className="text-[11px] text-gray-400 mt-0.5">Questions per attempt × marks per question</p>
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Passing Marks *</label>
                    <input
                      type="number" min="0" max={totalMarks || 100}
                      value={resultSettings.passMarksRaw}
                      onChange={(e) => setResultSettings({
                        ...resultSettings,
                        passMarksRaw: Math.max(0, Math.min(Number(e.target.value), totalMarks || 100)),
                      })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                    />
                    <p className="text-xs text-gray-500 mt-1">
                      {totalMarks > 0
                        ? `Student needs ${resultSettings.passMarksRaw} out of ${totalMarks} marks to pass`
                        : 'Add questions to set the total marks'}
                    </p>
                  </div>
                </div>
              </div>
            )}

            </div>
            </section>
          </div>

          {/* ── Right column: Questions & Attempts + Visibility + Actions ── */}
          <div className="space-y-6">
            <section className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden">
              <header className="px-5 py-3.5 border-b border-gray-100 flex items-center gap-2">
                <ListOrdered className="h-4 w-4 text-indigo-500" />
                <h2 className="text-sm font-semibold text-gray-900">Questions &amp; Attempts</h2>
              </header>
              <div className="p-5 space-y-4">
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Questions per Attempt</label>
                  <input
                    type="number" min="1" placeholder="All questions"
                    value={resultSettings.questionCount}
                    onChange={(e) => setResultSettings({ ...resultSettings, questionCount: e.target.value })}
                    className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                  />
                  <p className="text-xs text-gray-500 mt-1">
                    {assessmentKind === 'coding'
                      ? 'Each student gets this many questions — Marks per Question is auto-derived.'
                      : 'Randomly draws this many questions per student. Leave empty to present every question.'}
                  </p>
                </div>
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Attempt Limit</label>
                  <input
                    type="number" min="1" placeholder="Unlimited"
                    value={resultSettings.attemptLimit}
                    onChange={(e) => setResultSettings({ ...resultSettings, attemptLimit: e.target.value })}
                    className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                  />
                  <p className="text-xs text-gray-500 mt-1">Leave empty for unlimited attempts.</p>
                </div>
              </div>
            </section>

            <section className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden">
              <header className="px-5 py-3.5 border-b border-gray-100 flex items-center gap-2">
                <Eye className="h-4 w-4 text-indigo-500" />
                <h2 className="text-sm font-semibold text-gray-900">Student Visibility</h2>
              </header>
              <div className="p-5 space-y-4">
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Result Visibility</label>
                  <select
                    value={resultSettings.resultVisibility}
                    onChange={(e) => setResultSettings({ ...resultSettings, resultVisibility: e.target.value })}
                    className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent bg-white"
                  >
                    <option value="IMMEDIATE">Immediate — right after submission</option>
                    <option value="MANUAL">Manual — instructor publishes later</option>
                  </select>
                  <p className="text-xs text-gray-500 mt-1">When Manual, students see "Result Awaited" until you publish.</p>
                </div>
                <label className="flex items-center gap-3 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={resultSettings.showProctoringInfo}
                    onChange={(e) => setResultSettings({ ...resultSettings, showProctoringInfo: e.target.checked })}
                    className="h-4 w-4 text-indigo-600 rounded border-gray-300"
                  />
                  <span className="text-sm font-medium text-gray-700 flex items-center gap-1.5">
                    <ShieldCheck className="h-4 w-4 text-gray-500" /> Show proctoring details
                  </span>
                </label>
                <label className="flex items-center gap-3 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={resultSettings.showDetailedResult}
                    onChange={(e) => setResultSettings({ ...resultSettings, showDetailedResult: e.target.checked })}
                    className="h-4 w-4 text-indigo-600 rounded border-gray-300"
                  />
                  <span className="text-sm font-medium text-gray-700 flex items-center gap-1.5">
                    <FileSearch className="h-4 w-4 text-gray-500" /> Show detailed results &amp; source
                  </span>
                </label>
              </div>
            </section>

            <section className="bg-white rounded-xl shadow-sm border border-gray-200 p-5">
              <button
                type="button"
                onClick={handleResultSettingsSubmit}
                disabled={saveResultSettingsMutation.isPending}
                className="inline-flex w-full items-center justify-center gap-2 px-4 py-2.5 text-sm font-medium text-white bg-slate-700 hover:bg-slate-800 rounded-lg transition-colors disabled:opacity-50"
              >
                <Save className="h-4 w-4" />
                {saveResultSettingsMutation.isPending ? 'Saving...' : 'Save Result Settings'}
              </button>
            </section>
          </div>
        </div>

        <div className="flex justify-end gap-3 border-t border-gray-100 pt-5">
          <Link
            to="/instructor/assessments"
            className="px-4 py-2 text-sm font-medium text-gray-700 bg-white border border-gray-300 rounded-lg hover:bg-gray-50"
          >
            Cancel
          </Link>
          <button
            type="submit"
            disabled={saveMutation.isPending}
            className="inline-flex items-center gap-2 px-6 py-2 text-sm font-medium text-white bg-indigo-600 hover:bg-indigo-700 rounded-lg transition-colors disabled:opacity-50"
          >
            <Save className="h-4 w-4" />
            {saveMutation.isPending ? 'Saving...' : 'Save Settings'}
          </button>
        </div>
      </form>
    </div>
  );
}
