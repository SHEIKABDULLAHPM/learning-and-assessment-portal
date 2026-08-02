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
 * @param {'default'|'hero'} variant - 'hero' renders the indigo→violet gradient banner
 * @param {string} eyebrow - small uppercase label above the title (hero variant)
 * @param {React.ElementType} icon - Lucide icon displayed in the hero chip
 */
export default function PageHeader({
  title,
  subtitle,
  backTo,
  backLabel = 'Back',
  actions,
  children,
  variant = 'default',
  eyebrow,
  icon: Icon,
}) {
  if (variant === 'hero') {
    return (
      <div className="relative overflow-hidden rounded-2xl bg-gradient-to-r from-indigo-600 via-violet-600 to-purple-600 px-5 py-4 sm:px-6 sm:py-5 mb-6 text-white shadow-lg shadow-indigo-600/20">
        <div className="absolute -top-10 -right-10 h-40 w-40 rounded-full bg-white/10" />
        <div className="absolute -bottom-14 right-24 h-32 w-32 rounded-full bg-white/5" />
        <div className="absolute -top-16 -left-10 h-32 w-32 rounded-full bg-white/5" />
        <div className="relative">
          {backTo && (
            <Link
              to={backTo}
              className="inline-flex items-center text-sm font-medium text-indigo-100 hover:text-white mb-3 transition-colors"
            >
              <ArrowLeft className="h-4 w-4 mr-1.5" /> {backLabel}
            </Link>
          )}
          <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-4">
            <div className="flex items-center gap-3.5 min-w-0">
              {Icon && (
                <div className="h-10 w-10 shrink-0 rounded-lg bg-white/15 backdrop-blur-sm flex items-center justify-center ring-1 ring-white/20 shadow-inner">
                  <Icon className="h-5 w-5" />
                </div>
              )}
              <div className="min-w-0">
                {eyebrow && (
                  <p className="text-[11px] font-semibold uppercase tracking-widest text-indigo-200">{eyebrow}</p>
                )}
                <h1 className="mt-0.5 text-lg sm:text-2xl font-bold tracking-tight leading-tight">{title}</h1>
                {subtitle && <p className="mt-0.5 text-sm text-indigo-100/90 max-w-xl">{subtitle}</p>}
              </div>
            </div>
            {actions && <div className="flex gap-2.5 flex-wrap items-center shrink-0">{actions}</div>}
          </div>
          {children && <div className="relative mt-3.5 border-t border-white/10 pt-3.5">{children}</div>}
        </div>
      </div>
    );
  }

  return (
    <div className="mb-8">
      {backTo && (
        <Link
          to={backTo}
          className="inline-flex items-center text-sm font-medium text-gray-500 hover:text-indigo-600 mb-4 transition-colors"
        >
          <ArrowLeft className="h-4 w-4 mr-1.5" /> {backLabel}
        </Link>
      )}
      <div className="flex flex-col sm:flex-row justify-between items-start sm:items-center gap-4">
        <div>
          <h1 className="text-2xl sm:text-3xl font-bold text-gray-900 tracking-tight">{title}</h1>
          {subtitle && <p className="mt-1.5 text-gray-500">{subtitle}</p>}
        </div>
        {actions && <div className="flex gap-2 flex-wrap items-center">{actions}</div>}
      </div>
      {children}
    </div>
  );
}
