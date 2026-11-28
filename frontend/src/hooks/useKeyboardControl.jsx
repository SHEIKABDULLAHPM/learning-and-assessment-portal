import { useEffect } from 'react';

const BLOCKED_KEYS = new Set([
  'Delete',
  'Home',
  'End',
  'PageUp',
  'PageDown',
  'PrintScreen',
  'F12',
]);

const ALLOWED_KEYS = new Set([
  'Control',
  'Shift',
  'Alt',
  'Tab',
  'CapsLock',
]);

const BLOCKED_CTRL_KEYS = new Set(['p', 's', 'u']);

const normalizeKey = (key) => String(key || '').toLowerCase();

const shouldBlockShortcut = (event) => {
  const key = normalizeKey(event.key);
  const code = String(event.code || '');
  const keyCode = event.keyCode || event.which;
  const ctrlOrMeta = event.ctrlKey || event.metaKey;

  // Single keys without modifiers: F12 (DevTools)
  if (key === 'f12' || code === 'F12' || keyCode === 123) {
    return true;
  }

  if (!ctrlOrMeta) {
    return false;
  }

  if (BLOCKED_CTRL_KEYS.has(key)) {
    return true;
  }

  // Ctrl+Shift+I / Cmd+Option+I (Inspect)
  // Ctrl+Shift+J / Cmd+Option+J (Console)
  // Ctrl+Shift+C / Cmd+Option+C (Inspect Element)
  // Ctrl+Shift+K (Firefox Web Console)
  if ((event.shiftKey || event.altKey) && ['i', 'j', 'c', 'k'].includes(key)) {
    return true;
  }

  return false;
};

const clearClipboardBestEffort = async () => {
  try {
    if (!navigator.clipboard || typeof navigator.clipboard.writeText !== 'function') {
      return;
    }
    await navigator.clipboard.writeText('');
  } catch {
    // Ignore clipboard permission failures and browser limitations.
  }
};

const getClipboardContext = (target) => {
  const tag = target?.tagName?.toLowerCase();
  const editable = tag === 'textarea'
    || tag === 'input'
    || !!target?.isContentEditable
    || !!target?.closest?.('.monaco-editor');
  const answerField = !!target?.closest?.('.monaco-editor')
    || !!target?.closest?.('[data-answer-input]')
    || (typeof target?.name === 'string' && target.name.toLowerCase().includes('answer'));

  return { editable, answerField };
};

const shouldAllowClipboardAction = (eventType, target, policy) => {
  const { editable, answerField } = getClipboardContext(target);

  if (eventType === 'paste') {
    return editable && (
      policy.copyPasteAllowed
      || (policy.pasteInAnswersAllowed && answerField)
    );
  }

  if (eventType === 'copy' || eventType === 'cut') {
    return policy.copyPasteAllowed;
  }

  return false;
};

/**
 * useKeyboardControl
 * Silently blocks restricted keys and shortcuts without telemetry or alerts.
 */
export default function useKeyboardControl({
  enabled = true,
  keyboardBlockingEnabled = true,
  clipboardBlockingEnabled = true,
  copyPasteAllowed = false,
  pasteInAnswersAllowed = false,
  onSecurityEvent,
} = {}) {
  useEffect(() => {
    if (!enabled) {
      return undefined;
    }

    const policy = {
      keyboardBlockingEnabled,
      clipboardBlockingEnabled,
      copyPasteAllowed,
      pasteInAnswersAllowed,
    };

    const suppress = (event) => {
      event.preventDefault();
      event.stopPropagation();
    };

    const shouldBlockEvent = (event) => {
      if (!policy.keyboardBlockingEnabled) {
        return false;
      }

      const key = String(event.key || '');
      if (ALLOWED_KEYS.has(key)) {
        return false;
      }

      if (BLOCKED_KEYS.has(key)) {
        return true;
      }

      return shouldBlockShortcut(event);
    };

    const onKeydown = (event) => {
      const key = normalizeKey(event.key);
      const ctrlOrMeta = event.ctrlKey || event.metaKey;

      if (ctrlOrMeta && ['c', 'v', 'x'].includes(key) && policy.clipboardBlockingEnabled) {
        const action = key === 'c' ? 'copy' : key === 'x' ? 'cut' : 'paste';
        const blocked = !shouldAllowClipboardAction(action, event.target, policy);
        onSecurityEvent?.({
          type: 'clipboard',
          message: blocked
            ? `Clipboard ${action} blocked by policy`
            : `Clipboard ${action} attempted in allowed field`,
          context: {
            action,
            blocked,
            targetTag: event.target?.tagName,
            cooldownKey: `${action}:${blocked ? 'blocked' : 'allowed'}`,
          },
        });

        if (blocked) {
          suppress(event);
          return;
        }
      }

      if (!shouldBlockEvent(event)) return;

      suppress(event);

      onSecurityEvent?.({
        type: 'keyboard',
        message: `Restricted keyboard shortcut blocked (${event.key || 'unknown'})`,
        context: {
          blocked: true,
          key: event.key,
          ctrlKey: !!event.ctrlKey,
          metaKey: !!event.metaKey,
          altKey: !!event.altKey,
          shiftKey: !!event.shiftKey,
          cooldownKey: `shortcut:${normalizeKey(event.key)}`,
        },
      });

      if (event.key === 'PrintScreen') {
        clearClipboardBestEffort();
      }
    };

    const onKeyup = (event) => {
      if (!shouldBlockEvent(event)) {
        return;
      }

      suppress(event);
    };

    const onKeypress = (event) => {
      if (!shouldBlockEvent(event)) {
        return;
      }

      suppress(event);
    };

    const onClipboardEvent = (event) => {
      if (!policy.clipboardBlockingEnabled) {
        return;
      }

      const blocked = !shouldAllowClipboardAction(event.type, event.target, policy);
      onSecurityEvent?.({
        type: 'clipboard',
        message: blocked
          ? `Clipboard ${event.type} blocked by policy`
          : `Clipboard ${event.type} attempted in allowed field`,
        context: {
          action: event.type,
          blocked,
          targetTag: event.target?.tagName,
          cooldownKey: `${event.type}:${blocked ? 'blocked' : 'allowed'}`,
        },
      });

      if (!blocked) {
        return;
      }

      suppress(event);
    };

    document.addEventListener('keydown', onKeydown, true);
    document.addEventListener('keyup', onKeyup, true);
    document.addEventListener('keypress', onKeypress, true);
    document.addEventListener('copy', onClipboardEvent, true);
    document.addEventListener('cut', onClipboardEvent, true);
    document.addEventListener('paste', onClipboardEvent, true);

    return () => {
      document.removeEventListener('keydown', onKeydown, true);
      document.removeEventListener('keyup', onKeyup, true);
      document.removeEventListener('keypress', onKeypress, true);
      document.removeEventListener('copy', onClipboardEvent, true);
      document.removeEventListener('cut', onClipboardEvent, true);
      document.removeEventListener('paste', onClipboardEvent, true);
    };
  }, [enabled, keyboardBlockingEnabled, clipboardBlockingEnabled, copyPasteAllowed, pasteInAnswersAllowed, onSecurityEvent]);
}
