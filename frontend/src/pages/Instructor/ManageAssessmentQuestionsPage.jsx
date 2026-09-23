import { useParams, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Code2, Trash2, PlusCircle, Eye, EyeOff, Edit2, TerminalSquare, Save, RotateCcw, Copy, Hash, CheckCircle2, XCircle, ChevronRight } from 'lucide-react';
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
import Badge from '../../components/ui/Badge';
import toast from 'react-hot-toast';
import { useState, useEffect, useMemo } from 'react';

export default function ManageAssessmentQuestionsPage() {
  const { assessmentId } = useParams();
  const queryClient = useQueryClient();
  const [showQuestionModal, setShowQuestionModal] = useState(false);
  const [editingQuestion, setEditingQuestion] = useState(null);
  const [confirmDeleteQuestionId, setConfirmDeleteQuestionId] = useState(null);
  const [confirmDeleteAll, setConfirmDeleteAll] = useState(false);

  const { data: assessment, isLoading: loadingAssessment } = useQuery({
    queryKey: ['assessment', assessmentId],
    queryFn: () => getAssessment(assessmentId),
    staleTime: 5 * 60 * 1000, // Cache for 5 minutes - assessment rarely changes
  });

  const { data: assessmentSections = [], isLoading: loadingSections } = useQuery({
    queryKey: ['assessment-sections', assessmentId],
    queryFn: () => getAssessmentSections(assessmentId),
    enabled: !!assessmentId,
    staleTime: 0,
  });

  // Derive the bulk-upload question type from the assessment's category/subtype.
  const uploadMode = (() => {
    if (assessmentSections.length > 1) return 'mixed';
    const section = assessmentSections[0];
    const category = (section?.category?.name || assessment?.category?.name || '').toLowerCase();
    const type = (section?.type?.name || assessment?.type?.name || '').toLowerCase();
    if (
      category.includes('mcq') || category.includes('objective') || category.includes('multiple choice') ||
      type.includes('mcq') || type.includes('objective') || type.includes('multiple choice')
    ) {
      return 'mcq';
    }
    if (
      category.includes('linux') || type.includes('linux') ||
      type.includes('command line') || type.includes('system administration')
    ) {
      return 'linux';
    }
    return 'coding';
  })();

  const { data: questions = [], isLoading } = useQuery({
    queryKey: ['assessment-questions', assessmentId],
    queryFn: () => getAssessmentQuestions(assessmentId),
    staleTime: 2 * 60 * 1000, // Cache for 2 minutes
    select: (data) => (Array.isArray(data) ? data : []),
  });

  const { data: markedSheet } = useQuery({
    queryKey: ['assessment-marked-sheet', assessmentId],
    queryFn: () => getLinuxMarkedSheet(assessmentId),
    enabled: uploadMode === 'linux',
  });

  const [sheetDraft, setSheetDraft] = useState('');
  const [sheetIsDefault, setSheetIsDefault] = useState(true);

  useEffect(() => {
    if (markedSheet) {
      setSheetDraft(markedSheet.script || '');
      setSheetIsDefault(!!markedSheet.isDefault);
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

  const deleteMutation = useMutation({
    mutationFn: (questionId) => deleteAssessmentQuestion(questionId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['assessment-questions', assessmentId] });
      toast.success('Question deleted');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Delete failed'),
  });

  const deleteAllMutation = useMutation({
    mutationFn: () => deleteAllAssessmentQuestions(assessmentId),
    onSuccess: (data) => {
      queryClient.invalidateQueries({ queryKey: ['assessment-questions', assessmentId] });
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
      queryClient.invalidateQueries({ queryKey: ['assessment-questions', assessmentId] });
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

  // MCQ questions are only complete once a correct answer is configured.
  const answerStatus = (q) => {
    if (!isMcqQuestion(q)) return null;
    if (q.questionType === 'FILL_BLANK') {
      return !!(q.correctAnswer && q.correctAnswer.trim());
    }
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

  // Memoized question statistics to avoid recalculating on every render
  const questionStats = useMemo(() => ({
    easy: questions.filter((q) => q.difficulty === 'EASY').length,
    medium: questions.filter((q) => q.difficulty === 'MEDIUM').length,
    hard: questions.filter((q) => q.difficulty === 'HARD').length,
    mcq: questions.filter((q) => isMcqQuestion(q)).length,
    coding: questions.filter((q) => !isMcqQuestion(q)).length,
    totalMarks: questions.reduce((sum, q) => sum + (q.marks || 1), 0),
  }), [questions]);

  if (isLoading || loadingAssessment || loadingSections) {
    return <LoadingSpinner message="Loading questions..." className="h-64" />;
  }

  const assessmentTitle = assessment?.title || 'Assessment';
  const assessmentStatus = assessment?.status || 'DRAFT';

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
        subtitle={`${questions.length} question(s) · ${questionStats.totalMarks} total marks · ${assessmentStatus}`}
        actions={
          <div className="flex items-center gap-2">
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
            <button
              onClick={() => {
                setEditingQuestion(null);
                setShowQuestionModal(true);
              }}
              className="inline-flex items-center gap-1.5 px-4 py-2 bg-indigo-600 text-white text-sm font-medium rounded-lg hover:bg-indigo-700 transition-colors"
            >
              <PlusCircle className="h-4 w-4" /> Add Question
            </button>
          </div>
        }
      />

      {/* Assessment Sections */}
      <SectionManager
        assessmentId={assessmentId}
        onUpdate={() => queryClient.invalidateQueries({ queryKey: ['assessment', assessmentId] })}
      />

      {/* CSV Bulk Upload */}
      <AssessmentCSVUpload
        assessmentId={assessmentId}
        mode={uploadMode}
        onUploadSuccess={() =>
          queryClient.invalidateQueries({ queryKey: ['assessment-questions', assessmentId] })
        }
      />

      {/* Linux Marked Sheet editor */}
      {uploadMode === 'linux' && (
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
                  Q1..Q10 map positionally to your questions. A passed question scores full marks.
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

      {/* Assessment context banner */}
      {assessment && (
        <div className="bg-white rounded-xl border border-gray-200 shadow-sm p-4 flex items-center gap-4 flex-wrap">
          <div className="flex items-center gap-2">
            <span className="text-sm font-semibold text-gray-900">{assessmentTitle}</span>
            <Badge variant={
              assessmentStatus === 'SCHEDULED' ? 'blue' :
              assessmentStatus === 'COMPLETED' ? 'green' :
              assessmentStatus === 'DRAFT' ? 'gray' :
              assessmentStatus === 'PUBLISHED' ? 'indigo' : 'gray'
            }>{assessmentStatus}</Badge>
          </div>
          {assessment.course && (
            <span className="text-xs text-gray-500">Course: {assessment.course.title}</span>
          )}
          {assessment.level && (
            <span className="text-xs text-gray-500">Level {assessment.level.levelNumber}</span>
          )}
          {assessment.durationMinutes && (
            <span className="text-xs text-gray-500">{assessment.durationMinutes} min</span>
          )}
        </div>
      )}

      {/* Statistics */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
        {['EASY', 'MEDIUM', 'HARD'].map((d) => {
          const count = d === 'EASY' ? questionStats.easy : d === 'MEDIUM' ? questionStats.medium : questionStats.hard;
          return (
            <div key={d} className="bg-white rounded-lg border border-gray-200 p-4 text-center">
              <p className="text-2xl font-bold text-gray-900">{count}</p>
              <p className={`text-xs font-semibold ${diffColors[d].split(' ')[1]}`}>{d}</p>
            </div>
          );
        })}
        <div className="bg-white rounded-lg border border-gray-200 p-4 text-center">
          <p className="text-2xl font-bold text-indigo-600">{questionStats.totalMarks}</p>
          <p className="text-xs font-semibold text-indigo-600">Total Marks</p>
        </div>
      </div>

      {/* Questions List */}
      {questions.length === 0 ? (
        <div className="text-center py-12 bg-white rounded-xl border border-gray-200">
          <Code2 className="h-10 w-10 text-gray-300 mx-auto mb-3" />
          <p className="text-gray-500">No questions yet. Add questions to this assessment.</p>
        </div>
      ) : (
        <div className="space-y-4">
          {questions.map((q, idx) => (
            <div key={q.questionId} className="bg-white rounded-xl border border-gray-200 shadow-sm overflow-hidden">
              <div className="p-5 space-y-3">
                  <div className="flex items-start justify-between">
                    <div className="flex items-center gap-3">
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
                    <div className="flex items-center gap-1">
                      <button
                        onClick={() => duplicateMutation.mutate(q)}
                        disabled={duplicateMutation.isPending}
                        title="Duplicate question"
                        className="p-1.5 text-gray-400 hover:text-indigo-600 hover:bg-indigo-50 rounded-lg"
                      >
                        <Copy className="h-4 w-4" />
                      </button>
                      <button
                        onClick={() => {
                          setEditingQuestion(q);
                          setShowQuestionModal(true);
                        }}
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

                {/* Test Cases Summary */}
                <div className="flex items-center gap-4 text-xs text-gray-500">
                  <span className="inline-flex items-center gap-1">
                    <Eye className="h-3.5 w-3.5 text-green-500" />
                    {q.testCases?.filter((tc) => !tc.isHidden).length || 0} visible
                  </span>
                  <span className="inline-flex items-center gap-1">
                    <EyeOff className="h-3.5 w-3.5 text-amber-500" />
                    {q.testCases?.filter((tc) => tc.isHidden).length || 0} hidden
                  </span>
                  <span>
                    {q.testCases?.length || 0} total test cases
                  </span>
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

                {/* Sample I/O Preview */}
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
          ))}
        </div>
      )}

      {showQuestionModal && (
        <AssessmentQuestionModal
          assessmentId={assessmentId}
          question={editingQuestion}
          kind={uploadMode}
          isMultipleAnswer={/multiple\s*answer/i.test(assessment?.type?.name || "")}
          onClose={() => {
            setShowQuestionModal(false);
            setEditingQuestion(null);
          }}
          onSuccess={() => {
            queryClient.invalidateQueries({ queryKey: ['assessment-questions', assessmentId] });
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
    </div>
  );
}
