import { useMemo, useState } from 'react';
import { X, Plus, Trash2, Code2, FileText, Lock } from 'lucide-react';
import toast from 'react-hot-toast';
import { addQuestion, updateAssessmentQuestion } from '../../features/assessment/assessmentService';
import CodeEditorField from '../editor/CodeEditorField';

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

function buildPayload(form, kind) {
  // The section FK is authoritative; sectionName is only synced for legacy readers.
  // No invented "Section 1" fallback: an empty name means "unassigned" and must be sent
  // as such, otherwise the backend's title matcher is handed a section that does not
  // exist. Either the FK is set or the question is honestly unfiled.
  const section = form.sectionId
    ? { sectionId: form.sectionId, sectionName: form.sectionName?.trim() || '' }
    : { sectionName: form.sectionName?.trim() || '' };
  if (kind === 'linux') {
    return {
      title: form.title.trim(),
      difficulty: form.difficulty,
      description: form.description.trim(),
      ...section,
      marks: Number(form.marks) > 0 ? Number(form.marks) : 1,
      verificationScript: form.verificationScript?.trim() || '',
    };
  }

  const qType = form.questionType || 'SINGLE_ANSWER';

  if (form.isMcq) {
    const common = {
      title: form.title.trim(),
      difficulty: form.difficulty,
      description: form.description.trim(),
      marks: Number(form.marks) > 0 ? Number(form.marks) : 1,
      ...section,
      starterCode: form.starterCode || '',
    };

    if (qType === 'FILL_BLANK') {
      const rawAnswer = (form.fillBlankAnswer || '').trim();
      let correctAnswer;
      if (rawAnswer.includes(',')) {
        const parts = rawAnswer.split(',').map((s) => s.trim()).filter(Boolean);
        correctAnswer = parts.length > 1 ? JSON.stringify(parts) : rawAnswer;
      } else {
        correctAnswer = rawAnswer;
      }
      return {
        ...common,
        correctAnswer,
        questionType: 'FILL_BLANK',
        multipleAnswer: false,
      };
    }

    const options = (form.options || []).map((o) => (o || '').trim()).filter(Boolean);
    const multi = qType === 'MULTIPLE_ANSWER';
    const correctAnswer = multi
      ? JSON.stringify((form.correctAnswers || []).filter((a) => options.includes(a)))
      : form.correctAnswer || '';
    return {
      ...common,
      options,
      correctAnswer,
      questionType: qType,
      multipleAnswer: multi,
    };
  }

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
    ...section,
    inputFormat: form.inputFormat.trim(),
    outputFormat: form.outputFormat.trim(),
    constraints: form.constraints.trim(),
    sampleInput: form.sampleInput.trim(),
    sampleOutput: form.sampleOutput.trim(),
    starterCode: form.starterCode,
    testCases,
  };
}

const QUESTION_TYPES = [
  { value: 'SINGLE_ANSWER', label: 'Single Correct', desc: 'One correct option (radio)' },
  { value: 'MULTIPLE_ANSWER', label: 'Multiple Correct', desc: 'Two or more correct options (checkbox)' },
  { value: 'FILL_BLANK', label: 'Fill in the Blank', desc: 'Type the answer (text input)' },
];

