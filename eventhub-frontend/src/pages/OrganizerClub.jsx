import { useEffect, useState } from 'react';
import { isCancel } from 'axios';
import { Link } from 'react-router-dom';
import api from '../api/client';
import { getErrorMessage } from '../api/errors';
import usePageTitle from '../hooks/usePageTitle';

const STATUS_TEXT = {
  PENDING: 'Waiting for admin approval.',
  APPROVED: 'Approved. Your events show a Verified club badge.',
  REJECTED: 'Not approved. Update your details and save to submit again.',
};

export default function OrganizerClub() {
  usePageTitle('My club');
  const [loaded, setLoaded] = useState(false);
  const [club, setClub] = useState(null);
  const [form, setForm] = useState({ name: '', description: '' });
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    api
      .get('/api/organizer/club', { signal: controller.signal })
      .then(({ data }) => {
        setClub(data);
        setForm({ name: data.name, description: data.description ?? '' });
        setLoaded(true);
      })
      .catch((err) => {
        if (isCancel(err)) return;
        if (err.response?.status !== 404) setError(getErrorMessage(err));
        setLoaded(true);
      });
    return () => controller.abort();
  }, []);

  const handleChange = (e) => setForm({ ...form, [e.target.name]: e.target.value });

  const save = async (e) => {
    e.preventDefault();
    setError('');
    setSaving(true);
    try {
      const { data } = await api.put('/api/organizer/club', {
        name: form.name.trim(),
        description: form.description.trim() || null,
      });
      setClub(data);
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="container page">
      <Link to="/organizer/events" className="back-link">&larr; My events</Link>
      <h1>My club</h1>

      {!loaded && <p className="muted">Loading...</p>}

      {loaded && (
        <form className="form-card" onSubmit={save}>
          {club && (
            <div className={`club-status club-status-${club.status.toLowerCase()}`} role="status">
              {STATUS_TEXT[club.status]}
              {club.status === 'REJECTED' && club.decisionNote && <div>Reason: {club.decisionNote}</div>}
            </div>
          )}
          {error && <div className="alert-error" role="alert">{error}</div>}

          <div className="field">
            <label htmlFor="club-name">Club name *</label>
            <input id="club-name" name="name" type="text" minLength={3} maxLength={100}
                   value={form.name} onChange={handleChange} required />
          </div>
          <div className="field">
            <label htmlFor="club-description">About your club</label>
            <textarea id="club-description" name="description" rows={4} maxLength={1000}
                      value={form.description} onChange={handleChange} />
            <span className="hint">Changing the name or description sends the club for approval again.</span>
          </div>
          <button type="submit" className="btn btn-primary" disabled={saving}>
            {saving ? 'Saving...' : club ? 'Save changes' : 'Submit for approval'}
          </button>
        </form>
      )}
    </div>
  );
}