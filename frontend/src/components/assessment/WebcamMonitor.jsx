import { useEffect, useRef, useState } from 'react';
import { Camera, CameraOff } from 'lucide-react';

/**
 * WebcamMonitor – shows a small webcam preview during the secure assessment.
 * If the camera is unavailable it shows a warning but does not block the exam.
 */
export default function WebcamMonitor() {
  const videoRef = useRef(null);
  const [active, setActive] = useState(false);
  const [error, setError] = useState(false);

  useEffect(() => {
    let stream = null;

    const startCamera = async () => {
      try {
        stream = await navigator.mediaDevices.getUserMedia({ video: true, audio: false });
        if (videoRef.current) {
          videoRef.current.srcObject = stream;
          setActive(true);
        }
      } catch {
        setError(true);
      }
    };

    startCamera();

    return () => {
      if (stream) {
        stream.getTracks().forEach((track) => track.stop());
      }
    };
  }, []);

  return (
    <div className="relative">
      {active && !error ? (
        <div className="relative w-32 h-24 rounded-lg overflow-hidden border-2 border-green-500/50 shadow-lg">
          <video
            ref={videoRef}
            autoPlay
            muted
            playsInline
            className="w-full h-full object-cover scale-x-[-1]"
          />
          <div className="absolute top-1 left-1 flex items-center gap-1">
            <div className="w-2 h-2 bg-red-500 rounded-full animate-pulse" />
            <span className="text-[10px] text-white font-medium drop-shadow">REC</span>
          </div>
        </div>
      ) : (
        <div className="w-32 h-24 rounded-lg border-2 border-gray-600 bg-gray-800 flex flex-col items-center justify-center gap-1">
          {error ? (
            <>
              <CameraOff className="h-5 w-5 text-red-400" />
              <span className="text-[10px] text-red-400">Camera blocked</span>
            </>
          ) : (
            <>
              <Camera className="h-5 w-5 text-gray-500 animate-pulse" />
              <span className="text-[10px] text-gray-500">Starting…</span>
            </>
          )}
        </div>
      )}
    </div>
  );
}
