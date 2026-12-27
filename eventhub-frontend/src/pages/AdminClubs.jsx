import { useEffect, useState } from 'react';
import { isCancel } from 'axios';
import { Link } from 'react-router-dom';
import api from '../api/client';
import { getErrorMessage } from '../api/errors';
import useAuth from '../hooks/useAuth';
import usePageTitle from '../hooks/usePageTitle';
import { formatDateTime } from '../utils/format';

const TABS = ['PENDING', 'APPROVED', 'REJECTED'];

export default function AdminClubs() {
  usePageTitle('Admin: clubs');
  const { isAuthenticated } = useAuth();
  const [admin, setAdmin] = useState(null); // null while we find out
  const [tab, setTab] = useState('PENDING');
  const [refresh, setRefresh] = useState(0);
  const [list, setList] = useState({ key: null, items: [], error: '' });
  const [rejecting, setRejecting] = useState(null);
  const [note, setNote] = useState('');
  const [error, setError] = useState('');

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

  const key = `${tab}:${refresh}`;
  useEffect(() => {
    if (!admin) return undefined;
    const controller = new AbortController();
    api
      .get('/api/admin/clubs', { params: { status: tab }, signal: controller.signal })
      .then(({ data }) => setList({ key, items: data, error: '' }))
      .catch((err) => {
        if (isCancel(err)) return;
        setList({ key, items: [], error: getErrorMessage(err) });
      });
    return () => controller.abort();
  }, [admin, tab, key]);

  const decide = async (id, action, body) => {
    setError('');
    try {
      await api.post(`/api/admin/clubs/${id}/${action}`, body);
      setRejecting(null);
      setNote('');
      setRefresh((k) => k + 1);
    } catch (err) {
      setError(getErrorMessage(err));
    }
  };

  if (!isAuthenticated) {
    return (
      <div className="container page">
        <h1>Admin</h1>
        <p className="muted"><Link to="/login">Log in</Link> to continue.</p>
      </div>
    );
  }
  if (admin === null) {
    return <div className="container page"><p className="muted">Loading...</p></div>;
  }
  if (!admin) {
    return (
      <div className="container page">
        <h1>Admin</h1>
        <p className="muted">You don&apos;t have access to this page.</p>
      </div>
    );
  }

  const loading = list.key !== key;

  return (
    <div className="container page">
      <h1>Club approvals</h1>

      <div className="admin-tabs" role="tablist">
        {TABS.map((t) => (
          <button key={t} type="button" role="tab" aria-selected={tab === t}
                  className={`chip${tab === t ? ' chip-active' : ''}`} onClick={() => setTab(t)}>
            {t.charAt(0) + t.slice(1).toLowerCase()}
          </button>
        ))}
      </div>

      {error && <div className="alert-error" role="alert">{error}</div>}
      {loading && <p className="muted">Loading...</p>}
      {!loading && list.error && <div className="alert-error" role="alert">{list.error}</div>}
      {!loading && !list.error && list.items.length === 0 && <p className="muted">Nothing here.</p>}

      <div className="club-grid">
        {list.items.map((club) => (
          <div key={club.id} className="club-card">
            <h3>{club.name}</h3>
            <div className="muted">By {club.ownerName} · {formatDateTime(club.createdAt)}</div>
            {club.description && <p className="detail-desc">{club.description}</p>}
            {club.decisionNote && <p className="muted">Reason: {club.decisionNote}</p>}

            {rejecting === club.id ? (
              <div className="reject-box">
                <input value={note} onChange={(e) => setNote(e.target.value)} maxLength={300}
                       placeholder="Reason for the organizer" aria-label="Reason" />
                <button type="button" className="btn btn-primary btn-small" disabled={note.trim().length < 3}
                        onClick={() => decide(club.id, 'reject', { note: note.trim() })}>
                  Confirm reject
                </button>
                <button type="button" className="btn btn-outline btn-small" onClick={() => setRejecting(null)}>
                  Cancel
                </button>
              </div>
            ) : (
              <div className="ai-actions">
                {club.status !== 'APPROVED' && (
                  <button type="button" className="btn btn-primary btn-small"
                          onClick={() => decide(club.id, 'approve')}>
                    Approve
                  </button>
                )}
                {club.status !== 'REJECTED' && (
                  <button type="button" className="btn btn-outline btn-small"
                          onClick={() => { setRejecting(club.id); setNote(''); }}>
                    {club.status === 'APPROVED' ? 'Revoke' : 'Reject'}
                  </button>
                )}
              </div>
            )}
          </div>
        ))}
      </div>
    </div>
  );
}