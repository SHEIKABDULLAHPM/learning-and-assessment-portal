/**
 * Section-wise result breakdown.
 *
 * A multi-section assessment is graded per section, so the section is the unit a reader can
 * act on ("section 2 is where the marks went"), not the flattened question list. Shared by
 * the student's result page and the instructor's per-student report, which are graded from
 * the same `sectionResults` payload.
 */
// One row per question inside a section: title, earned/max marks, and outcome.
function QuestionResultRow({ q }) {
  const status = q.status || 'NOT_ANSWERED';
  const passed = status === 'PASSED' || status === 'PASSED_WITH_WARNINGS';
  const partial = status === 'PARTIAL';
  const notAnswered = status === 'NOT_ANSWERED' || status === 'PENDING';
  const tone = passed
    ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
    : partial
      ? 'bg-amber-50 border-amber-200 text-amber-800'
      : notAnswered
        ? 'bg-slate-50 border-slate-200 text-slate-600'
        : 'bg-rose-50 border-rose-200 text-rose-800';
  const label = passed
    ? 'Passed'
    : partial
      ? 'Partial'
      : notAnswered
        ? 'Not answered'
        : status.charAt(0) + status.slice(1).toLowerCase().replace(/_/g, ' ');

  return (
    <li className="flex items-start justify-between gap-3 py-2.5">
      <div className="min-w-0">
        <p className="text-sm font-medium text-gray-800 truncate">{q.questionTitle || 'Question'}</p>
        {q.marks != null && (
          <p className="text-xs text-gray-400 mt-0.5">
            Worth {q.marks} mark{q.marks === 1 ? '' : 's'}
            {q.totalTestCases ? ` \u00b7 ${q.totalPassed ?? 0}/${q.totalTestCases} test cases passed` : ''}
          </p>
        )}
      </div>
      <div className="shrink-0 text-right">
        <p className="text-sm font-bold tabular-nums text-gray-900">
          {q.score ?? 0}
          {q.marks != null ? ` / ${q.marks}` : ''}
        </p>
        <span className={`inline-block mt-0.5 px-1.5 py-0.5 text-[10px] font-semibold rounded border ${tone}`}>
          {label}
        </span>
      </div>
    </li>
  );
}

// Per-section marks breakdown. A multi-section assessment is graded per section, so the
// section is the unit the student can act on ("you lost it all in section 2"), not the
// flattened question list.
const round2 = (n) => Math.round((Number(n) || 0) * 100) / 100;
const FORMAT_LABEL = { coding: 'Coding', mcq: 'MCQ', linux: 'Linux' };

function CountPill({ value, label, tone }) {
  if (!value) return null;
  return (
    <span className={`inline-flex items-center gap-1 text-[11px] font-semibold px-1.5 py-0.5 rounded border ${tone}`}>
      {value} {label}
    </span>
  );
}

