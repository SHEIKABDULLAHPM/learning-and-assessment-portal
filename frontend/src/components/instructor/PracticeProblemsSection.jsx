import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, Code2, ExternalLink, Edit2, Trash2 } from 'lucide-react';
import toast from 'react-hot-toast';
import { getPracticeProblems, deletePracticeProblem, DIFFICULTY_CONFIG, PLATFORM_CONFIG } from '../../features/coding/practiceService';
import PracticeProblemsModal from './PracticeProblemsModal';
import PracticeCSVUpload from './PracticeCSVUpload';
import ConfirmDialog from '../common/ConfirmDialog';

export default function PracticeProblemsSection() {
  const queryClient = useQueryClient();
  const [showModal, setShowModal] = useState(false);
  const [editingProblem, setEditingProblem] = useState(null);
  const [deletingProblem, setDeletingProblem] = useState(null);

  const { data: problems = [], isLoading } = useQuery({
    queryKey: ['instructor-practice-problems'],
    queryFn: () => getPracticeProblems(),
  });

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ['instructor-practice-problems'] });

  const handleDelete = async () => {
    try {
      await deletePracticeProblem(deletingProblem.problemId);
      toast.success('Problem deleted!');
      invalidate();
      setDeletingProblem(null);
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to delete problem');
    }
  };

  return (
    <div className="mt-8">
      <div className="flex items-center justify-between mb-4">
        <div className="flex items-center gap-2">
          <Code2 className="h-5 w-5 text-blue-600" />
          <h2 className="text-lg font-bold text-gray-900">Practice Problems</h2>
          <span className="text-sm text-gray-400 ml-1">({problems.length})</span>
        </div>
        <button
          onClick={() => { setEditingProblem(null); setShowModal(true); }}
          className="inline-flex items-center px-4 py-2 bg-blue-600 text-white rounded-lg hover:bg-blue-700 text-sm font-medium shadow-sm"
        >
          <Plus className="h-4 w-4 mr-1.5" /> Add Problem
        </button>
      </div>

      <PracticeCSVUpload onUploadSuccess={invalidate} />

      {isLoading ? (
        <div className="text-center py-8 text-gray-400 text-sm">Loading problems...</div>
      ) : problems.length === 0 ? (
        <div className="bg-gray-50 border-2 border-dashed border-gray-200 rounded-xl p-8 text-center">
          <Code2 className="h-10 w-10 text-gray-300 mx-auto mb-3" />
          <p className="text-gray-500 text-sm mb-3">No practice problems yet</p>
          <p className="text-gray-400 text-xs mb-4">Add coding problems from LeetCode, HackerRank, NeetCode, or create custom ones.</p>
          <button
            onClick={() => { setEditingProblem(null); setShowModal(true); }}
            className="inline-flex items-center px-4 py-2 bg-blue-600 text-white rounded-lg hover:bg-blue-700 text-sm font-medium"
          >
            <Plus className="h-4 w-4 mr-1.5" /> Add First Problem
          </button>
        </div>
      ) : (
        <div className="bg-white border border-gray-200 rounded-xl overflow-hidden shadow-sm">
          <table className="w-full">
            <thead>
              <tr className="bg-gray-50 border-b border-gray-200">
                <th className="text-left px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide w-8">#</th>
                <th className="text-left px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide">Problem</th>
                <th className="text-left px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide w-24">Difficulty</th>
                <th className="text-left px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide w-28">Platform</th>
                <th className="text-left px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide w-32">Tags</th>
                <th className="text-right px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide w-28">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-100">
              {problems.map((problem, idx) => {
                const diffConfig = DIFFICULTY_CONFIG[problem.difficulty] || DIFFICULTY_CONFIG.EASY;
                const platConfig = PLATFORM_CONFIG[problem.platform] || PLATFORM_CONFIG.CUSTOM;
                return (
                  <tr key={problem.problemId} className="hover:bg-gray-50 transition-colors">
                    <td className="px-4 py-3 text-sm text-gray-400 font-mono">{problem.problemOrder || idx + 1}</td>
                    <td className="px-4 py-3">
                      <div className="flex items-center gap-2">
                        <span className="text-sm font-medium text-gray-900">{problem.title}</span>
                        {problem.platformUrl && (
                          <a
                            href={problem.platformUrl}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="text-gray-400 hover:text-blue-500 transition-colors"
                            title="Open original problem"
                          >
                            <ExternalLink className="h-3.5 w-3.5" />
                          </a>
                        )}
                      </div>
                    </td>
                    <td className="px-4 py-3">
                      <span className={`text-xs font-semibold px-2 py-0.5 rounded-full ${diffConfig.bg} ${diffConfig.color}`}>
                        {diffConfig.label}
                      </span>
                    </td>
                    <td className="px-4 py-3 text-xs text-gray-500">
                      {platConfig.icon} {platConfig.label}
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex flex-wrap gap-1">
                        {problem.tags?.split(',').slice(0, 2).map((tag, i) => (
                          <span key={i} className="text-[10px] text-gray-500 bg-gray-100 px-1.5 py-0.5 rounded">{tag.trim()}</span>
                        ))}
                      </div>
                    </td>
                    <td className="px-4 py-3 text-right">
                      <div className="flex items-center justify-end gap-1">
                        <button
                          onClick={() => { setEditingProblem(problem); setShowModal(true); }}
                          className="p-1.5 rounded-lg hover:bg-blue-50 text-gray-400 hover:text-blue-600 transition-colors"
                          title="Edit"
                        >
                          <Edit2 className="h-4 w-4" />
                        </button>
                        <button
                          onClick={() => setDeletingProblem(problem)}
                          className="p-1.5 rounded-lg hover:bg-red-50 text-gray-400 hover:text-red-600 transition-colors"
                          title="Delete"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {/* Add/Edit Modal */}
      {showModal && (
        <PracticeProblemsModal
          problem={editingProblem}
          onClose={() => { setShowModal(false); setEditingProblem(null); }}
          onSuccess={invalidate}
        />
      )}

      {/* Delete Confirm */}
      {deletingProblem && (
        <ConfirmDialog
          isOpen
          onClose={() => setDeletingProblem(null)}
          onConfirm={handleDelete}
          title="Delete Practice Problem"
          message={
            <p>
              Are you sure you want to delete &ldquo;<span className="font-semibold">{deletingProblem.title}</span>&rdquo;?
              This action cannot be undone.
            </p>
          }
          confirmLabel="Delete Problem"
          confirmingLabel="Deleting..."
          variant="danger"
        />
      )}
    </div>
  );
}
