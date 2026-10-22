import { useEffect, useEffectEvent, useRef, useState } from "react";
import { CheckCircle2, RotateCcw, Save } from "lucide-react";
import { cn } from "../../lib/utils";

/**
 * ScriptAnswerPanel — written-answer area for Linux/script assessment questions,
 * rendered inside the shared assessment shell. The student types a shell command /
 * script / written answer into a monospace textarea and saves it explicitly.
 *
 * Script answers are NOT auto-graded by test cases — they are recorded for manual
 * instructor review (the backend stores them as a "script" submission).
 *
 * Stateless with respect to persistence: the parent owns the save mutation and
 * passes `value` + `isSaving` back in.
 */
export default function ScriptAnswerPanel({
  question,
  value,
  isSaving,
  onSave,
  onClear,
}) {
  const [draft, setDraft] = useState(value || "");
  const dirtyRef = useRef(false);
  const changeTimerRef = useRef(null);

  // Mirror the saved answer into the draft when a new question arrives, unless the
  // student has unsent edits. The state update lives in an effect event so the
  // syncing effect itself stays free of synchronous setState calls.
  const syncDraft = useEffectEvent((nextValue) => {
    if (!dirtyRef.current) setDraft(nextValue || "");
  });
  useEffect(() => {
    syncDraft(value, question?.questionId);
    return () => {
      if (changeTimerRef.current) clearTimeout(changeTimerRef.current);
    };
  }, [value, question?.questionId]);

  const changed = draft.trim() !== (value || "").trim();
  const isAnswered = Boolean(value && value.trim());
  const lineCount = draft.split("\n").length;

  const handleSave = () => {
    dirtyRef.current = false;
    if (changeTimerRef.current) clearTimeout(changeTimerRef.current);
    onSave?.(question.questionId, draft.trim() ? draft : "");
  };

  const handleClear = () => {
    dirtyRef.current = false;
    if (changeTimerRef.current) clearTimeout(changeTimerRef.current);
    setDraft("");
    onClear?.(question.questionId);
  };

  const handleChange = (text) => {
    dirtyRef.current = true;
    setDraft(text);
    if (changeTimerRef.current) clearTimeout(changeTimerRef.current);
    if (text.trim()) {
      changeTimerRef.current = setTimeout(() => {
        if (text.trim() !== (value || "").trim()) {
          onSave?.(question.questionId, text);
        }
      }, 1500);
    }
  };

  return (
    <div className="flex-1 min-h-0 p-6 flex flex-col">
      {/* Panel header: instruction + save status */}
      <div className="flex items-center justify-between gap-2 mb-4 shrink-0">
        <p className="text-sm font-medium text-gray-700">
          Write your answer / shell script
          <span className="ml-2 text-xs font-normal text-gray-400">
            {lineCount} line{lineCount === 1 ? "" : "s"}
          </span>
        </p>
        {isAnswered && (
          <button
            type="button"
            onClick={handleClear}
            disabled={isSaving}
            className="inline-flex shrink-0 items-center gap-1 rounded-lg px-2.5 py-1.5 text-[11px] font-semibold text-gray-500 border border-gray-200 hover:text-red-600 hover:border-red-300 hover:bg-red-50 disabled:opacity-50 transition-colors"
          >
            <RotateCcw className="h-3 w-3" />
            Clear
          </button>
        )}
      </div>

      {/* Answer area */}
      <div className="flex-1 min-h-0 flex flex-col rounded-xl border border-gray-300 bg-white overflow-hidden focus-within:border-indigo-400 focus-within:ring-2 focus-within:ring-indigo-500/20">
        <textarea
          value={draft}
          onChange={(e) => handleChange(e.target.value)}
          placeholder="Type your command, script, or written answer here…"
          aria-label="Script or written answer"
          spellCheck="false"
          className="flex-1 min-h-0 w-full resize-none p-4 font-mono text-[13px] leading-6 text-gray-800 bg-transparent outline-none placeholder:text-gray-400"
        />
        <div className="shrink-0 flex items-center justify-between gap-2 border-t border-gray-200 bg-gray-50 px-3 py-2">
          <div className="flex items-center gap-1.5 text-xs">
            {isSaving ? (
              <span className="inline-flex items-center gap-1.5 font-medium text-amber-600">
                <span className="h-3 w-3 rounded-full border-2 border-amber-500 border-t-transparent animate-spin" />
                Saving answer…
              </span>
            ) : changed ? (
              <span className="font-medium text-amber-600">
                Unsaved changes — click Save
              </span>
            ) : isAnswered ? (
              <span className="inline-flex items-center gap-1.5 font-semibold text-emerald-600">
                <CheckCircle2 className="h-4 w-4" />
                Answer saved
              </span>
            ) : (
              <span className="text-gray-400">
                Script answers are saved for manual review.
              </span>
            )}
          </div>
          <button
            type="button"
            onClick={handleSave}
            disabled={isSaving || (!changed && isAnswered)}
            className={cn(
              "inline-flex shrink-0 items-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors",
              "bg-indigo-600 text-white hover:bg-indigo-700 disabled:opacity-50 disabled:cursor-not-allowed",
            )}
          >
            <Save className="h-3.5 w-3.5" />
            Save
          </button>
        </div>
      </div>
    </div>
  );
}
