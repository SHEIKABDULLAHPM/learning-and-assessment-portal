import { useParams, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, Code2, Trash2, PlusCircle, Eye, EyeOff, Edit2 } from 'lucide-react';
import { getAssessmentQuestions, deleteAssessmentQuestion } from '../../features/assessment/assessmentService';
import AssessmentCSVUpload from '../../components/instructor/AssessmentCSVUpload';
import AssessmentQuestionModal from '../../components/instructor/AssessmentQuestionModal';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import toast from 'react-hot-toast';
import { useState } from 'react';

export default function ManageAssessmentQuestionsPage() {
  const { assessmentId } = useParams();
  const queryClient = useQueryClient();
  const [showQuestionModal, setShowQuestionModal] = useState(false);
  const [editingQuestion, setEditingQuestion] = useState(null);
  const [confirmDeleteQuestionId, setConfirmDeleteQuestionId] = useState(null);

  const { data: questions = [], isLoading } = useQuery({
    queryKey: ['assessment-questions', assessmentId],
    queryFn: () => getAssessmentQuestions(assessmentId),
  });

  const deleteMutation = useMutation({
    mutationFn: (questionId) => deleteAssessmentQuestion(questionId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['assessment-questions', assessmentId] });
      toast.success('Question deleted');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Delete failed'),
  });

  const diffColors = {
    EASY: 'bg-green-100 text-green-700',
    MEDIUM: 'bg-yellow-100 text-yellow-700',
    HARD: 'bg-red-100 text-red-700',
  };

  if (isLoading) {
    return <LoadingSpinner message="Loading questions..." className="h-64" />;
  }

  return (
    <div className="space-y-6">
      {/* Header */}
      <div>
        <Link
          to="/instructor/assessments"
          className="inline-flex items-center text-sm text-gray-500 hover:text-gray-900 mb-4"
        >
          <ArrowLeft className="h-4 w-4 mr-1" /> Back to Assessments
        </Link>
        <div className="flex items-center justify-between">
          <div>
            <h1 className="text-2xl font-bold text-gray-900">Assessment Questions</h1>
            <p className="text-gray-500 text-sm mt-1">{questions.length} question(s) configured</p>
          </div>
          <button
            onClick={() => {
              setEditingQuestion(null);
              setShowQuestionModal(true);
            }}
            className="inline-flex items-center gap-1.5 px-4 py-2 bg-blue-600 text-white text-sm font-medium rounded-lg hover:bg-blue-700 transition-colors"
          >
            <PlusCircle className="h-4 w-4" /> Add Question
          </button>
        </div>
      </div>

      {/* CSV Bulk Upload */}
      <AssessmentCSVUpload
        assessmentId={assessmentId}
        onUploadSuccess={() =>
          queryClient.invalidateQueries({ queryKey: ['assessment-questions', assessmentId] })
        }
      />

      {/* Statistics */}
      <div className="grid grid-cols-3 gap-4">
        {['EASY', 'MEDIUM', 'HARD'].map((d) => {
          const count = questions.filter((q) => q.difficulty === d).length;
          return (
            <div key={d} className="bg-white rounded-lg border border-gray-200 p-4 text-center">
              <p className="text-2xl font-bold text-gray-900">{count}</p>
              <p className={`text-xs font-semibold ${diffColors[d].split(' ')[1]}`}>{d}</p>
            </div>
          );
        })}
      </div>

      {/* Questions List */}
      {questions.length === 0 ? (
        <div className="text-center py-16 bg-white rounded-xl border border-gray-200">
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
                    <span className={`px-2 py-0.5 text-xs font-semibold rounded-full ${diffColors[q.difficulty]}`}>
                      {q.difficulty}
                    </span>
                  </div>
                  <div className="flex items-center gap-1">
                    <button
                      onClick={() => {
                        setEditingQuestion(q);
                        setShowQuestionModal(true);
                      }}
                      className="p-1.5 text-gray-400 hover:text-blue-600 hover:bg-blue-50 rounded-lg"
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
                  <div className="grid grid-cols-2 gap-3 mt-2">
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
              </div>
            </div>
          ))}
        </div>
      )}

      {showQuestionModal && (
        <AssessmentQuestionModal
          assessmentId={assessmentId}
          question={editingQuestion}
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
        message="Are you sure you want to delete this question?"
        confirmLabel="Delete"
        variant="danger"
      />
    </div>
  );
}
