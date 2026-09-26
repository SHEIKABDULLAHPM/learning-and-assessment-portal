import { useState, useEffect } from 'react';
import { useParams, Link, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Save, BookOpen,
  Eye, ListOrdered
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

  // All marks criteria are stored as-is. Nullable fields stay '' (sent as null)
  // rather than being seeded with a made-up default — fabricating a value here
  // used to overwrite every question's real marks on unrelated saves. The
  // passing percentage is likewise left empty until the real setting arrives;
  // the form is disabled while loading so a guess can never be saved over the
  // instructor's configured criterion.
  const [resultSettings, setResultSettings] = useState({
    passPercentage: '',
    negativeMarking: 0,
    totalMarks: '',
    marksPerQuestion: '',
    partialCredit: '',
    questionCount: '',
    attemptLimit: '',
    resultVisibility: 'IMMEDIATE',
  });

  const { data: loadedResultSettings, isLoading: resultSettingsLoading } = useQuery({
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

  const bankSize = assessment?.questions?.length || 0;

  // Questions actually answered per attempt: a configured count capped at the
  // question bank, otherwise every question in the bank. Mirrors the backend's
  // scoringPlan so the live preview can never disagree with the saved value.
  const questionsPerAttempt = (() => {
    const q = Number(resultSettings.questionCount);
    if (Number.isFinite(q) && q > 0) return bankSize > 0 ? Math.min(q, bankSize) : q;
    return bankSize;
  })();

  const totalMarks = (() => {
    const raw = Number(resultSettings.totalMarks);
    if (assessmentKind === 'coding') {
      return raw > 0 ? raw : (loadedResultSettings?.totalMarks ?? 0);
    }
    const each = Number(resultSettings.marksPerQuestion);
    if (Number.isFinite(each) && each > 0) return questionsPerAttempt * each;
    return loadedResultSettings?.totalMarks ?? 0;
  })();

  // Passing criteria is a percentage; the absolute passing marks are always
  // derived from the total, never configured or stored independently. Rounded UP so
  // the shown threshold is one the student can actually reach (47/79 = 59.5% would
  // still fail a 60% criterion, so 60% of 79 is 48 marks, not 47).
  const passPercentage = Math.max(0, Math.min(Number(resultSettings.passPercentage) || 0, 100));
  const passingMarks = totalMarks > 0
    ? Math.ceil((totalMarks * passPercentage) / 100)
    : 0;

  // Coding derives marks per question from the instructor's total ÷ questions per
  // attempt (the same split the backend applies when the total is saved).
  const codingMarksPerQuestion = assessmentKind === 'coding' && totalMarks > 0 && questionsPerAttempt > 0
    ? Math.max(1, Math.round(totalMarks / questionsPerAttempt))
    : null;

  useEffect(() => {
    if (loadedResultSettings) {
      setResultSettings({
        // The API always returns the stored criterion, so no fallback guess is
        // needed here — mirroring it would hide a genuine "unset" behind 50.
        passPercentage: loadedResultSettings.passMarks ?? '',
        negativeMarking: loadedResultSettings.negativeMarking ?? 0,
        totalMarks: loadedResultSettings.totalMarks ?? '',
        marksPerQuestion: loadedResultSettings.marksPerQuestion ?? '',
        partialCredit: loadedResultSettings.partialCredit ?? '',
        questionCount: loadedResultSettings.questionCount ?? '',
        attemptLimit: loadedResultSettings.attemptLimit ?? '',
        resultVisibility: loadedResultSettings.resultVisibility || 'IMMEDIATE',
      });
    }
  }, [loadedResultSettings]);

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
    // Never submit before the real settings have loaded — the form fields start
    // empty precisely so no fabricated default can be written over the
    // instructor's configured values.
    if (resultSettingsLoading) return;
    const toNum = (v) => {
      const n = Number(v);
      return Number.isFinite(n) && n > 0 ? n : null;
    };
    // Partial Credit is the one optional number where 0 is a MEANINGFUL value
    // ("no partial credit"), so it must not be collapsed into null by toNum —
    // the backend treats a null here as "clear", which would have kept a stale
    // percentage in place instead of switching partial credit off.
    const partial = resultSettings.partialCredit === '' ? null : Number(resultSettings.partialCredit);
    // passMarks is the configured passing PERCENTAGE and is sent unchanged. The
    // absolute passing marks are derived on both sides from total × percentage,
    // so converting back from a rounded mark value here is what previously
    // corrupted the criterion (e.g. 47/79 re-entered as 59%).
    const payload = {
      passMarks: Math.round(passPercentage),
      negativeMarking: Number(resultSettings.negativeMarking) || 0,
      totalMarks: assessmentKind === 'coding' ? toNum(resultSettings.totalMarks) : null,
      marksPerQuestion: assessmentKind === 'mcq' || assessmentKind === 'linux'
        ? toNum(resultSettings.marksPerQuestion)
        : null,
      partialCredit: assessmentKind === 'linux' ? partial : null,
      questionCount: toNum(resultSettings.questionCount),
      attemptLimit: toNum(resultSettings.attemptLimit),
      resultVisibility: resultSettings.resultVisibility,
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
                        totalMarks: e.target.value,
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
                  <label className="block text-sm font-medium text-gray-700 mb-1">Passing Percentage *</label>
                  <input
                    type="number" min="0" max="100"
                    value={resultSettings.passPercentage}
                    onChange={(e) => setResultSettings({
                      ...resultSettings,
                      passPercentage: Math.max(0, Math.min(Number(e.target.value) || 0, 100)),
                    })}
                    className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                  />
                  <p className="text-xs text-gray-500 mt-1">
                    {totalMarks > 0
                      ? `Student needs ${passingMarks} out of ${totalMarks} marks to pass (${passPercentage}%)`
                      : 'Add questions and a total to set the passing criteria'}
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
                        marksPerQuestion: e.target.value,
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
                    <p className="text-[11px] text-gray-400 mt-0.5">
                      {questionsPerAttempt > 0
                        ? `${questionsPerAttempt} questions per attempt × marks per question`
                        : 'Questions per attempt × marks per question'}
                    </p>
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Passing Percentage *</label>
                    <input
                      type="number" min="0" max="100"
                      value={resultSettings.passPercentage}
                      onChange={(e) => setResultSettings({
                        ...resultSettings,
                        passPercentage: Math.max(0, Math.min(Number(e.target.value) || 0, 100)),
                      })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                    />
                    <p className="text-xs text-gray-500 mt-1">
                      {totalMarks > 0
                        ? `Student needs ${passingMarks} out of ${totalMarks} marks to pass (${passPercentage}%)`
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
                        marksPerQuestion: e.target.value,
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
                        partialCredit: e.target.value,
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
                    <p className="text-[11px] text-gray-400 mt-0.5">
                      {questionsPerAttempt > 0
                        ? `${questionsPerAttempt} questions per attempt × marks per question`
                        : 'Questions per attempt × marks per question'}
                    </p>
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Passing Percentage *</label>
                    <input
                      type="number" min="0" max="100"
                      value={resultSettings.passPercentage}
                      onChange={(e) => setResultSettings({
                        ...resultSettings,
                        passPercentage: Math.max(0, Math.min(Number(e.target.value) || 0, 100)),
                      })}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
                    />
                    <p className="text-xs text-gray-500 mt-1">
                      {totalMarks > 0
                        ? `Student needs ${passingMarks} out of ${totalMarks} marks to pass (${passPercentage}%)`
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
                <h2 className="text-sm font-semibold text-gray-900">Result Settings</h2>
              </header>
              <div className="p-5 space-y-4">
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Correction Mode</label>
                  <select
                    value={resultSettings.resultVisibility}
                    onChange={(e) => setResultSettings({ ...resultSettings, resultVisibility: e.target.value })}
                    className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent bg-white"
                  >
                    <option value="IMMEDIATE">Automatic Correction — grade right after submission</option>
                    <option value="MANUAL">Manual Correction — instructor issues a verdict</option>
                  </select>
                  <p className="text-xs text-gray-500 mt-1">
                    Manual Correction: the result stays "Pending" until you mark it Cleared or Not Cleared
                    from the student report. Re-booking is locked while pending.
                  </p>
                </div>
              </div>
            </section>

            <section className="bg-white rounded-xl shadow-sm border border-gray-200 p-5">
              <button
                type="button"
                onClick={handleResultSettingsSubmit}
                disabled={saveResultSettingsMutation.isPending || resultSettingsLoading}
                className="inline-flex w-full items-center justify-center gap-2 px-4 py-2.5 text-sm font-medium text-white bg-slate-700 hover:bg-slate-800 rounded-lg transition-colors disabled:opacity-50"
              >
                <Save className="h-4 w-4" />
                {saveResultSettingsMutation.isPending
                  ? 'Saving...'
                  : resultSettingsLoading
                    ? 'Loading settings...'
                    : 'Save Result Settings'}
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
