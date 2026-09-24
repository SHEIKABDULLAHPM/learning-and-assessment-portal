import { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { Loader2, Save } from 'lucide-react';
import api from '../../lib/axios';
import toast from 'react-hot-toast';
import Modal from '../ui/Modal';

/**
 * Edit the settings of a level's Overall Quiz (title, description, QPA,
 * duration, marks, pass %, published). On save the backend also writes the
 * pass percentage through to the level's authoritative quizPassPercent, so
 * the Student Portal threshold and progression stay consistent.
 */
export default function QuizSettingsModal({ levelId, quiz, levelPassPercent, onClose, onChanged }) {
  const queryClient = useQueryClient();
  const [saving, setSaving] = useState(false);

  const [title, setTitle] = useState(quiz.title || '');
  const [description, setDescription] = useState(quiz.description || '');
  const [questionsPerAttempt, setQuestionsPerAttempt] = useState(
    quiz.questionsPerAttempt ? String(quiz.questionsPerAttempt) : ''
  );
  const [durationMinutes, setDurationMinutes] = useState(
    quiz.durationMinutes ? String(quiz.durationMinutes) : ''
  );
  const [marksPerQuestion, setMarksPerQuestion] = useState(
    quiz.marksPerQuestion ? String(quiz.marksPerQuestion) : '1'
  );
  const [passingPercentage, setPassingPercentage] = useState(
    levelPassPercent != null ? String(levelPassPercent)
      : quiz.passingPercentage != null ? String(quiz.passingPercentage) : '50'
  );
  const [published, setPublished] = useState(quiz.published !== false);

  const invalidateAll = async () => {
    await Promise.allSettled([
      queryClient.invalidateQueries({ queryKey: ['instructor-level-quiz'] }),
      queryClient.invalidateQueries({ queryKey: ['admin-level-quiz'] }),
      queryClient.invalidateQueries({ queryKey: ['course-levels'] }),
      queryClient.invalidateQueries({ queryKey: ['student-quiz-start'] }),
      queryClient.invalidateQueries({ queryKey: ['level-quiz'] }),
      queryClient.invalidateQueries({ queryKey: ['course-player'] }),
      queryClient.invalidateQueries({ queryKey: ['assessment-unlock'] }),
    ]);
  };

  const handleSave = async () => {
    setSaving(true);
    try {
      const payload = {
        title,
        description,
        questionsPerAttempt: questionsPerAttempt ? Number(questionsPerAttempt) : null,
        durationMinutes: durationMinutes ? Number(durationMinutes) : null,
        published,
        marksPerQuestion: marksPerQuestion ? Number(marksPerQuestion) : 1,
        passingPercentage: passingPercentage ? Number(passingPercentage) : 50,
      };
      await api.put(`/instructor/levels/${levelId}/quiz/${quiz.quizId}`, payload);
      toast.success('Quiz settings updated.');
      await invalidateAll();
      onChanged?.();
      onClose?.();
    } catch (err) {
      console.error('Update quiz error:', err);
      toast.error(err.response?.data?.message || 'Failed to update quiz.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal isOpen onClose={onClose} title={`Edit Quiz — ${quiz.title}`} size="lg">
      <div className="space-y-4">
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Quiz Title</label>
            <input
              type="text"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              className="w-full px-3 py-2.5 border border-gray-300 rounded-lg text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Description</label>
            <input
              type="text"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              className="w-full px-3 py-2.5 border border-gray-300 rounded-lg text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
            />
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div className="bg-indigo-50 border border-indigo-100 rounded-lg p-4">
            <label className="block text-sm font-medium text-gray-800 mb-1">
              Questions Per Attempt
              <span className="text-gray-400 font-normal ml-1">(blank = all)</span>
            </label>
            <input
              type="number"
              min="1"
              value={questionsPerAttempt}
              onChange={(e) => setQuestionsPerAttempt(e.target.value)}
              placeholder="All questions"
              className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm bg-white focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
            />
          </div>
          <div className="bg-indigo-50 border border-indigo-100 rounded-lg p-4">
            <label className="block text-sm font-medium text-gray-800 mb-1">
              Time Limit (minutes)
              <span className="text-gray-400 font-normal ml-1">(blank = none)</span>
            </label>
            <input
              type="number"
              min="1"
              value={durationMinutes}
              onChange={(e) => setDurationMinutes(e.target.value)}
              placeholder="No limit"
              className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm bg-white focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
            />
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div className="bg-indigo-50/70 border border-indigo-100 rounded-lg p-3.5">
            <label className="block text-xs font-semibold text-gray-800 mb-1">Marks per Question</label>
            <input
              type="number"
              min="1"
              value={marksPerQuestion}
              onChange={(e) => setMarksPerQuestion(e.target.value)}
              className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm bg-white focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
            />
          </div>
          <div className="bg-indigo-50/70 border border-indigo-100 rounded-lg p-3.5">
            <label className="block text-xs font-semibold text-gray-800 mb-1">Pass Percentage (%)</label>
            <input
              type="number"
              min="1"
              max="100"
              value={passingPercentage}
              onChange={(e) => setPassingPercentage(e.target.value)}
              className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm bg-white focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
            />
            <span className="text-[11px] text-gray-500 block mt-1">
              Pass threshold used for progression (synced to the level).
            </span>
          </div>
        </div>

        <div className="flex items-center gap-2 p-3 bg-slate-50 border border-gray-200 rounded-lg">
          <input
            type="checkbox"
            id="quiz-settings-published"
            checked={published}
            onChange={(e) => setPublished(e.target.checked)}
            className="h-4 w-4 text-indigo-600 rounded border-gray-300 focus:ring-indigo-500"
          />
          <label htmlFor="quiz-settings-published" className="text-xs font-semibold text-gray-800 cursor-pointer">
            Published (visible to enrolled students in Student Portal)
          </label>
        </div>

        <div className="flex justify-end gap-3 pt-2 border-t border-gray-200">
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-2.5 text-sm font-medium text-gray-600 bg-gray-100 hover:bg-gray-200 rounded-lg"
          >
            Cancel
          </button>
          <button
            type="button"
            onClick={handleSave}
            disabled={saving}
            className="inline-flex items-center gap-2 px-5 py-2.5 text-sm font-semibold text-white bg-indigo-600 hover:bg-indigo-700 rounded-lg disabled:opacity-50"
          >
            {saving ? (
              <><Loader2 className="h-4 w-4 animate-spin" /> Saving...</>
            ) : (
              <><Save className="h-4 w-4" /> Save Settings</>
            )}
          </button>
        </div>
      </div>
    </Modal>
  );
}