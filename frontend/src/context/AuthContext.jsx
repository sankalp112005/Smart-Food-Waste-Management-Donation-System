import { createContext, useContext, useEffect, useState } from 'react';
import axiosClient, { TOKEN_STORAGE_KEY, USER_STORAGE_KEY } from '../api/axiosClient';
import { createSocketConnection } from '../api/socketClient';

const AuthContext = createContext(null);

export const ROLE_HOME = {
  ADMIN: '/admin',
  DONOR: '/donor',
  NGO: '/ngo',
};

function readStoredUser() {
  try {
    const raw = localStorage.getItem(USER_STORAGE_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function AuthProvider({ children }) {
  const [token, setToken] = useState(() => localStorage.getItem(TOKEN_STORAGE_KEY));
  const [user, setUser] = useState(readStoredUser);
  const [socket, setSocket] = useState(null);
  const [socketConnected, setSocketConnected] = useState(false);

  useEffect(() => {
    if (!token || !user) {
      setSocket(null);
      setSocketConnected(false);
      return;
    }

    const client = createSocketConnection(token);
    setSocket(client);

    const onConnect = () => setSocketConnected(true);
    const onDisconnect = () => setSocketConnected(false);

    client.on('connect', onConnect);
    client.on('disconnect', onDisconnect);

    return () => {
      client.off('connect', onConnect);
      client.off('disconnect', onDisconnect);
      client.disconnect();
      setSocketConnected(false);
      setSocket(null);
    };
  }, [token, user]);

  const persistAuth = (authData) => {
    const nextUser = {
      id: authData.id,
      name: authData.name,
      email: authData.email,
      role: authData.role,
    };
    localStorage.setItem(TOKEN_STORAGE_KEY, authData.token);
    localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(nextUser));
    setToken(authData.token);
    setUser(nextUser);
    return nextUser;
  };

  const login = async (credentials) => {
    const { data } = await axiosClient.post('/api/auth/login', credentials);
    return persistAuth(data);
  };

  const register = async (payload) => {
    const { data } = await axiosClient.post('/api/auth/register', payload);
    return persistAuth(data);
  };

  const logout = () => {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
    localStorage.removeItem(USER_STORAGE_KEY);
    setToken(null);
    setUser(null);
  };

  return (
    <AuthContext.Provider
      value={{
        token,
        user,
        socket,
        socketConnected,
        isAuthenticated: Boolean(token && user),
        login,
        register,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
