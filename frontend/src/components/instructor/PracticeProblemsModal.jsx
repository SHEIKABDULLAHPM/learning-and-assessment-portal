import { useState } from 'react';
import toast from 'react-hot-toast';
import { X, Plus, Trash2 } from 'lucide-react';
import { createPracticeProblem, updatePracticeProblem, DIFFICULTY_CONFIG, PLATFORM_CONFIG } from '../../features/coding/practice';

export default function PracticeProblemsModal({ problem, onClose, onSuccess }) {
  const isEditing = !!problem;

  const [form, setForm] = useState({
    title: problem?.title || '',
    description: problem?.description || '',
    difficulty: problem?.difficulty || 'EASY',
    platform: problem?.platform || 'LEETCODE',
    platformUrl: problem?.platformUrl || '',
    tags: problem?.tags || '',
    constraints: problem?.constraints || '',
    sampleInput: problem?.sampleInput || '',
    expectedOutput: problem?.expectedOutput || '',
    methodName: problem?.methodName || '',
    returnType: problem?.returnType || 'int',
    parameterDef: problem?.parameterDef || '',
    timeLimit: problem?.timeLimit !== undefined && problem?.timeLimit !== null ? problem.timeLimit : 2.0,
    isPublished: problem?.isPublished !== undefined && problem?.isPublished !== null ? Boolean(problem.isPublished) : true,
    starterCode: (() => {
      try {
        return problem?.starterCode ? JSON.parse(problem.starterCode) : { java: '', python: '', cpp: '', c: '', javascript: '' };
      } catch { return { java: '', python: '', cpp: '', c: '', javascript: '' }; }
    })(),
    examples: (() => {
      try {
        return problem?.examples ? JSON.parse(problem.examples) : [{ input: '', output: '', explanation: '' }];
      } catch { return [{ input: '', output: '', explanation: '' }]; }
    })(),
  });
  const [saving, setSaving] = useState(false);
  const [activeCodeTab, setActiveCodeTab] = useState('java');

  const update = (key, value) => setForm((prev) => ({ ...prev, [key]: value }));

  const generateJavaStarterCode = () => {
    const mName = form.methodName.trim() || 'solve';
    const rType = form.returnType.trim() || 'void';
    const pDef = form.parameterDef.trim() || '';

    let defaultReturn = '';
    if (rType === 'int' || rType === 'long' || rType === 'short' || rType === 'byte') defaultReturn = '        return 0;';
    else if (rType === 'double' || rType === 'float') defaultReturn = '        return 0.0;';
    else if (rType === 'boolean') defaultReturn = '        return false;';
    else if (rType === 'String') defaultReturn = '        return "";';
    else if (rType.endsWith('[]')) defaultReturn = `        return new ${rType}{};`;
    else if (rType !== 'void') defaultReturn = '        return null;';

    const snippet = `class Solution {\n    public ${rType} ${mName}(${pDef}) {\n        // Write your solution here\n${defaultReturn ? defaultReturn + '\n' : ''}    }\n}`;
    updateStarterCode('java', snippet);
    setActiveCodeTab('java');
    toast.success('Generated Java starter code template');
  };

  const updateExample = (idx, key, value) => {
    setForm((prev) => {
      const examples = [...prev.examples];
      examples[idx] = { ...examples[idx], [key]: value };
      return { ...prev, examples };
    });
  };

  const addExample = () => {
    setForm((prev) => ({ ...prev, examples: [...prev.examples, { input: '', output: '', explanation: '' }] }));
  };

  const removeExample = (idx) => {
    setForm((prev) => ({ ...prev, examples: prev.examples.filter((_, i) => i !== idx) }));
  };

  const updateStarterCode = (lang, value) => {
    setForm((prev) => ({ ...prev, starterCode: { ...prev.starterCode, [lang]: value } }));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!form.title.trim() || !form.description.trim()) {
      toast.error('Title and description are required');
      return;
    }

    setSaving(true);
    try {
      const payload = {
        title: form.title.trim(),
        description: form.description.trim(),
        difficulty: form.difficulty,
        platform: form.platform,
        platformUrl: form.platformUrl.trim(),
        tags: form.tags.trim(),
        constraints: form.constraints.trim(),
        sampleInput: form.sampleInput.trim(),
        expectedOutput: form.expectedOutput.trim(),
        methodName: form.methodName.trim() || 'solve',
        returnType: form.returnType.trim() || 'int',
        parameterDef: form.parameterDef.trim(),
        timeLimit: parseFloat(form.timeLimit) || 2.0,
        starterCode: JSON.stringify(form.starterCode),
        examples: JSON.stringify(form.examples.filter((ex) => ex.input || ex.output)),
        isPublished: Boolean(form.isPublished),
      };

      if (isEditing) {
        await updatePracticeProblem(problem.problemId, payload);
        toast.success('Problem updated!');
      } else {
        await createPracticeProblem(payload);
        toast.success('Problem added!');
      }
      onSuccess?.();
      onClose();
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to save problem');
    } finally {
      setSaving(false);
    }
  };

  const codeLanguages = [
    { key: 'java', label: 'Java' },
    { key: 'python', label: 'Python' },
    { key: 'cpp', label: 'C++' },
    { key: 'c', label: 'C' },
    { key: 'javascript', label: 'JavaScript' },
  ];

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 backdrop-blur-sm p-4" onClick={onClose}>
      <div
        className="bg-white rounded-xl shadow-2xl w-full max-w-4xl max-h-[90dvh] flex flex-col"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="flex items-center justify-between px-6 py-4 border-b border-gray-200 shrink-0">
          <h2 className="text-lg font-bold text-gray-900">
            {isEditing ? 'Edit Practice Problem' : 'Add Practice Problem'}
          </h2>
          <button onClick={onClose} className="p-1 rounded-lg hover:bg-gray-100 text-gray-400">
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Body */}
        <form onSubmit={handleSubmit} className="flex-1 overflow-y-auto p-6 space-y-5">
          {/* Row: Title + Difficulty + Platform */}
          <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
            <div className="md:col-span-1">
              <label className="block text-sm font-medium text-gray-700 mb-1">Title *</label>
              <input
                type="text"
                value={form.title}
                onChange={(e) => update('title', e.target.value)}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-blue-500"
                placeholder="e.g. Two Sum"
                required
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Difficulty</label>
              <select
                value={form.difficulty}
                onChange={(e) => update('difficulty', e.target.value)}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-blue-500"
              >
                {Object.entries(DIFFICULTY_CONFIG).map(([k, v]) => (
                  <option key={k} value={k}>{v.label}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Platform</label>
              <select
                value={form.platform}
                onChange={(e) => update('platform', e.target.value)}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-blue-500"
              >
                {Object.entries(PLATFORM_CONFIG).map(([k, v]) => (
                  <option key={k} value={k}>{v.icon} {v.label}</option>
                ))}
              </select>
            </div>
          </div>

          {/* Publish Status Toggle */}
          <div className="flex items-center justify-between p-3.5 bg-slate-50 border border-slate-200 rounded-xl">
            <div>
              <span className="text-sm font-semibold text-gray-900 block">Publish to Students</span>
              <span className="text-xs text-gray-500">
                {form.isPublished
                  ? 'This question will be visible to students in the Practice Arena.'
                  : 'Saved as draft. Hidden from students until published.'}
              </span>
            </div>
            <label className="relative inline-flex items-center cursor-pointer">
              <input
                type="checkbox"
                checked={form.isPublished}
                onChange={(e) => update('isPublished', e.target.checked)}
                className="sr-only peer"
              />
              <div className="w-11 h-6 bg-gray-200 peer-focus:outline-none rounded-full peer peer-checked:after:translate-x-full peer-checked:after:border-white after:content-[''] after:absolute after:top-[2px] after:left-[2px] after:bg-white after:border-gray-300 after:border after:rounded-full after:h-5 after:w-5 after:transition-all peer-checked:bg-emerald-600"></div>
            </label>
          </div>

          {/* Platform URL */}
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Problem URL</label>
            <input
              type="url"
              value={form.platformUrl}
              onChange={(e) => update('platformUrl', e.target.value)}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-blue-500"
              placeholder="https://leetcode.com/problems/two-sum/"
            />
          </div>

          {/* Description */}
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Description *</label>
            <textarea
              value={form.description}
              onChange={(e) => update('description', e.target.value)}
              rows={5}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-blue-500 resize-none"
              placeholder="Given an array of integers nums and an integer target, return indices of the two numbers such that they add up to target..."
              required
            />
          </div>

          {/* Tags */}
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Tags (comma-separated)</label>
            <input
              type="text"
              value={form.tags}
              onChange={(e) => update('tags', e.target.value)}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-blue-500"
              placeholder="Array, Hash Table, Two Pointers"
            />
          </div>

          {/* Java Method Signature (Manual Coding Mode) */}
          <div className="rounded-xl border border-indigo-100 bg-indigo-50/50 p-4 space-y-3">
            <div className="flex items-center justify-between">
              <div>
                <h4 className="text-sm font-semibold text-indigo-950 flex items-center gap-1.5">
                  <span>Java Method Signature</span>
                  <span className="text-[11px] font-normal px-2 py-0.5 rounded-full bg-indigo-100 text-indigo-700">Manual Coding Mode</span>
                </h4>
                <p className="text-xs text-indigo-600 mt-0.5">
                  Defines the required Java method signature students must manually implement.
                </p>
              </div>
              <button
                type="button"
                onClick={generateJavaStarterCode}
                className="inline-flex items-center gap-1 px-2.5 py-1 text-xs font-medium rounded-md bg-indigo-600 text-white hover:bg-indigo-700 shadow-sm transition-colors"
              >
                Generate Java Template
              </button>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-4 gap-3">
              <div>
                <label className="block text-xs font-medium text-gray-700 mb-1">Method Name *</label>
                <input
                  type="text"
                  value={form.methodName}
                  onChange={(e) => update('methodName', e.target.value)}
                  className="w-full border border-gray-300 rounded-lg px-2.5 py-1.5 text-xs font-mono focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  placeholder="e.g. findMaximum"
                  required
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-gray-700 mb-1">Return Type *</label>
                <input
                  type="text"
                  value={form.returnType}
                  onChange={(e) => update('returnType', e.target.value)}
                  className="w-full border border-gray-300 rounded-lg px-2.5 py-1.5 text-xs font-mono focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  placeholder="e.g. int, int[], String"
                  required
                />
              </div>
              <div className="md:col-span-2">
                <label className="block text-xs font-medium text-gray-700 mb-1">Parameters *</label>
                <input
                  type="text"
                  value={form.parameterDef}
                  onChange={(e) => update('parameterDef', e.target.value)}
                  className="w-full border border-gray-300 rounded-lg px-2.5 py-1.5 text-xs font-mono focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  placeholder="e.g. int[] arr  OR  int[] nums, int target"
                  required
                />
              </div>
            </div>

            <div className="flex items-center justify-between text-xs text-indigo-900 bg-white/80 rounded-lg px-3 py-2 border border-indigo-100/80 font-mono">
              <span>Signature preview: <code className="text-indigo-600 font-semibold">public {form.returnType || 'void'} {form.methodName || 'solve'}({form.parameterDef || ''})</code></span>
              <div className="flex items-center gap-2">
                <span className="text-gray-500 text-[11px]">Time Limit:</span>
                <input
                  type="number"
                  step="0.1"
                  min="0.5"
                  max="10"
                  value={form.timeLimit}
                  onChange={(e) => update('timeLimit', e.target.value)}
                  className="w-16 border border-gray-300 rounded px-1.5 py-0.5 text-xs text-right font-mono"
                />
                <span className="text-gray-500 text-[11px]">sec</span>
              </div>
            </div>
          </div>

          {/* Constraints */}
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Constraints (one per line)</label>
            <textarea
              value={form.constraints}
              onChange={(e) => update('constraints', e.target.value)}
              rows={3}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-blue-500 resize-none"
              placeholder={"2 <= nums.length <= 10^4\n-10^9 <= nums[i] <= 10^9\n-10^9 <= target <= 10^9"}
            />
          </div>

          {/* Sample Input & Expected Output */}
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Sample Input (stdin)</label>
              <textarea
                value={form.sampleInput}
                onChange={(e) => update('sampleInput', e.target.value)}
                rows={4}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-blue-500 resize-none"
                placeholder={"5\n1 2 3 4 5"}
              />
              <p className="text-[11px] text-gray-400 mt-1">Input that will be fed via stdin when students test their code</p>
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Expected Output</label>
              <textarea
                value={form.expectedOutput}
                onChange={(e) => update('expectedOutput', e.target.value)}
                rows={4}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-blue-500 resize-none"
                placeholder={"15"}
              />
              <p className="text-[11px] text-gray-400 mt-1">The expected stdout output for the sample input above</p>
            </div>
          </div>

          {/* Examples */}
          <div>
            <div className="flex items-center justify-between mb-2">
              <label className="block text-sm font-medium text-gray-700">Examples</label>
              <button
                type="button"
                onClick={addExample}
                className="inline-flex items-center gap-1 text-xs text-indigo-600 hover:text-indigo-700 font-medium"
              >
                <Plus className="h-3.5 w-3.5" /> Add Example
              </button>
            </div>
            <div className="space-y-3">
              {form.examples.map((ex, idx) => (
                <div key={idx} className="bg-gray-50 rounded-lg p-3 border border-gray-200 relative">
                  <div className="flex items-center justify-between mb-2">
                    <span className="text-xs font-semibold text-gray-500">Example {idx + 1}</span>
                    {form.examples.length > 1 && (
                      <button type="button" onClick={() => removeExample(idx)} className="text-red-400 hover:text-red-600">
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    )}
                  </div>
                  <div className="grid grid-cols-1 md:grid-cols-2 gap-2">
                    <div>
                      <label className="text-[11px] text-gray-500">Input</label>
                      <textarea
                        value={ex.input}
                        onChange={(e) => updateExample(idx, 'input', e.target.value)}
                        rows={2}
                        className="w-full border border-gray-200 rounded px-2 py-1 text-xs font-mono resize-none focus:outline-none focus:ring-1 focus:ring-blue-500"
                        placeholder="nums = [2,7,11,15], target = 9"
                      />
                    </div>
                    <div>
                      <label className="text-[11px] text-gray-500">Output</label>
                      <textarea
                        value={ex.output}
                        onChange={(e) => updateExample(idx, 'output', e.target.value)}
                        rows={2}
                        className="w-full border border-gray-200 rounded px-2 py-1 text-xs font-mono resize-none focus:outline-none focus:ring-1 focus:ring-blue-500"
                        placeholder="[0, 1]"
                      />
                    </div>
                  </div>
                  <div className="mt-2">
                    <label className="text-[11px] text-gray-500">Explanation (optional)</label>
                    <input
                      type="text"
                      value={ex.explanation}
                      onChange={(e) => updateExample(idx, 'explanation', e.target.value)}
                      className="w-full border border-gray-200 rounded px-2 py-1 text-xs focus:outline-none focus:ring-1 focus:ring-blue-500"
                      placeholder="Because nums[0] + nums[1] == 9, we return [0, 1]."
                    />
                  </div>
                </div>
              ))}
            </div>
          </div>

          {/* Starter Code */}
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-2">Starter Code (per language)</label>
            <div className="border border-gray-200 rounded-lg overflow-hidden">
              <div className="flex bg-gray-50 border-b border-gray-200">
                {codeLanguages.map((lang) => (
                  <button
                    key={lang.key}
                    type="button"
                    onClick={() => setActiveCodeTab(lang.key)}
                    className={`px-4 py-2 text-xs font-medium transition-colors ${
                      activeCodeTab === lang.key
                        ? 'bg-white text-indigo-600 border-b-2 border-indigo-600'
                        : 'text-gray-500 hover:text-gray-700'
                    }`}
                  >
                    {lang.label}
                  </button>
                ))}
              </div>
              <textarea
                value={form.starterCode[activeCodeTab] || ''}
                onChange={(e) => updateStarterCode(activeCodeTab, e.target.value)}
                rows={8}
                className="w-full p-3 text-xs font-mono bg-gray-900 text-green-300 resize-none focus:outline-none"
                placeholder={`// ${activeCodeTab} starter code template...`}
                spellCheck={false}
              />
            </div>
          </div>
        </form>

        {/* Footer */}
        <div className="flex items-center justify-end gap-3 px-6 py-4 border-t border-gray-200 shrink-0">
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-2 text-sm text-gray-700 border border-gray-300 rounded-lg hover:bg-gray-50"
          >
            Cancel
          </button>
          <button
            onClick={handleSubmit}
            disabled={saving}
            className="px-5 py-2 text-sm font-medium bg-indigo-600 text-white rounded-lg hover:bg-indigo-700 disabled:opacity-50 disabled:cursor-not-allowed"
          >
            {saving ? 'Saving...' : isEditing ? 'Update Problem' : 'Add Problem'}
          </button>
        </div>
      </div>
    </div>
  );
}
