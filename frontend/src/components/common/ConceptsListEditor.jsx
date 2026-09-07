import { useState } from 'react';
import { Plus, Trash2, ListChecks } from 'lucide-react';

function parseConcepts(raw) {
  if (!raw) return [];
  try {
    const arr = JSON.parse(raw);
    return Array.isArray(arr) ? arr.map((c) => String(c).trim()).filter(Boolean) : [];
  } catch {
    return [];
  }
}

export default function ConceptsListEditor({ value, onChange }) {
  const [items, setItems] = useState(() => parseConcepts(value));

  const commit = (next) => {
    setItems(next);
    onChange(JSON.stringify(next));
  };

  const updateItem = (idx, text) => {
    const next = items.slice();
    next[idx] = text;
    commit(next);
  };

  const addItem = () => commit([...items, '']);

  const removeItem = (idx) => {
    const next = items.filter((_, i) => i !== idx);
    commit(next);
  };

  return (
    <div>
      {/* Header */}
      <div className="flex items-center justify-between mb-3">
        <label className="flex items-center gap-1.5 text-sm font-medium text-gray-700">
          <ListChecks className="h-4 w-4 text-indigo-500" />
          Concepts List
        </label>
        <button
          type="button"
          onClick={addItem}
          className="inline-flex items-center gap-1 text-xs font-medium text-indigo-600 hover:text-indigo-800 transition-colors"
        >
          <Plus className="h-3.5 w-3.5" /> Add Concept
        </button>
      </div>

      {/* Items */}
      <div className="space-y-2.5">
        {items.length === 0 && (
          <div className="border border-dashed border-gray-200 rounded-xl px-4 py-4 text-center">
            <ListChecks className="h-6 w-6 mx-auto text-gray-300 mb-1.5" />
            <p className="text-xs text-gray-400">
              No concepts yet. Add the key topics covered in this level.
            </p>
          </div>
        )}

        {items.map((item, idx) => (
          <div
            key={idx}
            className="flex items-center gap-2.5 group"
          >
            {/* Number badge */}
            <span className="inline-flex items-center justify-center h-6 min-w-[1.5rem] rounded-full bg-indigo-50 text-indigo-600 text-[11px] font-semibold shrink-0">
              {idx + 1}
            </span>

            {/* Concept input */}
            <input
              value={item}
              onChange={(e) => updateItem(idx, e.target.value)}
              className="flex-1 min-w-0 border border-gray-200 rounded-xl px-3.5 py-2 text-sm focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-400 outline-none transition-all placeholder:text-gray-300"
              placeholder={`Concept ${idx + 1}`}
            />

            {/* Delete button */}
            <button
              type="button"
              onClick={() => removeItem(idx)}
              className="p-1.5 rounded-lg text-gray-300 hover:text-red-500 hover:bg-red-50 transition-colors shrink-0 opacity-60 group-hover:opacity-100"
              title="Remove concept"
            >
              <Trash2 className="h-3.5 w-3.5" />
            </button>
          </div>
        ))}
      </div>

      {/* Count */}
      {items.length > 0 && (
        <p className="mt-2 text-[11px] text-gray-400">
          {items.length} concept{items.length !== 1 ? 's' : ''} defined
        </p>
      )}
    </div>
  );
}
