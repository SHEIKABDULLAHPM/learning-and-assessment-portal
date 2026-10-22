import { useState, useEffect } from "react";
import { getLatestFrame } from "../../../features/proctoring/proctoringService";

/**
 * Live frame polling hook. Lives in its own module because Fast Refresh
 * requires component files to export only components
 * (react-refresh/only-export-components) — keeping it beside CompactStat
 * would flag that file.
 */
export function useLiveFrames(sessionId, active) {
  const [frames, setFrames] = useState({ webcam: null, screen: null });
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!sessionId || !active) return undefined;

    let cancelled = false;
    setLoading(true);
    const load = async () => {
      try {
        const data = await getLatestFrame(sessionId);
        if (cancelled || !data) return;
        const prefix = "data:image/jpeg;base64,";
        // Backend sends the webcam frame as `frame` (screen as `screenFrame`);
        // accept the legacy `webcamFrame` key too so either shape renders.
        const webcamRaw = data.webcamFrame ?? data.frame;
        setFrames((prev) => ({
          webcam:
            webcamRaw != null
              ? prefix + webcamRaw
              : prev.webcam,
          screen:
            data.screenFrame != null
              ? prefix + data.screenFrame
              : prev.screen,
        }));
      } catch {
        // frame may not exist yet
      } finally {
        if (!cancelled) setLoading(false);
      }
    };

    load();
    const interval = setInterval(load, 2000);
    return () => {
      cancelled = true;
      clearInterval(interval);
    };
  }, [sessionId, active]);

  return { webcamFrame: frames.webcam, screenFrame: frames.screen, loading };
}
