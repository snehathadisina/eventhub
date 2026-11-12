import { useEffect, useState } from 'react';
import { isCancel } from 'axios';
import api from '../api/client';
import { getErrorMessage } from '../api/errors';

const EXAMPLES = [
  'cheap tech meetup this weekend in Hyderabad',
  'free events tomorrow',
  'music shows next week under 500',
];

export default function SmartSearchBar({ onApply }) {
  const [enabled, setEnabled] = useState(null); // null while we find out
  const [text, setText] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [summary, setSummary] = useState('');

  useEffect(() => {
    const controller = new AbortController();
    api
      .get('/api/ai/status', { signal: controller.signal })
      .then(({ data }) => setEnabled(Boolean(data.enabled)))
      .catch((err) => {
        if (!isCancel(err)) setEnabled(false);
      });
    return () => controller.abort();
  }, []);

  // No API key on the server, or still checking: show nothing
  if (!enabled) return null;

  const run = async (query) => {
    const trimmed = query.trim();
    if (trimmed.length < 3 || loading) return;
    setLoading(true);
    setError('');
    try {
      const { data } = await api.post('/api/ai/smart-search', { query: trimmed });
      setSummary(data.summary);
      onApply(data);
    } catch (err) {
      setSummary('');
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    run(text);
  };

  return (
    <section className="smart-search" aria-label="Smart search">
      <form className="smart-form" onSubmit={handleSubmit}>
        <input
          value={text}
          onChange={(e) => setText(e.target.value)}
          placeholder='Try: "cheap tech meetup this weekend in Hyderabad"'
          maxLength={200}
          aria-label="Describe the events you want"
        />
        <button type="submit" className="btn btn-primary" disabled={loading || text.trim().length < 3}>
          {loading ? 'Understanding...' : 'Smart search'}
        </button>
      </form>

      <div className="smart-chips">
        {EXAMPLES.map((example) => (
          <button key={example} type="button" className="chip" disabled={loading}
                  onClick={() => { setText(example); run(example); }}>
            {example}
          </button>
        ))}
      </div>

      {summary && (
        <p className="ai-note" aria-live="polite">
          Showing: {summary}. Change the filters below if it isn&apos;t quite right.
        </p>
      )}
      {error && <div className="alert-error" role="alert">{error}</div>}
    </section>
  );
}