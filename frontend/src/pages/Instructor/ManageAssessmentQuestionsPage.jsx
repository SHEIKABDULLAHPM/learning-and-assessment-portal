import { useParams, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Code2, Trash2, PlusCircle, Eye, EyeOff, Edit2, TerminalSquare, Save, RotateCcw, Copy, Hash, CheckCircle2, XCircle, ChevronRight, Layers, Lock, CodeXml, ListChecks, Terminal, ShieldAlert, RefreshCw, Target } from 'lucide-react';
import {
  getCourseObeSnapshot,
  listAssessmentQuestionObjectives,
  replaceQuestionObjectives,
} from '../../features/obe/obeService';
import {
  getAssessmentQuestions,
  getAssessment,
  addQuestion,
  deleteAssessmentQuestion,
  deleteAllAssessmentQuestions,
  getLinuxMarkedSheet,
  updateLinuxMarkedSheet,
  getAssessmentSections,
} from '../../features/assessment/assessmentService';
import AssessmentCSVUpload from '../../components/instructor/AssessmentCSVUpload';
import AssessmentQuestionModal from '../../components/instructor/AssessmentQuestionModal';
import SectionManager from '../../features/assessment/SectionManager';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import PageHeader from '../../components/common/PageHeader';
import Button from '../../components/ui/Button';
import toast from 'react-hot-toast';
import { useState, useEffect, useEffectEvent, useMemo } from 'react';

const FORMAT_META = {
  coding: { label: 'Coding', icon: CodeXml, chip: 'bg-indigo-50 text-indigo-700 border-indigo-200' },
  mcq: { label: 'MCQ', icon: ListChecks, chip: 'bg-violet-50 text-violet-700 border-violet-200' },
  linux: { label: 'Linux', icon: Terminal, chip: 'bg-emerald-50 text-emerald-700 border-emerald-200' },
};

