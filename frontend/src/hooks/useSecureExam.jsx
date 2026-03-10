import { useEffect, useRef, useCallback } from 'react';

/**
 * useSecureExam – enforces anti-cheating measures during a secure assessment.
 *
 * Features:
 *  - Full-screen mode request
 *  - Copy/paste/cut disabled
 *  - Right-click disabled
 *  - Tab-switching / visibility-change detection
 *  - Keyboard-shortcut restriction (Ctrl+C/V/P/S/U, F12, etc.)
 *  - Fullscreen-exit detection
 *
 * @param {Object}   options
 * @param {boolean}  options.enabled   – whether security is active
 * @param {function} options.onViolation – callback with { type, message } on breach
 * @returns {{ requestFullscreen, exitFullscreen, violations }}
 */
export default function useSecureExam({ enabled = true, onViolation } = {}) {
  const violationsRef = useRef([]);

  const addViolation = useCallback(
    (type, message) => {
      const v = { type, message, timestamp: new Date().toISOString() };
      violationsRef.current.push(v);
      onViolation?.(v);
    },
    [onViolation]
  );

  // ── Fullscreen helpers ──────────────────────────────────────
  const requestFullscreen = useCallback(() => {
    const el = document.documentElement;
    const rfs =
      el.requestFullscreen ||
      el.webkitRequestFullscreen ||
      el.msRequestFullscreen;
    if (rfs) rfs.call(el).catch(() => {});
  }, []);

  const exitFullscreen = useCallback(() => {
    const efs =
      document.exitFullscreen ||
      document.webkitExitFullscreen ||
      document.msExitFullscreen;
    if (efs && document.fullscreenElement) efs.call(document).catch(() => {});
  }, []);

  useEffect(() => {
    if (!enabled) return;

    // ── Copy / Cut / Paste ─────────────────────────────────
    // Allow clipboard within the code editor (textarea, input, Monaco)
    const blockClipboard = (e) => {
      const tag = e.target?.tagName?.toLowerCase();
      const isEditable = tag === 'textarea' || tag === 'input'
        || e.target?.isContentEditable
        || e.target?.closest?.('.monaco-editor');
      if (isEditable) return; // allow clipboard inside the editor
      e.preventDefault();
      addViolation('clipboard', `${e.type} action blocked`);
    };

    // ── Right-click ────────────────────────────────────────
    const blockContextMenu = (e) => {
      e.preventDefault();
      addViolation('contextmenu', 'Right-click blocked');
    };

    // ── Tab / visibility change ────────────────────────────
    const handleVisibilityChange = () => {
      if (document.hidden) {
        addViolation('tab-switch', 'Browser tab switch detected');
      }
    };

    const handleBlur = () => {
      addViolation('window-blur', 'Window lost focus');
    };

    // ── Fullscreen exit ────────────────────────────────────
    const handleFullscreenChange = () => {
      if (!document.fullscreenElement) {
        addViolation('fullscreen-exit', 'Exited fullscreen mode');
      }
    };

    // ── Keyboard shortcuts ─────────────────────────────────
    const restrictedKeys = (e) => {
      // Allow Ctrl+C/V/X inside the code editor (textarea, input, Monaco)
      const tag = e.target?.tagName?.toLowerCase();
      const isEditable = tag === 'textarea' || tag === 'input'
        || e.target?.isContentEditable
        || e.target?.closest?.('.monaco-editor');

      const isClipboardKey = e.ctrlKey && ['c', 'v', 'x'].includes(e.key.toLowerCase());
      if (isEditable && isClipboardKey) return; // allow within editor

      const blocked =
        // Ctrl+C, Ctrl+V, Ctrl+X, Ctrl+P, Ctrl+S, Ctrl+U, Ctrl+Shift+I
        (e.ctrlKey && ['c', 'v', 'x', 'p', 's', 'u'].includes(e.key.toLowerCase())) ||
        (e.ctrlKey && e.shiftKey && ['i', 'j'].includes(e.key.toLowerCase())) ||
        // F12, F5
        e.key === 'F12' ||
        // Alt+Tab cannot be prevented, but flag Alt usage
        (e.altKey && e.key === 'Tab');

      if (blocked) {
        e.preventDefault();
        e.stopPropagation();
        addViolation('keyboard', `Blocked key combo: ${e.ctrlKey ? 'Ctrl+' : ''}${e.shiftKey ? 'Shift+' : ''}${e.key}`);
      }
    };

    // ── Attach event listeners ─────────────────────────────
    document.addEventListener('copy', blockClipboard, true);
    document.addEventListener('cut', blockClipboard, true);
    document.addEventListener('paste', blockClipboard, true);
    document.addEventListener('contextmenu', blockContextMenu, true);
    document.addEventListener('visibilitychange', handleVisibilityChange);
    document.addEventListener('fullscreenchange', handleFullscreenChange);
    window.addEventListener('blur', handleBlur);
    document.addEventListener('keydown', restrictedKeys, true);

    // Request fullscreen on mount
    requestFullscreen();

    return () => {
      document.removeEventListener('copy', blockClipboard, true);
      document.removeEventListener('cut', blockClipboard, true);
      document.removeEventListener('paste', blockClipboard, true);
      document.removeEventListener('contextmenu', blockContextMenu, true);
      document.removeEventListener('visibilitychange', handleVisibilityChange);
      document.removeEventListener('fullscreenchange', handleFullscreenChange);
      window.removeEventListener('blur', handleBlur);
      document.removeEventListener('keydown', restrictedKeys, true);
      exitFullscreen();
    };
  }, [enabled, addViolation, requestFullscreen, exitFullscreen]);

  return {
    requestFullscreen,
    exitFullscreen,
    violations: violationsRef.current,
  };
}
