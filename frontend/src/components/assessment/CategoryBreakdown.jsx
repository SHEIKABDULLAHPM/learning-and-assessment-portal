/**
 * Category-wise result breakdown.
 *
 * A category (Coding / MCQ / Linux) is the unit an instructor sets a passing criterion on,
 * so it is also the unit a result has to report: the aggregate score against the category's
 * own maximum, the percentage that was required, and whether the category was satisfied.
 *
 * Every number here comes from the server. The component only formats it — it never derives
 * an authoritative percentage, and it never turns a missing criterion into a verdict.
 * Shared by the student's result page and the instructor's per-student report.
 */

// Display-only rounding. The backend keeps full precision; nothing here is fed back into a
// calculation.
const round = (value, digits = 2) => {
  const n = Number(value);
  if (value == null || !Number.isFinite(n)) return null;
  const factor = 10 ** digits;
  return Math.round(n * factor) / factor;
};

const fmtMarks = (value) => {
  const rounded = round(value);
  if (rounded == null) return '0';
  return Number.isInteger(rounded) ? String(rounded) : rounded.toFixed(2);
};

const fmtPercent = (value) => {
  const rounded = round(value, 1);
  return rounded == null ? '—' : `${rounded}%`;
};

// A status is a badge, not a sentence: keep the colour semantic and neutral when the
// backend has not decided anything.
const STATUS_META = {
  PASSED: { label: 'Passed', tone: 'bg-emerald-50 border-emerald-200 text-emerald-700' },
  FAILED: { label: 'Failed', tone: 'bg-rose-50 border-rose-200 text-rose-700' },
  PENDING: { label: 'Pending', tone: 'bg-amber-50 border-amber-200 text-amber-700' },
  NOT_ATTEMPTED: { label: 'Not attempted', tone: 'bg-slate-50 border-slate-200 text-slate-600' },
  NOT_APPLICABLE: { label: 'Not applicable', tone: 'bg-slate-50 border-slate-200 text-slate-500' },
  NOT_REQUIRED: { label: 'Not required', tone: 'bg-slate-50 border-slate-200 text-slate-500' },
};

function StatusBadge({ status }) {
  if (!status) return <span className="text-xs text-gray-400">—</span>;
  const meta = STATUS_META[status] || {
    label: status.replace(/_/g, ' ').toLowerCase(),
    tone: 'bg-slate-50 border-slate-200 text-slate-600',
  };
  return (
    <span className={`inline-block rounded border px-1.5 py-0.5 text-[10px] font-semibold ${meta.tone}`}>
      {meta.label}
    </span>
  );
}

