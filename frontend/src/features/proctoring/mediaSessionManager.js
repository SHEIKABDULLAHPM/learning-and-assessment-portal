// ─── Singleton state ───────────────────────────────────────────
const state = {
  secureContext: false,
  support: {
    mediaDevices: false,
    webcam: false,
    screen: false,
    permissions: false,
  },
  webcam: { stream: null, status: 'idle', error: null, permission: 'prompt' },
  screen: { stream: null, status: 'idle', error: null },
};

const listeners = new Set();
let mediaSessionCounter = 0;

const isSecureRuntime = () => {
  if (typeof window === 'undefined') return true;
  return window.isSecureContext ||
    window.location.hostname === 'localhost' ||
    window.location.hostname === '127.0.0.1' ||
    window.location.hostname === '::1';
};

const updateState = (partial) => { Object.assign(state, partial); };
const updateStreamState = (kind, partial) => {
  state[kind] = { ...state[kind], ...partial };
  emitChange();
};

const hasLiveStream = (kind) => {
  const track = state[kind]?.stream?.getVideoTracks?.()?.find((t) => t.readyState === 'live');
  return !!track;
};

const emitChange = () => listeners.forEach((fn) => { try { fn(state); } catch { /* ignore */ } });

// ─── Detect support ────────────────────────────────────────────
(function detectSupport() {
  if (typeof navigator === 'undefined') {
    state.support.mediaDevices = false;
    return;
  }

  const md = navigator.mediaDevices;
  if (!md) {
    state.support.mediaDevices = false;
    return;
  }

  state.support.mediaDevices = true;
  state.secureContext = isSecureRuntime();
  state.support.webcam = typeof md.getUserMedia === 'function';
  state.support.screen = typeof md.getDisplayMedia === 'function';
  state.support.permissions = typeof navigator.permissions?.query === 'function';
})();

// ─── Track lifecycle (mute / unmute / ended) ───────────────────
// Use addEventListener (not the single-slot onended/onmute/onunmute props) so that
// other consumers (e.g. useProctoring) can attach their own handlers on the same
// track without clobbering this manager's lifecycle tracking.
const trackLifecycleCleanup = new WeakMap();

function bindTrackLifecycle(track, kind) {
  const handlers = [
    ['ended', () => {
      if (state[kind]?.stream) {
        state[kind].stream.getTracks().forEach((t) => t.stop());
      }
      updateStreamState(kind, {
        stream: null,
        status: 'ended',
        error: { code: 'TRACK_ENDED', message: `${kind} stream ended`, recoverable: true },
      });
    }],
    ['mute', () => updateStreamState(kind, { status: 'muted' })],
    ['unmute', () => updateStreamState(kind, { status: 'ready' })],
  ];
  for (const [type, handler] of handlers) track.addEventListener(type, handler);
  trackLifecycleCleanup.set(track, handlers);
}

function unbindTrackLifecycle(track) {
  const handlers = trackLifecycleCleanup.get(track);
  if (handlers) {
    for (const [type, handler] of handlers) track.removeEventListener(type, handler);
  }
  trackLifecycleCleanup.delete(track);
}

// ─── Stop stream helper ────────────────────────────────────────
function stopStream(kind) {
  const current = state[kind];
  if (current?.stream) {
    current.stream.getTracks().forEach((t) => {
      unbindTrackLifecycle(t);
      t.stop();
    });
  }
  updateStreamState(kind, { stream: null, status: 'idle', error: null });
}

// ─── Request helpers ───────────────────────────────────────────
function mapMediaError(kind, error) {
  const name = error?.name || 'UnknownError';
  const kindUpper = kind.toUpperCase();
  const defaults = {
    webcam: 'Camera',
    screen: 'Screen sharing',
  };
  const label = defaults[kind] || kind;

  const map = {
    NotAllowedError: { code: `${kindUpper}_DENIED`, permission: 'denied', recoverable: true, message: `${label} was denied. Allow permission and retry.` },
    PermissionDeniedError: { code: `${kindUpper}_DENIED`, permission: 'denied', recoverable: true, message: `${label} was denied. Allow permission and retry.` },
    NotFoundError: { code: `${kindUpper}_NOT_FOUND`, permission: 'prompt', recoverable: false, message: `No ${label.toLowerCase()} found.` },
    DevicesNotFoundError: { code: `${kindUpper}_NOT_FOUND`, permission: 'prompt', recoverable: false, message: `No ${label.toLowerCase()} found.` },
    NotReadableError: { code: `${kindUpper}_BUSY`, permission: 'granted', recoverable: true, message: `${label} is in use by another application.` },
    TrackStartError: { code: `${kindUpper}_BUSY`, permission: 'granted', recoverable: true, message: `${label} is in use by another application.` },
    OverconstrainedError: { code: `${kindUpper}_CONSTRAINT`, permission: 'prompt', recoverable: true, message: `${label} settings not supported.` },
    ConstraintNotSatisfiedError: { code: `${kindUpper}_CONSTRAINT`, permission: 'prompt', recoverable: true, message: `${label} settings not supported.` },
    AbortError: { code: `${kindUpper}_ABORTED`, permission: 'prompt', recoverable: true, message: `${label} was interrupted.` },
    InvalidStateError: { code: `${kindUpper}_INVALID_STATE`, permission: 'prompt', recoverable: true, message: `${label} not ready.` },
  };

  return map[name] || { code: `${kindUpper}_ERROR`, permission: 'prompt', recoverable: true, message: `${label} could not be started.` };
}

