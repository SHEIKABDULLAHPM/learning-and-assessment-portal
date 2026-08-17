import {
  Check,
  CheckCircle2,
  RotateCcw,
} from "lucide-react";
import { cn } from "../../lib/utils";
import { useState } from "react";

const LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";

/**
 * McqAnswerPanel — answer-selection area for a single MCQ question, rendered inside
 * the shared assessment shell (same split-pane as the coding editor).
 *
 * Supports three question formats:
 *  - SINGLE_ANSWER: exactly one answer (radio-style selection).
 *  - MULTIPLE_ANSWER: any subset of options (checkbox-style), stored as a JSON array
 *    of option texts, mirroring the backend isMcqAnswerCorrect contract.
 *  - FILL_BLANK: free-text input, case-insensitive matching.
 *
 * The panel is stateless with respect to persistence — the parent owns the save
 * mutation (onSave/onClear) and passes `value` + `isSaving` back in.
 */
export default function McqAnswerPanel({
  question,
  value,
  isSaving,
  onSave,
  onClear,
}) {
  const options = parseOptions(question?.optionsJson);
  const qType = question?.questionType || (question?.multipleAnswer ? 'MULTIPLE_ANSWER' : 'SINGLE_ANSWER');
  const isMultiple = qType === 'MULTIPLE_ANSWER';
  const isFillBlank = qType === 'FILL_BLANK';

  const currentSingle = value || "";
  const currentMulti = parseSelection(value);

  const isAnswered = isFillBlank
    ? Boolean(value && value.trim())
    : isMultiple ? currentMulti.length > 0 : Boolean(currentSingle);

  const choose = (option) => {
    if (isSaving) return;
    if (isMultiple) {
      const next = currentMulti.includes(option)
        ? currentMulti.filter((o) => o !== option)
        : [...currentMulti, option];
      onSave?.(question.questionId, next.length ? JSON.stringify(next) : "");
    } else {
      onSave?.(question.questionId, currentSingle === option ? "" : option);
    }
  };

  const handleTextChange = (text) => {
    if (isSaving) return;
    onSave?.(question.questionId, text);
  };

  const isSelected = (option) =>
    isMultiple ? currentMulti.includes(option) : currentSingle === option;

  if (isFillBlank) {
    return (
      <FillBlankPanel
        question={question}
        value={value}
        isSaving={isSaving}
        isAnswered={isAnswered}
        onTextChange={handleTextChange}
        onClear={() => onClear?.(question.questionId)}
      />
    );
  }

  return (
    <div className="flex-1 min-h-0 overflow-y-auto p-6 flex flex-col">
      {/* Panel header: instruction + clear */}
      <div className="flex items-center justify-between gap-2 mb-4 shrink-0">
        <p className="text-sm font-medium text-gray-700">
          {isMultiple ? "Select all that apply" : "Choose the correct answer"}
          {isMultiple && (
            <span className="ml-2 text-xs font-normal text-gray-400">
              {currentMulti.length} of {options.length} selected
            </span>
          )}
        </p>
        {isAnswered && (
          <button
            type="button"
            onClick={() => onClear?.(question.questionId)}
            disabled={isSaving}
            className="inline-flex shrink-0 items-center gap-1 rounded-lg px-2.5 py-1.5 text-[11px] font-semibold text-gray-500 border border-gray-200 hover:text-red-600 hover:border-red-300 hover:bg-red-50 disabled:opacity-50 transition-colors"
          >
            <RotateCcw className="h-3 w-3" />
            Clear
          </button>
        )}
      </div>

      {/* Options */}
      <div className="space-y-3">
        {options.map((option, idx) => {
          const selected = isSelected(option);
          return (
            <button
              key={idx}
              type="button"
              disabled={isSaving}
              onClick={() => choose(option)}
              aria-pressed={selected}
              className={cn(
                "w-full flex items-start gap-3 text-left px-4 py-3 rounded-xl border text-sm transition-all disabled:opacity-60 group",
                selected
                  ? "border-indigo-500 bg-indigo-50/70 shadow-sm"
                  : "border-gray-200 bg-white hover:border-indigo-300 hover:bg-indigo-50/40",
              )}
            >
              <span
                className={cn(
                  "mt-0.5 flex h-5 w-5 shrink-0 items-center justify-center transition-colors",
                  isMultiple ? "rounded-md" : "rounded-full",
                  selected
                    ? "bg-indigo-600 text-white"
                    : "border-2 border-gray-300 group-hover:border-indigo-400",
                )}
              >
                {selected && <Check className="h-3.5 w-3.5" strokeWidth={3} />}
              </span>
              <span className="pt-0.5 flex-1 font-medium">
                <span
                  className={cn(
                    "mr-2 font-bold",
                    selected ? "text-indigo-700" : "text-gray-400",
                  )}
                >
                  {LETTERS[idx] || `${idx + 1}.`}
                </span>
                <span className={selected ? "text-indigo-900" : "text-gray-700"}>
                  {option}
                </span>
              </span>
            </button>
          );
        })}
      </div>

      {/* Save status */}
      <div className="mt-4 pb-1 flex items-center gap-1.5 text-xs shrink-0">
        {isSaving ? (
          <span className="inline-flex items-center gap-1.5 font-medium text-amber-600">
            <span className="h-3 w-3 rounded-full border-2 border-amber-500 border-t-transparent animate-spin" />
            Saving answer...
          </span>
        ) : isAnswered ? (
          <span className="inline-flex items-center gap-1.5 font-semibold text-emerald-600">
            <CheckCircle2 className="h-4 w-4" />
            Answer saved
          </span>
        ) : (
          <span className="text-gray-400">
            {isMultiple
              ? "Select one or more options to save your answer."
              : "Select an option to save your answer automatically."}
          </span>
        )}
      </div>
    </div>
  );
}

