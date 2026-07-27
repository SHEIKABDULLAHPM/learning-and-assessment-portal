import { useEffect, useRef, useCallback, useState } from 'react';
import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client';

/**
 * Reads the access_token cookie value.
 */
function getAccessTokenCookie() {
  if (typeof document === 'undefined') return null;
  const match = document.cookie.match(/(?:^|;\s*)access_token=([^;]*)/);
  return match ? decodeURIComponent(match[1]) : null;
}

/**
 * useWebSocket - manages a STOMP-over-SockJS connection.
 *
 * @param {Object}  options
 * @param {boolean} options.enabled          - whether to connect
 * @param {string}  options.url              - WebSocket endpoint override
 * @param {Array}   options.subscriptions    - [{ destination, callback }]
 * @returns {{ connected, publish }}
 */
export default function useWebSocket({ enabled = true, url, subscriptions = [] } = {}) {
  const envWsUrl = import.meta.env.VITE_WS_URL;
  const envApiBaseUrl = import.meta.env.VITE_API_BASE_URL;

  const deriveSockJsUrl = (apiBaseUrl) => {
    if (!apiBaseUrl) return null;
    if (apiBaseUrl.startsWith('/')) {
      return '/assessment/ws';
    }

    try {
      const parsed = new URL(apiBaseUrl);
      const origin = `${parsed.protocol}//${parsed.host}`;
      let path = parsed.pathname || '';
      path = path.replace(/\/+$/, '');
      if (path.endsWith('/api')) {
        path = path.slice(0, -4);
      }
      return `${origin}${path}/ws`;
    } catch {
      return null;
    }
  };

  const wsUrl = url ?? envWsUrl ?? deriveSockJsUrl(envApiBaseUrl) ?? '/assessment/ws';
  const clientRef = useRef(null);
  const [connected, setConnected] = useState(false);
  const subsRef = useRef(subscriptions);
  const stompSubsRef = useRef({});

  useEffect(() => {
    subsRef.current = subscriptions;
  }, [subscriptions]);

  const subscribeAll = useCallback((client, subs) => {
    subs.forEach(({ destination, callback }) => {
      const sub = client.subscribe(destination, (message) => {
        try {
          callback(JSON.parse(message.body));
        } catch {
          callback(message.body);
        }
      });
      stompSubsRef.current[destination] = sub;
    });
  }, []);

  const unsubscribeAll = useCallback(() => {
    Object.values(stompSubsRef.current).forEach((sub) => sub?.unsubscribe());
    stompSubsRef.current = {};
  }, []);

  const publish = useCallback((destination, body) => {
    if (clientRef.current?.connected) {
      clientRef.current.publish({
        destination,
        body: typeof body === 'string' ? body : JSON.stringify(body),
      });
    }
  }, []);

  useEffect(() => {
    if (!enabled) return;

    const token = getAccessTokenCookie();
    const connectHeaders = {};
    if (token) {
      connectHeaders['X-Access-Token'] = token;
    }

    const client = new Client({
      webSocketFactory: () => new SockJS(wsUrl),
      connectHeaders,
      reconnectDelay: 5000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        setConnected(true);
        const currentSubs = subsRef.current;
        if (currentSubs.length > 0) {
          subscribeAll(client, currentSubs);
        }
      },
      onDisconnect: () => {
        stompSubsRef.current = {};
        setConnected(false);
      },
      onStompError: (frame) => {
        console.error('STOMP error:', frame.headers?.message);
        stompSubsRef.current = {};
        setConnected(false);
      },
      onWebSocketClose: () => {
        stompSubsRef.current = {};
        setConnected(false);
      },
    });

    clientRef.current = client;
    client.activate();

    return () => {
      unsubscribeAll();
      client.deactivate();
      stompSubsRef.current = {};
      setConnected(false);
    };
  }, [enabled, wsUrl, subscribeAll, unsubscribeAll]);

  useEffect(() => {
    const client = clientRef.current;
    if (!client?.connected) {
      subsRef.current = subscriptions;
      return;
    }

    const prevDests = Object.keys(stompSubsRef.current);
    const newDests = subscriptions.map((s) => s.destination);

    const removed = prevDests.filter(
      (dest) => !newDests.includes(dest),
    );

    removed.forEach((dest) => {
      stompSubsRef.current[dest]?.unsubscribe();
      delete stompSubsRef.current[dest];
    });

    const added = subscriptions.filter(
      (s) => !prevDests.includes(s.destination),
    );

    subscribeAll(client, added);
  }, [subscriptions, subscribeAll]);

  return { connected, publish };
}