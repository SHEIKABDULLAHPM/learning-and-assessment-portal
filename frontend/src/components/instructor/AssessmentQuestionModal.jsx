import { useMemo, useState } from 'react';
import { X, Plus, Trash2 } from 'lucide-react';
import toast from 'react-hot-toast';
import { addQuestion, updateAssessmentQuestion } from '../../features/assessment/assessmentService';

function normalizeTestCases(testCases = []) {
  const normalized = (testCases || []).map((tc, idx) => ({
    id: `${tc.testCaseId || 'new'}-${idx}`,
    type: tc.isHidden ? 'HIDDEN' : 'VISIBLE',
    input: tc.input || '',
    expectedOutput: tc.expectedOutput || '',
  }));

  if (normalized.length === 0) {
    return [{ id: `new-${Date.now()}`, type: 'VISIBLE', input: '', expectedOutput: '' }];
  }

  return normalized;
}

function buildPayload(form) {
  const testCases = form.testCases
    .filter((tc) => tc.input.trim() && tc.expectedOutput.trim())
    .map((tc) => ({
      input: tc.input.trim(),
      expectedOutput: tc.expectedOutput.trim(),
      isHidden: tc.type === 'HIDDEN',
    }));

  return {
    title: form.title.trim(),
    difficulty: form.difficulty,
    description: form.description.trim(),
    inputFormat: form.inputFormat.trim(),
    outputFormat: form.outputFormat.trim(),
    constraints: form.constraints.trim(),
    sampleInput: form.sampleInput.trim(),
    sampleOutput: form.sampleOutput.trim(),
    starterCode: form.starterCode,
    testCases,
  };
}

