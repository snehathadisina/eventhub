import { useEffect, useState } from 'react';
import { isCancel } from 'axios';
import { Link } from 'react-router-dom';
import api from '../api/client';
import { getErrorMessage } from '../api/errors';
import usePageTitle from '../hooks/usePageTitle';

export default function Clubs() {
  usePageTitle('Clubs');
  const [result, setResult] = useState({ done: false, clubs: [], error: '' });

  useEffect(() => {
    const controller = new AbortController();
    api
      .get('/api/clubs', { signal: controller.signal })
      .then(({ data }) => setResult({ done: true, clubs: data, error: '' }))
      .catch((err) => {
        if (isCancel(err)) return;
        setResult({ done: true, clubs: [], error: getErrorMessage(err) });
      });
    return () => controller.abort();
  }, []);

  return (
    <div className="container page">
      <Link to="/" className="back-link">&larr; Upcoming events</Link>
      <h1>Verified clubs</h1>
      <p className="muted">Clubs approved by the EventHub team.</p>

      {!result.done && <p className="muted">Loading...</p>}
      {result.error && <div className="alert-error" role="alert">{result.error}</div>}
      {result.done && !result.error && result.clubs.length === 0 && <p className="muted">No clubs yet.</p>}

      <div className="club-grid">
        {result.clubs.map((club) => (
          <div key={club.id} className="club-card">
            <h3>{club.name}</h3>
            {club.description && <p className="detail-desc">{club.description}</p>}
          </div>
        ))}
      </div>
    </div>
  );
}