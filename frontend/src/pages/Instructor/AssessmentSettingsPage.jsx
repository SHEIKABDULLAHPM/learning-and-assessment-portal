import { useState, useEffect } from 'react';
import { useParams, Link, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Calendar, Clock, Users, Save, BookOpen,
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
    scheduledAt: '',
    durationMinutes: 60,
    slotStartDate: '',
    slotEndDate: '',
    slotStartHour: 9,
    slotEndHour: 18,
    capacityPerSlot: '',
  });

  useEffect(() => {
    if (assessment) {
      const timer = window.setTimeout(() => {
        setForm({
          title: assessment.title || '',
          description: assessment.description || '',
          scheduledAt: assessment.scheduledAt
            ? new Date(assessment.scheduledAt).toISOString().slice(0, 16)
            : '',
          durationMinutes: assessment.durationMinutes || 60,
          slotStartDate: assessment.slotStartDate || '',
          slotEndDate: assessment.slotEndDate || '',
          slotStartHour: assessment.slotStartHour ?? 9,
          slotEndHour: assessment.slotEndHour ?? 18,
          capacityPerSlot: assessment.capacityPerSlot ?? '',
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
      toast.success('Assessment settings saved! Status updated to Scheduled.');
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
    if (!form.title || !form.scheduledAt) {
      toast.error('Please fill in title and schedule date');
      return;
    }
    saveMutation.mutate({
      ...form,
      durationMinutes: Number(form.durationMinutes),
      slotStartHour: Number(form.slotStartHour),
      slotEndHour: Number(form.slotEndHour),
      capacityPerSlot: form.capacityPerSlot === '' || form.capacityPerSlot == null ? null : Number(form.capacityPerSlot),
    });
  };

  if (isLoading) {
    return <LoadingSpinner message="Loading assessment settings..." className="h-64" />;
  }

  return (
    <div className="max-w-2xl mx-auto">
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
        {assessment?.status === 'DRAFT' && (
          <p className="text-sm text-amber-600 bg-amber-50 rounded-lg p-3 mt-3">
            This assessment is in Draft status. Configure the schedule and save to make it available for students to book.
          </p>
        )}
      </PageHeader>

      <form onSubmit={handleSubmit} className="space-y-6">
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
                required
              />
            </div>
            <div className="md:col-span-2">
              <label className="block text-sm font-medium text-gray-700 mb-1">Description</label>
              <textarea
                value={form.description}
                onChange={(e) => setForm({ ...form, description: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent h-20 resize-none"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">
                <Calendar className="h-3.5 w-3.5 inline mr-1" />
                Schedule Date & Time *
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
                onChange={(e) => setForm({ ...form, durationMinutes: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                min="15"
                max="300"
              />
            </div>

            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">
                <Users className="h-3.5 w-3.5 inline mr-1" />
                Capacity Per Slot
              </label>
              <input
                type="number"
                value={form.capacityPerSlot}
                onChange={(e) => setForm({ ...form, capacityPerSlot: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                min="1"
                max="500"
                placeholder="Leave empty for global capacity"
              />
              <p className="text-xs text-gray-500 mt-1">Per time-window capacity. When set, each hourly slot allows this many bookings independently.</p>
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Slot Start Date</label>
              <input
                type="date"
                value={form.slotStartDate}
                onChange={(e) => setForm({ ...form, slotStartDate: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Slot End Date</label>
              <input
                type="date"
                value={form.slotEndDate}
                onChange={(e) => setForm({ ...form, slotEndDate: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
              />
            </div>
            <div className="md:col-span-2">
              <label className="block text-sm font-medium text-gray-700 mb-1">Daily Slot Start Hour</label>
              <input
                type="number"
                min="0"
                max="23"
                value={form.slotStartHour}
                onChange={(e) => setForm({ ...form, slotStartHour: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
              />
            </div>
            <div className="md:col-span-2">
              <label className="block text-sm font-medium text-gray-700 mb-1">Daily Slot End Hour</label>
              <input
                type="number"
                min="1"
                max="24"
                value={form.slotEndHour}
                onChange={(e) => setForm({ ...form, slotEndHour: e.target.value })}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
              />
              <p className="text-xs text-gray-500 mt-1">Hourly slots are generated from the start hour up to (but not including) the end hour.</p>
            </div>
          </div>
        </div>

        <div className="bg-white rounded-xl shadow-sm border border-gray-200 overflow-hidden">
          <div className="px-6 py-4 border-b border-gray-100">
            <div className="flex items-center justify-between">
              <div>
                <h2 className="text-lg font-semibold text-gray-900">Result Settings</h2>
                <p className="text-sm text-gray-500 mt-0.5">
                  Configure scoring, attempts, and student visibility.
                </p>
              </div>
              <span className={`px-2.5 py-1 text-xs font-semibold rounded-full ${
                assessmentKind === 'mcq' ? 'bg-purple-100 text-purple-700' :
                assessmentKind === 'linux' ? 'bg-emerald-100 text-emerald-700' :
                'bg-blue-100 text-blue-700'
              }`}>
                {assessmentKind === 'mcq' ? 'MCQ' : assessmentKind === 'linux' ? 'Linux' : 'Coding'}
              </span>
            </div>
          </div>
          <div className="p-6 space-y-6">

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

            {/* ── Questions & Attempts (shared) ── */}
            <div className="space-y-4">
              <h3 className="text-sm font-semibold text-gray-700 uppercase tracking-wide">Questions & Attempts</h3>
              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">
                    <ListOrdered className="h-3.5 w-3.5 inline mr-1" />
                    Questions per Attempt
                  </label>
                  <input
                    type="number" min="1" placeholder="All questions"
                    value={resultSettings.questionCount}
                    onChange={(e) => setResultSettings({ ...resultSettings, questionCount: e.target.value })}
                    className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                  />
                  <p className="text-xs text-gray-500 mt-1">
                    {assessmentKind === 'coding'
                      ? 'Each student gets this many questions — Marks per Question is auto-derived from Total Marks ÷ this count.'
                      : 'Randomly draws this many questions per student. Leave empty to present every question.'}
                  </p>
                </div>
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">
                    <ListOrdered className="h-3.5 w-3.5 inline mr-1" />
                    Attempt Limit
                  </label>
                  <input
                    type="number" min="1" placeholder="Unlimited"
                    value={resultSettings.attemptLimit}
                    onChange={(e) => setResultSettings({ ...resultSettings, attemptLimit: e.target.value })}
                    className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                  />
                  <p className="text-xs text-gray-500 mt-1">Leave empty for unlimited attempts.</p>
                </div>
              </div>
            </div>

            {/* ── Student Visibility (shared) ── */}
            <div className="space-y-4">
              <h3 className="text-sm font-semibold text-gray-700 uppercase tracking-wide">Student Visibility</h3>
              <div className="grid grid-cols-1 gap-4">
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">
                    <Eye className="h-3.5 w-3.5 inline mr-1" />
                    Result Visibility
                  </label>
                  <select
                    value={resultSettings.resultVisibility}
                    onChange={(e) => setResultSettings({ ...resultSettings, resultVisibility: e.target.value })}
                    className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent bg-white"
                  >
                    <option value="IMMEDIATE">Immediate — students see results right after submission</option>
                    <option value="MANUAL">Manual — instructor publishes results later</option>
                  </select>
                  <p className="text-xs text-gray-500 mt-1">
                    When Manual, students see "Result Awaited" until you publish.
                  </p>
                </div>
                <div className="space-y-3">
                  <label className="flex items-center gap-3 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={resultSettings.showProctoringInfo}
                      onChange={(e) => setResultSettings({ ...resultSettings, showProctoringInfo: e.target.checked })}
                      className="h-4 w-4 text-indigo-600 rounded border-gray-300"
                    />
                    <span className="text-sm font-medium text-gray-700 flex items-center gap-1.5">
                      <ShieldCheck className="h-4 w-4 text-blue-500" />
                      Show proctoring details to students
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
                      <FileSearch className="h-4 w-4 text-blue-500" />
                      Show detailed question results & source code
                    </span>
                  </label>
                  <p className="text-xs text-gray-500 pl-7">
                    Proctoring details (IP, browser, tab switches, violations) and submitted source code.
                  </p>
                </div>
              </div>
            </div>

            {/* ── Save ── */}
            <div className="flex justify-end pt-2">
              <button
                type="button"
                onClick={handleResultSettingsSubmit}
                disabled={saveResultSettingsMutation.isPending}
                className="inline-flex items-center gap-2 px-4 py-2 text-sm font-medium text-white bg-slate-700 hover:bg-slate-800 rounded-lg transition-colors disabled:opacity-50"
              >
                <Save className="h-4 w-4" />
                {saveResultSettingsMutation.isPending ? 'Saving...' : 'Save Result Settings'}
              </button>
            </div>
          </div>
        </div>

        <div className="flex justify-end gap-3">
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
            {saveMutation.isPending ? 'Saving...' : 'Save & Schedule'}
          </button>
        </div>
      </form>
    </div>
  );
}
