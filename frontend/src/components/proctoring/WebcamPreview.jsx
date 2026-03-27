import { useRef, useEffect } from 'react';
import { Camera, CameraOff } from 'lucide-react';

/**
 * WebcamPreview
 *
 * Renders the live webcam feed during proctoring setup and monitors.
 * Pass `stream` (a `MediaStream`) to display the live video, or leave
 * it null to show a "camera unavailable" placeholder.
 *
 * @param {Object}  props
 * @param {MediaStream|null} props.stream   – live MediaStream from getUserMedia
 * @param {string}  [props.className]       – additional Tailwind classes
 * @param {boolean} [props.mirrored=true]   – mirror the video (natural selfie view)
 */
export default function WebcamPreview({ stream, className = '', mirrored = true }) {
  const videoRef = useRef(null);

  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;
    video.srcObject = stream ?? null;
  }, [stream]);

  if (!stream) {
    return (
      <div
        className={`flex flex-col items-center justify-center bg-gray-900 rounded-xl border border-gray-700 text-gray-500 ${className}`}
      >
        <CameraOff className="h-10 w-10 mb-2" />
        <p className="text-sm">Camera unavailable</p>
      </div>
    );
  }

  return (
    <div className={`relative rounded-xl overflow-hidden bg-black ${className}`}>
      <video
        ref={videoRef}
        autoPlay
        muted
        playsInline
        className={`w-full h-full object-cover ${mirrored ? 'scale-x-[-1]' : ''}`}
      />
      {/* Live indicator */}
      <span className="absolute top-2 left-2 flex items-center gap-1.5 px-2 py-1 bg-black/60 rounded-full text-xs text-white">
        <span className="h-2 w-2 rounded-full bg-red-500 animate-pulse" />
        <Camera className="h-3 w-3" />
        LIVE
      </span>
    </div>
  );
}
