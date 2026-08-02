import { useState } from 'react';
import { AlertTriangle } from 'lucide-react';
import Modal from '../ui/Modal';
import Button from '../ui/Button';

/**
 * Reusable confirmation dialog built on top of Modal.
 * @param {boolean} isOpen
 * @param {function} onClose
 * @param {function} onConfirm - async callback invoked when user confirms
 * @param {string} title
 * @param {React.ReactNode} message - descriptive body text / JSX
 * @param {string} confirmLabel - e.g. "Delete Module"
 * @param {string} confirmingLabel - e.g. "Deleting..."
 * @param {string} variant - 'danger' | 'primary'
 */
export default function ConfirmDialog({
  isOpen,
  onClose,
  onConfirm,
  title = 'Confirm Action',
  message,
  confirmLabel = 'Confirm',
  confirmingLabel = 'Processing...',
  variant = 'danger',
  inputLabel,
  inputValue,
  onInputChange,
  inputPlaceholder,
}) {
  const [loading, setLoading] = useState(false);

  const handleConfirm = async () => {
    setLoading(true);
    try {
      await onConfirm();
    } finally {
      setLoading(false);
    }
  };

  const icon = variant === 'danger' ? 'bg-red-100 text-red-600' : 'bg-indigo-100 text-indigo-600';

  return (
    <Modal isOpen={isOpen} onClose={onClose} title={title} size="sm">
      <div className="flex items-start gap-4">
        <div className={`h-10 w-10 rounded-xl flex items-center justify-center shrink-0 ${icon}`}>
          <AlertTriangle className="h-5 w-5" />
        </div>
        <div className="flex-1">
          <div className="text-gray-600 leading-relaxed">{message}</div>
          {inputLabel && (
            <div className="mt-4">
              <label className="block text-sm font-medium text-gray-700 mb-1.5">{inputLabel}</label>
              <input
                type="text"
                value={inputValue || ''}
                onChange={(e) => onInputChange?.(e.target.value)}
                placeholder={inputPlaceholder || ''}
                className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-indigo-500 focus:ring-2 focus:ring-indigo-500/20 outline-none transition-all"
                autoFocus
              />
            </div>
          )}
        </div>
      </div>
      <div className="flex justify-end gap-3 mt-6 pt-5 border-t border-gray-100">
        <Button variant="ghost" onClick={onClose} disabled={loading}>
          Cancel
        </Button>
        <Button
          variant={variant === 'danger' ? 'danger' : 'primary'}
          onClick={handleConfirm}
          disabled={loading}
          loading={loading}
        >
          {loading ? confirmingLabel : confirmLabel}
        </Button>
      </div>
    </Modal>
  );
}
