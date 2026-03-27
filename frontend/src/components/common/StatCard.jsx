<<<<<<< Updated upstream
import { createElement } from 'react';

/**
 * Reusable stat card for dashboards.
 * @param {string} label
 * @param {string|number} value
 * @param {React.ElementType} icon - Lucide icon component
 * @param {string} color - Tailwind bg class e.g. 'bg-blue-500'
 */
export default function StatCard({ label, value, icon: Icon, color = 'bg-blue-500' }) {
  return (
    <div className="bg-white rounded-xl shadow-sm border border-gray-200 p-6">
      <div className="flex items-center">
        <div className={`${color} p-3 rounded-lg`}>
          {createElement(Icon, { className: 'h-6 w-6 text-white' })}
        </div>
        <div className="ml-4">
          <p className="text-sm font-medium text-gray-500">{label}</p>
          <p className="text-2xl font-semibold text-gray-900">{value}</p>
        </div>
      </div>
    </div>
  );
}
=======
import { createElement } from 'react';

/**
 * Reusable stat card for dashboards.
 * @param {string} label
 * @param {string|number} value
 * @param {React.ElementType} icon - Lucide icon component
 * @param {string} color - Tailwind bg class e.g. 'bg-blue-500'
 */
export default function StatCard({ label, value, icon: Icon, color = 'bg-blue-500' }) {
  return (
    <div className="bg-white rounded-xl shadow-sm border border-gray-200 p-6">
      <div className="flex items-center">
        <div className={`${color} p-3 rounded-lg`}>
          {createElement(Icon, { className: 'h-6 w-6 text-white' })}
        </div>
        <div className="ml-4">
          <p className="text-sm font-medium text-gray-500">{label}</p>
          <p className="text-2xl font-semibold text-gray-900">{value}</p>
        </div>
      </div>
    </div>
  );
}
>>>>>>> Stashed changes
