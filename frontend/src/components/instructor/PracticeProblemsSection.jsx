import { useEffect, useMemo, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, Code2, ExternalLink, Edit2, Trash2 } from 'lucide-react';
import toast from 'react-hot-toast';
import {
  getPracticeProblems,
  deletePracticeProblem,
  bulkDeletePracticeProblems,
  togglePracticeProblemPublish,
  DIFFICULTY_CONFIG,
  PLATFORM_CONFIG,
} from '../../features/coding/practice';
import PracticeProblemsModal from './PracticeProblemsModal';
import PracticeCSVUpload from './PracticeCSVUpload';
import ConfirmDialog from '../common/ConfirmDialog';
import EmptyState from '../ui/EmptyState';
import Button from '../ui/Button';
import { cn } from '../../lib/utils';

export default function PracticeProblemsSection() {
  const queryClient = useQueryClient();
  const [showModal, setShowModal] = useState(false);
  const [editingProblem, setEditingProblem] = useState(null);
  const [deletingProblem, setDeletingProblem] = useState(null);
  const [selectedProblemIds, setSelectedProblemIds] = useState([]);
  const [isBulkDeleting, setIsBulkDeleting] = useState(false);
  const [showBulkDeleteConfirm, setShowBulkDeleteConfirm] = useState(false);
  const [togglingId, setTogglingId] = useState(null);

  const { data: problems = [], isLoading } = useQuery({
    queryKey: ['instructor-practice-problems'],
    queryFn: () => getPracticeProblems(),
  });

  const handleTogglePublish = async (problem) => {
    setTogglingId(problem.problemId);
    try {
      const updated = await togglePracticeProblemPublish(problem.problemId);
      toast.success(
        updated.isPublished
          ? `Published "${problem.title}" - now visible to students`
          : `Unpublished "${problem.title}" - hidden from students`
      );
      invalidate();
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to update publish status');
    } finally {
      setTogglingId(null);
    }
  };

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ['instructor-practice-problems'] });

  const allProblemIds = useMemo(
    () => problems.map((problem) => problem.problemId),
    [problems]
  );
  const isAllSelected = allProblemIds.length > 0 && selectedProblemIds.length === allProblemIds.length;

  useEffect(() => {
    const validIds = new Set(allProblemIds);
    setSelectedProblemIds((prev) => prev.filter((id) => validIds.has(id)));
  }, [allProblemIds]);

  const handleDelete = async () => {
    try {
      await deletePracticeProblem(deletingProblem.problemId);
      toast.success('Problem deleted!');
      setSelectedProblemIds((prev) => prev.filter((id) => id !== deletingProblem.problemId));
      invalidate();
      setDeletingProblem(null);
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to delete problem');
    }
  };

  const toggleSelectProblem = (problemId) => {
    setSelectedProblemIds((prev) => {
      if (prev.includes(problemId)) {
        return prev.filter((id) => id !== problemId);
      }
      return [...prev, problemId];
    });
  };

  const handleSelectAll = () => {
    if (isAllSelected) {
      setSelectedProblemIds([]);
      return;
    }
    setSelectedProblemIds(allProblemIds);
  };

  const handleBulkDelete = async () => {
    if (selectedProblemIds.length === 0) {
      toast.error('Select at least one problem to delete');
      return;
    }

    setShowBulkDeleteConfirm(true);
  };

  const confirmBulkDelete = async () => {
    setShowBulkDeleteConfirm(false);

    setIsBulkDeleting(true);
    try {
      const result = await bulkDeletePracticeProblems(selectedProblemIds);
      toast.success(`${result.deletedCount || selectedProblemIds.length} problem(s) deleted successfully`);
      setSelectedProblemIds([]);
      invalidate();
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to delete selected problems');
    } finally {
      setIsBulkDeleting(false);
    }
  };

  return (
    <div>
      <div className="flex items-center justify-between mb-4">
        <div className="flex items-center gap-2">
          <div className="h-9 w-9 rounded-xl bg-gradient-to-br from-indigo-50 to-violet-100 flex items-center justify-center">
            <Code2 className="h-5 w-5 text-indigo-600" />
          </div>
          <h2 className="text-lg font-bold text-gray-900">Practice Problems</h2>
          <span className="text-sm text-gray-400 ml-1">({problems.length})</span>
        </div>
        <Button
          onClick={() => { setEditingProblem(null); setShowModal(true); }}
          size="sm"
        >
          <Plus className="h-4 w-4" /> Add Problem
        </Button>
      </div>

      <PracticeCSVUpload onUploadSuccess={invalidate} />

      {problems.length > 0 && (
        <div className="mt-4 mb-3 flex flex-wrap items-center justify-between gap-3 rounded-xl border border-gray-200 bg-gray-50 px-4 py-2.5">
          <div className="text-sm text-gray-600">
            {selectedProblemIds.length > 0
              ? `${selectedProblemIds.length} selected`
              : 'Select multiple problems to manage in bulk'}
          </div>
          <div className="flex items-center gap-2">
            <button
              onClick={handleSelectAll}
              className="px-3 py-1.5 text-xs font-medium border border-gray-300 rounded-md text-gray-700 hover:bg-white"
            >
              {isAllSelected ? 'Clear All' : 'Select All'}
            </button>
            <button
              onClick={handleBulkDelete}
              disabled={selectedProblemIds.length === 0 || isBulkDeleting}
              className="px-3 py-1.5 text-xs font-medium rounded-md text-white bg-red-600 hover:bg-red-700 disabled:opacity-50 disabled:cursor-not-allowed"
            >
              {isBulkDeleting ? 'Deleting...' : `Delete Selected (${selectedProblemIds.length})`}
            </button>
          </div>
        </div>
      )}

      {isLoading ? (
        <div className="text-center py-8 text-gray-400 text-sm">Loading problems...</div>
      ) : problems.length === 0 ? (
        <EmptyState
          icon={Code2}
          title="No practice problems yet"
          description="Add coding problems from LeetCode, HackerRank, NeetCode, or create custom ones."
          action={
            <Button onClick={() => { setEditingProblem(null); setShowModal(true); }}>
              <Plus className="h-4 w-4" /> Add First Problem
            </Button>
          }
        />
      ) : (
        <div className="bg-white border border-gray-200 rounded-2xl overflow-x-auto shadow-sm">
          <table className="w-full min-w-[640px]">
            <thead>
              <tr className="bg-gray-50 border-b border-gray-200">
                <th className="text-left px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide w-8">#</th>
                <th className="text-left px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide w-10">
                  <input
                    type="checkbox"
                    checked={isAllSelected}
                    onChange={handleSelectAll}
                    aria-label="Select all practice problems"
                    className="h-4 w-4 rounded border-gray-300 text-indigo-600 focus:ring-indigo-500"
                  />
                </th>
                <th className="text-left px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide">Problem</th>
                <th className="text-left px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide w-24">Difficulty</th>
                <th className="text-left px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide w-28">Platform</th>
                <th className="text-left px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide w-32">Tags</th>
                <th className="text-left px-4 py-3 text-xs font-semibold text-gray-500 uppercase tracking-wide w-28">Status</th>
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
                      <input
                        type="checkbox"
                        checked={selectedProblemIds.includes(problem.problemId)}
                        onChange={() => toggleSelectProblem(problem.problemId)}
                        aria-label={`Select ${problem.title}`}
                        className="h-4 w-4 rounded border-gray-300 text-indigo-600 focus:ring-indigo-500"
                      />
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex items-center gap-2">
                        <span className="text-sm font-medium text-gray-900">{problem.title}</span>
                        {problem.platformUrl && (
                          <a
                            href={problem.platformUrl}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="text-gray-400 hover:text-indigo-500 transition-colors"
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
                    <td className="px-4 py-3">
                      <button
                        type="button"
                        onClick={() => handleTogglePublish(problem)}
                        disabled={togglingId === problem.problemId}
                        className={cn(
                          'inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-semibold border transition-colors cursor-pointer',
                          problem.isPublished !== false
                            ? 'bg-emerald-50 text-emerald-700 border-emerald-200 hover:bg-emerald-100'
                            : 'bg-amber-50 text-amber-700 border-amber-200 hover:bg-amber-100'
                        )}
                        title={
                          problem.isPublished !== false
                            ? 'Click to unpublish (hide from students)'
                            : 'Click to publish (show to students)'
                        }
                      >
                        <span
                          className={cn(
                            'h-1.5 w-1.5 rounded-full',
                            problem.isPublished !== false ? 'bg-emerald-500' : 'bg-amber-500'
                          )}
                        />
                        <span>{problem.isPublished !== false ? 'Published' : 'Draft'}</span>
                      </button>
                    </td>
                    <td className="px-4 py-3 text-right">
                      <div className="flex items-center justify-end gap-1">
                        <button
                          onClick={() => { setEditingProblem(problem); setShowModal(true); }}
                          className="p-1.5 rounded-lg hover:bg-indigo-50 text-gray-400 hover:text-indigo-600 transition-colors"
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

      {showBulkDeleteConfirm && (
        <ConfirmDialog
          isOpen
          onClose={() => setShowBulkDeleteConfirm(false)}
          onConfirm={confirmBulkDelete}
          title="Delete Selected Practice Problems"
          message={
            <p>
              Are you sure you want to delete <span className="font-semibold">{selectedProblemIds.length}</span> selected question(s)?
              This action cannot be undone.
            </p>
          }
          confirmLabel="Delete Selected"
          confirmingLabel="Deleting..."
          variant="danger"
        />
      )}
    </div>
  );
}
