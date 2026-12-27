import { useCallback, useEffect, useMemo, useState } from 'react';
import { isCancel } from 'axios';
import { googleLogout } from '@react-oauth/google';
import api from '../api/client';
import { clearSession, loadSession, saveSession } from '../api/session';
import { AuthContext } from './authContext';

export default function AuthProvider({ children }) {
  const [session, setSession] = useState(() => loadSession());
  const [adminCheck, setAdminCheck] = useState({ token: null, admin: false });

  // Ask the server whether this logged-in user is an admin
  useEffect(() => {
    if (!session?.token) return undefined;
    const controller = new AbortController();

    api
      .get('/api/admin/me', { signal: controller.signal })
      .then(({ data }) => setAdminCheck({ token: session.token, admin: data.admin === true }))
      .catch((err) => {
        if (!isCancel(err)) setAdminCheck({ token: session.token, admin: false });
      });

    return () => controller.abort();
  }, [session?.token]);

  // Worked out from the session, so nothing is set synchronously in an effect.
  // After logout the token no longer matches, so this becomes false straight away.
  const isAdmin = Boolean(session?.token) && adminCheck.token === session.token && adminCheck.admin;

  const startSession = useCallback((data) => {
    const next = {
      token: data.token,
      user: data.user,
      expiresAt: Date.now() + data.expiresInSeconds * 1000,
    };
    saveSession(next);
    setSession(next);
    return data.user;
  }, []);

  const login = useCallback(
    async (email, password) => {
      const { data } = await api.post('/api/auth/login', { email, password });
      return startSession(data);
    },
    [startSession],
  );

  const loginWithGoogle = useCallback(
    async (idToken) => {
      const { data } = await api.post('/api/auth/google', { idToken });
      return startSession(data);
    },
    [startSession],
  );

  const register = useCallback(
    async ({ name, email, password, role }) => {
      await api.post('/api/auth/register', { name, email, password, role });
      return login(email, password);
    },
    [login],
  );

  const logout = useCallback(() => {
    googleLogout(); // stops Google from silently signing the same person back in
    clearSession();
    setSession(null);
  }, []);

  const value = useMemo(
    () => ({
      user: session?.user ?? null,
      isAuthenticated: session !== null,
      isOrganizer: session?.user?.role === 'ORGANIZER',
      isAdmin,
      login,
      loginWithGoogle,
      register,
      logout,
    }),
    [session, isAdmin, login, loginWithGoogle, register, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}