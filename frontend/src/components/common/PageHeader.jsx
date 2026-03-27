import { Link } from 'react-router-dom';
import { ArrowLeft } from 'lucide-react';

/**
 * Reusable page header with optional back link and right-side actions.
 * @param {string} title
 * @param {string} subtitle
 * @param {string} backTo - route path for the back link
 * @param {string} backLabel
 * @param {React.ReactNode} actions - buttons / controls rendered on the right
 * @param {React.ReactNode} children - extra content below the title row
 */
export default function PageHeader({
  title,
  subtitle,
  backTo,
  backLabel = 'Back',
  actions,
  children,
}) {
  return (
    <div className="mb-8">
      {backTo && (
        <Link
          to={backTo}
          className="inline-flex items-center text-sm text-gray-500 hover:text-gray-900 mb-4"
        >
          <ArrowLeft className="h-4 w-4 mr-1" /> {backLabel}
        </Link>
      )}
      <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-4">
        <div>
          <h1 className="text-3xl font-bold text-gray-900">{title}</h1>
          {subtitle && <p className="mt-1 text-gray-500">{subtitle}</p>}
        </div>
        {actions && <div className="flex gap-2 flex-wrap">{actions}</div>}
      </div>
      {children}
    </div>
  );
}
