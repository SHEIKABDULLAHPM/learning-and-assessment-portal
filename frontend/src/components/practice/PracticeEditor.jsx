import { useState, useEffect, useRef, useCallback } from 'react';
import Editor from '@monaco-editor/react';
import { Play, RotateCcw, Settings, Lock, ShieldAlert } from 'lucide-react';
import { cn } from '../../lib/utils';

export default function PracticeEditor({
  problem,
  code,
  setCode,
  onRun,
  isRunning,
}) {
  const [fontSize, setFontSize] = useState(14);
  const [showSettings, setShowSettings] = useState(false);
  const [pasteWarning, setPasteWarning] = useState(null);
  const editorRef = useRef(null);
  const containerRef = useRef(null);
  const warningTimerRef = useRef(null);

  // Starter code is empty so student manually writes full program from scratch
  const getStarterCode = useCallback(() => {
    return '';
  }, []);

  // Sync problem code when problem changes or initial load, prioritizing saved draft
  useEffect(() => {
    if (!problem) return;
    let saved = null;
    try {
      saved = localStorage.getItem(`practice_code_${problem.problemId}`);
    } catch {
      // Ignore localStorage access errors
    }

    if (saved !== null && saved !== undefined && saved.length > 0) {
      setCode(saved);
    } else {
      const initial = getStarterCode(problem);
      setCode(initial);
    }
  }, [problem, getStarterCode, setCode]);

  const triggerPasteWarning = useCallback((message = 'Pasting is disabled in Manual Coding Mode. Please write your code manually.') => {
    setPasteWarning(message);
    if (warningTimerRef.current) {
      clearTimeout(warningTimerRef.current);
    }
    warningTimerRef.current = setTimeout(() => {
      setPasteWarning(null);
    }, 3500);
  }, []);

  const handleEditorMount = (editor, monaco) => {
    editorRef.current = editor;
    editor.focus();

    // Prevent Monaco's internal paste action
    try {
      editor.addAction({
        id: 'manual-mode-paste-block',
        label: 'Paste Disabled in Manual Mode',
        keybindings: [
          monaco.KeyMod.CtrlCmd | monaco.KeyCode.KeyV,
          monaco.KeyMod.CtrlCmd | monaco.KeyCode.KeyC,
          monaco.KeyMod.CtrlCmd | monaco.KeyCode.KeyX,
        ],
        run: () => {
          triggerPasteWarning();
        },
      });
    } catch (e) {
      // Ignore if action registry doesn't permit overwrite
    }
  };

  const handleReset = () => {
    if (!problem) return;
    const initial = getStarterCode(problem);
    try {
      localStorage.removeItem(`practice_code_${problem.problemId}`);
    } catch {
      // Ignore localStorage access errors
    }
    setCode(initial);
  };

  // Keyboard shortcut & clipboard restriction listener on editor container
  useEffect(() => {
    const container = containerRef.current;
    if (!container) return;

    const handleKeyDown = (e) => {
      // Block Ctrl+V / Cmd+V
      if ((e.ctrlKey || e.metaKey) && (e.key === 'v' || e.key === 'V')) {
        e.preventDefault();
        e.stopPropagation();
        triggerPasteWarning();
        return false;
      }

      // Block Ctrl+C / Cmd+C (Copy restriction)
      if ((e.ctrlKey || e.metaKey) && (e.key === 'c' || e.key === 'C')) {
        e.preventDefault();
        e.stopPropagation();
        return false;
      }

      // Block Ctrl+X / Cmd+X (Cut restriction)
      if ((e.ctrlKey || e.metaKey) && (e.key === 'x' || e.key === 'X')) {
        e.preventDefault();
        e.stopPropagation();
        return false;
      }

      // Block Shift+Insert (alternative paste on Windows)
      if (e.shiftKey && e.key === 'Insert') {
        e.preventDefault();
        e.stopPropagation();
        triggerPasteWarning();
        return false;
      }

      // Shortcut: Ctrl+Enter to Run
      if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') {
        e.preventDefault();
        if (!isRunning && code.trim()) {
          onRun?.(code);
        }
      }
    };

    const handlePaste = (e) => {
      e.preventDefault();
      e.stopPropagation();
      triggerPasteWarning();
    };

    const handleCopy = (e) => {
      e.preventDefault();
      e.stopPropagation();
    };

    const handleCut = (e) => {
      e.preventDefault();
      e.stopPropagation();
    };

    const handleDrop = (e) => {
      e.preventDefault();
      e.stopPropagation();
      triggerPasteWarning('Drag and drop is disabled in Manual Coding Mode.');
    };

    const handleContextMenu = (e) => {
      e.preventDefault();
      e.stopPropagation();
    };

    container.addEventListener('keydown', handleKeyDown, true);
    container.addEventListener('paste', handlePaste, true);
    container.addEventListener('copy', handleCopy, true);
    container.addEventListener('cut', handleCut, true);
    container.addEventListener('drop', handleDrop, true);
    container.addEventListener('contextmenu', handleContextMenu, true);

    return () => {
      container.removeEventListener('keydown', handleKeyDown, true);
      container.removeEventListener('paste', handlePaste, true);
      container.removeEventListener('copy', handleCopy, true);
      container.removeEventListener('cut', handleCut, true);
      container.removeEventListener('drop', handleDrop, true);
      container.removeEventListener('contextmenu', handleContextMenu, true);
      if (warningTimerRef.current) clearTimeout(warningTimerRef.current);
    };
  }, [code, isRunning, onRun, triggerPasteWarning]);

  const canRun = !isRunning && code.trim().length > 0;

  return (
    <div ref={containerRef} className="flex flex-col h-full bg-white relative">
      {/* Paste / Clipboard Warning Toast */}
      {pasteWarning && (
        <div className="absolute top-12 left-1/2 -translate-x-1/2 z-50 flex items-center gap-2.5 px-4 py-2.5 rounded-xl bg-amber-500 text-white shadow-xl shadow-amber-500/25 border border-amber-400 animate-in fade-in slide-in-from-top-2 duration-200">
          <ShieldAlert className="h-4 w-4 shrink-0 text-white" />
          <span className="text-xs font-semibold">{pasteWarning}</span>
        </div>
      )}

      {/* Toolbar */}
      <div className="flex items-center justify-between px-3 py-2 bg-slate-50 border-b border-gray-200 shrink-0">
        <div className="flex items-center gap-2">
          {/* Java Language Lock Badge */}
          <div className="inline-flex items-center gap-1.5 px-2.5 py-1.5 bg-white border border-gray-200 rounded-lg text-xs font-semibold text-gray-800 shadow-sm">
            <span className="h-2 w-2 rounded-full bg-emerald-500" />
            <span>Java (OpenJDK 21)</span>
          </div>

          {/* Manual Coding Mode Badge */}
          <div
            className="inline-flex items-center gap-1 px-2.5 py-1 bg-amber-50 border border-amber-200 rounded-lg text-[11px] font-semibold text-amber-800"
            title="Copy, paste, and external code insertion are strictly restricted. Code must be written manually."
          >
            <Lock className="h-3 w-3 text-amber-600" />
            <span>Manual Mode</span>
          </div>


          {/* Divider */}
          <div className="h-5 w-px bg-gray-200 hidden sm:block" />

          {/* Settings */}
          <div className="relative hidden sm:block">
            <button
              onClick={() => setShowSettings(!showSettings)}
              className="p-2 rounded-lg text-gray-400 hover:text-gray-700 hover:bg-gray-100 transition-colors"
              title="Editor settings"
            >
              <Settings className="h-3.5 w-3.5" />
            </button>
            {showSettings && (
              <div className="absolute top-full left-0 mt-1 bg-white border border-gray-200 rounded-xl shadow-xl p-3 z-20 min-w-44">
                <label className="text-[11px] font-medium text-gray-500 block mb-1.5">Font Size</label>
                <div className="flex items-center gap-2">
                  <input
                    type="range"
                    min="10"
                    max="24"
                    value={fontSize}
                    onChange={(e) => setFontSize(Number(e.target.value))}
                    className="flex-1 accent-indigo-600"
                  />
                  <span className="text-xs text-gray-700 font-semibold w-6 text-right">{fontSize}</span>
                </div>
              </div>
            )}
          </div>

          {/* Reset Code */}
          <button
            onClick={handleReset}
            className="p-2 rounded-lg text-gray-400 hover:text-gray-700 hover:bg-gray-100 transition-colors"
            title="Reset code to starter template"
          >
            <RotateCcw className="h-3.5 w-3.5" />
          </button>
        </div>

        {/* Action Button: Run */}
        <div className="flex items-center gap-2">
          {/* Run Button */}
          <button
            onClick={() => onRun?.(code)}
            disabled={!canRun}
            className={cn(
              'inline-flex items-center gap-1.5 px-4 py-1.5 text-xs font-semibold rounded-lg transition-all shadow-sm cursor-pointer',
              !canRun
                ? 'bg-gray-100 text-gray-400 cursor-not-allowed border border-gray-200'
                : 'bg-emerald-600 text-white hover:bg-emerald-700 shadow-emerald-600/20 active:scale-98'
            )}
            title="Run solution with manual input (Ctrl+Enter)"
          >
            {isRunning ? (
              <>
                <svg className="animate-spin h-3.5 w-3.5 text-white" viewBox="0 0 24 24">
                  <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" fill="none" />
                  <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z" />
                </svg>
                <span>Running...</span>
              </>
            ) : (
              <>
                <Play className="h-3.5 w-3.5 fill-white" />
                <span>Run</span>
              </>
            )}
          </button>
        </div>
      </div>

      {/* Monaco Editor */}
      <div className="flex-1 min-h-0">
        <Editor
          height="100%"
          language="java"
          value={code}
          onChange={(val) => {
            const newCode = val || '';
            setCode(newCode);
            if (problem?.problemId) {
              try {
                localStorage.setItem(`practice_code_${problem.problemId}`, newCode);
              } catch {
                // Ignore localStorage errors
              }
            }
          }}
          onMount={handleEditorMount}
          theme="light"
          options={{
            fontSize,
            fontFamily: "'JetBrains Mono', 'Fira Code', 'Cascadia Code', Consolas, monospace",
            fontLigatures: true,
            minimap: { enabled: false },
            scrollBeyondLastLine: false,
            automaticLayout: true,
            tabSize: 4,
            insertSpaces: true,
            wordWrap: 'on',
            lineNumbers: 'on',
            renderLineHighlight: 'all',
            suggestOnTriggerCharacters: true,
            quickSuggestions: true,
            contextmenu: false,
            dragAndDrop: false,
            padding: { top: 12, bottom: 12 },
            scrollbar: {
              verticalScrollbarSize: 8,
              horizontalScrollbarSize: 8,
            },
          }}
        />
      </div>
    </div>
  );
}
