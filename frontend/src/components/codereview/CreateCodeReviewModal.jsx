import React, { useState, useEffect, useEffectEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  X, Code2, HelpCircle, BookOpen, UserCheck, Send, Sparkles, AlertCircle
} from 'lucide-react';
import { createCodeReview, getCodeReviewOptions } from '../../features/codereview/codeReviewService';
import toast from 'react-hot-toast';

const LANGUAGES = [
  { value: 'java', label: 'Java' },
  { value: 'python', label: 'Python' },
  { value: 'cpp', label: 'C++' },
  { value: 'c', label: 'C' },
  { value: 'javascript', label: 'JavaScript' },
  { value: 'typescript', label: 'TypeScript' },
  { value: 'sql', label: 'SQL' },
  { value: 'html', label: 'HTML / CSS' },
  { value: 'go', label: 'Go' },
  { value: 'rust', label: 'Rust' },
  { value: 'other', label: 'Other' },
];

export default function CreateCodeReviewModal({ isOpen, onClose, onSuccess }) {
  const queryClient = useQueryClient();

  const [formData, setFormData] = useState({
    title: '',
    language: 'java',
    courseId: '',
    instructorId: '',
    reason: '',
    codeSnippet: '',
  });

  const [errors, setErrors] = useState({});

  // Fetch available courses and instructors
  const { data: options } = useQuery({
    queryKey: ['code-review-options'],
    queryFn: getCodeReviewOptions,
    enabled: isOpen,
  });

  // Reset the form every time the modal opens. The state updates live in an effect
  // event so the effect itself stays free of synchronous setState calls.
  const resetForm = useEffectEvent(() => {
    setFormData({
      title: '',
      language: 'java',
      courseId: '',
      instructorId: '',
      reason: '',
      codeSnippet: '',
    });
    setErrors({});
  });
  useEffect(() => {
    if (isOpen) {
      resetForm();
    }
  }, [isOpen]);
  // When a course is selected, auto-select its instructor if available
  const handleCourseChange = (courseIdVal) => {
    const selectedCourse = options?.courses?.find(
      (c) => String(c.courseId) === String(courseIdVal)
    );
    setFormData((prev) => ({
      ...prev,
      courseId: courseIdVal,
      instructorId: selectedCourse?.instructorId ? String(selectedCourse.instructorId) : prev.instructorId,
    }));
  };

  const createMutation = useMutation({
    mutationFn: createCodeReview,
    onSuccess: (newReview) => {
      queryClient.invalidateQueries({ queryKey: ['student-code-reviews'] });
      queryClient.invalidateQueries({ queryKey: ['instructor-code-reviews'] });
      toast.success('Code review query submitted successfully!');
      onClose();
      if (onSuccess) onSuccess(newReview);
    },
    onError: (err) => {
      const msg = err.response?.data?.message || err.message || 'Failed to submit code review query';
      toast.error(msg);
    },
  });

  const validate = () => {
    const newErrors = {};
    if (!formData.title.trim()) {
      newErrors.title = 'Title / topic is required';
    } else if (formData.title.length < 5) {
      newErrors.title = 'Title should be at least 5 characters';
    }

    if (!formData.reason.trim()) {
      newErrors.reason = 'Please explain the specific reason or question for the review';
    } else if (formData.reason.length < 10) {
      newErrors.reason = 'Reason should be at least 10 characters';
    }

    if (!formData.codeSnippet.trim()) {
      newErrors.codeSnippet = 'Please provide the code snippet you want reviewed';
    }

    setErrors(newErrors);
    return Object.keys(newErrors).length === 0;
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    if (!validate()) return;

    createMutation.mutate({
      title: formData.title.trim(),
      language: formData.language,
      reason: formData.reason.trim(),
      codeSnippet: formData.codeSnippet.trim(),
      courseId: formData.courseId ? parseInt(formData.courseId, 10) : null,
      instructorId: formData.instructorId ? parseInt(formData.instructorId, 10) : null,
    });
  };

  if (!isOpen) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/60 backdrop-blur-sm animate-in fade-in duration-200">
      <div
        className="bg-white rounded-2xl shadow-2xl border border-slate-200 w-full max-w-3xl max-h-[90vh] flex flex-col overflow-hidden animate-in zoom-in-95 duration-200"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="flex items-center justify-between px-6 py-4 border-b border-slate-100 bg-gradient-to-r from-indigo-50/70 via-slate-50 to-white">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-indigo-600 text-white flex items-center justify-center shadow-md shadow-indigo-200">
              <Code2 className="w-5 h-5" />
            </div>
            <div>
              <h2 className="text-lg font-bold text-slate-900 flex items-center gap-2">
                Ask for Code Review
                <span className="inline-flex items-center gap-1 text-[11px] font-semibold text-indigo-600 bg-indigo-100 px-2 py-0.5 rounded-full">
                  <Sparkles className="w-3 h-3" /> Instructor Guidance
                </span>
              </h2>
              <p className="text-xs text-slate-500">
                Submit your code snippet with a specific question to receive feedback from your instructor.
              </p>
            </div>
          </div>
          <button
            onClick={onClose}
            className="text-slate-400 hover:text-slate-600 p-1.5 rounded-lg hover:bg-slate-100 transition-colors"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Scrollable Form Body */}
        <form onSubmit={handleSubmit} className="flex-1 overflow-y-auto p-6 space-y-5">
          {/* Query Title */}
          <div>
            <label className="block text-xs font-semibold uppercase tracking-wider text-slate-700 mb-1.5">
              Query Title / Problem Summary <span className="text-rose-500">*</span>
            </label>
            <input
              type="text"
              placeholder="e.g., Recursion depth issue in binary tree traversal or IndexOutOfBoundsException in merge sort"
              value={formData.title}
              onChange={(e) => setFormData({ ...formData, title: e.target.value })}
              className={`w-full px-3.5 py-2.5 rounded-xl border text-sm text-slate-800 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-indigo-500 transition-all ${
                errors.title ? 'border-rose-400 bg-rose-50/20' : 'border-slate-300 bg-white'
              }`}
            />
            {errors.title && (
              <p className="text-xs text-rose-600 mt-1 flex items-center gap-1">
                <AlertCircle className="w-3.5 h-3.5" /> {errors.title}
              </p>
            )}
          </div>

          {/* Grid: Language, Course, Instructor */}
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            {/* Language */}
            <div>
              <label className="block text-xs font-semibold uppercase tracking-wider text-slate-700 mb-1.5">
                Language <span className="text-rose-500">*</span>
              </label>
              <select
                value={formData.language}
                onChange={(e) => setFormData({ ...formData, language: e.target.value })}
                className="w-full px-3 py-2.5 rounded-xl border border-slate-300 bg-white text-sm text-slate-800 focus:outline-none focus:ring-2 focus:ring-indigo-500"
              >
                {LANGUAGES.map((lang) => (
                  <option key={lang.value} value={lang.value}>
                    {lang.label}
                  </option>
                ))}
              </select>
            </div>

            {/* Course */}
            <div>
              <label className="block text-xs font-semibold uppercase tracking-wider text-slate-700 mb-1.5">
                Course (Optional)
              </label>
              <div className="relative">
                <select
                  value={formData.courseId}
                  onChange={(e) => handleCourseChange(e.target.value)}
                  className="w-full px-3 py-2.5 rounded-xl border border-slate-300 bg-white text-sm text-slate-800 focus:outline-none focus:ring-2 focus:ring-indigo-500"
                >
                  <option value="">General (No specific course)</option>
                  {options?.courses?.map((c) => (
                    <option key={c.courseId} value={c.courseId}>
                      {c.title}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            {/* Instructor */}
            <div>
              <label className="block text-xs font-semibold uppercase tracking-wider text-slate-700 mb-1.5">
                Instructor (Optional)
              </label>
              <select
                value={formData.instructorId}
                onChange={(e) => setFormData({ ...formData, instructorId: e.target.value })}
                className="w-full px-3 py-2.5 rounded-xl border border-slate-300 bg-white text-sm text-slate-800 focus:outline-none focus:ring-2 focus:ring-indigo-500"
              >
                <option value="">Any Available Instructor</option>
                {options?.instructors?.map((inst) => (
                  <option key={inst.instructorId} value={inst.instructorId}>
                    {inst.name} {inst.department ? `(${inst.department})` : ''}
                  </option>
                ))}
              </select>
            </div>
          </div>

          {/* Reason / Specific Question */}
          <div>
            <label className="block text-xs font-semibold uppercase tracking-wider text-slate-700 mb-1.5">
              Specific Reason / What Help Do You Need? <span className="text-rose-500">*</span>
            </label>
            <textarea
              rows={3}
              placeholder="Describe what isn't working as expected, error messages you received, or specific areas of code optimization/logic you'd like feedback on..."
              value={formData.reason}
              onChange={(e) => setFormData({ ...formData, reason: e.target.value })}
              className={`w-full px-3.5 py-2.5 rounded-xl border text-sm text-slate-800 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-indigo-500 transition-all ${
                errors.reason ? 'border-rose-400 bg-rose-50/20' : 'border-slate-300 bg-white'
              }`}
            />
            {errors.reason && (
              <p className="text-xs text-rose-600 mt-1 flex items-center gap-1">
                <AlertCircle className="w-3.5 h-3.5" /> {errors.reason}
              </p>
            )}
          </div>

          {/* Code Snippet Area */}
          <div>
            <div className="flex items-center justify-between mb-1.5">
              <label className="block text-xs font-semibold uppercase tracking-wider text-slate-700">
                Code Snippet <span className="text-rose-500">*</span>
              </label>
              <span className="text-[11px] text-slate-400">
                Paste the relevant lines of code
              </span>
            </div>

            <div className="rounded-xl border border-slate-800 bg-[#0f172a] overflow-hidden focus-within:ring-2 focus-within:ring-indigo-500 transition-all">
              <div className="flex items-center justify-between px-3 py-1.5 bg-[#1e293b] border-b border-slate-800 text-xs text-slate-400 font-mono">
                <span>{formData.language.toUpperCase()}</span>
                <span>{(formData.codeSnippet || '').split('\n').length} lines</span>
              </div>
              <textarea
                rows={10}
                placeholder={`// Paste your ${formData.language} code here...\n\npublic class Solution {\n    public static void main(String[] args) {\n        // Your code here\n    }\n}`}
                value={formData.codeSnippet}
                onChange={(e) => setFormData({ ...formData, codeSnippet: e.target.value })}
                className="w-full p-3.5 font-mono text-xs text-slate-100 bg-transparent placeholder:text-slate-600 focus:outline-none resize-y leading-relaxed"
                spellCheck={false}
              />
            </div>
            {errors.codeSnippet && (
              <p className="text-xs text-rose-600 mt-1 flex items-center gap-1">
                <AlertCircle className="w-3.5 h-3.5" /> {errors.codeSnippet}
              </p>
            )}
          </div>
        </form>

        {/* Footer actions */}
        <div className="flex items-center justify-end gap-3 px-6 py-4 border-t border-slate-100 bg-slate-50">
          <button
            type="button"
            onClick={onClose}
            disabled={createMutation.isPending}
            className="px-4 py-2 rounded-xl text-sm font-semibold text-slate-600 hover:text-slate-800 hover:bg-slate-200/60 transition-colors"
          >
            Cancel
          </button>
          <button
            type="button"
            onClick={handleSubmit}
            disabled={createMutation.isPending}
            className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl text-sm font-semibold text-white bg-indigo-600 hover:bg-indigo-700 shadow-md shadow-indigo-200 transition-all disabled:opacity-50 active:scale-95 cursor-pointer"
          >
            {createMutation.isPending ? (
              <>
                <div className="w-4 h-4 border-2 border-white/30 border-t-white rounded-full animate-spin" />
                Submitting Query...
              </>
            ) : (
              <>
                <Send className="w-4 h-4" />
                Submit Code Query
              </>
            )}
          </button>
        </div>
      </div>
    </div>
  );
}
