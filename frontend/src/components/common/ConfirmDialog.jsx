import { useState } from 'react';
import Modal from '../ui/Modal';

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

  const btnClasses =
    variant === 'danger'
      ? 'bg-red-600 text-white hover:bg-red-700'
      : 'bg-blue-600 text-white hover:bg-blue-700';

  return (
    <Modal isOpen={isOpen} onClose={onClose} title={title}>
      <div className="text-gray-600 mb-6">{message}</div>
      {inputLabel && (
        <div className="mb-4">
          <label className="block text-sm font-medium text-gray-700 mb-1">{inputLabel}</label>
          <input
            type="text"
            value={inputValue || ''}
            onChange={(e) => onInputChange?.(e.target.value)}
            placeholder={inputPlaceholder || ''}
            className="w-full rounded-lg border border-gray-300 px-3 py-2 text-sm focus:border-blue-500 focus:ring-1 focus:ring-blue-500 outline-none"
            autoFocus
          />
        </div>
      )}
      <div className="flex justify-end gap-3">
        <button
          onClick={onClose}
          disabled={loading}
          className="px-4 py-2 text-gray-700 hover:bg-gray-100 rounded-lg"
        >
          Cancel
        </button>
        <button
          onClick={handleConfirm}
          disabled={loading}
          className={`px-4 py-2 rounded-lg disabled:opacity-50 ${btnClasses}`}
        >
          {loading ? confirmingLabel : confirmLabel}
        </button>
      </div>
    </Modal>
  );
}
