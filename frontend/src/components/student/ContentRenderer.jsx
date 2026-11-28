import { File, FileText, Presentation, Maximize2, Minimize2 } from 'lucide-react';
import YouTubeEmbed from '../ui/YouTubeEmbed';
import { getGoogleDriveEmbedUrl } from '../../lib/utils';

/**
 * Renders lesson content based on type (VIDEO / PDF / TEXT / SLIDE).
 * Supports Fullscreen mode overlay toggle.
 */
export default function ContentRenderer({ lesson, isFullscreen = false, onToggleFullscreen }) {
  if (lesson.contentType === 'VIDEO') {
    return (
      <div className="relative flex items-center justify-center h-full w-full bg-black group p-0 sm:p-2 overflow-hidden">
        <div className="w-full max-w-full aspect-video max-h-full relative flex items-center justify-center">
          <YouTubeEmbed url={lesson.videoPath} title={lesson.title} className="w-full h-full" />
        </div>
        {onToggleFullscreen && (
          <button
            type="button"
            onClick={onToggleFullscreen}
            className="absolute top-4 right-4 z-40 p-2.5 rounded-xl bg-slate-900/85 hover:bg-slate-900 text-white backdrop-blur-md border border-slate-700/60 shadow-xl transition-all hover:scale-105 opacity-90 hover:opacity-100 flex items-center gap-1.5 text-xs font-semibold"
            title={isFullscreen ? "Exit Fullscreen (Esc)" : "Fullscreen Video Mode"}
          >
            {isFullscreen ? (
              <>
                <Minimize2 className="h-4 w-4 text-indigo-400" />
                <span className="hidden sm:inline">Exit Fullscreen</span>
              </>
            ) : (
              <>
                <Maximize2 className="h-4 w-4 text-indigo-400" />
                <span className="hidden sm:inline">Fullscreen Video</span>
              </>
            )}
          </button>
        )}
      </div>
    );
  }

  if (lesson.contentType === 'PDF') {
    const embedUrl = getGoogleDriveEmbedUrl(lesson.pdfPath);
    if (embedUrl) {
      return (
        <div className="relative w-full h-full bg-white group flex flex-col min-h-0 overflow-hidden">
          <iframe
            src={embedUrl}
            className="w-full flex-1 min-h-0 bg-white border-0"
            title="PDF Viewer"
            allow="autoplay; fullscreen"
            allowFullScreen
          />
          <div className="sm:hidden px-3 py-2 bg-slate-100 border-t border-slate-200 flex items-center justify-between text-xs text-slate-600 shrink-0">
            <span>Viewing document</span>
            <a
              href={lesson.pdfPath}
              target="_blank"
              rel="noopener noreferrer"
              className="font-semibold text-indigo-600 hover:text-indigo-800"
            >
              Open in Drive &rarr;
            </a>
          </div>
          {onToggleFullscreen && (
            <button
              type="button"
              onClick={onToggleFullscreen}
              className="absolute top-4 right-4 z-40 p-2.5 rounded-xl bg-slate-900/85 hover:bg-slate-900 text-white backdrop-blur-md border border-slate-700/60 shadow-xl transition-all hover:scale-105 opacity-90 hover:opacity-100 flex items-center gap-1.5 text-xs font-semibold"
              title={isFullscreen ? "Exit Fullscreen (Esc)" : "Fullscreen Mode"}
            >
              {isFullscreen ? <Minimize2 className="h-4 w-4 text-indigo-400" /> : <Maximize2 className="h-4 w-4 text-indigo-400" />}
            </button>
          )}
        </div>
      );
    }
    return (
      <div className="flex flex-col items-center justify-center h-full text-slate-300 gap-4">
        <div className="h-16 w-16 rounded-2xl bg-slate-800 flex items-center justify-center">
          <File className="h-8 w-8 text-slate-500" />
        </div>
        <p className="text-sm text-slate-400">This document is hosted externally.</p>
        <a
          href={lesson.pdfPath}
          target="_blank"
          rel="noopener noreferrer"
          className="inline-flex items-center px-5 py-2.5 bg-indigo-600 text-white rounded-lg hover:bg-indigo-700 text-sm font-medium shadow-md shadow-indigo-600/20 transition-colors"
        >
          Open in Google Drive
        </a>
      </div>
    );
  }

  if (lesson.contentType === 'TEXT') {
    return (
      <div className="relative h-full overflow-y-auto bg-slate-950 p-6 sm:p-10">
        {onToggleFullscreen && (
          <button
            type="button"
            onClick={onToggleFullscreen}
            className="absolute top-4 right-4 z-40 p-2.5 rounded-xl bg-slate-900/85 hover:bg-slate-900 text-white backdrop-blur-md border border-slate-700/60 shadow-xl transition-all hover:scale-105 opacity-90 hover:opacity-100 flex items-center gap-1.5 text-xs font-semibold"
            title={isFullscreen ? "Exit Fullscreen (Esc)" : "Fullscreen Reader Mode"}
          >
            {isFullscreen ? <Minimize2 className="h-4 w-4 text-indigo-400" /> : <Maximize2 className="h-4 w-4 text-indigo-400" />}
          </button>
        )}
        <div className="bg-slate-900 border border-slate-800 shadow-2xl rounded-2xl max-w-4xl mx-auto p-8 sm:p-10 min-h-[60vh] animate-fadeIn text-slate-200">
          <div className="flex items-center gap-3 mb-6 pb-5 border-b border-slate-800">
            <div className="h-10 w-10 rounded-xl bg-indigo-500/10 border border-indigo-500/20 flex items-center justify-center shrink-0">
              <FileText className="h-5 w-5 text-indigo-400" />
            </div>
            <div>
              <h1 className="text-2xl font-bold text-white leading-tight">{lesson.title}</h1>
              <p className="text-sm text-slate-400 mt-0.5">Lesson Notes</p>
            </div>
          </div>
          <div className="prose prose-invert max-w-none text-slate-300 leading-relaxed whitespace-pre-wrap text-[15px]">
            {lesson.textContent}
          </div>
        </div>
      </div>
    );
  }

  if (lesson.contentType === 'SLIDE' || lesson.contentType === 'SLIDES') {
    const slideUrl = lesson.pdfPath || lesson.videoPath;
    const embedUrl = slideUrl ? getGoogleDriveEmbedUrl(slideUrl) : null;

    if (embedUrl) {
      return (
        <div className="relative w-full h-full bg-slate-900 border-0 group flex flex-col min-h-0 overflow-hidden">
          <iframe
            src={embedUrl}
            className="w-full flex-1 min-h-0 bg-slate-900 border-0"
            title="Slide Presentation"
            allow="autoplay; fullscreen"
            allowFullScreen
          />
          <div className="sm:hidden px-3 py-2 bg-slate-800 border-t border-slate-700 flex items-center justify-between text-xs text-slate-300 shrink-0">
            <span>Viewing presentation</span>
            <a
              href={slideUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="font-semibold text-amber-400 hover:text-amber-300"
            >
              Open in Drive &rarr;
            </a>
          </div>
          {onToggleFullscreen && (
            <button
              type="button"
              onClick={onToggleFullscreen}
              className="absolute top-4 right-4 z-40 p-2.5 rounded-xl bg-slate-900/85 hover:bg-slate-900 text-white backdrop-blur-md border border-slate-700/60 shadow-xl transition-all hover:scale-105 opacity-90 hover:opacity-100 flex items-center gap-1.5 text-xs font-semibold"
              title={isFullscreen ? "Exit Fullscreen (Esc)" : "Fullscreen Presentation Mode"}
            >
              {isFullscreen ? <Minimize2 className="h-4 w-4 text-amber-400" /> : <Maximize2 className="h-4 w-4 text-amber-400" />}
            </button>
          )}
        </div>
      );
    }

    return (
      <div className="relative h-full overflow-y-auto bg-slate-950 p-6 sm:p-10 flex flex-col items-center justify-center">
        {onToggleFullscreen && (
          <button
            type="button"
            onClick={onToggleFullscreen}
            className="absolute top-4 right-4 z-40 p-2.5 rounded-xl bg-slate-900/85 hover:bg-slate-900 text-white backdrop-blur-md border border-slate-700/60 shadow-xl transition-all hover:scale-105 opacity-90 hover:opacity-100 flex items-center gap-1.5 text-xs font-semibold"
            title={isFullscreen ? "Exit Fullscreen (Esc)" : "Fullscreen Presentation Mode"}
          >
            {isFullscreen ? <Minimize2 className="h-4 w-4 text-amber-400" /> : <Maximize2 className="h-4 w-4 text-amber-400" />}
          </button>
        )}
        <div className="bg-slate-900 border border-slate-800 rounded-2xl max-w-4xl w-full p-8 sm:p-12 text-center shadow-2xl animate-fadeIn">
          <div className="h-16 w-16 rounded-2xl bg-amber-500/10 border border-amber-500/20 flex items-center justify-center mx-auto mb-6 text-amber-400">
            <Presentation className="h-8 w-8" />
          </div>
          <h1 className="text-2xl font-bold text-white mb-3">{lesson.title}</h1>
          <p className="text-sm text-slate-400 mb-8 max-w-xl mx-auto">
            {lesson.textContent || 'Interactive Slide Deck / Presentation Material'}
          </p>
          {slideUrl && (
            <a
              href={slideUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex items-center px-6 py-3 bg-amber-600 hover:bg-amber-500 text-white rounded-xl text-sm font-bold shadow-lg shadow-amber-600/20 transition-all gap-2"
            >
              Open Presentation Slides →
            </a>
          )}
        </div>
      </div>
    );
  }

  return (
    <div className="flex items-center justify-center h-full text-gray-400">
      Unsupported content type
    </div>
  );
}