function SectionBreakdown({ sections }) {
  if (!Array.isArray(sections) || sections.length === 0) return null;
  // Totals are summed from the sections themselves, so the header can never disagree with
  // the cards beneath it (the backend derives its overall the same way).
  const totalMax = sections.reduce((sum, s) => sum + (s.maxMarks ?? 0), 0);
  const totalObtained = sections.reduce((sum, s) => sum + (s.obtainedMarks ?? 0), 0);

  return (
    <div className="bg-white rounded-2xl shadow-sm border overflow-hidden">
      <div className="px-6 py-4 border-b border-gray-100 flex items-center justify-between">
        <h3 className="text-base font-semibold text-gray-900">Section-wise result</h3>
        <span className="text-sm font-bold tabular-nums text-gray-700">
          {round2(totalObtained)} / {round2(totalMax)}
        </span>
      </div>

      <div className="divide-y divide-gray-100">
        {sections.map((sec) => {
          const pct = sec.percentage ?? (sec.maxMarks > 0 ? (sec.obtainedMarks / sec.maxMarks) * 100 : 0);
          // A live in-exam section has no verdict, so it must not be coloured like a failed
          // one: a student at 10% with time left would read red as "you have already failed".
          // Neutral until the result decides.
          const barTone = sec.passed == null
            ? 'bg-indigo-500'
            : sec.passed
              ? 'bg-emerald-500'
              : pct >= 50
                ? 'bg-amber-500'
                : 'bg-rose-500';
          // `passed` is null when neither the section nor the assessment declares a
          // criterion — say nothing rather than claiming a failure that was never decided.
          const verdict = sec.passed == null
            ? null
            : sec.passed
              ? { text: 'passed', tone: 'text-emerald-600' }
              : { text: 'not passed', tone: 'text-rose-600' };
          const rules = [
            sec.marksPerQuestion != null && sec.marksPerQuestion > 0
              ? `${round2(sec.marksPerQuestion)} mark${sec.marksPerQuestion === 1 ? '' : 's'} per question`
              : null,
            sec.negativeMarking != null && sec.negativeMarking > 0
              ? `${round2(sec.negativeMarking)}% negative marking`
              : null,
            sec.maxMarksSource === 'CONFIGURED' ? 'section maximum as configured' : 'maximum from drawn questions',
          ].filter(Boolean);

          return (
            <div key={sec.sectionId ?? 'unsectioned'} className="px-6 py-4">
              <div className="flex items-start justify-between gap-3 mb-2">
                <div className="min-w-0">
                  <p className="text-sm font-semibold text-gray-900">
                    {sec.sectionTitle || `Section ${sec.displayOrder ?? ''}`}
                  </p>
                  <p className="text-xs text-gray-400 mt-0.5">
                    {sec.answeredQuestions ?? 0} of {sec.totalQuestions ?? 0} attempted
                    {sec.passMarks != null ? ` \u00b7 pass at ${sec.passMarks}%` : ''}
                    {sec.status ? ` \u00b7 ${sec.status.replace(/_/g, ' ').toLowerCase()}` : ''}
                  </p>
                </div>
                <div className="shrink-0 text-right">
                  <p className="text-sm font-bold tabular-nums text-gray-900">
                    {round2(sec.obtainedMarks)} / {round2(sec.maxMarks)}
                  </p>
                  <p className="text-xs font-semibold text-gray-500">
                    {Math.round(pct)}%
                    {verdict ? <span className={verdict.tone}> \u00b7 {verdict.text}</span> : null}
                  </p>
                </div>
              </div>

              <div className="h-1.5 rounded-full bg-gray-100 overflow-hidden">
                <div className={`h-full rounded-full ${barTone}`} style={{ width: `${Math.min(100, Math.max(0, pct))}%` }} />
              </div>

              <div className="mt-2.5 flex flex-wrap items-center gap-1.5">
                {sec.questionFormat && (
                  <span className="inline-flex items-center text-[11px] font-semibold px-1.5 py-0.5 rounded border border-indigo-200 bg-indigo-50 text-indigo-700">
                    {FORMAT_LABEL[sec.questionFormat] || sec.questionFormat}
                  </span>
                )}
                <CountPill value={sec.correctQuestions} label="correct" tone="bg-emerald-50 border-emerald-200 text-emerald-700" />
                <CountPill value={sec.wrongQuestions} label="wrong" tone="bg-rose-50 border-rose-200 text-rose-700" />
                <CountPill value={sec.unansweredQuestions} label="unanswered" tone="bg-slate-50 border-slate-200 text-slate-600" />
                <CountPill value={sec.ungradedQuestions} label="awaiting review" tone="bg-amber-50 border-amber-200 text-amber-700" />
                <span className="text-[11px] text-gray-400">{rules.join(' \u00b7 ')}</span>
                {(sec.positiveMarks > 0 || sec.negativeMarks > 0) && (
                  <span className="text-[11px] tabular-nums text-gray-400">
                    {round2(sec.positiveMarks)} earned
                    {sec.negativeMarks > 0 ? ` \u2212 ${round2(sec.negativeMarks)} deducted` : ''}
                  </span>
                )}
              </div>

              {Array.isArray(sec.questions) && sec.questions.length > 0 && (
                <ul className="mt-3 divide-y divide-gray-50">
                  {sec.questions.map((q) => (
                    <QuestionResultRow key={q.questionId} q={q} />
                  ))}
                </ul>
              )}
            </div>
          );
        })}
      </div>
    </div>
  );
}

export default SectionBreakdown;
