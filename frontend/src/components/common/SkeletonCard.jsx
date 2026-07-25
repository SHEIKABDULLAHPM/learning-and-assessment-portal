export function SkeletonLine({ width = 'w-full', className = '' }) {
  return <div className={`h-3 bg-gray-200 rounded animate-pulse ${width} ${className}`} />;
}

export function SkeletonCard({ lines = 3, className = '' }) {
  return (
    <div className={`bg-white rounded-xl shadow-sm border border-gray-200 p-6 ${className}`}>
      <div className="h-4 bg-gray-200 rounded w-1/3 animate-pulse mb-4" />
      {Array.from({ length: lines }).map((_, i) => (
        <SkeletonLine key={i} width={i % 2 === 0 ? 'w-full' : 'w-3/4'} className="mb-2" />
      ))}
    </div>
  );
}

export function SkeletonAvatar() {
  return (
    <div className="flex items-center gap-3">
      <div className="h-12 w-12 rounded-full bg-gray-200 animate-pulse" />
      <div className="flex-1">
        <div className="h-4 bg-gray-200 rounded w-1/2 animate-pulse mb-1" />
        <div className="h-3 bg-gray-200 rounded w-1/3 animate-pulse" />
      </div>
    </div>
  );
}

export function SkeletonStatsGrid({ count = 3 }) {
  return (
    <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
      {Array.from({ length: count }).map((_, i) => (
        <div key={i} className="bg-gray-50 rounded-lg p-4">
          <div className="h-8 w-8 bg-gray-200 rounded-lg animate-pulse mb-2" />
          <div className="h-6 bg-gray-200 rounded w-1/2 animate-pulse mb-1" />
          <div className="h-3 bg-gray-200 rounded w-2/3 animate-pulse" />
        </div>
      ))}
    </div>
  );
}
