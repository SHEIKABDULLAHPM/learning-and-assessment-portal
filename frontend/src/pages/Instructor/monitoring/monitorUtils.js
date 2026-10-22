/**
 * Pure monitoring helpers shared by the Live Monitoring pages and the
 * useMonitorData hook. No components in this module — Fast Refresh requires
 * component files to export only components
 * (react-refresh/only-export-components), so these live here and are imported
 * back where needed.
 */

const REJOIN_BLOCK_REASONS = new Set([
  "TAB_SWITCH_DETECTED",
  "WINDOW_BLUR_DETECTED",
  "FULLSCREEN_EXIT_DETECTED",
  "MULTI_TAB_DETECTED",
  "UNLOAD_ATTEMPT_DETECTED",
  "BROWSER_CLOSED",
  "MANUAL_EXIT",
  "INACTIVITY_TIMEOUT",
  "SESSION_LEFT",
  "SCREEN_SHARE_ENDED",
  "SCREEN_TRACK_ENDED",
  "AI_VIOLATION_DETECTED",
  "AUDIO_VIOLATION_DETECTED",
  "CLIENT_VIOLATION_REPORTED",
]);

export function normalizeRiskValue(value, fallback = 0) {
  const parsed = Number(value);
  if (Number.isFinite(parsed)) return parsed;
  return fallback;
}

export function normalizeCountValue(value, fallback = 0) {
  const parsed = Number(value);
  if (Number.isFinite(parsed)) return parsed;
  return fallback;
}

export function isBlockedRejoinSession(session) {
  if (!session) return false;
  if (String(session.status || "").toUpperCase() === "BLOCKED") return true;
  if (
    String(session.status || "").toUpperCase() === "RECONNECTED" &&
    session.rejoinAllowed
  )
    return true;
  const reason = String(
    session?.terminationReason || session?.rejectionReason || session?.reason,
  );
  return REJOIN_BLOCK_REASONS.has(reason);
}

export function normalizeSessionPatch(patch = {}, previous = {}, { stripReadiness = true } = {}) {
  const safePatch = patch || {};
  const { webcamReady: _webcamReady, screenReady: _screenReady, ...stripped } = safePatch;
  // WebSocket patches carry sticky entity flags that must never overwrite the
  // polled frame-cache truth — strip them there. The initial REST load carries
  // the polled truth itself, so callers pass { stripReadiness: false } for it.
  const patchRest = stripReadiness ? stripped : safePatch;
  return {
    ...previous,
    ...patchRest,
    sessionId: patchRest.sessionId || previous.sessionId,
    riskScore: normalizeRiskValue(
      patchRest.riskScore,
      normalizeRiskValue(previous.riskScore, 0),
    ),
  };
}

export function normalizeSeverityLevel(severity) {
  const raw = String(severity || "").toUpperCase();
  if (raw === "CRITICAL" || raw === "HIGH") return "HIGH";
  if (raw === "MEDIUM") return "MEDIUM";
  return "LOW";
}

export function prettifyViolationType(type) {
  if (!type) return "Unknown";
  return String(type)
    .replace(/[_-]+/g, " ")
    .toLowerCase()
    .replace(/^\w/, (c) => c.toUpperCase());
}

/**
 * Human labels for the fields carried by a violation's `details` payload.
 * Anything not listed here still renders — with a de-camelised label — so a new
 * field is never silently dropped from the log.
 */
const DETAIL_FIELD_LABELS = {
  category: "category",
  pattern: "pattern",
  riskDelta: "risk",
  cumulativeRisk: "cumulative risk",
  tabSwitchCount: "tab switches",
  confidence: "confidence",
  durationMs: "duration",
  frameId: "frame",
  source: "source",
};

/** "tabSwitchCount" -> "tab switch count" */
function humaniseField(name) {
  return String(name)
    .replace(/([a-z0-9])([A-Z])/g, "$1 $2")
    .replace(/[_-]+/g, " ")
    .toLowerCase();
}

function formatDetailValue(value) {
  if (value === null || value === undefined) return null;
  if (typeof value === "object") {
    const text = JSON.stringify(value);
    return text.length > 120 ? `${text.slice(0, 120)}…` : text;
  }
  return String(value);
}

/**
 * Renders a violation's `details` WITHOUT dropping any of it.
 *
 * <p>An AI violation's details are a JSON payload (message, category, pattern,
 * riskDelta, cumulativeRisk, tabSwitchCount, …). Showing only the `message`
 * hid the risk arithmetic and the tab-switch count — the very numbers the
 * instructor reads the log for. The message is shown first, then every
 * remaining field on a second line. Plain-text details are returned as-is.
 */
export function formatEventDetails(details) {
  if (!details) return "—";
  try {
    const parsed = JSON.parse(details);
    if (parsed && typeof parsed === "object" && !Array.isArray(parsed)) {
      const { message, ...rest } = parsed;
      const parts = [];
      for (const [key, value] of Object.entries(rest)) {
        const formatted = formatDetailValue(value);
        if (formatted === null || formatted === "") continue;
        const label = DETAIL_FIELD_LABELS[key] || humaniseField(key);
        parts.push(`${label}: ${formatted}`);
      }
      const head = message ? String(message) : "";
      if (parts.length === 0) return head || details;
      return head ? `${head}\n${parts.join(" · ")}` : parts.join(" · ");
    }
    if (parsed?.message) return parsed.message;
  } catch {
    // details may be plain text
  }
  return details;
}

export function getRiskBorderColor(score) {
  if (score > 70) return "border-red-400 ring-2 ring-red-100";
  if (score > 40) return "border-yellow-400 ring-1 ring-yellow-100";
  return "border-gray-200";
}

export function getRiskTextColor(score) {
  if (score > 70) return "text-red-600";
  if (score > 40) return "text-yellow-600";
  return "text-green-600";
}

export function getCandidateStatus(session) {
  const risk = Number(session?.riskScore || 0);
  if (session?.flagged || risk > 70 || session?.latestViolationType)
    return "SUSPICIOUS";
  if (
    session?.status === "IN_PROGRESS" ||
    session?.status === "APPROVED" ||
    session?.status === "RECONNECTED"
  )
    return "ACTIVE";
  return session?.status || "UNKNOWN";
}
