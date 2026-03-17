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
