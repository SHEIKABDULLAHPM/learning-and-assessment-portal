import { Fragment } from 'react';
import {
  Grid3x3,
  X,
  CheckCircle2,
  Circle,
  Star,
  Eye,
  ChevronRight,
  ChevronLeft,
} from 'lucide-react';
import { cn } from '../../lib/utils';

/**
 * QuestionNavigator – slide-in palette showing per-question status:
 * current / answered / bookmarked / reviewed / not-answered, with a legend
 * and overall progress.
 *
 * `statusByQuestion` (optional) is a Map<questionId, {status}> used to paint a
 * small auto-graded task-status dot on Linux assessment questions — Passed /
 * Failed / Partial / In Progress / Not Started — without changing any other
 * behavior.
 */
const EVAL_DOT_COLOR = {
  PASSED: "#10b981",
  PARTIAL: "#f59e0b",
  FAILED: "#ef4444",
  PENDING: "#818cf8",
  RUNNING: "#818cf8",
  ERROR: "#818cf8",
  NOT_STARTED: "#cbd5e1",
};

export default function QuestionNavigator({
  open,
  onClose,
  questions = [],
  activeQuestionIdx,
  onSelect,
  answeredSet,
  bookmarkSet,
  reviewSet,
  assessmentTypeName,
  statusByQuestion = null,
}) {
  const evalStatusOf = (qid) => {
    if (!statusByQuestion) return null;
    const entry = statusByQuestion.get(qid);
    return entry?.status ? String(entry.status).toUpperCase() : "NOT_STARTED";
  };

  const answeredCount = questions.filter((q) =>
    answeredSet.has(String(q.questionId)),
  ).length;
  const bookmarkCount = questions.filter((q) =>
    bookmarkSet.has(String(q.questionId)),
  ).length;
  const reviewCount = questions.filter((q) => reviewSet.has(String(q.questionId))).length;
  const pct =
    questions.length > 0 ? Math.round((answeredCount / questions.length) * 100) : 0;

  const statusFor = (idx) => {
    if (idx === activeQuestionIdx) return 'current';
    const q = questions[idx];
    const answered = answeredSet.has(String(q?.questionId));
    const bookmarked = bookmarkSet.has(String(q?.questionId));
    const reviewed = reviewSet.has(String(q?.questionId));
    if (answered && (bookmarked || reviewed)) return 'answered-bookmarked';
    if (bookmarked) return 'bookmarked';
    if (reviewed) return 'reviewed';
    if (answered) return 'answered';
    return 'not-answered';
  };

  return (
    <>
      {/* Overlay */}
      {open && (
        <div
          className="fixed inset-0 bg-slate-900/40 backdrop-blur-[2px] z-40 animate-fadeIn"
          onClick={onClose}
        />
      )}

      {/* Panel */}
      <aside
        className={cn(
          'fixed right-0 top-0 h-full w-80 max-w-[85vw] bg-white shadow-2xl border-l border-gray-200 z-50 transition-transform duration-300 ease-in-out flex flex-col',
          open ? 'translate-x-0' : 'translate-x-full',
        )}
      >
        {/* Header */}
        <div className="flex items-center justify-between px-4 py-3 border-b border-gray-200 bg-slate-50">
          <div className="flex items-center gap-2">
            <Grid3x3 className="h-4 w-4 text-indigo-600" />
            <h3 className="text-sm font-semibold text-gray-900">
              Question Navigator
            </h3>
          </div>
          <button
            onClick={onClose}
            className="p-1.5 rounded-lg hover:bg-gray-200 text-gray-500 transition-colors"
            aria-label="Close navigator"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        {/* Progress */}
        <div className="px-4 py-3 border-b border-gray-100">
          <div className="flex items-center justify-between text-xs mb-2">
            <span className="font-medium text-gray-500">
              Progress: {answeredCount}/{questions.length} answered
            </span>
            <span className="font-bold text-indigo-600">{pct}%</span>
          </div>
          <div className="h-2 bg-gray-100 rounded-full overflow-hidden">
            <div
              className="h-full bg-gradient-to-r from-indigo-500 to-violet-500 rounded-full transition-all duration-500"
              style={{ width: `${pct}%` }}
            />
          </div>
          {(bookmarkCount > 0 || reviewCount > 0) && (
            <div className="flex items-center gap-3 mt-2 text-[11px] text-gray-500">
              <span className="inline-flex items-center gap-1">
                <Star className="h-3 w-3 text-amber-500" />
                {bookmarkCount} bookmarked
              </span>
              <span className="inline-flex items-center gap-1">
                <Eye className="h-3 w-3 text-violet-500" />
                {reviewCount} for review
              </span>
            </div>
          )}
        </div>

        {/* Grid */}
        <div className="flex-1 overflow-y-auto px-4 py-4">
          <div className="grid grid-cols-3 sm:grid-cols-5 gap-2">
            {questions.map((q, idx) => {
              const status = statusFor(idx);
              const number = idx + 1;
              const sectionNameFor = (qq) =>
                qq?.sectionName || assessmentTypeName || 'Section 1';
              const name = sectionNameFor(q);
              const prev = questions[idx - 1];
              const isSectionStart = idx === 0 || name !== sectionNameFor(prev);
              return (
                <Fragment key={q.questionId}>
                  {isSectionStart && (
                    <div className="col-span-4 flex items-center gap-2 mt-2 mb-0.5">
                      <span className="text-[10px] font-bold text-gray-500 uppercase tracking-wide">
                        {name}
                      </span>
                      <span className="text-[10px] text-gray-400 font-medium">
                        {questions.filter((qq) => sectionNameFor(qq) === name).length} Q
                      </span>
                      <div className="flex-1 h-px bg-gray-200" />
                    </div>
                  )}
                <button
                  onClick={() => onSelect(idx)}
                  className={cn(
                    'relative h-10 rounded-xl text-xs font-bold transition-all flex items-center justify-center',
                    status === 'current' &&
                      'bg-indigo-600 text-white shadow-md shadow-indigo-600/30 ring-2 ring-indigo-600 ring-offset-1',
                    status === 'answered' &&
                      'bg-emerald-50 text-emerald-700 border border-emerald-300 hover:bg-emerald-100',
                    status === 'bookmarked' &&
                      'bg-amber-50 text-amber-700 border border-amber-300 hover:bg-amber-100',
                    status === 'reviewed' &&
                      'bg-violet-50 text-violet-700 border border-violet-300 hover:bg-violet-100',
                    status === 'answered-bookmarked' &&
                      'bg-emerald-50 text-emerald-700 border border-emerald-300 hover:bg-emerald-100',
                    status === 'not-answered' &&
                      'bg-white text-gray-500 border border-gray-200 hover:border-gray-300 hover:bg-gray-50',
                  )}
                >
                  {number}
                  {status === 'bookmarked' && (
                    <Star className="absolute -top-1 -right-1 h-3.5 w-3.5 text-amber-500 fill-amber-500" />
                  )}
                  {status === 'reviewed' && (
                    <Eye className="absolute -top-1 -right-1 h-3.5 w-3.5 text-violet-500 fill-violet-500" />
                  )}
                  {status === 'answered-bookmarked' && (
                    <Star className="absolute -top-1 -right-1 h-3.5 w-3.5 text-amber-500 fill-amber-500" />
                  )}
                  {statusByQuestion && (
                    <span
                      className="absolute -top-1 -left-1 h-2.5 w-2.5 rounded-full border-2 border-white shadow-sm"
                      style={{ background: EVAL_DOT_COLOR[evalStatusOf(q.questionId)] || EVAL_DOT_COLOR.NOT_STARTED }}
                    />                    )}
                </button>
                </Fragment>
              );
            })}
          </div>

          {/* Legend */}
          <div className="mt-6 space-y-2.5">
            <p className="text-[11px] font-semibold text-gray-400 uppercase tracking-wide mb-3">
              Legend
            </p>
            {[
              { key: 'current', icon: <span className="h-3.5 w-3.5 rounded-md bg-indigo-600" />, label: 'Current question' },
              { key: 'answered', icon: <CheckCircle2 className="h-4 w-4 text-emerald-500" />, label: 'Answered' },
              { key: 'bookmarked', icon: <Star className="h-4 w-4 text-amber-500 fill-amber-500" />, label: 'Bookmarked' },
              { key: 'reviewed', icon: <Eye className="h-4 w-4 text-violet-500 fill-violet-500" />, label: 'Marked for review' },
              { key: 'not-answered', icon: <Circle className="h-4 w-4 text-gray-300" />, label: 'Not answered' },
            ].map(({ key, icon, label }) => (
              <div key={key} className="flex items-center gap-2.5 text-xs text-gray-600">
                {icon}
                {label}
              </div>
            ))}
            {statusByQuestion && (
              <div className="mt-3 pt-3 border-t border-gray-100 space-y-2">
                <p className="text-[11px] font-semibold text-gray-400 uppercase tracking-wide mb-2">
                  Auto-graded task status
                </p>
                {[
                  { color: EVAL_DOT_COLOR.PASSED, label: 'Passed' },
                  { color: EVAL_DOT_COLOR.PARTIAL, label: 'Partial' },
                  { color: EVAL_DOT_COLOR.FAILED, label: 'Failed' },
                  { color: EVAL_DOT_COLOR.PENDING, label: 'In Progress' },
                  { color: EVAL_DOT_COLOR.NOT_STARTED, label: 'Not Started' },
                ].map(({ color, label }) => (
                  <div key={label} className="flex items-center gap-2.5 text-xs text-gray-600">
                    <span
                      className="h-2.5 w-2.5 rounded-full border-2 border-white shadow-sm"
                      style={{ background: color }}
                    />
                    {label}
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>

        {/* Footer nav */}
        <div className="px-4 py-3 border-t border-gray-200 bg-slate-50">
          <div className="flex items-center justify-between">
            <button
              onClick={() => onSelect(Math.max(0, activeQuestionIdx - 1))}
              disabled={activeQuestionIdx === 0}
              className="inline-flex items-center gap-1 text-xs font-medium text-gray-500 hover:text-indigo-600 disabled:opacity-40 transition-colors"
            >
              <ChevronLeft className="h-3.5 w-3.5" /> Prev
            </button>
            <span className="text-xs text-gray-400">
              {activeQuestionIdx + 1} / {questions.length}
            </span>
            <button
              onClick={() =>
                onSelect(Math.min(questions.length - 1, activeQuestionIdx + 1))
              }
              disabled={activeQuestionIdx >= questions.length - 1}
              className="inline-flex items-center gap-1 text-xs font-medium text-gray-500 hover:text-indigo-600 disabled:opacity-40 transition-colors"
            >
              Next <ChevronRight className="h-3.5 w-3.5" />
            </button>
          </div>
        </div>
      </aside>
    </>
  );
}
