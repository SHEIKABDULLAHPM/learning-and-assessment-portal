import { Component } from 'react';

export default class ErrorBoundary extends Component {
  constructor(props) {
    super(props);
    this.state = { hasError: false, error: null };
  }

  static getDerivedStateFromError(error) {
    return { hasError: true, error };
  }

  componentDidCatch(error, info) {
    const msg = String(error?.message || '');
    const isChunkError =
      msg.includes('dynamically imported module') ||
      msg.includes('Loading chunk') ||
      msg.includes('ChunkLoadError');
    if (isChunkError && typeof window !== 'undefined') {
      try {
        const key = 'chunk-reload-attempted';
        if (!sessionStorage.getItem(key)) {
          sessionStorage.setItem(key, '1');
          window.location.reload();
          return;
        }
        sessionStorage.removeItem(key);
      } catch { /* ignore storage errors */ }
    }
    if (this.props.onError) {
      this.props.onError(error, info);
    } else {
      // Fallback to console to avoid silent blank screens.
      console.error('UI ErrorBoundary caught an error:', error, info);
    }
  }

  render() {
    const { hasError, error } = this.state;
    const { fallback } = this.props;

    if (!hasError) {
      return this.props.children;
    }

    if (typeof fallback === 'function') {
      return fallback({ error });
    }

    return fallback ?? null;
  }
}
