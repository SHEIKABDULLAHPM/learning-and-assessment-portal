import React, { useState } from 'react';
import {
  X, User, Mail, Phone, BookOpen, GraduationCap, Calendar,
  Clock, Trophy, CheckCircle2, XCircle, Code2, Copy, Check,
  Layers, AlertCircle, Sparkles, Building, Award, Terminal
} from 'lucide-react';
import CodeSnippetViewer from './CodeSnippetViewer';
import toast from 'react-hot-toast';

export default function StudentAssessmentDetailModal({
  isOpen,
  onClose,
  review,
}) {
  const [copiedIndex, setCopiedIndex] = useState(null);

  if (!isOpen || !review) return null;

  const handleCopyCode = (code, index) => {
    if (!code) return;
    navigator.clipboard.writeText(code);
    setCopiedIndex(index);
    toast.success('Code copied to clipboard!');
    setTimeout(() => setCopiedIndex(null), 2000);
  };

  const formatDate = (dateString) => {
    if (!dateString) return 'N/A';
    try {
      const d = new Date(dateString);
      return d.toLocaleDateString(undefined, {
        month: 'short',
        day: 'numeric',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
      });
    } catch {
      return dateString;
    }
  };

  const studentName = review.studentName || review.studentEmail || 'Student';
  const studentEmail = review.studentEmail || 'N/A';
  const studentRollNo = review.studentRollNumber || 'N/A';
  const studentDept = review.studentDepartment || 'Computer Science & Engineering';
  const studentProg = review.studentProgram || 'B.Tech';
  const studentYear = review.studentYear ? `Year ${review.studentYear}` : null;
  const studentSem = review.studentSemester ? `Semester ${review.studentSemester}` : null;
  const yearSem = [studentYear, studentSem].filter(Boolean).join(' • ') || 'N/A';
  const studentPhone = review.studentPhone || 'N/A';

  const testSubmissions = review.testSubmissions && review.testSubmissions.length > 0
    ? review.testSubmissions
    : [
        {
          submissionId: review.questionId || 1,
          questionNumber: review.questionNumber || 1,
          questionTitle: review.questionTitle || review.title || 'Coding Problem',
          language: review.language || 'java',
          sourceCode: review.codeSnippet || '// No code recorded',
          totalPassed: review.testPassed ? 5 : 0,
          totalTestCases: 5,
          score: review.testScore || 0,
          status: review.testPassed ? 'PASSED' : 'PARTIAL',
          submittedAt: review.createdAt,
        },
      ];

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/60 backdrop-blur-xs animate-in fade-in duration-150"
      onClick={onClose}
    >
      <div
        className="bg-white rounded-3xl shadow-2xl border border-slate-200 w-full max-w-4xl max-h-[92vh] flex flex-col overflow-hidden animate-in zoom-in-95 duration-150"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Modal Header */}
        <div className="p-6 border-b border-slate-100 bg-gradient-to-r from-indigo-50/60 via-slate-50 to-purple-50/40 flex items-start justify-between gap-4">
          <div className="flex items-center gap-4">
            <div className="w-14 h-14 rounded-2xl bg-indigo-600 text-white font-extrabold text-xl flex items-center justify-center shadow-lg shadow-indigo-200">
              {studentName.charAt(0).toUpperCase()}
            </div>
            <div>
              <div className="flex items-center gap-2">
                <h2 className="text-xl font-extrabold text-slate-900 tracking-tight">
                  {studentName}
                </h2>
                <span className="px-2.5 py-0.5 rounded-full text-xs font-bold bg-indigo-100 text-indigo-700 border border-indigo-200">
                  Student Details & Test Assessment
                </span>
              </div>
              <p className="text-xs text-slate-500 mt-0.5 flex items-center gap-2">
                <span className="flex items-center gap-1">
                  <Mail className="w-3.5 h-3.5 text-slate-400" />
                  {studentEmail}
                </span>
                <span>•</span>
                <span className="font-semibold text-slate-700">
                  Roll No: {studentRollNo}
                </span>
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={onClose}
            className="p-2 rounded-xl text-slate-400 hover:text-slate-700 hover:bg-slate-100 transition-colors cursor-pointer"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Modal Body */}
        <div className="p-6 overflow-y-auto space-y-6 flex-1 bg-slate-50/30">
          {/* Section 1: Complete Student Profile Details */}
          <div className="bg-white rounded-2xl border border-slate-200/90 p-5 shadow-2xs space-y-3">
            <div className="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-slate-800 border-b border-slate-100 pb-2.5">
              <User className="w-4 h-4 text-indigo-600" />
              <span>Complete Student Details</span>
            </div>

            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs">
              <div className="p-3 rounded-xl bg-slate-50/80 border border-slate-100">
                <span className="text-[10px] font-bold text-slate-400 uppercase tracking-wider block mb-0.5">
                  Roll / Reg Number
                </span>
                <span className="font-bold text-slate-800">{studentRollNo}</span>
              </div>

              <div className="p-3 rounded-xl bg-slate-50/80 border border-slate-100">
                <span className="text-[10px] font-bold text-slate-400 uppercase tracking-wider block mb-0.5">
                  Department
                </span>
                <span className="font-bold text-slate-800 truncate block" title={studentDept}>
                  {studentDept}
                </span>
              </div>

              <div className="p-3 rounded-xl bg-slate-50/80 border border-slate-100">
                <span className="text-[10px] font-bold text-slate-400 uppercase tracking-wider block mb-0.5">
                  Program & Year
                </span>
                <span className="font-bold text-slate-800 truncate block">
                  {studentProg} • {yearSem}
                </span>
              </div>

              <div className="p-3 rounded-xl bg-slate-50/80 border border-slate-100">
                <span className="text-[10px] font-bold text-slate-400 uppercase tracking-wider block mb-0.5">
                  Phone Number
                </span>
                <span className="font-bold text-slate-800">{studentPhone}</span>
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 pt-1 text-xs">
              <div className="p-3 rounded-xl bg-indigo-50/50 border border-indigo-100/70">
                <span className="text-[10px] font-bold text-indigo-500 uppercase tracking-wider block mb-0.5">
                  Course
                </span>
                <span className="font-bold text-indigo-950">
                  {review.courseName || review.courseTitle || 'N/A'}
                </span>
              </div>

              <div className="p-3 rounded-xl bg-purple-50/50 border border-purple-100/70">
                <span className="text-[10px] font-bold text-purple-500 uppercase tracking-wider block mb-0.5">
                  Assessment Slot Timing
                </span>
                <span className="font-bold text-purple-950">
                  {review.slot || 'N/A'}
                </span>
              </div>
            </div>
          </div>

          {/* Section 2: Test Assessment Performance Summary */}
          <div className="bg-white rounded-2xl border border-slate-200/90 p-5 shadow-2xs space-y-4">
            <div className="flex items-center justify-between border-b border-slate-100 pb-2.5">
              <div className="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-slate-800">
                <Trophy className="w-4 h-4 text-amber-500" />
                <span>Test Assessment Overall Result</span>
              </div>

              <div className="flex items-center gap-2">
                <span className="text-xs font-extrabold text-slate-900">
                  Score: {review.testScore != null ? review.testScore : '0'} / {review.testMaxScore != null ? review.testMaxScore : 100}
                </span>
                <span className="px-2 py-0.5 rounded text-xs font-bold bg-indigo-100 text-indigo-800">
                  {review.testPercentage != null ? `${Math.round(review.testPercentage)}%` : 'Completed'}
                </span>
                <span
                  className={`px-2.5 py-0.5 rounded-full text-xs font-bold border ${
                    review.testPassed
                      ? 'bg-emerald-50 text-emerald-800 border-emerald-200'
                      : 'bg-rose-50 text-rose-800 border-rose-200'
                  }`}
                >
                  {review.testPassed ? 'CLEARED' : 'NOT CLEARED'}
                </span>
              </div>
            </div>

            {/* Section 3: Actual Answers Submitted During Test Assessment */}
            <div className="space-y-4 pt-1">
              <div className="flex items-center justify-between">
                <span className="text-xs font-bold uppercase tracking-wider text-slate-700 flex items-center gap-1.5">
                  <Terminal className="w-4 h-4 text-indigo-600" />
                  Actual Answers Submitted During Test Assessment ({testSubmissions.length})
                </span>
                <span className="text-[11px] text-slate-400">
                  Inspect code, test case results, and logic submitted in the test
                </span>
              </div>

              <div className="space-y-4">
                {testSubmissions.map((sub, index) => {
                  const isQueryQuestion =
                    review.questionId &&
                    (sub.questionId === review.questionId || sub.submissionId === review.questionId);

                  return (
                    <div
                      key={sub.submissionId || index}
                      className={`rounded-2xl border p-4 transition-all ${
                        isQueryQuestion
                          ? 'bg-indigo-50/40 border-indigo-300 ring-2 ring-indigo-500/10'
                          : 'bg-white border-slate-200'
                      }`}
                    >
                      {/* Question Header */}
                      <div className="flex flex-wrap items-center justify-between gap-2 mb-3 pb-2 border-b border-slate-100">
                        <div className="flex items-center gap-2">
                          <span className="px-2.5 py-0.5 rounded-lg bg-indigo-600 text-white font-bold text-xs">
                            Question {sub.questionNumber || index + 1}
                          </span>
                          <span className="font-bold text-sm text-slate-900">
                            {sub.questionTitle || `Coding Problem #${sub.questionNumber || index + 1}`}
                          </span>
                          {isQueryQuestion && (
                            <span className="px-2 py-0.5 rounded-full text-[10px] font-bold bg-amber-100 text-amber-800 border border-amber-200">
                              Queried by Student
                            </span>
                          )}
                        </div>

                        <div className="flex items-center gap-3 text-xs">
                          <span className="font-mono text-slate-600 font-bold bg-slate-100 px-2 py-0.5 rounded">
                            {sub.language || 'java'}
                          </span>
                          <span className="font-semibold text-emerald-700 bg-emerald-50 px-2 py-0.5 rounded border border-emerald-100">
                            Tests Passed: {sub.totalPassed != null ? sub.totalPassed : 0}/{sub.totalTestCases != null ? sub.totalTestCases : 0}
                          </span>
                          {sub.score != null && (
                            <span className="font-bold text-slate-700">
                              Score: {sub.score}
                            </span>
                          )}
                        </div>
                      </div>

                      {/* Actual Code Submitted */}
                      <div className="space-y-1.5">
                        <div className="flex items-center justify-between">
                          <span className="text-[11px] font-bold text-slate-500 uppercase tracking-wider flex items-center gap-1">
                            <Code2 className="w-3.5 h-3.5 text-indigo-500" />
                            Submitted Source Code
                          </span>
                          <button
                            type="button"
                            onClick={() => handleCopyCode(sub.sourceCode, index)}
                            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg text-xs font-semibold text-slate-600 hover:text-indigo-600 hover:bg-slate-100 transition-colors cursor-pointer"
                          >
                            {copiedIndex === index ? (
                              <>
                                <Check className="w-3 h-3 text-emerald-600" />
                                <span className="text-emerald-600">Copied!</span>
                              </>
                            ) : (
                              <>
                                <Copy className="w-3 h-3" />
                                <span>Copy Code</span>
                              </>
                            )}
                          </button>
                        </div>

                        <CodeSnippetViewer
                          code={sub.sourceCode}
                          language={sub.language || 'java'}
                          title={`Submitted Code for Question ${sub.questionNumber || index + 1}`}
                          maxHeight="max-h-72"
                          collapsible={true}
                          defaultExpanded={true}
                        />

                        {/* Output / Errors if any */}
                        {sub.error && (
                          <div className="p-3 bg-rose-50 border border-rose-200 rounded-xl text-xs text-rose-800 font-mono">
                            <span className="font-bold block mb-0.5">Execution Error:</span>
                            <pre className="whitespace-pre-wrap">{sub.error}</pre>
                          </div>
                        )}
                        {sub.output && !sub.error && (
                          <div className="p-2.5 bg-slate-50 border border-slate-200 rounded-xl text-xs text-slate-700 font-mono">
                            <span className="font-bold text-[10px] text-slate-400 uppercase block mb-0.5">Output:</span>
                            <pre className="whitespace-pre-wrap">{sub.output}</pre>
                          </div>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          </div>
        </div>

        {/* Modal Footer */}
        <div className="p-4 border-t border-slate-100 bg-slate-50 flex items-center justify-end">
          <button
            type="button"
            onClick={onClose}
            className="px-5 py-2.5 rounded-xl text-xs font-bold text-slate-700 bg-white border border-slate-200 hover:bg-slate-100 transition-colors cursor-pointer shadow-2xs"
          >
            Close Details
          </button>
        </div>
      </div>
    </div>
  );
}