export default function AssessmentQuestionModal({ assessmentId, question, onClose, onSuccess }) {
  const isEditing = Boolean(question);

  const initial = useMemo(() => {
    return {
      title: question?.title || '',
      difficulty: question?.difficulty || 'EASY',
      description: question?.description || '',
      inputFormat: question?.inputFormat || '',
      outputFormat: question?.outputFormat || '',
      constraints: question?.constraints || '',
      sampleInput: question?.sampleInput || '',
      sampleOutput: question?.sampleOutput || '',
      starterCode: question?.starterCode || '',
      testCases: normalizeTestCases(question?.testCases),
    };
  }, [question]);

  const [form, setForm] = useState(initial);
  const [saving, setSaving] = useState(false);

  const update = (key, value) => setForm((prev) => ({ ...prev, [key]: value }));

  const addTestCase = (type) => {
    setForm((prev) => ({
      ...prev,
      testCases: [
        ...prev.testCases,
        {
          id: `new-${Date.now()}-${Math.random()}`,
          type,
          input: '',
          expectedOutput: '',
        },
      ],
    }));
  };

  const updateTestCase = (id, field, value) => {
    setForm((prev) => ({
      ...prev,
      testCases: prev.testCases.map((tc) => (tc.id === id ? { ...tc, [field]: value } : tc)),
    }));
  };

  const removeTestCase = (id) => {
    setForm((prev) => ({
      ...prev,
      testCases: prev.testCases.filter((tc) => tc.id !== id),
    }));
  };

  const submit = async (e) => {
    e.preventDefault();

    if (!form.title.trim() || !form.description.trim()) {
      toast.error('Title and description are required');
      return;
    }

    const validCases = form.testCases.filter((tc) => tc.input.trim() && tc.expectedOutput.trim());
    if (validCases.length === 0) {
      toast.error('Add at least one valid test case (input and expected output).');
      return;
    }

    setSaving(true);
    try {
      const payload = buildPayload(form);
      if (isEditing) {
        await updateAssessmentQuestion(question.questionId, payload);
        toast.success('Question updated');
      } else {
        await addQuestion(assessmentId, payload);
        toast.success('Question created');
      }
      onSuccess?.();
      onClose?.();
    } catch (error) {
      toast.error(error.response?.data?.message || 'Failed to save question');
    } finally {
      setSaving(false);
    }
  };

  const visibleCount = form.testCases.filter((tc) => tc.type === 'VISIBLE').length;
  const hiddenCount = form.testCases.filter((tc) => tc.type === 'HIDDEN').length;

  return (
    <div className="fixed inset-0 z-50 bg-black/60 p-4 flex items-center justify-center" onClick={onClose}>
      <div
        className="bg-white w-full max-w-5xl rounded-xl shadow-2xl max-h-[90vh] flex flex-col"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="px-6 py-4 border-b border-gray-200 flex items-center justify-between">
          <h2 className="text-lg font-bold text-gray-900">
            {isEditing ? 'Edit Assessment Question' : 'Add Assessment Question'}
          </h2>
          <button onClick={onClose} className="text-gray-400 hover:text-gray-700 p-1 rounded">
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={submit} className="p-6 overflow-y-auto space-y-4">
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Question Title *</label>
              <input
                value={form.title}
                onChange={(e) => update('title', e.target.value)}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
                required
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Difficulty Level</label>
              <select
                value={form.difficulty}
                onChange={(e) => update('difficulty', e.target.value)}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
              >
                <option value="EASY">Easy</option>
                <option value="MEDIUM">Medium</option>
                <option value="HARD">Hard</option>
              </select>
            </div>
          </div>

          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Problem Description *</label>
            <textarea
              value={form.description}
              onChange={(e) => update('description', e.target.value)}
              rows={5}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
              required
            />
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Input Format</label>
              <textarea
                value={form.inputFormat}
                onChange={(e) => update('inputFormat', e.target.value)}
                rows={3}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Output Format</label>
              <textarea
                value={form.outputFormat}
                onChange={(e) => update('outputFormat', e.target.value)}
                rows={3}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
              />
            </div>
          </div>

          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Constraints</label>
            <textarea
              value={form.constraints}
              onChange={(e) => update('constraints', e.target.value)}
              rows={3}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
            />
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Sample Input</label>
              <textarea
                value={form.sampleInput}
                onChange={(e) => update('sampleInput', e.target.value)}
                rows={3}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Sample Output</label>
              <textarea
                value={form.sampleOutput}
                onChange={(e) => update('sampleOutput', e.target.value)}
                rows={3}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
              />
            </div>
          </div>

          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Starter Code</label>
            <textarea
              value={form.starterCode}
              onChange={(e) => update('starterCode', e.target.value)}
              rows={6}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm font-mono"
            />
          </div>

          <div>
            <div className="flex items-center justify-between mb-2">
              <h3 className="text-sm font-semibold text-gray-800">Test Cases</h3>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => addTestCase('VISIBLE')}
                  className="inline-flex items-center gap-1 px-2.5 py-1.5 text-xs font-medium text-green-700 bg-green-50 border border-green-200 rounded-md hover:bg-green-100"
                >
                  <Plus className="h-3.5 w-3.5" />
                  Add Visible
                </button>
                <button
                  type="button"
                  onClick={() => addTestCase('HIDDEN')}
                  className="inline-flex items-center gap-1 px-2.5 py-1.5 text-xs font-medium text-amber-700 bg-amber-50 border border-amber-200 rounded-md hover:bg-amber-100"
                >
                  <Plus className="h-3.5 w-3.5" />
                  Add Hidden
                </button>
              </div>
            </div>

            <div className="flex items-center gap-4 mb-3 text-xs text-gray-500">
              <span>{visibleCount} visible</span>
              <span>{hiddenCount} hidden</span>
              <span>{form.testCases.length} total</span>
            </div>

            <div className="space-y-3">
              {form.testCases.map((testCase, idx) => (
                <div key={testCase.id} className="border border-gray-200 rounded-lg p-3">
                  <div className="flex items-center justify-between mb-2">
                    <p className="text-xs font-medium text-gray-500">Test Case {idx + 1}</p>
                    <div className="flex items-center gap-2">
                      <select
                        value={testCase.type}
                        onChange={(e) => updateTestCase(testCase.id, 'type', e.target.value)}
                        className="text-xs border border-gray-300 rounded px-2 py-1"
                      >
                        <option value="VISIBLE">Visible</option>
                        <option value="HIDDEN">Hidden</option>
                      </select>
                      <button
                        type="button"
                        onClick={() => removeTestCase(testCase.id)}
                        className="p-1 text-red-400 hover:text-red-600 hover:bg-red-50 rounded"
                        title="Delete test case"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  </div>
                  <div className="grid grid-cols-1 md:grid-cols-2 gap-2">
                    <textarea
                      value={testCase.input}
                      onChange={(e) => updateTestCase(testCase.id, 'input', e.target.value)}
                      rows={2}
                      placeholder="Input"
                      className="w-full border border-gray-300 rounded px-2 py-1 text-xs font-mono"
                    />
                    <textarea
                      value={testCase.expectedOutput}
                      onChange={(e) => updateTestCase(testCase.id, 'expectedOutput', e.target.value)}
                      rows={2}
                      placeholder="Expected Output"
                      className="w-full border border-gray-300 rounded px-2 py-1 text-xs font-mono"
                    />
                  </div>
                </div>
              ))}
            </div>
          </div>
        </form>

        <div className="px-6 py-4 border-t border-gray-200 flex justify-end gap-2">
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-2 text-sm border border-gray-300 rounded-lg text-gray-700 hover:bg-gray-50"
          >
            Cancel
          </button>
          <button
            type="button"
            onClick={submit}
            disabled={saving}
            className="px-4 py-2 text-sm bg-indigo-600 text-white rounded-lg hover:bg-indigo-700 disabled:opacity-50"
          >
            {saving ? 'Saving...' : isEditing ? 'Update Question' : 'Add Question'}
          </button>
        </div>
      </div>
    </div>
  );
}