function FillBlankPanel({ question, value, isSaving, isAnswered, onTextChange, onClear }) {
  const [localValue, setLocalValue] = useState(value || '');
  const debounceRef = useState(null);

  const handleChange = (text) => {
    setLocalValue(text);
    if (debounceRef.current) clearTimeout(debounceRef.current);
    debounceRef.current = setTimeout(() => {
      onTextChange(text);
    }, 800);
  };

  const handleBlur = () => {
    if (debounceRef.current) clearTimeout(debounceRef.current);
    onTextChange(localValue);
  };

  return (
    <div className="flex-1 min-h-0 overflow-y-auto p-6 flex flex-col">
      <div className="flex items-center justify-between gap-2 mb-4 shrink-0">
        <p className="text-sm font-medium text-gray-700">
          Type your answer below
        </p>
        {isAnswered && (
          <button
            type="button"
            onClick={onClear}
            disabled={isSaving}
            className="inline-flex shrink-0 items-center gap-1 rounded-lg px-2.5 py-1.5 text-[11px] font-semibold text-gray-500 border border-gray-200 hover:text-red-600 hover:border-red-300 hover:bg-red-50 disabled:opacity-50 transition-colors"
          >
            <RotateCcw className="h-3 w-3" />
            Clear
          </button>
        )}
      </div>

      <div className="flex-1">
        <input
          value={localValue}
          onChange={(e) => handleChange(e.target.value)}
          onBlur={handleBlur}
          disabled={isSaving}
          placeholder="Type your answer here..."
          className="w-full border border-gray-300 rounded-xl px-4 py-3 text-sm font-mono focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500 disabled:opacity-60"
        />
        <p className="text-xs text-gray-400 mt-2">
          Matching is case-insensitive. Comma-separated accepted variants are possible (set by instructor).
        </p>
      </div>

      <div className="mt-4 pb-1 flex items-center gap-1.5 text-xs shrink-0">
        {isSaving ? (
          <span className="inline-flex items-center gap-1.5 font-medium text-amber-600">
            <span className="h-3 w-3 rounded-full border-2 border-amber-500 border-t-transparent animate-spin" />
            Saving answer...
          </span>
        ) : isAnswered ? (
          <span className="inline-flex items-center gap-1.5 font-semibold text-emerald-600">
            <CheckCircle2 className="h-4 w-4" />
            Answer saved
          </span>
        ) : (
          <span className="text-gray-400">
            Type your answer to save it automatically.
          </span>
        )}
      </div>
    </div>
  );
}

function parseOptions(optionsJson) {
  if (!optionsJson) return [];
  try {
    const parsed = JSON.parse(optionsJson);
    return Array.isArray(parsed) ? parsed.map(String) : [];
  } catch {
    return [];
  }
}

function parseSelection(value) {
  if (!value) return [];
  try {
    const parsed = JSON.parse(value);
    return Array.isArray(parsed) ? parsed.map(String) : [];
  } catch {
    return [];
  }
}
