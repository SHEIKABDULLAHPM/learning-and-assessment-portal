import { useState } from "react";
import {
  ChevronDown,
  FileText,
  ArrowDownToLine,
  ArrowUpFromLine,
  Gauge,
  Braces,
  FlaskConical,
  Hash,
} from "lucide-react";
import { cn } from "../../lib/utils";
import { DIFFICULTY_BADGE } from "../../features/assessment/assessmentService";

/**
 * AssessmentQuestionPanel – clean, professional question view for coding (and any
 * typed) assessments. The statement is the primary content; the structured spec
 * blocks (input/output format, constraints, examples, test cases) are collapsible
 * so the student can focus on the problem without a wall of boxes.
 */
function SpecSection({ icon, title, defaultOpen = true, children }) {
  const Icon = icon;
  const [open, setOpen] = useState(defaultOpen);
  return (
    <div className="border border-gray-200 bg-white rounded-xl overflow-hidden">
      <button
        type="button"
        onClick={() => setOpen((o) => !o)}
        aria-expanded={open}
        className="w-full flex items-center justify-between gap-2 px-3.5 py-2.5 hover:bg-gray-50 transition-colors"
      >
        <span className="inline-flex items-center gap-2 text-[11px] font-semibold uppercase tracking-wide text-gray-500">
          <Icon className="h-3.5 w-3.5 text-indigo-500" />
          {title}
        </span>
        <ChevronDown
          className={cn(
            "h-3.5 w-3.5 text-gray-400 transition-transform duration-200",
            open && "rotate-180",
          )}
        />
      </button>
      {open && <div className="border-t border-gray-100 p-3.5">{children}</div>}
    </div>
  );
}

function MonoBlock({ children, className }) {
  return (
    <pre
      className={cn(
        "bg-slate-50 border border-gray-100 rounded-lg p-3 text-sm text-gray-700 font-mono whitespace-pre-wrap overflow-x-auto",
        className,
      )}
    >
      {children}
    </pre>
  );
}