export default function AssessmentQuestionModal({
  assessmentId,
  question,
  onClose,
  onSuccess,
  kind = 'generic',
  // The section this question is locked to (from the section card it was added from).
  // When its sectionId is present the section can never be retyped or changed here.
  section = null,
  // The assessment's real sections, so an unlocked question can still be filed by
  // picking an actual section instead of typing a name that may not match one.
  sections = [],
}) {
  const isEditing = Boolean(question);
  const lockedKind = ['coding', 'mcq', 'linux'].includes(kind) ? kind : null;
  const lockedSectionId = section?.sectionId ?? question?.section?.sectionId ?? null;

  const initial = useMemo(() => {
    let parsedOptions = [];
    try {
      if (question?.optionsJson) {
        const parsed = JSON.parse(question.optionsJson);
        if (Array.isArray(parsed)) parsedOptions = parsed.map(String);
      }
    } catch { /* ignore */ }
    const isMcq = lockedKind === 'mcq' ? true : lockedKind ? false : parsedOptions.length > 0;

    // Resolve questionType: explicit > derived from multipleAnswer
    let questionType = question?.questionType || null;
    if (!questionType && isMcq) {
      if (question?.multipleAnswer === true) questionType = 'MULTIPLE_ANSWER';
      else if (parsedOptions.length === 0 && question?.correctAnswer) questionType = 'FILL_BLANK';
      else questionType = 'SINGLE_ANSWER';
    }
    if (!questionType) questionType = 'SINGLE_ANSWER';

    let correctAnswers = [];
    if (isMcq && questionType === 'MULTIPLE_ANSWER' && question?.correctAnswer) {
      try {
        const parsed = JSON.parse(question.correctAnswer);
        if (Array.isArray(parsed)) correctAnswers = parsed.map(String);
      } catch { correctAnswers = []; }
    }

    let fillBlankAnswer = '';
    if (isMcq && questionType === 'FILL_BLANK' && question?.correctAnswer) {
      try {
        const parsed = JSON.parse(question.correctAnswer);
        if (Array.isArray(parsed)) fillBlankAnswer = parsed.join(', ');
        else fillBlankAnswer = question.correctAnswer;
      } catch { fillBlankAnswer = question.correctAnswer; }
    }

    return {
      title: question?.title || '',
      difficulty: question?.difficulty || 'EASY',
      description: question?.description || '',
      isMcq,
      questionType,
      options: isMcq
        ? parsedOptions.length > 5
          ? parsedOptions
          : Array.from({ length: 5 }, (_, i) => parsedOptions[i] || '')
        : ['', '', '', '', ''],
      correctAnswer: question?.multipleAnswer ? '' : (question?.correctAnswer || ''),
      correctAnswers,
      fillBlankAnswer,
      multipleAnswer: questionType === 'MULTIPLE_ANSWER',
      sectionId: lockedSectionId,
      // No invented default: an unlocked question starts genuinely unassigned so the
      // instructor must pick a real section instead of inheriting a name that
      // probably does not exist.
      sectionName: section?.title || question?.sectionName || '',
      inputFormat: question?.inputFormat || '',
      outputFormat: question?.outputFormat || '',
      constraints: question?.constraints || '',
      sampleInput: question?.sampleInput || '',
      sampleOutput: question?.sampleOutput || '',
      starterCode: question?.starterCode || '',
      marks: question?.marks || 1,
      verificationScript: question?.verificationScript || '',
      testCases: normalizeTestCases(question?.testCases),
    };
  }, [question, section, lockedSectionId, lockedKind]);

  const [form, setForm] = useState(initial);
  const [saving, setSaving] = useState(false);
  const [optionModes, setOptionModes] = useState({});

  const toggleOptionMode = (idx) =>
    setOptionModes((prev) => ({ ...prev, [idx]: prev[idx] === 'code' ? 'text' : 'code' }));

  const mcqMode = lockedKind === 'mcq' || (!lockedKind && form.isMcq);
  const linuxMode = lockedKind === 'linux';
  const codingMode = lockedKind === 'coding' || (!lockedKind && !form.isMcq);
  const qType = form.questionType || 'SINGLE_ANSWER';
  const isFillBlank = mcqMode && qType === 'FILL_BLANK';
  const isMulti = mcqMode && qType === 'MULTIPLE_ANSWER';

  const update = (key, value) => setForm((prev) => ({ ...prev, [key]: value }));
  const updateOption = (idx, value) =>
    setForm((prev) => ({
      ...prev,
      options: prev.options.map((o, i) => (i === idx ? value : o)),
    }));

  const addTestCase = (type) => {
    setForm((prev) => ({
      ...prev,
      testCases: [...prev.testCases, { id: `new-${Date.now()}-${Math.random()}`, type, input: '', expectedOutput: '' }],
    }));
  };
  const updateTestCase = (id, field, value) => {
    setForm((prev) => ({
      ...prev,
      testCases: prev.testCases.map((tc) => (tc.id === id ? { ...tc, [field]: value } : tc)),
    }));
  };
  const removeTestCase = (id) => {
    setForm((prev) => ({ ...prev, testCases: prev.testCases.filter((tc) => tc.id !== id) }));
  };

  const submit = async (e) => {
    e.preventDefault();
    if (!form.title.trim()) { toast.error('Question text is required'); return; }

    if (linuxMode) {
      if (!form.marks || Number(form.marks) < 1) { toast.error('Script questions need marks of at least 1.'); return; }
    } else if (mcqMode) {
      if (!form.marks || Number(form.marks) < 1) { toast.error('Marks must be at least 1.'); return; }
      if (isFillBlank) {
        if (!(form.fillBlankAnswer || '').trim()) { toast.error('Enter the correct answer for the blank.'); return; }
      } else {
        const options = (form.options || []).map((o) => (o || '').trim()).filter(Boolean);
        if (options.length < 2) { toast.error('MCQ questions need at least two options.'); return; }
        if (isMulti) {
          const chosen = (form.correctAnswers || []).filter((a) => options.includes(a));
          if (chosen.length < 1) { toast.error('Select at least one correct answer.'); return; }
        } else if (!form.correctAnswer) {
          toast.error('Select the correct answer.'); return;
        }
      }
    } else {
      if (!form.description.trim()) { toast.error('Problem description is required'); return; }
      const validCases = form.testCases.filter((tc) => tc.input.trim() && tc.expectedOutput.trim());
      if (validCases.length === 0) { toast.error('Add at least one valid test case.'); return; }
    }

    setSaving(true);
    try {
      const payload = buildPayload(form, lockedKind);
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
        className="bg-white w-full max-w-5xl rounded-xl shadow-2xl max-h-[90dvh] flex flex-col"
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
          {/* Question Type Selector — only for MCQ-kind assessments */}
          {mcqMode && (
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-2">Question Type *</label>
              <div className="grid grid-cols-3 gap-2">
                {QUESTION_TYPES.map((t) => (
                  <button
                    key={t.value}
                    type="button"
                    onClick={() => {
                      update('questionType', t.value);
                      if (t.value === 'FILL_BLANK') {
                        update('correctAnswers', []);
                        update('correctAnswer', '');
                      }
                    }}
                    className={[
                      'px-3 py-2.5 rounded-lg border text-left transition-colors',
                      qType === t.value
                        ? 'border-indigo-500 bg-indigo-50 shadow-sm'
                        : 'border-gray-200 bg-white hover:border-indigo-300 hover:bg-indigo-50/40',
                    ].join(' ')}
                  >
                    <span className={`text-xs font-semibold ${qType === t.value ? 'text-indigo-700' : 'text-gray-700'}`}>
                      {t.label}
                    </span>
                    <span className={`block text-[11px] mt-0.5 ${qType === t.value ? 'text-indigo-500' : 'text-gray-400'}`}>
                      {t.desc}
                    </span>
                  </button>
                ))}
              </div>
            </div>
          )}

          {/* Question text — shared across all MCQ types */}
          {mcqMode ? (
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Question *</label>
              <input
                value={form.title}
                onChange={(e) => update('title', e.target.value)}
                placeholder="Enter the question text shown to students"
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
                required
              />
              <p className="text-xs text-gray-400 mt-1">
                {isFillBlank
                  ? 'Use ___ or a blank space to indicate where the student should type their answer.'
                  : 'The full question text, exactly as students will see it.'}
              </p>
            </div>
          ) : (
          <>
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
            <label className="block text-sm font-medium text-gray-700 mb-1">Section</label>
            {lockedSectionId != null ? (
              <>
                <div className="w-full border border-indigo-200 bg-indigo-50/60 rounded-lg px-3 py-2 text-sm text-indigo-900 font-medium flex items-center gap-2">
                  <Lock className="h-3.5 w-3.5 text-indigo-500 shrink-0" />
                  {form.sectionName}
                </div>
                <p className="text-xs text-indigo-500 mt-1">
                  Locked to this section. Questions in the same section appear together and share its
                  {' '}{lockedKind === 'mcq' ? 'MCQ' : lockedKind === 'linux' ? 'Linux' : 'Coding'} format.
                </p>
              </>
            ) : (
              <>
                {sections.length > 0 ? (
                  <>
                    <select
                      value={form.sectionId ?? ''}
                      onChange={(e) => {
                        const picked = sections.find(
                          (s) => String(s.sectionId) === e.target.value,
                        );
                        // Set the FK *and* the title together. The backend links a
                        // question by matching the typed name against section titles,
                        // so a free-text name that does not match exactly (a typo, a
                        // different case, "Section 1" when no such section exists)
                        // silently files the question under NO section — it then
                        // disappears from every section card and is graded outside
                        // its section's format. Picking from the real list makes
                        // that impossible.
                        update('sectionId', picked ? picked.sectionId : null);
                        update('sectionName', picked ? picked.title : '');
                      }}
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm bg-white"
                    >
                      <option value="">— No section (unassigned) —</option>
                      {sections.map((s) => (
                        <option key={s.sectionId} value={s.sectionId}>
                          {s.title}
                          {s.questionFormat ? ` · ${s.questionFormat}` : ''}
                        </option>
                      ))}
                    </select>
                    <p className="text-xs text-gray-400 mt-1">
                      Files this question under a real section. Its
                      {' '}{lockedKind === 'mcq' ? 'MCQ' : lockedKind === 'linux' ? 'Linux' : 'Coding'}{' '}
                      format and marks come from that section. Leaving it unassigned
                      keeps it out of every section card.
                    </p>
                  </>
                ) : (
                  <>
                    <input
                      value={form.sectionName}
                      onChange={(e) => update('sectionName', e.target.value)}
                      placeholder="e.g. Section 1, MCQ Part A, Coding Part B"
                      className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
                    />
                    <p className="text-xs text-gray-400 mt-1">
                      This assessment has no sections yet, so the name is matched
                      against section titles as you create them.
                    </p>
                  </>
                )}
              </>
            )}
          </div>

          <CodeEditorField
            label="Problem Description *"
            value={form.description}
            onChange={(v) => update('description', v)}
            rows={5}
            placeholder="Describe the problem. Use Code mode for questions that involve code snippets."
          />

          <div>
            <label className="block text-sm font-medium text-gray-700 mb-2">Question Format</label>
            {lockedKind ? (
              <span className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold rounded-lg bg-indigo-50 text-indigo-700 border border-indigo-200">
                {lockedKind === 'mcq' ? 'Multiple Choice' : lockedKind === 'linux' ? 'Script (Linux)' : 'Coding'}
                <span className="font-normal text-indigo-400">
                  · locked to {form.sectionName || 'this section'}
                </span>
              </span>
            ) : (
            <div className="flex gap-2">
              <button
                type="button"
                onClick={() => update('isMcq', false)}
                className={[
                  'px-3 py-1.5 text-xs font-semibold rounded-lg border transition-colors',
                  !form.isMcq
                    ? 'bg-indigo-50 text-indigo-700 border-indigo-200'
                    : 'bg-white text-gray-500 border-gray-200 hover:border-gray-300',
                ].join(' ')}
              >
                Coding
              </button>
              <button
                type="button"
                onClick={() => update('isMcq', true)}
                className={[
                  'px-3 py-1.5 text-xs font-semibold rounded-lg border transition-colors',
                  form.isMcq
                    ? 'bg-indigo-50 text-indigo-700 border-indigo-200'
                    : 'bg-white text-gray-500 border-gray-200 hover:border-gray-300',
                ].join(' ')}
              >
                Multiple Choice
              </button>
            </div>
            )}
          </div>
          </>
          )}

          {/* Common MCQ fields — difficulty, marks, explanation (all three types) */}
          {mcqMode && (
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Difficulty</label>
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
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Marks *</label>
                <input
                  type="number"
                  min="1"
                  value={form.marks}
                  onChange={(e) => update('marks', Number(e.target.value))}
                  className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
                />
                <p className="text-xs text-gray-400 mt-1">
                  Points awarded for a correct answer.
                </p>
              </div>
            </div>
          )}

          {mcqMode && (
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">
                Explanation <span className="font-normal text-gray-400">(optional)</span>
              </label>
              <textarea
                value={form.description || ''}
                onChange={(e) => update('description', e.target.value)}
                rows={3}
                placeholder="Optional explanation shown with the question (context, hints, or instructions)"
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
              />
            </div>
          )}

          {/* MCQ Section — options + answer */}
          {mcqMode && !isFillBlank && (
            <div className="border border-indigo-100 bg-indigo-50/40 rounded-xl p-4 space-y-4">
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">
                  Code <span className="font-normal text-gray-400">(optional)</span>
                </label>
                <CodeEditorField
                  value={form.starterCode}
                  onChange={(v) => update('starterCode', v)}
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

              <div>
                <h3 className="text-sm font-semibold text-gray-800 mb-2">
                  Answer Options <span className="font-normal text-gray-400">(Option 1-4 required, Option 5 optional)</span>
                </h3>
                <div className="space-y-2">
                  {form.options.map((option, idx) => {
                    const isCodeOption = optionModes[idx] === 'code';
                    return (
                      <div key={idx} className={`flex gap-2 ${isCodeOption ? 'items-start' : 'items-center'}`}>
                        <span className={`w-16 text-right text-xs font-semibold text-gray-400 shrink-0 ${isCodeOption ? 'pt-2.5' : ''}`}>
                          Option {idx + 1}
                        </span>
                        <div className="flex-1 min-w-0">
                          {isCodeOption ? (
                            <CodeEditorField
                              value={option}
                              onChange={(v) => updateOption(idx, v)}
                              placeholder={`Option ${idx + 1}`}
                              showModeToggle={false}
                              mode="code"
                              minHeight={110}
                              compact
                            />
                          ) : (
                            <input
                              value={option}
                              onChange={(e) => updateOption(idx, e.target.value)}
                              placeholder={`Option ${idx + 1}`}
                              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
                            />
                          )}
                        </div>
                        <button
                          type="button"
                          onClick={() => toggleOptionMode(idx)}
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
                <label className="block text-sm font-medium text-gray-700 mb-1">
                  {isMulti ? 'Correct Answers (select all that apply) *' : 'Correct Answer *'}
                </label>
                {isMulti ? (
                  <div className="space-y-1.5">
                    {form.options.map((option, idx) =>
                      option.trim() ? (
                        <label
                          key={idx}
                          className={[
                            'flex items-center gap-2.5 px-3 py-2 rounded-lg border text-sm cursor-pointer transition-colors',
                            (form.correctAnswers || []).includes(option.trim())
                              ? 'border-emerald-400 bg-emerald-50 text-emerald-900'
                              : 'border-gray-200 bg-white text-gray-700 hover:border-gray-300',
                          ].join(' ')}
                        >
                          <input
                            type="checkbox"
                            checked={(form.correctAnswers || []).includes(option.trim())}
                            onChange={(e) => {
                              const value = option.trim();
                              const current = form.correctAnswers || [];
                              const next = e.target.checked ? [...current, value] : current.filter((a) => a !== value);
                              update('correctAnswers', next);
                            }}
                            className="h-4 w-4 rounded border-gray-300 text-emerald-600 focus:ring-emerald-500"
                          />
                          <span className="font-bold mr-1">{String.fromCharCode(65 + idx)}.</span>
                          {option.trim()}
                        </label>
                      ) : null,
                    )}
                  </div>
                ) : (
                  <select
                    value={form.correctAnswer}
                    onChange={(e) => update('correctAnswer', e.target.value)}
                    className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
                  >
                    <option value="">Select the correct option…</option>
                    {form.options.map((option, idx) =>
                      option.trim() ? (
                        <option key={idx} value={option.trim()}>
                          {String.fromCharCode(65 + idx)}. {option.trim()}
                        </option>
                      ) : null,
                    )}
                  </select>
                )}
                <p className="text-xs text-gray-400 mt-1">
                  The correct answer stays on the server — students never see it.
                </p>
              </div>
            </div>
          )}

          {/* Fill-in-the-Blank Section */}
          {mcqMode && isFillBlank && (
            <div className="border border-indigo-100 bg-indigo-50/40 rounded-xl p-4 space-y-4">
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">
                  Code <span className="font-normal text-gray-400">(optional)</span>
                </label>
                <CodeEditorField
                  value={form.starterCode}
                  onChange={(v) => update('starterCode', v)}
                  placeholder="Optional code snippet shown with the question"
                  mode="code"
                  showModeToggle={false}
                  minHeight={110}
                  compact
                />
                <p className="text-xs text-gray-400 mt-1">
                  Shown to students as a code block under the question.
                </p>
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">
                  Correct Answer <span className="font-normal text-gray-400">*</span>
                </label>
                <input
                  value={form.fillBlankAnswer || ''}
                  onChange={(e) => update('fillBlankAnswer', e.target.value)}
                  placeholder="e.g. bash, or: bash,zsh,sh (comma-separated accepted variants)"
                  className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm font-mono"
                />
                <p className="text-xs text-gray-400 mt-1">
                  The expected answer. Comma-separated values create multiple accepted variants (all matched case-insensitively).
                  Students never see this.
                </p>
              </div>
              <p className="text-xs text-gray-500">
                Fill-in-the-blank questions present a text field to students. Matching is case-insensitive.
              </p>
            </div>
          )}

          {/* Linux Section */}
          {linuxMode && (
            <div className="border border-emerald-100 bg-emerald-50/40 rounded-xl p-4 space-y-3">
              <h3 className="text-sm font-semibold text-gray-800">Script Question</h3>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Marks</label>
                <input
                  type="number"
                  value={form.marks}
                  onChange={(e) => update('marks', Number(e.target.value))}
                  min="1"
                  className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
                />
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">
                  Hidden Verification Script <span className="font-normal text-gray-400">(optional)</span>
                </label>
                <textarea
                  value={form.verificationScript}
                  onChange={(e) => update('verificationScript', e.target.value)}
                  rows={8}
                  placeholder={'#!/bin/bash\n# Inspect the student container state and print CHECK lines:\nif [ -f /home/student/result.txt ]; then\n  echo "CHECK|result_file|PASS|The result file was created."\nelse\n  echo "CHECK|result_file|FAIL|The result file was not created."\nfi'}
                  className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm font-mono"
                />
                <p className="text-xs text-gray-500 mt-1">
                  Bash run inside the student's container at finish/verify. Prints one
                  <code className="font-mono"> CHECK|id|PASS|FAIL|message </code>
                  line per requirement (an optional <code className="font-mono">RESULT|PASS|FAIL</code> line or the
                  exit code is the fallback). All PASS = full marks, some PASS = partial, none = 0.
                  Blank falls back to the bundled default verifier for this question position.
                  Never shown to students.
                </p>
              </div>
              <p className="text-xs text-gray-500">
                The student answers in the Linux terminal. Grading inspects the container state,
                not the exact command text typed.
              </p>
            </div>
          )}

          {/* Coding Section */}
          {codingMode && (
          <>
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
          </>
          )}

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
