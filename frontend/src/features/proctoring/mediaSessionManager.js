const listeners = new Set();

const localhostHosts = new Set(['localhost', '127.0.0.1', '::1']);

function isSecureRuntime() {
  if (typeof window === 'undefined') {
    return true;
  }

  // Browsers require a secure context (HTTPS) for getUserMedia/getDisplayMedia.
  // localhost / 127.0.0.1 / ::1 are treated as secure even on HTTP.
  // LAN IPs (192.168.x.x, 10.x.x.x, etc.) require HTTPS — the browser itself
  // enforces this, so we only log a warning and let the native error surface.
  if (!window.isSecureContext && !localhostHosts.has(window.location.hostname)) {
    console.warn(
      '[mediaSession] Insecure context – camera/screen APIs require HTTPS. ' +
      'Access via localhost or a secure (HTTPS) connection.'
    );
  }

  return window.isSecureContext || localhostHosts.has(window.location.hostname);
}

function createStreamState(kind) {
  return {
    kind,
    stream: null,
    status: 'idle',
    permission: 'prompt',
    error: null,
    deviceLabel: '',
    lastUpdatedAt: Date.now(),
  };
}

let state = {
  secureContext: isSecureRuntime(),
  support: {
    mediaDevices: typeof navigator !== 'undefined' && !!navigator.mediaDevices,
    webcam:
      typeof navigator !== 'undefined' && !!navigator.mediaDevices?.getUserMedia,
    screen:
      typeof navigator !== 'undefined' && !!navigator.mediaDevices?.getDisplayMedia,
    permissions:
      typeof navigator !== 'undefined' && !!navigator.permissions?.query,
  },
  webcam: createStreamState('webcam'),
  screen: createStreamState('screen'),
};

function emitChange() {
  listeners.forEach((listener) => listener());
}

function updateState(patch) {
  state = {
    ...state,
    ...patch,
  };
  emitChange();
}

function updateStreamState(kind, patch) {
  updateState({
    [kind]: {
      ...state[kind],
      ...patch,
      lastUpdatedAt: Date.now(),
    },
  });
}

function getActiveTrack(stream) {
  return stream?.getVideoTracks?.().find((track) => track.readyState === 'live') ?? null;
}

function hasLiveStream(kind) {
  return !!getActiveTrack(state[kind].stream);
}

function stopStream(kind) {
  const stream = state[kind].stream;
  if (stream) {
    stream.getTracks().forEach((track) => track.stop());
  }

  updateStreamState(kind, {
    stream: null,
    status: 'idle',
    deviceLabel: '',
  });
}

function mapMediaError(kind, error) {
  const name = error?.name || 'UnknownError';

  switch (name) {
    case 'NotAllowedError':
    case 'PermissionDeniedError':
      return {
        code: `${kind.toUpperCase()}_DENIED`,
        permission: 'denied',
        recoverable: true,
        message:
          kind === 'screen'
            ? 'Screen sharing was denied. Choose a screen, window, or tab to continue.'
            : 'Camera access was denied. Allow camera permission and retry.',
      };
    case 'NotFoundError':
    case 'DevicesNotFoundError':
      return {
        code: `${kind.toUpperCase()}_NOT_FOUND`,
        permission: 'prompt',
        recoverable: false,
        message:
          kind === 'screen'
            ? 'No shareable display source is available in this browser.'
            : 'No camera was found. Connect a webcam and retry.',
      };
    case 'NotReadableError':
    case 'TrackStartError':
      return {
        code: `${kind.toUpperCase()}_BUSY`,
        permission: 'granted',
        recoverable: true,
        message:
          kind === 'screen'
            ? 'Screen capture is busy or blocked by another application.'
            : 'The camera is already in use by another application or device.',
      };
    case 'OverconstrainedError':
    case 'ConstraintNotSatisfiedError':
      return {
        code: `${kind.toUpperCase()}_CONSTRAINT`,
        permission: 'prompt',
        recoverable: true,
        message:
          kind === 'screen'
            ? 'The browser could not satisfy the screen-share capture settings.'
            : 'The requested camera settings are not supported on this device.',
      };
    case 'AbortError':
      return {
        code: `${kind.toUpperCase()}_ABORTED`,
        permission: 'prompt',
        recoverable: true,
        message:
          kind === 'screen'
            ? 'Screen sharing was interrupted before it could start.'
            : 'Camera startup was interrupted before it could begin.',
      };
    case 'InvalidStateError':
      return {
        code: `${kind.toUpperCase()}_INVALID_STATE`,
        permission: 'prompt',
        recoverable: true,
        message:
          kind === 'screen'
            ? 'Screen sharing must be started from an active browser interaction.'
            : 'The browser is not ready to start the camera yet.',
      };
    default:
      return {
        code: `${kind.toUpperCase()}_ERROR`,
        permission: 'prompt',
        recoverable: true,
        message:
          kind === 'screen'
            ? 'Screen sharing could not be started in this browser.'
            : 'Camera access could not be started in this browser.',
      };
  }
}

