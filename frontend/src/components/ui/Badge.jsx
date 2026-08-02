import { cn } from '../../lib/utils';

const variants = {
  indigo: 'bg-indigo-50 text-indigo-700 ring-1 ring-indigo-100',
  blue: 'bg-blue-50 text-blue-700 ring-1 ring-blue-100',
  green: 'bg-emerald-50 text-emerald-700 ring-1 ring-emerald-100',
  emerald: 'bg-emerald-50 text-emerald-700 ring-1 ring-emerald-100',
  orange: 'bg-orange-50 text-orange-700 ring-1 ring-orange-100',
  purple: 'bg-violet-50 text-violet-700 ring-1 ring-violet-100',
  red: 'bg-red-50 text-red-700 ring-1 ring-red-100',
  gray: 'bg-gray-100 text-gray-600 ring-1 ring-gray-200',
  yellow: 'bg-amber-50 text-amber-700 ring-1 ring-amber-100',
};

export default function Badge({ children, variant = 'indigo', className }) {
  return (
    <span
      className={cn(
        'inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium',
        variants[variant],
        className
      )}
    >
      {children}
    </span>
  );
}
