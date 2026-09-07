import { useState, useEffect, useRef } from "react";
import { getLatestFrame } from "../../../features/proctoring/proctoringService";

// ── Live frame polling hook ──────────────────────────────────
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
        setFrames((prev) => ({
          webcam:
            data.webcamFrame != null
              ? prefix + data.webcamFrame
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

// ── Compact stat badge ───────────────────────────────────────
export function CompactStat({ icon: Icon, label, value, tone }) {
  const tones = {
    indigo: "text-indigo-600 bg-indigo-50 ring-indigo-200",
    blue: "text-blue-600 bg-blue-50 ring-blue-200",
    red: "text-red-600 bg-red-50 ring-red-200",
    amber: "text-amber-600 bg-amber-50 ring-amber-200",
    emerald: "text-emerald-600 bg-emerald-50 ring-emerald-200",
  };
  return (
    <div
      className={`inline-flex items-center gap-2 rounded-xl px-3 py-2 text-xs font-medium ring-1 ring-inset ${tones[tone] || tones.indigo}`}
    >
      <Icon className="h-3.5 w-3.5" />
      <span className="text-gray-600">{label}</span>
      <span className="font-bold">{value}</span>
    </div>
  );
}
