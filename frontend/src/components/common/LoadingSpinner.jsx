<<<<<<< Updated upstream
import { createElement } from 'react';
import { Loader2 } from 'lucide-react';
import { cn } from '../../lib/utils';

/**
 * Reusable loading spinner with optional message.
 * @param {string} message - Text to display below the spinner
 * @param {string} className - Additional container classes
 * @param {React.ElementType} icon - Custom icon component (defaults to Loader2)
 * @param {string} size - 'sm' | 'md' | 'lg'
 */
export default function LoadingSpinner({
  message = 'Loading...',
  className,
  icon: Icon = Loader2,
  size = 'md',
}) {
  const sizes = {
    sm: 'h-6 w-6',
    md: 'h-8 w-8',
    lg: 'h-10 w-10',
  };

  return (
    <div className={cn('flex flex-col items-center justify-center', className)}>
      {createElement(Icon, { className: cn(sizes[size], 'text-blue-600 animate-pulse mb-3') })}
      {message && <p className="text-gray-500 text-sm">{message}</p>}
    </div>
  );
}
=======
import { createElement } from 'react';
import { Loader2 } from 'lucide-react';
import { cn } from '../../lib/utils';

/**
 * Reusable loading spinner with optional message.
 * @param {string} message - Text to display below the spinner
 * @param {string} className - Additional container classes
 * @param {React.ElementType} icon - Custom icon component (defaults to Loader2)
 * @param {string} size - 'sm' | 'md' | 'lg'
 */
export default function LoadingSpinner({
  message = 'Loading...',
  className,
  icon: Icon = Loader2,
  size = 'md',
}) {
  const sizes = {
    sm: 'h-6 w-6',
    md: 'h-8 w-8',
    lg: 'h-10 w-10',
  };

  return (
    <div className={cn('flex flex-col items-center justify-center', className)}>
      {createElement(Icon, { className: cn(sizes[size], 'text-blue-600 animate-pulse mb-3') })}
      {message && <p className="text-gray-500 text-sm">{message}</p>}
    </div>
  );
}
>>>>>>> Stashed changes
