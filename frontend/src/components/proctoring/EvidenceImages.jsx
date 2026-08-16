import { useState } from 'react';
import { Camera, Monitor, Maximize } from 'lucide-react';
import Modal from '../ui/Modal';
import { cn } from '../../lib/utils';

/**
 * Normalizes a single evidence value to a usable <img> src.
 * The webcam/screen capture pipeline stores raw base64 (canvas toDataURL
 * split, no MIME prefix); this re-adds it so the image renders. Values that
 * are already data URIs (or URLs) pass through untouched.
 */
export function toImageSrc(value) {
  if (!value) return null;
  if (value.startsWith('data:') || value.startsWith('http://') || value.startsWith('https://')) {
    return value;
  }
  return `data:image/jpeg;base64,${value}`;
}

export function parseScreenshotData(json) {
  if (!json) return null;
  try {
    const parsed = JSON.parse(json);
    if (typeof parsed === 'string') return { webcam: parsed };
    return parsed;
  } catch {
    return null;
  }
}

/**
 * Renders webcam + screen evidence screenshots captured at the moment a
 * proctoring violation was reported. Clicking a thumbnail opens a lightbox
 * for detailed inspection.
 *
 * @param {string} screenshotData – JSON string `{"webcam":..., "screen":...}`
 * @param {string} [layout]       – "stack" (tiles side by side) or "row"
 */
export default function EvidenceImages({ screenshotData, layout = 'stack' }) {
  const [lightbox, setLightbox] = useState(null);

  const evidence = parseScreenshotData(screenshotData);
  if (!evidence) return null;

  const webcam = toImageSrc(evidence.webcam);
  const screen = toImageSrc(evidence.screen);

  const tiles = [
    { key: 'webcam', label: 'Webcam', icon: Camera, src: webcam },
    { key: 'screen', label: 'Screen', icon: Monitor, src: screen },
  ].filter((t) => t.src);

  if (tiles.length === 0) return null;

  const gridClass = layout === 'row' ? 'flex flex-wrap gap-2' : 'grid grid-cols-1 sm:grid-cols-2 gap-2';

  return (
    <>
      <div className={cn('mt-2', gridClass)}>
        {tiles.map((tile) => (
          <button
            type="button"
            key={tile.key}
            onClick={() => setLightbox(tile.src)}
            className="group relative block w-full text-left rounded-lg overflow-hidden border border-gray-200 bg-slate-900 focus:outline-none focus:ring-2 focus:ring-indigo-500"
            aria-label={`View ${tile.label} screenshot`}
          >
            <img
              src={tile.src}
              alt={`${tile.label} capture at violation`}
              className="w-full h-32 object-contain bg-slate-900"
            />
            <span className="absolute top-0 left-0 flex items-center gap-1 px-2 py-1 text-[10px] font-semibold uppercase tracking-wide text-white bg-black/50 backdrop-blur-sm rounded-br-lg">
              <tile.icon className="h-3 w-3" />
              {tile.label}
            </span>
            <span className="absolute inset-0 flex items-center justify-center opacity-0 group-hover:opacity-100 transition-opacity">
              <span className="inline-flex items-center gap-1 text-xs font-medium text-white bg-black/60 px-2.5 py-1 rounded-full">
                <Maximize className="h-3.5 w-3.5" /> View
              </span>
            </span>
          </button>
        ))}
      </div>

      {lightbox && <EvidenceLightbox src={lightbox} onClose={() => setLightbox(null)} />}
    </>
  );
}

function EvidenceLightbox({ src, onClose }) {
  return (
    <Modal
      isOpen
      onClose={onClose}
      title="Violation Evidence"
      subtitle="Captured at the time the violation was reported"
      size="3xl"
      icon={Camera}
    >
      <div className="flex items-center justify-center rounded-xl overflow-hidden border border-gray-200 bg-slate-950">
        <img
          src={src}
          alt="Violation evidence"
          className="max-h-[60dvh] w-auto object-contain"
        />
      </div>
    </Modal>
  );
}