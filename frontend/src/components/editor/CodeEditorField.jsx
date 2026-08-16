import { useState } from 'react';
import Editor from '@monaco-editor/react';
import { Code2, FileText } from 'lucide-react';
import { cn } from '../../lib/utils';

/**
 * A labelled input field that can switch between a plain-text textarea and a
 * Monaco code editor. Used in the instructor question editors so that question
 * descriptions / options containing code can be written cleanly.
 *
 * - `defaultMode` / controlled `mode` + `onModeChange` choose the active mode.
 * - `showModeToggle` renders the Text/Code segmented control next to the label.
 * - `compact` renders a tighter editor suited to inline option rows.
 */
export default function CodeEditorField({
  label,
  value = '',
  onChange,
  placeholder,
  rows = 4,
  hint,
  language = 'plaintext',
  defaultMode = 'text',
  mode: controlledMode,
  onModeChange,
  showModeToggle = true,
  minHeight = 160,
  compact = false,
  className = '',
}) {
  const [internalMode, setInternalMode] = useState(defaultMode);
  const mode = controlledMode ?? internalMode;
  const setMode = (next) => {
    if (onModeChange) onModeChange(next);
    else setInternalMode(next);
  };
  const isCode = mode === 'code';

  const toggle = (
    <div className="flex items-center gap-0.5 bg-gray-100 rounded-lg p-0.5 shrink-0">
      <button
        type="button"
        onClick={() => setMode('text')}
        className={cn(
          'inline-flex items-center gap-1 px-2.5 py-1 text-[11px] font-semibold rounded-md transition-colors',
          !isCode ? 'bg-white text-gray-900 shadow-sm' : 'text-gray-500 hover:text-gray-700',
        )}
      >
        <FileText className="h-3 w-3" /> Text
      </button>
      <button
        type="button"
        onClick={() => setMode('code')}
        className={cn(
          'inline-flex items-center gap-1 px-2.5 py-1 text-[11px] font-semibold rounded-md transition-colors',
          isCode ? 'bg-white text-gray-900 shadow-sm' : 'text-gray-500 hover:text-gray-700',
        )}
      >
        <Code2 className="h-3 w-3" /> Code
      </button>
    </div>
  );

  return (
    <div className={cn('w-full', className)}>
      {(label || showModeToggle) && (
        <div className={cn('flex items-center justify-between gap-3', label ? 'mb-1' : 'mb-1.5')}>
          {label && <label className="block text-sm font-medium text-gray-700">{label}</label>}
          {showModeToggle && toggle}
        </div>
      )}

      {isCode ? (
        <div className="overflow-hidden rounded-lg border border-gray-300 transition-all focus-within:border-indigo-400 focus-within:ring-2 focus-within:ring-indigo-500/20">
          <div
            className={cn(
              'flex items-center justify-between border-b border-gray-200 bg-slate-50',
              compact ? 'px-2.5 py-1' : 'px-3 py-1.5',
            )}
          >
            <span className="inline-flex items-center gap-1.5 text-[11px] font-semibold text-gray-500 uppercase tracking-wide">
              <Code2 className={cn('text-indigo-500', compact ? 'h-3 w-3' : 'h-3.5 w-3.5')} /> Code Snippet
            </span>
            <span className="text-[10px] font-medium text-gray-400">
              {language === 'plaintext' ? 'Plain text' : language}
            </span>
          </div>
          <Editor
            height={minHeight}
            language={language}
            value={value}
            onChange={(v) => onChange(v || '')}
            theme="light"
            options={{
              minimap: { enabled: false },
              fontSize: compact ? 12 : 13,
              scrollBeyondLastLine: false,
              automaticLayout: true,
              tabSize: 4,
              insertSpaces: true,
              wordWrap: 'on',
              lineNumbers: 'on',
              renderLineHighlight: 'all',
              padding: { top: compact ? 8 : 10, bottom: compact ? 8 : 10 },
              fontFamily: "'Fira Code', 'Cascadia Code', 'JetBrains Mono', Consolas, monospace",
              scrollbar: { verticalScrollbarSize: 8, horizontalScrollbarSize: 8 },
            }}
          />
        </div>
      ) : (
        <textarea
          value={value}
          onChange={(e) => onChange(e.target.value)}
          rows={rows}
          placeholder={placeholder}
          spellCheck={false}
          className={cn(
            'w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent transition-shadow',
            compact && 'font-mono text-xs',
          )}
        />
      )}

      {hint && <p className="text-xs text-gray-400 mt-1">{hint}</p>}
    </div>
  );
}