async function refreshPermission(kind) {
  if (!state.support.permissions || kind === 'screen') return state[kind].permission;
  try {
    const status = await navigator.permissions.query({ name: 'camera' });
    updateStreamState(kind, { permission: status.state });
    status.onchange = () => updateStreamState(kind, { permission: status.state });
    return status.state;
  } catch {
    return state[kind].permission;
  }
}

export async function requestWebcam({ withAudio = false } = {}) {
  updateState({ secureContext: isSecureRuntime() });
  if (!state.secureContext) {
    const err = { code: 'INSECURE_CONTEXT', permission: 'denied', recoverable: false, message: 'Camera requires HTTPS or localhost.' };
    updateStreamState('webcam', { status: 'error', error: err });
    return { ok: false, error: err };
  }
  if (!state.support.webcam) {
    const err = { code: 'WEBCAM_UNSUPPORTED', permission: 'denied', recoverable: false, message: 'Webcam not supported.' };
    updateStreamState('webcam', { status: 'error', error: err });
    return { ok: false, error: err };
  }

  await refreshPermission('webcam');
  if (hasLiveStream('webcam')) {
    updateStreamState('webcam', { status: 'ready', error: null });
    return { ok: true, stream: state.webcam.stream };
  }

  const videoConstraints = { facingMode: 'user', width: { ideal: 1280 }, height: { ideal: 720 }, frameRate: { ideal: 12 } };

  try {
    let stream;
    try {
      stream = await navigator.mediaDevices.getUserMedia({
        video: videoConstraints,
        // Only request the microphone when audio monitoring is actually enabled.
        ...(withAudio ? { audio: true } : {}),
      });
    } catch {
      // Fall back to video-only if the requested audio is denied/unavailable.
      stream = await navigator.mediaDevices.getUserMedia({ video: videoConstraints });
    }

    state.webcam.stream?.getTracks().forEach((t) => t.stop());
    const [track] = stream.getVideoTracks();
    if (track) bindTrackLifecycle(track, 'webcam');

    updateStreamState('webcam', { stream, status: 'ready', error: null });
    return { ok: true, stream };
  } catch (err) {
    const mapped = mapMediaError(err, 'webcam');
    updateStreamState('webcam', { status: 'error', error: mapped });
    return { ok: false, error: mapped };
  }
}

async function requestScreenShare() {
  updateState({ secureContext: isSecureRuntime() });
  if (!state.secureContext) {
    const err = { code: 'INSECURE_CONTEXT', permission: 'denied', recoverable: false, message: 'Screen sharing requires HTTPS or localhost.' };
    updateStreamState('screen', { status: 'error', error: err });
    return { ok: false, error: err };
  }
  if (!state.support.screen) {
    const err = { code: 'SCREEN_UNSUPPORTED', permission: 'denied', recoverable: false, message: 'Screen sharing not supported.' };
    updateStreamState('screen', { status: 'error', error: err });
    return { ok: false, error: err };
  }

  if (hasLiveStream('screen')) {
    updateStreamState('screen', { status: 'ready', error: null });
    return { ok: true, stream: state.screen.stream };
  }

  try {
    const stream = await navigator.mediaDevices.getDisplayMedia({
      video: { width: { ideal: 1440 }, height: { ideal: 900 }, frameRate: { ideal: 8 } },
      audio: false,
    });

    state.screen.stream?.getTracks().forEach((t) => t.stop());
    const [track] = stream.getVideoTracks();
    if (track) bindTrackLifecycle(track, 'screen');

    updateStreamState('screen', { stream, status: 'ready', error: null });
    return { ok: true, stream };
  } catch (err) {
    const mapped = mapMediaError(err, 'screen');
    updateStreamState('screen', { status: 'error', error: mapped });
    return { ok: false, error: mapped };
  }
}

// ─── Exports ───────────────────────────────────────────────────

export function subscribeToMediaSession(listener) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function getMediaSessionSnapshot() {
  return state;
}

export async function ensureCameraPermission() {
  return requestWebcam();
}

export async function ensureScreenPermission() {
  return requestScreenShare();
}

export function stopCameraStream() {
  stopStream('webcam');
}

export function stopScreenStream() {
  stopStream('screen');
}

export function releaseAllMediaStreams() {
  stopStream('webcam');
  stopStream('screen');
}

export function getMediaStreams() {
  return { webcam: state.webcam.stream, screen: state.screen.stream };
}