function bindTrackLifecycle(kind, stream) {
  stream.getTracks().forEach((track) => {
    track.onended = () => {
      if (state[kind].stream !== stream) {
        return;
      }

      updateStreamState(kind, {
        stream: null,
        status: 'ended',
        deviceLabel: '',
        error: {
          code: `${kind.toUpperCase()}_ENDED`,
          permission: kind === 'screen' ? 'prompt' : state[kind].permission,
          recoverable: true,
          message:
            kind === 'screen'
              ? 'Screen sharing stopped. Re-share your screen to continue the assessment.'
              : 'Camera stream stopped. Re-enable the camera to continue the assessment.',
        },
      });
    };

    track.onmute = () => {
      if (state[kind].stream !== stream) {
        return;
      }

      updateStreamState(kind, { status: 'muted' });
    };

    track.onunmute = () => {
      if (state[kind].stream !== stream) {
        return;
      }

      updateStreamState(kind, { status: 'ready', error: null });
    };
  });
}

async function refreshPermission(kind) {
  if (!state.support.permissions || kind === 'screen') {
    return state[kind].permission;
  }

  try {
    const status = await navigator.permissions.query({ name: 'camera' });
    updateStreamState(kind, { permission: status.state });
    status.onchange = () => updateStreamState(kind, { permission: status.state });
    return status.state;
  } catch {
    return state[kind].permission;
  }
}

async function requestWebcam() {
  updateState({ secureContext: isSecureRuntime() });
  if (!state.secureContext) {
    const error = {
      code: 'INSECURE_CONTEXT',
      permission: 'denied',
      recoverable: false,
      message: 'Camera access requires a secure context. Use HTTPS or localhost.',
    };
    updateStreamState('webcam', { status: 'error', error });
    return { ok: false, error };
  }

  if (!state.support.webcam) {
    const error = {
      code: 'WEBCAM_UNSUPPORTED',
      permission: 'denied',
      recoverable: false,
      message: 'This browser does not support webcam capture.',
    };
    updateStreamState('webcam', { status: 'error', error });
    return { ok: false, error };
  }

  await refreshPermission('webcam');
  if (hasLiveStream('webcam')) {
    updateStreamState('webcam', { status: 'ready', error: null });
    return { ok: true, stream: state.webcam.stream };
  }

  try {
    updateStreamState('webcam', { status: 'requesting', error: null });

    // Request with audio first — needed for ambient noise monitoring.
    // If audio is denied, fall back to video-only (audio monitor skips gracefully).
    let stream;
    try {
      stream = await navigator.mediaDevices.getUserMedia({
        video: {
          facingMode: 'user',
          width: { ideal: 1280, max: 1280 },
          height: { ideal: 720, max: 720 },
          frameRate: { ideal: 12, max: 15 },
        },
        audio: true,
      });
    } catch (audioErr) {
      // Audio denied or unavailable — attempt video-only
      stream = await navigator.mediaDevices.getUserMedia({
        video: {
          facingMode: 'user',
          width: { ideal: 1280, max: 1280 },
          height: { ideal: 720, max: 720 },
          frameRate: { ideal: 12, max: 15 },
        },
        audio: false,
      });
    }

    const track = getActiveTrack(stream);
    updateStreamState('webcam', {
      stream,
      status: 'ready',
      permission: 'granted',
      error: null,
      deviceLabel: track?.label || '',
    });
    bindTrackLifecycle('webcam', stream);
    return { ok: true, stream };
  } catch (error) {
    const mapped = mapMediaError('webcam', error);
    updateStreamState('webcam', {
      stream: null,
      status: 'error',
      permission: mapped.permission,
      error: mapped,
      deviceLabel: '',
    });
    return { ok: false, error: mapped };
  }
}

