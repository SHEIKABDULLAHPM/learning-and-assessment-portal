import { useForm } from 'react-hook-form';
import Modal from '../ui/Modal';
import api from '../../lib/axios';
import toast from 'react-hot-toast';

/**
 * Modal for adding a new module to a course.
 * @param {string|number} courseId
 * @param {function} onClose
 * @param {function} onSuccess
 */
export default function AddModuleModal({ courseId, onClose, onSuccess }) {
  const { register, handleSubmit, formState: { isSubmitting } } = useForm();

  const onSubmit = async (data) => {
    try {
      await api.post(`/courses/${courseId}/modules`, { title: data.title, moduleOrder: 1 });
      toast.success('Module added successfully!');
      onSuccess();
      onClose();
    } catch (error) {
      console.error(error);
      toast.error('Failed to add module');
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