export default function AssessmentQuestionPanel({ question, index }) {
  if (!question) {
    return (
      <div className="h-full flex items-center justify-center text-gray-400 text-sm">
        Select a question to begin
      </div>
    );
  }

  const diff = DIFFICULTY_BADGE[question.difficulty] || DIFFICULTY_BADGE.EASY;
  const visibleTestCases = (question.testCases || []).filter((tc) => !tc.isHidden);
  // MCQ-like questions (options, or an explicit single/multiple/fill-blank type)
  // carry an optional code snippet shown to students. Coding questions show their
  // starter code in the editor instead, so this block stays MCQ-only.
  const isMcqLike =
    (!!question.optionsJson && question.optionsJson !== '[]') ||
    question.questionType === 'FILL_BLANK' ||
    (Boolean(question.multipleAnswer) && !!question.optionsJson);

  return (
    <div
      data-question-content
      className="h-full overflow-y-auto bg-slate-50 text-gray-800 select-none"
    >
      <div className="p-5">
        {/* Title row: number + title + difficulty + marks */}
        <div className="flex items-start gap-3 mb-4">
          <div className="flex items-center gap-2.5 flex-wrap min-w-0">
            {index != null && (
              <span className="inline-flex items-center justify-center h-8 w-8 shrink-0 rounded-lg bg-indigo-600 text-white text-sm font-bold shadow-sm shadow-indigo-600/25">
                {index}
              </span>
            )}
            <h2 className="text-lg font-bold text-gray-900 tracking-tight leading-snug min-w-0">
              {question.title}
            </h2>
            <span
              className={cn(
                "px-2.5 py-1 text-[11px] font-semibold rounded-full border",
                diff.bg,
                diff.color,
                diff.border,
              )}
            >
              {diff.label}
            </span>
          </div>
          {question.marks != null && (
            <span className="ml-auto shrink-0 inline-flex items-center gap-1 rounded-lg bg-white border border-gray-200 px-2.5 py-1 text-[11px] font-semibold text-gray-600">
              <Hash className="h-3 w-3 text-indigo-500" />
              {question.marks} mark{question.marks === 1 ? "" : "s"}
            </span>
          )}
        </div>

        {/* Statement — the primary content, no separate section chrome */}
        {question.description && (
          <div className="mb-5 text-sm leading-relaxed whitespace-pre-wrap text-gray-700">
            {question.description}
          </div>
        )}

        {/* Code snippet — MCQ questions carry an optional code snippet (the "Code"
            column of the bulk-upload format) across ALL three types, including
            fill-in-the-blank (which has no optionsJson); render it so students see it. */}
        {isMcqLike && question.starterCode && (
          <div className="mb-5">
            <span className="block text-[10px] text-gray-400 uppercase font-medium mb-1.5">
              Code
            </span>
            <MonoBlock>{question.starterCode}</MonoBlock>
          </div>
        )}

        {/* Structured spec blocks (collapsible) */}
        <div className="space-y-3">
          {question.inputFormat && (
            <SpecSection icon={ArrowDownToLine} title="Input Format">
              <MonoBlock>{question.inputFormat}</MonoBlock>
            </SpecSection>
          )}

          {question.outputFormat && (
            <SpecSection icon={ArrowUpFromLine} title="Output Format">
              <MonoBlock>{question.outputFormat}</MonoBlock>
            </SpecSection>
          )}

          {question.constraints && (
            <SpecSection icon={Gauge} title="Constraints">
              <MonoBlock>{question.constraints}</MonoBlock>
            </SpecSection>
          )}

          {(question.sampleInput || question.sampleOutput) && (
            <SpecSection icon={FileText} title="Examples">
              <div className="grid grid-cols-1 lg:grid-cols-2 gap-3">
                {question.sampleInput && (
                  <div>
                    <span className="block text-[10px] text-gray-400 uppercase font-medium mb-1.5">
                      Sample Input
                    </span>
                    <pre className="bg-gray-900 border border-gray-800 rounded-lg p-3 text-sm text-emerald-300 font-mono overflow-x-auto">
                      {question.sampleInput}
                    </pre>
                  </div>
                )}
                {question.sampleOutput && (
                  <div>
                    <span className="block text-[10px] text-gray-400 uppercase font-medium mb-1.5">
                      Sample Output
                    </span>
                    <pre className="bg-gray-900 border border-gray-800 rounded-lg p-3 text-sm text-emerald-300 font-mono overflow-x-auto">
                      {question.sampleOutput}
                    </pre>
                  </div>
                )}
              </div>
            </SpecSection>
          )}

          {visibleTestCases.length > 0 && (
            <SpecSection
              icon={FlaskConical}
              title={`Visible Test Cases (${visibleTestCases.length})`}
            >
              <div className="space-y-2.5">
                {visibleTestCases.map((tc, idx) => (
                  <div
                    key={tc.testCaseId || idx}
                    className="border border-gray-100 rounded-lg bg-slate-50/60 p-3"
                  >
                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                      <div>
                        <span className="text-[10px] text-gray-400 uppercase font-medium inline-flex items-center gap-1">
                          <Braces className="h-3 w-3" /> Input
                        </span>
                        <pre className="text-sm text-gray-700 font-mono mt-1 whitespace-pre-wrap">
                          {tc.input}
                        </pre>
                      </div>
                      <div>
                        <span className="text-[10px] text-gray-400 uppercase font-medium">
                          Expected Output
                        </span>
                        <pre className="text-sm text-emerald-700 font-mono mt-1 whitespace-pre-wrap">
                          {tc.expectedOutput}
                        </pre>
                      </div>
                    </div>
                  </div>
                ))}
              </div>
            </SpecSection>
          )}
        </div>
      </div>
    </div>
  );
}
