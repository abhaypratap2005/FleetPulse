import { useEffect, useRef, useState } from 'react';
import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client';
import { getAccessToken } from '../api/client';

const BASE_DELAY_MS = 1000;
const MAX_DELAY_MS = 30000;

export function useWebSocket({
  enabled,
  onVehicleUpdate,
  onDeliveryUpdate,
  onReconnectSnapshot,
}) {
  const [status, setStatus] = useState('DISCONNECTED');
  const [reconnectAttempt, setReconnectAttempt] = useState(0);
  const [nextRetryMs, setNextRetryMs] = useState(null);
  const [lastEventAt, setLastEventAt] = useState(null);

  const onVehicleRef = useRef(onVehicleUpdate);
  const onDeliveryRef = useRef(onDeliveryUpdate);
  const onSnapshotRef = useRef(onReconnectSnapshot);
  onVehicleRef.current = onVehicleUpdate;
  onDeliveryRef.current = onDeliveryUpdate;
  onSnapshotRef.current = onReconnectSnapshot;

  useEffect(() => {
    if (!enabled) {
      setStatus('DISCONNECTED');
      return;
    }

    let cancelled = false;
    let attempt = 0;
    let retryTimer = null;
    let activeClient = null;

    const connect = () => {
      if (cancelled) return;
      const token = getAccessToken();
      if (!token) {
        setStatus('DISCONNECTED');
        return;
      }

      setStatus(attempt === 0 ? 'CONNECTING' : 'RECONNECTING');

      const wsBase = import.meta.env.VITE_WS_URL ?? '/ws/live';
      const client = new Client({
        webSocketFactory: () => new SockJS(wsBase),
        connectHeaders: {
          Authorization: `Bearer ${token}`,
        },
        reconnectDelay: 0, // Managed manually for exponential backoff + snapshot refetch
        heartbeatIncoming: 10000,
        heartbeatOutgoing: 10000,
        onConnect: () => {
          if (cancelled) return;
          attempt = 0;
          setReconnectAttempt(0);
          setNextRetryMs(null);
          setStatus('CONNECTED');

          client.subscribe('/topic/vehicles', (msg) => {
            try {
              const payload = JSON.parse(msg.body);
              setLastEventAt(Date.now());
              onVehicleRef.current(payload);
            } catch {
              // ignore malformed payload
            }
          });

          client.subscribe('/topic/deliveries', (msg) => {
            try {
              const payload = JSON.parse(msg.body);
              setLastEventAt(Date.now());
              onDeliveryRef.current?.(payload);
            } catch {
              // ignore malformed payload
            }
          });

          // Resync full snapshot after every connect/reconnect
          onSnapshotRef.current?.();
        },
        onStompError: () => {
          scheduleReconnect();
        },
        onWebSocketClose: () => {
          scheduleReconnect();
        },
      });

      activeClient = client;
      client.activate();
    };

    const scheduleReconnect = () => {
      if (cancelled) return;
      if (activeClient) {
        try {
          void activeClient.deactivate();
        } catch {
          // ignore cleanup errors
        }
        activeClient = null;
      }
      if (retryTimer !== null) return;

      attempt += 1;
      const exp = Math.min(MAX_DELAY_MS, BASE_DELAY_MS * Math.pow(2, attempt - 1));
      const jitter = Math.floor(Math.random() * 400);
      const delay = Math.min(MAX_DELAY_MS, exp + jitter);

      setReconnectAttempt(attempt);
      setNextRetryMs(delay);
      setStatus('RECONNECTING');

      retryTimer = window.setTimeout(() => {
        retryTimer = null;
        connect();
      }, delay);
    };

    connect();

    return () => {
      cancelled = true;
      if (retryTimer !== null) {
        window.clearTimeout(retryTimer);
      }
      if (activeClient) {
        void activeClient.deactivate();
      }
    };
  }, [enabled]);

  return { status, reconnectAttempt, nextRetryMs, lastEventAt };
}
