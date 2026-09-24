import { useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Plus, Pencil, Trash2, Code2, HelpCircle, CheckCircle2, ChevronDown, ChevronRight } from 'lucide-react';
import api from '../../lib/axios';
import toast from 'react-hot-toast';
import Badge from '../ui/Badge';
import Button from '../ui/Button';
import Modal from '../ui/Modal';
import Input from '../ui/Input';
import ConfirmDialog from '../common/ConfirmDialog';

const EMPTY_FORM = { questionText: '', code: '', optionA: '', optionB: '', optionC: '', optionD: '', correctOption: 'A', marks: 1 };
const OPTION_KEYS = ['A', 'B', 'C', 'D'];

/**
 * Reusable per-quiz question management for the level's OVERALL QUIZ.
 *
 * Renders the questions already embedded in the quiz list response and
 * provides Add / View / Edit / Delete for individual questions (backend:
 * POST/PUT/DELETE /api/instructor/levels/{levelId}/quiz/{quizId}/questions).
 *
 * Props:
 *  - levelId: owning course level id
 *  - quiz: quiz object from the level-quiz list query ({quizId, title, questions[]})
 *  - onChanged: optional callback fired after every mutation (parent invalidation)
 *
 * Works for both Instructor and Admin pages (the admin page uses the same
 * /api/instructor/** endpoints, which are INSTRUCTOR/ADMIN-gated).
 */