export default function ManageAssessmentQuestionsPage() {
  const { assessmentId } = useParams();
  const queryClient = useQueryClient();
  // Modal state is section-scoped: `activeSection` is the card the modal was opened from.
  const [modalState, setModalState] = useState(null); // { section, question }
  const [confirmDeleteQuestionId, setConfirmDeleteQuestionId] = useState(null);
  const [confirmDeleteAll, setConfirmDeleteAll] = useState(false);
  const [taggingQuestion, setTaggingQuestion] = useState(null);
  const [selectedObjectiveIds, setSelectedObjectiveIds] = useState([]);

  const { data: assessment, isLoading: loadingAssessment } = useQuery({
    queryKey: ['assessment', assessmentId],
    queryFn: () => getAssessment(assessmentId),
    staleTime: 5 * 60 * 1000,
  });

  const {
    data: assessmentSections = [],
    isLoading: loadingSections,
    isError: sectionsError,
    error: sectionsErrorDetail,
    refetch: refetchSections,
  } = useQuery({
    queryKey: ['assessment-sections', assessmentId],
    queryFn: () => getAssessmentSections(assessmentId),
    enabled: !!assessmentId,
    staleTime: 0,
  });

  const { data: questions = [], isLoading, isError: questionsError, error: questionsErrorDetail } = useQuery({
    queryKey: ['assessment-questions', assessmentId],
    queryFn: () => getAssessmentQuestions(assessmentId),
    staleTime: 2 * 60 * 1000,
    select: (data) => (Array.isArray(data) ? data : []),
  });

  // The marked sheet is assessment-wide (Q1..Q10 map positionally across ALL questions),
  // so it is shown whenever ANY section is a Linux section — not just when the whole
  // assessment is Linux, which is what previously hid it on mixed assessments.
  const hasLinuxSection = useMemo(
    () => assessmentSections.some((s) => s?.questionFormat === 'linux'),
    [assessmentSections]
  );

  const { data: markedSheet } = useQuery({
    queryKey: ['assessment-marked-sheet', assessmentId],
    queryFn: () => getLinuxMarkedSheet(assessmentId),
    enabled: hasLinuxSection,
  });

  const [sheetDraft, setSheetDraft] = useState('');
  const [sheetIsDefault, setSheetIsDefault] = useState(true);

  // Mirror the server marked-sheet into the editable draft. Routed through an
  // effect event so the effect itself stays free of synchronous setState calls.
  const hydrateSheetDraft = useEffectEvent((serverSheet) => {
    setSheetDraft(serverSheet.script || '');
    setSheetIsDefault(!!serverSheet.isDefault);
  });
  useEffect(() => {
    if (markedSheet) {
      hydrateSheetDraft(markedSheet);
    }
  }, [markedSheet]);

  const markedSheetMutation = useMutation({
    mutationFn: (script) => updateLinuxMarkedSheet(assessmentId, script),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['assessment-marked-sheet', assessmentId] });
      toast.success('Marked sheet saved');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to save marked sheet'),
  });

  const refreshQuestions = () =>
    queryClient.invalidateQueries({ queryKey: ['assessment-questions', assessmentId] });

  const refreshSections = () =>
    queryClient.invalidateQueries({ queryKey: ['assessment-sections', assessmentId] });

  const courseId = assessment?.course?.courseId;

  const { data: courseObe } = useQuery({
    queryKey: ['course-obe-snapshot', courseId],
    queryFn: () => getCourseObeSnapshot(courseId),
    enabled: !!courseId && !!taggingQuestion,
  });

  const { data: questionTags = [] } = useQuery({
    queryKey: ['assessment-question-objectives', assessmentId],
    queryFn: () => listAssessmentQuestionObjectives(assessmentId),
    enabled: !!assessmentId,
  });

  const saveTagsMutation = useMutation({
    mutationFn: () => replaceQuestionObjectives(assessmentId, taggingQuestion.questionId, selectedObjectiveIds),
    onSuccess: () => {
      toast.success('Objective tags updated');
      setTaggingQuestion(null);
      queryClient.invalidateQueries({ queryKey: ['assessment-question-objectives', assessmentId] });
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to save tags'),
  });

  const deleteMutation = useMutation({
    mutationFn: (questionId) => deleteAssessmentQuestion(questionId),
    onSuccess: () => {
      refreshQuestions();
      refreshSections();
      toast.success('Question deleted');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Delete failed'),
  });

  const deleteAllMutation = useMutation({
    mutationFn: () => deleteAllAssessmentQuestions(assessmentId),
    onSuccess: (data) => {
      refreshQuestions();
      refreshSections();
      toast.success(data?.message || 'All questions deleted');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to delete all questions'),
  });

  const duplicateMutation = useMutation({
    mutationFn: (q) => {
      const payload = {
        title: `${q.title} (Copy)`,
        difficulty: q.difficulty,
        description: q.description || '',
        // Keep the copy in the SAME section (FK authoritative, title as a legacy sync).
        sectionId: q.section?.sectionId ?? null,
        sectionName: q.sectionName,
        starterCode: q.starterCode || '',
        marks: q.marks || 1,
      };
      if (isMcqQuestion(q)) {
        const qType = q.questionType || (q.multipleAnswer ? 'MULTIPLE_ANSWER' : 'SINGLE_ANSWER');
        payload.questionType = qType;
        payload.multipleAnswer = qType === 'MULTIPLE_ANSWER';
        payload.correctAnswer = q.correctAnswer || '';
        if (qType !== 'FILL_BLANK') {
          payload.options = parseOptions(q.optionsJson);
        }
      } else {
        payload.inputFormat = q.inputFormat || '';
        payload.outputFormat = q.outputFormat || '';
        payload.constraints = q.constraints || '';
        payload.sampleInput = q.sampleInput || '';
        payload.sampleOutput = q.sampleOutput || '';
        payload.verificationScript = q.verificationScript || '';
        payload.testCases = (q.testCases || []).map((tc) => ({
          input: tc.input,
          expectedOutput: tc.expectedOutput,
          isHidden: !!tc.isHidden,
        }));
      }
      return addQuestion(assessmentId, payload);
    },
    onSuccess: () => {
      refreshQuestions();
      refreshSections();
      toast.success('Question duplicated');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to duplicate question'),
  });

  const diffColors = {
    EASY: 'bg-green-100 text-green-700',
    MEDIUM: 'bg-yellow-100 text-yellow-700',
    HARD: 'bg-red-100 text-red-700',
  };

  const parseOptions = (optionsJson) => {
    if (!optionsJson) return [];
    try {
      const parsed = JSON.parse(optionsJson);
      return Array.isArray(parsed) ? parsed.map(String) : [];
    } catch {
      return [];
    }
  };

  const isMcqQuestion = (q) => {
    if (q.questionType === 'FILL_BLANK') return true;
    if (!q.optionsJson) return false;
    return parseOptions(q.optionsJson).length > 0;
  };

  const questionTypeLabel = (q) => {
    if (q.questionType === 'MULTIPLE_ANSWER') return 'MCQ · Multiple Answer';
    if (q.questionType === 'FILL_BLANK') return 'Fill in the Blank';
    if (q.questionType === 'SINGLE_ANSWER') return 'MCQ · Single Answer';
    if (q.multipleAnswer) return 'MCQ · Multiple Answer';
    if (q.optionsJson && parseOptions(q.optionsJson).length > 0) return 'MCQ · Single Answer';
    return null;
  };

  const questionTypeBadgeClass = (q) => {
    if (q.questionType === 'FILL_BLANK') return 'bg-amber-50 text-amber-700 border border-amber-200';
    if (q.questionType === 'MULTIPLE_ANSWER' || q.multipleAnswer) return 'bg-violet-50 text-violet-700 border border-violet-200';
    return 'bg-indigo-50 text-indigo-700 border border-indigo-100';
  };

  const answerStatus = (q) => {
    if (!isMcqQuestion(q)) return null;
    return !!(q.correctAnswer && q.correctAnswer.trim());
  };

  const formatAnswer = (q) => {
    if (q.questionType === 'FILL_BLANK' && q.correctAnswer) {
      try {
        const arr = JSON.parse(q.correctAnswer);
        if (Array.isArray(arr)) return arr.join(' | ');
      } catch { /* fall through */ }
      return q.correctAnswer;
    }
    if (q.multipleAnswer && q.correctAnswer) {
      try {
        const arr = JSON.parse(q.correctAnswer);
        if (Array.isArray(arr)) return arr.join(', ');
      } catch { /* fall through */ }
    }
    return q.correctAnswer || '';
  };

  // Questions are filed under the section FK. Anything with no FK (legacy rows) falls
  // back to matching the section by its legacy sectionName, then to an "Unassigned" bucket
  // so a question can never silently disappear from the list.
  const UNASSIGNED = { sectionId: null, title: 'Unassigned', questionFormat: 'coding', __unassigned: true };

  const questionsBySection = useMemo(() => {
    const byId = new Map(assessmentSections.map((s) => [s.sectionId, []]));
    byId.set('__unassigned__', []);
    questions.forEach((q) => {
      const id = q.section?.sectionId;
      if (id != null && byId.has(id)) {
        byId.get(id).push(q);
        return;
      }
      if (id == null && q.sectionName) {
        const byName = assessmentSections.find(
          (s) => (s.title || '').trim().toLowerCase() === q.sectionName.trim().toLowerCase()
        );
        if (byName) {
          byId.get(byName.sectionId).push(q);
          return;
        }
      }
      byId.get('__unassigned__').push(q);
    });
    return byId;
  }, [questions, assessmentSections]);

  /* Header total. A QUESTION COUNT only — this page is the question bank, and the
     marks total is owned by Assessment Settings → Section Scoring. */
  const questionStats = useMemo(() => ({
    questionCount: questions.length,
  }), [questions]);

  /* Section-wise question COUNTS, derived from questionsBySection rather than a
     second pass over questions. That map already owns the section bucketing
     (including the null-sectionId → section-title fallback and the __unassigned__
     bucket), so reusing it is what guarantees a section's counts always add up to
     the same bucket its question list is rendered from.

     Counts only: Easy + Medium + Hard === total. No marks figure is computed or
     shown here — marks are configured and totalled in Assessment Settings →
     Section Scoring, and must not be duplicated on this page. */
  const sectionStats = useMemo(() => {
    const map = new Map();
    questionsBySection.forEach((list, key) => {
      map.set(key, {
        easy: list.filter((q) => q.difficulty === 'EASY').length,
        medium: list.filter((q) => q.difficulty === 'MEDIUM').length,
        hard: list.filter((q) => q.difficulty === 'HARD').length,
        total: list.length,
      });
    });
    return map;
  }, [questionsBySection]);

  // A denied read must be reported as denied. Without this the failed query looks
  // like "this assessment has no sections and no questions", which both misleads
  // a non-owner about their access and hides the 403 from anyone reviewing the
  // backend's authorization behaviour.
  const accessError = sectionsError ? sectionsErrorDetail : (questionsError ? questionsErrorDetail : null);
  // A denied read must be reported as denied. Without this the failed query looks
  // like "this assessment has no sections and no questions", which both misleads a
  // non-owner about their access and hides the 403 from anyone reviewing the
  // backend's authorization behaviour. Rendered after every hook so the order of
  // hooks stays stable.
  if (accessError) {
    const status = accessError?.response?.status;
    return (
      <div className="max-w-3xl">
        <div className="rounded-2xl border border-red-200 bg-red-50 p-6">
          <div className="flex items-start gap-3">
            <ShieldAlert className="h-5 w-5 text-red-600 shrink-0 mt-0.5" />
            <div className="min-w-0 flex-1">
              <h2 className="text-base font-semibold text-red-900">
                {status === 403
                  ? 'You do not have access to this assessment’s questions'
                  : status === 404
                    ? 'This assessment no longer exists'
                    : 'Could not load questions'}
              </h2>
              <p className="text-sm text-red-800 mt-1">
                {accessError?.response?.data?.message
                  || 'You may not own this assessment, or it has been removed.'}
              </p>
              <Button variant="secondary" size="sm" className="mt-4" onClick={() => refetchSections()}>
                <RefreshCw className="h-3.5 w-3.5" /> Retry
              </Button>
            </div>
          </div>
        </div>
      </div>
    );
  }

  if (isLoading || loadingAssessment || loadingSections) {
    return <LoadingSpinner message="Loading questions..." className="h-64" />;
  }

  const assessmentTitle = assessment?.title || 'Assessment';
  const assessmentStatus = assessment?.status || 'DRAFT';
  const unassigned = questionsBySection.get('__unassigned__') || [];

  /* One field renderer for every count tile. A single definition is what guarantees
     the labels and values line up across all tiles and across breakpoints: each tile
     is its own grid cell, so a long value truncates inside its own box instead of
     pushing the row around. */
  const summaryField = (label, value, valueClass = 'text-gray-900') => (
    <div className="min-w-0 rounded-xl border border-gray-200 bg-gray-50/60 px-3.5 py-3">
      <dt className="text-[11px] font-semibold uppercase tracking-wide text-gray-500">{label}</dt>
      <dd className={`mt-1 truncate text-base font-semibold ${valueClass}`} title={typeof value === 'string' ? value : undefined}>
        {value}
      </dd>
    </div>
  );

  const renderQuestionCard = (q, idx) => (
    <div key={q.questionId} className="bg-white rounded-xl border border-gray-200 shadow-sm overflow-hidden">
      <div className="p-5 space-y-3">
        <div className="flex items-start justify-between">
          <div className="flex items-center gap-3 flex-wrap">
            <span className="text-sm font-bold text-gray-400">#{idx + 1}</span>
            <h3 className="font-semibold text-gray-900">{q.title}</h3>
            {isMcqQuestion(q) ? (
              <span className={`px-2 py-0.5 text-xs font-semibold rounded-full ${questionTypeBadgeClass(q)}`}>
                {questionTypeLabel(q)}
              </span>
            ) : (
              <span className={`px-2 py-0.5 text-xs font-semibold rounded-full ${diffColors[q.difficulty]}`}>
                {q.difficulty}
              </span>
            )}
            <span className="inline-flex items-center gap-1 px-2 py-0.5 text-xs font-semibold rounded-full bg-gray-100 text-gray-700">
              <Hash className="h-3 w-3 text-indigo-500" />
              {q.marks ?? 1} mark{q.marks === 1 ? '' : 's'}
            </span>
            {isMcqQuestion(q) && (
              answerStatus(q) ? (
                <span className="inline-flex items-center gap-1 px-2 py-0.5 text-[11px] font-semibold rounded-full bg-emerald-50 text-emerald-700 border border-emerald-200">
                  <CheckCircle2 className="h-3 w-3" /> Answer set
                </span>
              ) : (
                <span className="inline-flex items-center gap-1 px-2 py-0.5 text-[11px] font-semibold rounded-full bg-red-50 text-red-600 border border-red-200">
                  <XCircle className="h-3 w-3" /> Answer missing
                </span>
              )
            )}
          </div>
          <div className="flex items-center gap-1 shrink-0">
            <button
              onClick={() => {
                const existing = questionTags
                  .filter((t) => t.questionId === q.questionId)
                  .map((t) => t.objectiveId);
                setSelectedObjectiveIds(existing);
                setTaggingQuestion(q);
              }}
              title="Tag Learning Objectives"
              className="p-1.5 text-gray-400 hover:text-emerald-600 hover:bg-emerald-50 rounded-lg"
            >
              <Target className="h-4 w-4" />
            </button>
            <button
              onClick={() => duplicateMutation.mutate(q)}
              disabled={duplicateMutation.isPending}
              title="Duplicate question"
              className="p-1.5 text-gray-400 hover:text-indigo-600 hover:bg-indigo-50 rounded-lg"
            >
              <Copy className="h-4 w-4" />
            </button>
            <button
              onClick={() =>
                setModalState({
                  section: assessmentSections.find((s) => s.sectionId === q.section?.sectionId) || UNASSIGNED,
                  question: q,
                })
              }
              className="p-1.5 text-gray-400 hover:text-indigo-600 hover:bg-indigo-50 rounded-lg"
            >
              <Edit2 className="h-4 w-4" />
            </button>
            <button
              onClick={() => setConfirmDeleteQuestionId(q.questionId)}
              className="p-1.5 text-red-400 hover:text-red-600 hover:bg-red-50 rounded-lg"
            >
              <Trash2 className="h-4 w-4" />
            </button>
          </div>
        </div>

        {isMcqQuestion(q) ? (
          <div className="space-y-2">
            {q.questionType !== 'FILL_BLANK' && parseOptions(q.optionsJson).length > 0 && (
              <div className="flex flex-wrap gap-2">
                {parseOptions(q.optionsJson).map((opt, optIdx) => (
                  <span
                    key={optIdx}
                    className="inline-flex items-center gap-1.5 px-2.5 py-1 text-xs rounded-lg border border-indigo-100 bg-indigo-50/40 text-gray-700"
                  >
                    <span className="font-bold text-indigo-500">
                      {String.fromCharCode(65 + optIdx)}.
                    </span>
                    {opt}
                  </span>
                ))}
              </div>
            )}
            {q.questionType === 'FILL_BLANK' && (
              <p className="text-xs text-amber-600 font-medium">
                Fill-in-the-Blank question — students type the answer directly.
              </p>
            )}
            <p className="text-xs text-gray-500">
              Answer: <span className="font-medium text-gray-700">{formatAnswer(q)}</span>
              <span className="text-gray-400"> · the answer stays on the server, students never see it</span>
            </p>
          </div>
        ) : (
          <>
            <p className="text-sm text-gray-600 line-clamp-2">{q.description}</p>

            <div className="flex items-center gap-4 text-xs text-gray-500">
              <span className="inline-flex items-center gap-1">
                <Eye className="h-3.5 w-3.5 text-green-500" />
                {q.testCases?.filter((tc) => !tc.isHidden).length || 0} visible
              </span>
              <span className="inline-flex items-center gap-1">
                <EyeOff className="h-3.5 w-3.5 text-amber-500" />
                {q.testCases?.filter((tc) => tc.isHidden).length || 0} hidden
              </span>
              <span>{q.testCases?.length || 0} total test cases</span>
            </div>

            {!!(q.testCases?.length) && (
              <div className="grid grid-cols-1 md:grid-cols-2 gap-3 mt-2">
                <div className="bg-green-50 border border-green-100 rounded-lg p-3">
                  <p className="text-xs font-semibold text-green-700 mb-2">Visible Test Cases</p>
                  <div className="space-y-2 max-h-40 overflow-y-auto">
                    {q.testCases
                      .filter((tc) => !tc.isHidden)
                      .map((tc, tcIdx) => (
                        <div key={tc.testCaseId || `v-${tcIdx}`} className="text-xs text-green-900 bg-white rounded p-2 border border-green-100">
                          <p className="font-medium mb-1">Case {tcIdx + 1}</p>
                          <p className="text-[11px] text-gray-600 mb-1">Input</p>
                          <pre className="font-mono whitespace-pre-wrap text-[11px] mb-1">{tc.input}</pre>
                          <p className="text-[11px] text-gray-600 mb-1">Expected Output</p>
                          <pre className="font-mono whitespace-pre-wrap text-[11px]">{tc.expectedOutput}</pre>
                        </div>
                      ))}
                    {q.testCases.filter((tc) => !tc.isHidden).length === 0 && (
                      <p className="text-xs text-gray-500">No visible test cases.</p>
                    )}
                  </div>
                </div>

                <div className="bg-amber-50 border border-amber-100 rounded-lg p-3">
                  <p className="text-xs font-semibold text-amber-700 mb-2">Hidden Test Cases</p>
                  <div className="space-y-2 max-h-40 overflow-y-auto">
                    {q.testCases
                      .filter((tc) => tc.isHidden)
                      .map((tc, tcIdx) => (
                        <div key={tc.testCaseId || `h-${tcIdx}`} className="text-xs text-amber-900 bg-white rounded p-2 border border-amber-100">
                          <p className="font-medium mb-1">Case {tcIdx + 1}</p>
                          <p className="text-[11px] text-gray-600 mb-1">Input</p>
                          <pre className="font-mono whitespace-pre-wrap text-[11px] mb-1">{tc.input}</pre>
                          <p className="text-[11px] text-gray-600 mb-1">Expected Output</p>
                          <pre className="font-mono whitespace-pre-wrap text-[11px]">{tc.expectedOutput}</pre>
                        </div>
                      ))}
                    {q.testCases.filter((tc) => tc.isHidden).length === 0 && (
                      <p className="text-xs text-gray-500">No hidden test cases.</p>
                    )}
                  </div>
                </div>
              </div>
            )}

            {(q.sampleInput || q.sampleOutput) && (
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 mt-2">
                {q.sampleInput && (
                  <div className="bg-gray-50 rounded-lg p-3">
                    <p className="text-xs font-medium text-gray-400 mb-1">Sample Input</p>
                    <pre className="text-xs text-gray-700 font-mono whitespace-pre-wrap">{q.sampleInput}</pre>
                  </div>
                )}
                {q.sampleOutput && (
                  <div className="bg-gray-50 rounded-lg p-3">
                    <p className="text-xs font-medium text-gray-400 mb-1">Sample Output</p>
                    <pre className="text-xs text-gray-700 font-mono whitespace-pre-wrap">{q.sampleOutput}</pre>
                  </div>
                )}
              </div>
            )}
          </>
        )}
      </div>
    </div>
  );

  return (
    <div className="space-y-6">
      {/* Breadcrumb navigation */}
      <div className="flex items-center gap-2 text-sm text-gray-500">
        <Link to="/instructor/assessments" className="hover:text-indigo-600 transition-colors">Assessments</Link>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <span className="text-gray-900 font-medium truncate max-w-75">{assessmentTitle}</span>
        <ChevronRight className="h-3.5 w-3.5 shrink-0" />
        <span className="text-gray-900 font-medium">Questions</span>
      </div>

      <PageHeader
        title={`Questions — ${assessmentTitle}`}
        backTo="/instructor/assessments"
        backLabel="Back to Assessments"
        subtitle={`${questionStats.questionCount} question${questionStats.questionCount === 1 ? '' : 's'} across ${assessmentSections.length} section${assessmentSections.length === 1 ? '' : 's'} · ${assessmentStatus}`}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <Link
              to={`/instructor/assessments/${assessmentId}/blueprint`}
              className="inline-flex items-center gap-1.5 px-3 py-2 text-sm font-medium text-gray-700 bg-white border border-gray-300 rounded-lg hover:bg-gray-50"
            >
              Blueprint
            </Link>
            {questions.length > 0 && (
              <button
                onClick={() => setConfirmDeleteAll(true)}
                disabled={deleteAllMutation.isPending}
                className="inline-flex items-center gap-1.5 px-4 py-2 text-sm font-medium text-red-600 border border-red-200 rounded-lg hover:bg-red-50 disabled:opacity-50 transition-colors"
              >
                <Trash2 className="h-4 w-4" />
                {deleteAllMutation.isPending ? 'Deleting...' : 'Delete All'}
              </button>
            )}
          </div>
        }
      />

      {/* Assessment-wide counts are not repeated here: the page header subtitle
          already carries the assessment-wide question count, and every section
          card below carries its own Easy/Medium/Hard/Total breakdown. Marks are
          absent from this page entirely — they are configured and totalled in
          Assessment Settings → Section Scoring. A duplicate assessment-level card
          was removed to keep one source of truth. */}

      {/* Assessment Sections */}
      <SectionManager
        assessmentId={assessmentId}
        onUpdate={() => {
          queryClient.invalidateQueries({ queryKey: ['assessment', assessmentId] });
          refreshSections();
        }}
      />

      {/* ── Per-section question workspace ──────────────────────────────
          Each section is a self-contained card: its own bulk upload (template and
          validation derived from THIS section's category/type), its own Add Question
          (the section can never be changed from inside the modal), and only that
          section's questions. */}
      {assessmentSections.map((section) => {
        const meta = FORMAT_META[section.questionFormat] || FORMAT_META.coding;
        const FormatIcon = meta.icon;
        const sectionQuestions = questionsBySection.get(section.sectionId) || [];
        const stats = sectionStats.get(section.sectionId) || {
          easy: 0, medium: 0, hard: 0, total: 0,
        };

        return (
          <div
            key={section.sectionId}
            className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden"
          >
            <div className="px-5 py-4 border-b border-gray-100 flex items-start justify-between gap-3 flex-wrap">
              <div className="flex items-start gap-3 min-w-0">
                <span className="p-2 bg-indigo-50 text-indigo-600 rounded-lg shrink-0">
                  <Layers className="h-5 w-5" />
                </span>
                <div className="min-w-0">
                  <div className="flex items-center gap-2 flex-wrap">
                    <h3 className="font-semibold text-gray-900 truncate">{section.title}</h3>
                    <span className="text-xs font-semibold text-gray-400">
                      #{section.displayOrder ?? section.sectionId}
                    </span>
                    <span className={`inline-flex items-center gap-1.5 px-2.5 py-0.5 text-xs font-semibold rounded-full border ${meta.chip}`}>
                      <FormatIcon className="h-3.5 w-3.5" />
                      {meta.label}
                    </span>
                    {section.enabled === false && (
                      <span className="px-2.5 py-0.5 text-xs font-semibold rounded-full bg-gray-100 text-gray-600">
                        Disabled
                      </span>
                    )}
                  </div>
                  <p className="text-xs text-gray-500 mt-1 flex items-center gap-1.5 flex-wrap">
                    <span className="inline-flex items-center gap-1">
                      <Lock className="h-3 w-3 text-indigo-400" />
                      Bulk upload and Add Question are locked to this section
                    </span>
                    {(section.category?.name || section.type?.name) && (
                      <>
                        <span className="text-gray-300">·</span>
                        <span>
                          {[
                            section.category?.name,
                            section.type?.name,
                          ].filter(Boolean).join(' / ')}
                        </span>
                      </>
                    )}
                    <span className="text-gray-300">·</span>
                    <span>{sectionQuestions.length} question(s)</span>
                  </p>
                </div>
              </div>

              {/* Section-wise counts, inside this section's own card. Same
                  summaryField renderer used everywhere, so every tile on the page
                  reads as one system.

                  This page is about the QUESTION BANK, so every tile here is a question
                  count and the four must reconcile: Easy + Medium + Hard === Total
                  Questions. Marks are deliberately absent. A marks total is a different
                  quantity, it is derived from the section's marks-per-question, and it is
                  owned solely by Assessment Settings → Section Scoring — duplicating it
                  here is what previously produced a "Total" of 450 beside counts summing
                  to 9, with no way to tell the two apart. Per-question marks remain
                  visible on each individual question card below. */}
              <div className="flex items-center gap-4 flex-wrap">
                <dl
                  aria-label={`Section question counts — ${section.title}`}
                  className="grid grid-cols-2 gap-2 sm:grid-cols-4"
                >
                  {summaryField('Easy', stats.easy, 'text-green-600')}
                  {summaryField('Medium', stats.medium, 'text-yellow-600')}
                  {summaryField('Hard', stats.hard, 'text-red-600')}
                  {summaryField('Total Questions', stats.total, 'text-indigo-600')}
                </dl>

                <button
                  onClick={() => setModalState({ section, question: null })}
                  className="inline-flex items-center gap-1.5 px-4 py-2 bg-indigo-600 text-white text-sm font-medium rounded-lg hover:bg-indigo-700 transition-colors shrink-0"
                >
                  <PlusCircle className="h-4 w-4" /> Add Question
                </button>
              </div>
            </div>

            <div className="p-5 space-y-4">
              <AssessmentCSVUpload
                assessmentId={assessmentId}
                section={section}
                onUploadSuccess={() => {
                  refreshQuestions();
                  refreshSections();
                }}
              />

              {sectionQuestions.length === 0 ? (
                <div className="text-center py-8 bg-gray-50 rounded-xl border border-dashed border-gray-200">
                  <Code2 className="h-8 w-8 text-gray-300 mx-auto mb-2" />
                  <p className="text-sm text-gray-500">
                    No questions in this section yet. Use Add Question or bulk upload a CSV.
                  </p>
                </div>
              ) : (
                <div className="space-y-3">
                  {sectionQuestions.map((q, idx) => renderQuestionCard(q, idx))}
                </div>
              )}
            </div>
          </div>
        );
      })}

      {/* Questions that are not filed under any configured section — surfaced explicitly
          so they can never be silently hidden. */}
      {unassigned.length > 0 && (
        <div className="bg-amber-50 border border-amber-200 rounded-2xl overflow-hidden">
          <div className="px-5 py-4 border-b border-amber-200 flex items-center gap-3 flex-wrap">
            <span className="p-2 bg-amber-100 text-amber-700 rounded-lg shrink-0">
              <Code2 className="h-5 w-5" />
            </span>
            <div>
              <h3 className="font-semibold text-amber-900">Unassigned questions</h3>
              <p className="text-xs text-amber-700 mt-0.5">
                {unassigned.length} question(s) are not filed under any section and will not be shown to
                students in a section. Re-add them through their section card.
              </p>
            </div>
          </div>
          <div className="p-5 space-y-3">
            {unassigned.map((q, idx) => renderQuestionCard(q, idx))}
          </div>
        </div>
      )}

      {/* Linux Marked Sheet editor — assessment-wide, shown when any section is Linux */}
      {hasLinuxSection && (
        <div className="bg-white rounded-xl border border-gray-200 shadow-sm overflow-hidden">
          <div className="px-5 py-4 border-b border-gray-100 flex items-start justify-between gap-3">
            <div className="flex items-center gap-3">
              <span className="p-2 bg-emerald-50 text-emerald-600 rounded-lg">
                <TerminalSquare className="h-5 w-5" />
              </span>
              <div>
                <h3 className="font-semibold text-gray-900">Linux Marked Sheet</h3>
                <p className="text-xs text-gray-500 mt-0.5">
                  Bash script run against each student's container state at finish. Prints{' '}
                  <code className="text-[11px] bg-gray-100 px-1 rounded">Q1 Passed</code> /{' '}
                  <code className="text-[11px] bg-gray-100 px-1 rounded">Q1 Failed</code> /{' '}
                  <code className="text-[11px] bg-gray-100 px-1 rounded">Q1 Partial</code> lines;
                  Q1..Q10 map positionally to this assessment's Linux questions. A passed question scores full marks.
                </p>
              </div>
            </div>
            <span className={`shrink-0 px-2.5 py-1 text-xs font-semibold rounded-full ${sheetIsDefault ? 'bg-gray-100 text-gray-600' : 'bg-emerald-100 text-emerald-700'}`}>
              {sheetIsDefault ? 'Bundled default' : 'Custom'}
            </span>
          </div>
          <div className="p-5 space-y-3">
            <textarea
              value={sheetDraft}
              onChange={(e) => setSheetDraft(e.target.value)}
              rows={14}
              spellCheck={false}
              placeholder="#!/bin/bash&#10;# Save a custom marked sheet, or leave empty to use the bundled default."
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm font-mono bg-slate-50 focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
            />
            <div className="flex items-center gap-2 flex-wrap">
              <button
                onClick={() => markedSheetMutation.mutate(sheetDraft)}
                disabled={markedSheetMutation.isPending}
                className="inline-flex items-center gap-1.5 px-4 py-2 bg-indigo-600 text-white text-sm font-medium rounded-lg hover:bg-indigo-700 disabled:opacity-60 transition-colors"
              >
                <Save className="h-4 w-4" /> {markedSheetMutation.isPending ? 'Saving…' : 'Save Marked Sheet'}
              </button>
              <button
                onClick={() => markedSheetMutation.mutate('')}
                disabled={markedSheetMutation.isPending || sheetIsDefault}
                className="inline-flex items-center gap-1.5 px-3 py-2 border border-gray-300 text-gray-600 text-sm font-medium rounded-lg hover:bg-gray-50 disabled:opacity-50 transition-colors"
              >
                <RotateCcw className="h-4 w-4" /> Reset to default
              </button>
            </div>
          </div>
        </div>
      )}

      {modalState && (
        <AssessmentQuestionModal
          assessmentId={assessmentId}
          question={modalState.question}
          // The format comes from the section, so the editor is never a guess.
          kind={modalState.section.questionFormat || 'coding'}
          section={modalState.section.__unassigned ? null : modalState.section}
          sections={assessmentSections}
          isMultipleAnswer={/multiple\s*answer/i.test(modalState.section?.type?.name || '')}
          onClose={() => setModalState(null)}
          onSuccess={() => {
            refreshQuestions();
            refreshSections();
          }}
        />
      )}

      <ConfirmDialog
        isOpen={!!confirmDeleteQuestionId}
        onClose={() => setConfirmDeleteQuestionId(null)}
        onConfirm={async () => {
          const id = confirmDeleteQuestionId;
          setConfirmDeleteQuestionId(null);
          deleteMutation.mutate(id);
        }}
        title="Delete Question"
        message="Are you sure you want to delete this question? It will be removed from the question bank along with its test cases, but submitted student answers and results are preserved."
        confirmLabel="Delete"
        variant="danger"
      />

      <ConfirmDialog
        isOpen={confirmDeleteAll}
        onClose={() => setConfirmDeleteAll(false)}
        onConfirm={async () => {
          setConfirmDeleteAll(false);
          deleteAllMutation.mutate();
        }}
        title="Delete All Questions"
        message={`Are you sure you want to delete all ${questions.length} question(s) for this assessment? They will be removed from the question bank along with their test cases, but submitted student answers and results are preserved. This action cannot be undone.`}
        confirmLabel="Delete All"
        variant="danger"
      />

      {/* Tag Learning Objectives Modal */}
      {taggingQuestion && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-lg rounded-xl bg-white p-6 shadow-xl space-y-4">
            <h3 className="text-lg font-semibold text-gray-900">Tag Learning Objectives — {taggingQuestion.title}</h3>
            <div className="max-h-72 overflow-y-auto space-y-2">
              {(courseObe?.objectives || []).map((obj) => {
                const checked = selectedObjectiveIds.includes(obj.objectiveId);
                return (
                  <label key={obj.objectiveId} className="flex items-center gap-2 rounded-lg border p-2.5 text-sm cursor-pointer hover:bg-gray-50">
                    <input
                      type="checkbox"
                      checked={checked}
                      onChange={() =>
                        setSelectedObjectiveIds((prev) =>
                          checked ? prev.filter((id) => id !== obj.objectiveId) : [...prev, obj.objectiveId]
                        )
                      }
                    />
                    <span>{obj.code ? `${obj.code}: ` : ''}{obj.title}</span>
                  </label>
                );
              })}
              {(courseObe?.objectives || []).length === 0 && (
                <p className="text-sm text-gray-500">No learning objectives defined for this course yet.</p>
              )}
            </div>
            <div className="flex justify-end gap-2">
              <Button variant="secondary" onClick={() => setTaggingQuestion(null)}>Cancel</Button>
              <Button onClick={() => saveTagsMutation.mutate()} disabled={saveTagsMutation.isPending}>
                Save Tags
              </Button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
