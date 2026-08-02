import { MonitorX } from "lucide-react";
import { useIsDesktop } from "../../hooks/useIsDesktop";

/**
 * Renders its children only on desktop/laptop devices and shows a friendly
 * full-screen blocker on mobile/tablet. Used to restrict the proctored
 * Assessment UI (webcam + screen share + fullscreen) to desktop computers.
 * When `pending` is true (UA not yet resolved) it renders nothing to avoid flashing
 * the exam before the device check runs.
 */
export default function DesktopOnlyGate({ children }) {
  const { isDesktop, ready } = useIsDesktop();

  if (!ready) return null;

  if (!isDesktop) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-100 p-6">
        <div className="w-full max-w-md rounded-2xl bg-white p-8 text-center shadow-lg ring-1 ring-slate-200">
          <div className="mx-auto mb-4 flex h-16 w-16 items-center justify-center rounded-2xl bg-indigo-100 text-indigo-600">
            <MonitorX className="h-8 w-8" />
          </div>
          <h1 className="text-xl font-bold text-slate-900">Desktop-only examination</h1>
          <p className="mt-2 text-sm text-slate-600">
            The secure assessment requires a webcam, screen sharing and full-screen
            mode, which are only supported on a desktop or laptop computer.
          </p>
          <p className="mt-4 rounded-xl bg-slate-100 px-4 py-3 text-sm font-medium text-slate-700">
            Please continue on a desktop or laptop to attempt this assessment.
          </p>
        </div>
      </div>
    );
  }

  return children;
}