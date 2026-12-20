import { io } from 'socket.io-client';

const fallbackSocketUrl = (() => {
  try {
    const apiBase = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api';
    const parsed = new URL(apiBase);
    return `${parsed.protocol}//${parsed.hostname}:9092`;
  } catch {
    return 'http://localhost:9092';
  }
})();

export const SOCKET_URL = (import.meta.env.VITE_SOCKET_URL || fallbackSocketUrl).replace(/\/+$/, '');

export function createSocketConnection(token) {
  return io(SOCKET_URL, {
    query: { token },
    auth: { token },
    transports: ['websocket', 'polling'],
    reconnection: true,
    reconnectionAttempts: Infinity,
    reconnectionDelay: 1500,
  });
}
