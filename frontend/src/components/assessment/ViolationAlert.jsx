<<<<<<< Updated upstream
import { useEffect } from 'react';
import { AlertTriangle, X } from 'lucide-react';

/**
 * ViolationAlert – shows a temporary warning when a security violation is detected.
 */
export default function ViolationAlert({ violation, onDismiss }) {
  useEffect(() => {
    if (!violation) return;
    const timer = setTimeout(() => {
      onDismiss?.();
    }, 4000);
    return () => clearTimeout(timer);
  }, [violation, onDismiss]);

  if (!violation) return null;

  return (
    <div
      className="fixed top-4 left-1/2 -translate-x-1/2 z-50 animate-in slide-in-from-top"
      style={{ zIndex: 9999 }}
    >
      <div className="flex items-center gap-3 px-5 py-3 bg-red-600/95 backdrop-blur-sm border border-red-500 rounded-xl shadow-2xl shadow-red-500/20 text-white max-w-md">
        <AlertTriangle className="h-5 w-5 flex-none text-yellow-300" />
        <div className="flex-1">
          <p className="text-sm font-semibold">Security Violation</p>
          <p className="text-xs text-red-100">{violation.message}</p>
        </div>
        <button
          onClick={() => {
            onDismiss?.();
          }}
          className="p-1 hover:bg-red-500 rounded-lg transition-colors"
        >
          <X className="h-3.5 w-3.5" />
        </button>
      </div>
    </div>
  );
}
=======
import { useEffect } from 'react';
import { AlertTriangle, X } from 'lucide-react';

/**
 * ViolationAlert – shows a temporary warning when a security violation is detected.
 */
export default function ViolationAlert({ violation, onDismiss }) {
  useEffect(() => {
    if (!violation) return;
    const timer = setTimeout(() => {
      onDismiss?.();
    }, 4000);
    return () => clearTimeout(timer);
  }, [violation, onDismiss]);

  if (!violation) return null;

  return (
    <div
      className="fixed top-4 left-1/2 -translate-x-1/2 z-50 animate-in slide-in-from-top"
      style={{ zIndex: 9999 }}
    >
      <div className="flex items-center gap-3 px-5 py-3 bg-red-600/95 backdrop-blur-sm border border-red-500 rounded-xl shadow-2xl shadow-red-500/20 text-white max-w-md">
        <AlertTriangle className="h-5 w-5 flex-none text-yellow-300" />
        <div className="flex-1">
          <p className="text-sm font-semibold">Security Violation</p>
          <p className="text-xs text-red-100">{violation.message}</p>
        </div>
        <button
          onClick={() => {
            onDismiss?.();
          }}
          className="p-1 hover:bg-red-500 rounded-lg transition-colors"
        >
          <X className="h-3.5 w-3.5" />
        </button>
      </div>
    </div>
  );
}
>>>>>>> Stashed changes
