import { useEffect, useRef, useCallback, useState } from 'react';
import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client';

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

  useEffect(() => {
    subsRef.current = subscriptions;
  }, [subscriptions]);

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

    const client = new Client({
      webSocketFactory: () => new SockJS(wsUrl),
      reconnectDelay: 5000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        setConnected(true);
        subsRef.current.forEach(({ destination, callback }) => {
          client.subscribe(destination, (message) => {
            try {
              callback(JSON.parse(message.body));
            } catch {
              callback(message.body);
            }
          });
        });
      },
      onDisconnect: () => setConnected(false),
      onStompError: (frame) => {
        console.error('STOMP error:', frame.headers?.message);
        setConnected(false);
      },
    });

    clientRef.current = client;
    client.activate();

    return () => {
      client.deactivate();
      setConnected(false);
    };
  }, [enabled, wsUrl]);

  return { connected, publish };
}