import { createElement } from 'react';
import { cn } from '../../lib/utils';

/**
 * Reusable stat card for dashboards.
 * @param {string} label
 * @param {string|number} value
 * @param {React.ElementType} icon - Lucide icon component
 * @param {string} color - Tailwind bg class e.g. 'bg-indigo-500'
 * @param {string} colorSoft - soft bg for the icon chip e.g. 'bg-indigo-50 text-indigo-600'
 * @param {React.ReactNode} footer - optional extra content below value
 */
export default function StatCard({ label, value, icon: Icon, color, colorSoft, footer, accent }) {
  const chipClass =
    colorSoft ||
    (color ? `bg-indigo-50 text-indigo-600` : 'bg-indigo-50 text-indigo-600');
  const accentClass =
    accent || (color ? `from-${color}` : 'from-indigo-500 to-violet-600');

  return (
    <div className="group relative bg-white rounded-2xl border border-gray-200 p-5 shadow-sm hover:shadow-md hover:-translate-y-0.5 transition-all duration-200 overflow-hidden">
      <div className={cn('absolute inset-x-0 top-0 h-0.5 bg-gradient-to-r', accentClass)} />
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="text-sm font-medium text-gray-500 truncate">{label}</p>
          <p className="mt-2 text-3xl font-bold text-gray-900 tracking-tight">{value}</p>
          {footer && <div className="mt-2">{footer}</div>}
        </div>
        {Icon && (
          <div className={cn('h-11 w-11 rounded-xl flex items-center justify-center shrink-0 transition-transform group-hover:scale-105', chipClass)}>
            {createElement(Icon, { className: 'h-5 w-5' })}
          </div>
        )}
      </div>
    </div>
  );
}