async function requestScreenShare() {
  updateState({ secureContext: isSecureRuntime() });
  if (!state.secureContext) {
    const error = {
      code: 'INSECURE_CONTEXT',
      permission: 'denied',
      recoverable: false,
      message: 'Screen sharing requires a secure context. Use HTTPS or localhost.',
    };
    updateStreamState('screen', { status: 'error', error });
    return { ok: false, error };
  }

  if (!state.support.screen) {
    const error = {
      code: 'SCREEN_UNSUPPORTED',
      permission: 'denied',
      recoverable: false,
      message: 'This browser does not support screen sharing.',
    };
    updateStreamState('screen', { status: 'error', error });
    return { ok: false, error };
  }

  if (hasLiveStream('screen')) {
    updateStreamState('screen', { status: 'ready', error: null });
    return { ok: true, stream: state.screen.stream };
  }

  try {
    updateStreamState('screen', { status: 'requesting', error: null });

    const stream = await navigator.mediaDevices.getDisplayMedia({
      video: {
        frameRate: { ideal: 8, max: 12 },
        width: { ideal: 1440, max: 1920 },
        height: { ideal: 900, max: 1080 },
        cursor: 'always',
      },
      audio: false,
    });

    const track = getActiveTrack(stream);
    updateStreamState('screen', {
      stream,
      status: 'ready',
      permission: 'granted',
      error: null,
      deviceLabel: track?.label || '',
    });
    bindTrackLifecycle('screen', stream);
    return { ok: true, stream };
  } catch (error) {
    const mapped = mapMediaError('screen', error);
    updateStreamState('screen', {
      stream: null,
      status: 'error',
      permission: mapped.permission,
      error: mapped,
      deviceLabel: '',
    });
    return { ok: false, error: mapped };
  }
}

function attachStreamToElement(element, stream) {
  if (!element || element.srcObject === stream) {
    return;
  }

  element.srcObject = stream ?? null;
}

function getSnapshot() {
  return state;
}

const onDeviceChange = () => {
  updateStreamState('webcam', {
    error: state.webcam.error,
  });
};

if (typeof navigator !== 'undefined' && navigator.mediaDevices?.addEventListener) {
  navigator.mediaDevices.addEventListener('devicechange', onDeviceChange);
}

export function subscribeToMediaSession(listener) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function getMediaSessionSnapshot() {
  return getSnapshot();
}

export async function ensureCameraPermission() {
  return requestWebcam();
}

export async function ensureScreenPermission() {
  return requestScreenShare();
}

export async function refreshCameraPermissionState() {
  return refreshPermission('webcam');
}

export function bindStream(element, kind) {
  attachStreamToElement(element, state[kind].stream);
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
  if (typeof navigator !== 'undefined' && navigator.mediaDevices?.removeEventListener) {
    navigator.mediaDevices.removeEventListener('devicechange', onDeviceChange);
  }
}

export function getMediaStreams() {
  return {
    webcam: state.webcam.stream,
    screen: state.screen.stream,
  };
}
