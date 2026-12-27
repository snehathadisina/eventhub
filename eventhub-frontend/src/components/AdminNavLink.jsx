import { useEffect, useState } from 'react';
import { isCancel } from 'axios';
import { NavLink } from 'react-router-dom';
import api from '../api/client';
import useAuth from '../hooks/useAuth';

export default function AdminNavLink() {
  const { isAuthenticated } = useAuth();
  const [admin, setAdmin] = useState(false);

  useEffect(() => {
    if (!isAuthenticated) return undefined;
    const controller = new AbortController();
    api
      .get('/api/admin/me', { signal: controller.signal })
      .then(({ data }) => setAdmin(Boolean(data.admin)))
      .catch((err) => {
        if (!isCancel(err)) setAdmin(false);
      });
    return () => controller.abort();
  }, [isAuthenticated]);

  return isAuthenticated && admin ? <NavLink to="/admin/clubs">Club approvals</NavLink> : null;
}