function CategoryBreakdown({
  categories,
  derivedStatus,
  categoryGatingEnabled,
  totalObtained,
  totalMax,
  overallPercentage,
}) {
  if (!Array.isArray(categories) || categories.length === 0) return null;

  // Fall back to summing the published rows purely for display. The server's own totals are
  // always preferred when provided, so a round-trip can never disagree with itself.
  const sumObtained = categories.reduce((sum, c) => sum + (Number(c?.obtainedMarks) || 0), 0);
  const sumMax = categories.reduce((sum, c) => sum + (Number(c?.maxMarks) || 0), 0);
  const obtained = totalObtained != null ? totalObtained : sumObtained;
  const max = totalMax != null ? totalMax : sumMax;
  const pct = overallPercentage != null
    ? overallPercentage
    : (max > 0 ? (obtained / max) * 100 : null);

  return (
    <div className="overflow-hidden rounded-2xl border bg-white shadow-sm">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-gray-100 px-6 py-4">
        <div className="min-w-0">
          <h3 className="text-base font-semibold text-gray-900">Category-wise result</h3>
          <p className="mt-0.5 text-xs text-gray-400">
            {categoryGatingEnabled
              ? 'Every required category must be passed on its own — a strong category cannot compensate for a weak one.'
              : 'Categories are reported for reference; the overall pass percentage decides this result.'}
          </p>
        </div>
        {derivedStatus && (
          <div className="flex shrink-0 items-center gap-2">
            <span className="text-xs font-medium text-gray-500">Final status</span>
            <span
              className={`inline-block rounded-full border px-2.5 py-0.5 text-[11px] font-semibold ${
                (STATUS_META[derivedStatus] || {}).tone || 'bg-slate-50 border-slate-200 text-slate-600'
              }`}
            >
              {(STATUS_META[derivedStatus] || {}).label
                || derivedStatus.replace(/_/g, ' ').toLowerCase()}
            </span>
          </div>
        )}
      </div>

      <div className="overflow-x-auto">
        <table className="min-w-full text-sm">
          <thead>
            <tr className="text-left text-[11px] uppercase tracking-wide text-gray-500">
              <th className="px-6 py-2 font-medium">Category</th>
              <th className="px-3 py-2 font-medium">Questions</th>
              <th className="px-3 py-2 font-medium">Score</th>
              <th className="px-3 py-2 font-medium">Required</th>
              <th className="px-3 py-2 font-medium">Status</th>
              <th className="px-6 py-2 font-medium">Breakdown</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-gray-100">
            {categories.map((c) => {
              const categoryPct = c?.percentage != null
                ? c.percentage
                : (Number(c?.maxMarks) > 0
                  ? ((Number(c?.obtainedMarks) || 0) / Number(c.maxMarks)) * 100
                  : null);
              return (
                <tr key={c?.categoryId ?? c?.categoryName}>
                  <td className="px-6 py-3 font-medium text-gray-900">
                    {c?.categoryName || `Category ${c?.categoryId ?? ''}`}
                  </td>
                  <td className="px-3 py-3 tabular-nums text-gray-600">{c?.questionCount ?? 0}</td>
                  <td className="px-3 py-3 tabular-nums text-gray-900">
                    <span className="font-semibold">
                      {fmtMarks(c?.obtainedMarks)} / {fmtMarks(c?.maxMarks)}
                    </span>
                    {categoryPct != null && (
                      <span className="ml-1.5 text-xs text-gray-500">({fmtPercent(categoryPct)})</span>
                    )}
                  </td>
                  <td className="px-3 py-3 tabular-nums text-gray-600">
                    {c?.configured && c?.passingPercentage != null
                      ? fmtPercent(c.passingPercentage)
                      : '—'}
                    {c?.configured && c?.required === false && (
                      <span className="ml-1 text-[10px] text-gray-400">advisory</span>
                    )}
                  </td>
                  <td className="px-3 py-3">
                    <StatusBadge status={c?.status} />
                  </td>
                  <td className="px-6 py-3 text-[11px] text-gray-500">
                    {[
                      c?.correct ? `${c.correct} correct` : null,
                      c?.wrong ? `${c.wrong} wrong` : null,
                      c?.unanswered ? `${c.unanswered} unanswered` : null,
                      c?.ungraded ? `${c.ungraded} awaiting review` : null,
                    ].filter(Boolean).join(' \u00b7 ') || '—'}
                  </td>
                </tr>
              );
            })}
          </tbody>
          <tfoot>
            <tr className="border-t border-gray-200 bg-gray-50/60 text-sm">
              <td className="px-6 py-3 font-semibold text-gray-900">Total</td>
              <td className="px-3 py-3 tabular-nums text-gray-600">
                {categories.reduce((sum, c) => sum + (Number(c?.questionCount) || 0), 0)}
              </td>
              <td className="px-3 py-3 tabular-nums text-gray-900">
                <span className="font-bold">{fmtMarks(obtained)} / {fmtMarks(max)}</span>
                {pct != null && <span className="ml-1.5 text-xs text-gray-500">({fmtPercent(pct)})</span>}
              </td>
              <td className="px-3 py-3" />
              <td className="px-3 py-3">
                <StatusBadge status={derivedStatus} />
              </td>
              <td className="px-6 py-3" />
            </tr>
          </tfoot>
        </table>
      </div>
    </div>
  );
}

export default CategoryBreakdown;
