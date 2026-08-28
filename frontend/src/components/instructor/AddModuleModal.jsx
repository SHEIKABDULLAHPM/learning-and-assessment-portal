import { useForm } from 'react-hook-form';
import Modal from '../ui/Modal';
import api from '../../lib/axios';
import toast from 'react-hot-toast';

/**
 * Modal for adding a new module to a course, optionally linked to a level.
 * @param {string|number} courseId
 * @param {string|number} [levelId] - If provided, the module is associated with this level
 * @param {function} onClose
 * @param {function} onSuccess
 */
export default function AddModuleModal({ courseId, levelId, onClose, onSuccess }) {
  const { register, handleSubmit, formState: { isSubmitting } } = useForm();

  const onSubmit = async (data) => {
    try {
      const payload = { title: data.title, moduleOrder: 1 };
      if (levelId) {
        payload.levelId = Number(levelId);
      }
      await api.post(`/courses/${courseId}/modules`, payload);
      toast.success('Module added successfully!');
      onSuccess();
      onClose();
    } catch (error) {
      console.error(error);
      toast.error(error.response?.data?.message || 'Failed to add module');
    }
  };

  return (
    <Modal isOpen onClose={onClose} title="Add New Module">
      <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1">Module Title</label>
          <input
            {...register('title', { required: true })}
            placeholder="e.g., Introduction to Java"
            className="w-full border border-gray-300 p-2.5 rounded-lg focus:ring-2 focus:ring-blue-500 outline-none"
          />
        </div>
        {levelId && (
          <p className="text-xs text-gray-500 bg-gray-50 rounded-lg p-2.5">
            This module will be linked to the currently selected level.
          </p>
        )}
        <div className="flex justify-end gap-3 pt-2">
          <button type="button" onClick={onClose} className="px-4 py-2 text-gray-700 hover:bg-gray-100 rounded-lg">
            Cancel
          </button>
          <button type="submit" disabled={isSubmitting} className="px-4 py-2 bg-indigo-600 text-white rounded-lg hover:bg-indigo-700 disabled:opacity-50">
            {isSubmitting ? 'Saving...' : 'Save Module'}
          </button>
        </div>
      </form>
    </Modal>
  );
}