export default function QuizQuestionsManager({ levelId, quiz, onChanged }) {
  const queryClient = useQueryClient();
  const [expanded, setExpanded] = useState(false);
  const [formOpen, setFormOpen] = useState(false);
  const [editingQuestion, setEditingQuestion] = useState(null);
  const [form, setForm] = useState(EMPTY_FORM);
  const [formError, setFormError] = useState('');
  const [deletingQuestion, setDeletingQuestion] = useState(null);

  const invalidateAll = () => {
    queryClient.invalidateQueries({ queryKey: ['instructor-level-quiz'] });
    queryClient.invalidateQueries({ queryKey: ['admin-level-quiz'] });
    onChanged?.();
  };

  const addMutation = useMutation({
    mutationFn: (payload) => api.post(`/instructor/levels/${levelId}/quiz/${quiz.quizId}/questions`, payload),
    onSuccess: () => {
      toast.success('Question added to the quiz pool.');
      setFormOpen(false);
      invalidateAll();
    },
    onError: () => toast.error('Failed to add question. Check all fields are filled in.'),
  });

  const updateMutation = useMutation({
    mutationFn: ({ questionId, payload }) =>
      api.put(`/instructor/levels/${levelId}/quiz/${quiz.quizId}/questions/${questionId}`, payload),
    onSuccess: () => {
      toast.success('Question updated.');
      setFormOpen(false);
      invalidateAll();
    },
    onError: () => toast.error('Failed to update question.'),
  });

  const deleteMutation = useMutation({
    mutationFn: (questionId) => api.delete(`/instructor/levels/${levelId}/quiz/${quiz.quizId}/questions/${questionId}`),
    onSuccess: () => {
      toast.success('Question removed from the quiz pool.');
      setDeletingQuestion(null);
      invalidateAll();
    },
    onError: () => toast.error('Failed to delete question.'),
  });

  const questions = quiz.questions || [];

  const canSubmit = () =>
    form.questionText.trim() &&
    form.optionA.trim() && form.optionB.trim() && form.optionC.trim() && form.optionD.trim() &&
    Number(form.marks) > 0;

  const openAdd = () => {
    setEditingQuestion(null);
    setForm(EMPTY_FORM);
    setFormError('');
    setFormOpen(true);
  };

  const openEdit = (question) => {
    setEditingQuestion(question);
    setForm({
      questionText: question.questionText || '',
      code: question.code || '',
      optionA: question.optionA || '',
      optionB: question.optionB || '',
      optionC: question.optionC || '',
      optionD: question.optionD || '',
      correctOption: question.correctOption || 'A',
      marks: question.marks || 1,
    });
    setFormError('');
    setFormOpen(true);
  };

  const handleSubmit = () => {
    if (!canSubmit()) {
      setFormError('Question text, all four options, and marks (≥ 1) are required.');
      return;
    }
    setFormError('');
    const payload = {
      questionText: form.questionText.trim(),
      code: form.code.trim() || null,
      optionA: form.optionA.trim(),
      optionB: form.optionB.trim(),
      optionC: form.optionC.trim(),
      optionD: form.optionD.trim(),
      correctOption: form.correctOption,
      marks: Number(form.marks),
    };
    if (editingQuestion) {
      updateMutation.mutate({ questionId: editingQuestion.questionId, payload });
    } else {
      addMutation.mutate(payload);
    }
  };

  const loading = addMutation.isPending || updateMutation.isPending || deleteMutation.isPending;

  return (
    <div className="mt-3 rounded-xl border border-violet-100 bg-violet-50/40 overflow-hidden">
      <button
        type="button"
        onClick={() => setExpanded((v) => !v)}
        className="w-full flex items-center justify-between gap-3 px-4 py-2.5 text-left hover:bg-violet-50/70 transition-colors"
        aria-expanded={expanded}
      >
        <span className="flex items-center gap-2 text-sm font-medium text-violet-700">
          {expanded ? <ChevronDown className="h-4 w-4" /> : <ChevronRight className="h-4 w-4" />}
          <HelpCircle className="h-4 w-4" />
          Manage Questions
          <Badge variant="indigo">{questions.length}</Badge>
        </span>
        <span
          role="button"
          tabIndex={0}
          onClick={(e) => { e.stopPropagation(); openAdd(); }}
          onKeyDown={(e) => { if (e.key === 'Enter' || e.key === ' ') { e.stopPropagation(); openAdd(); } }}
          className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-violet-600 text-white text-xs font-semibold hover:bg-violet-700 transition-colors"
          title="Add a new question to this quiz"
        >
          <Plus className="h-3.5 w-3.5" /> Add Question
        </span>
      </button>

      {expanded && (
        <div className="px-4 pb-4 space-y-2">
          {questions.length === 0 ? (
            <div className="text-xs text-violet-600/70 py-2">
              No questions in this quiz yet. Use “Add Question” to build the pool by hand, or re-upload a CSV.
            </div>
          ) : (
            questions.map((q, idx) => (
              <div key={q.questionId} className="bg-white rounded-lg border border-violet-100 px-3.5 py-3">
                <div className="flex items-start justify-between gap-3">
                  <div className="min-w-0 flex-1">
                    <p className="text-sm font-medium text-gray-800">
                      <span className="text-violet-500 font-semibold mr-1.5">Q{idx + 1}.</span>
                      {q.questionText}
                    </p>
                    <div className="flex flex-wrap items-center gap-1.5 mt-2">
                      {OPTION_KEYS.map((key) => (
                        <span
                          key={key}
                          className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-md text-[11px] font-medium border ${
                            (q.correctOption || '').toUpperCase() === key
                              ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
                              : 'bg-gray-50 text-gray-600 border-gray-200'
                          }`}
                          title={key === ((q.correctOption || '').toUpperCase()) ? 'Correct answer' : undefined}
                        >
                          {key === ((q.correctOption || '').toUpperCase()) && <CheckCircle2 className="h-3 w-3" />}
                          {key}. {q[key === 'A' ? 'optionA' : key === 'B' ? 'optionB' : key === 'C' ? 'optionC' : 'optionD']}
                        </span>
                      ))}
                    </div>
                    {q.marks > 0 && (
                      <div className="mt-1.5">
                        <Badge variant="gray">{q.marks} mark{q.marks !== 1 ? 's' : ''}</Badge>
                      </div>
                    )}
                    {q.code && (
                      <pre className="mt-2 rounded-lg bg-gray-900 text-gray-100 text-[11px] p-2.5 overflow-x-auto whitespace-pre-wrap break-words">
                        {q.code}
                      </pre>
                    )}
                  </div>
                  <div className="flex items-center gap-1 shrink-0">
                    <button
                      type="button"
                      onClick={() => openEdit(q)}
                      className="p-1.5 rounded-lg text-gray-400 hover:text-indigo-600 hover:bg-indigo-50 transition-colors"
                      title="Edit question"
                    >
                      <Pencil className="h-4 w-4" />
                    </button>
                    <button
                      type="button"
                      onClick={() => setDeletingQuestion(q)}
                      className="p-1.5 rounded-lg text-gray-400 hover:text-red-500 hover:bg-red-50 transition-colors"
                      title="Delete question"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>
              </div>
            ))
          )}
        </div>
      )}

      {/* Add / Edit question form */}
      <Modal
        isOpen={formOpen}
        onClose={() => setFormOpen(false)}
        title={editingQuestion ? 'Edit Question' : 'Add Question'}
        subtitle={editingQuestion ? `Editing a question in "${quiz.title}"` : `Add a question to "${quiz.title}"`}
        size="2xl"
        icon={editingQuestion ? Pencil : Plus}
      >
        <div className="space-y-4">
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Question Text *</label>
            <textarea
              value={form.questionText}
              onChange={(e) => setForm({ ...form, questionText: e.target.value })}
              rows={3}
              placeholder="Type the question…"
              className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-indigo-500 focus:ring-2 focus:ring-indigo-500/20 outline-none transition-all"
            />
          </div>

          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">
              <span className="inline-flex items-center gap-1"><Code2 className="h-4 w-4 text-gray-400" /> Code Snippet (optional)</span>
            </label>
            <textarea
              value={form.code}
              onChange={(e) => setForm({ ...form, code: e.target.value })}
              rows={3}
              placeholder="Optional code shown with the question…"
              className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm font-mono focus:border-indigo-500 focus:ring-2 focus:ring-indigo-500/20 outline-none transition-all"
            />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            {OPTION_KEYS.map((key) => (
              <Input
                key={key}
                label={`Option ${key} *`}
                value={form[key === 'A' ? 'optionA' : key === 'B' ? 'optionB' : key === 'C' ? 'optionC' : 'optionD']}
                onChange={(e) =>
                  setForm({ ...form, [key === 'A' ? 'optionA' : key === 'B' ? 'optionB' : key === 'C' ? 'optionC' : 'optionD']: e.target.value })
                }
                placeholder={`Option ${key}`}
              />
            ))}
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Correct Answer *</label>
              <select
                value={form.correctOption}
                onChange={(e) => setForm({ ...form, correctOption: e.target.value })}
                className="w-full rounded-lg border border-gray-300 bg-white px-3 py-2 text-sm focus:border-indigo-500 focus:ring-2 focus:ring-indigo-500/20 outline-none transition-all"
              >
                {OPTION_KEYS.map((key) => (
                  <option key={key} value={key}>Option {key}</option>
                ))}
              </select>
            </div>
            <Input
              label="Marks *"
              type="number"
              min={1}
              value={form.marks}
              onChange={(e) => setForm({ ...form, marks: Number(e.target.value) })}
            />
          </div>

          {formError && <p className="text-sm text-red-500">{formError}</p>}

          <div className="flex justify-end gap-3 pt-4 border-t border-gray-100">
            <Button variant="ghost" onClick={() => setFormOpen(false)} disabled={loading}>
              Cancel
            </Button>
            <Button onClick={handleSubmit} loading={loading} disabled={!canSubmit()}>
              {editingQuestion ? 'Save Changes' : 'Add Question'}
            </Button>
          </div>
        </div>
      </Modal>

      {/* Delete confirm */}
      <ConfirmDialog
        isOpen={!!deletingQuestion}
        onClose={() => setDeletingQuestion(null)}
        onConfirm={() => deleteMutation.mutate(deletingQuestion.questionId)}
        title="Delete Question"
        message={
          <p>
            Are you sure you want to delete Q: “<span className="font-semibold">{(deletingQuestion?.questionText || '').slice(0, 80)}</span>”?
            This removes it from the quiz pool and cannot be undone.
          </p>
        }
        confirmLabel="Delete Question"
        variant="danger"
      />
    </div>
  );
}