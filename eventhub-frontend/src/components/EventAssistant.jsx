import { useEffect, useRef, useState } from 'react';
import { isCancel } from 'axios';
import api from '../api/client';
import { getErrorMessage } from '../api/errors';

const SUGGESTIONS = [
  'When does it start?',
  'How much are the tickets?',
  'Can I cancel my booking?',
  'What if the tickets sell out?',
];

export default function EventAssistant({ eventId }) {
  const [enabled, setEnabled] = useState(null); // null while we find out
  const [question, setQuestion] = useState('');
  const [items, setItems] = useState([]); // { id, question, answer?, error? }
  const [loading, setLoading] = useState(false);
  const counter = useRef(0);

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

  const ask = async (text) => {
    const trimmed = text.trim();
    if (trimmed.length < 3 || loading) return;

    counter.current += 1;
    const id = counter.current;
    setQuestion('');
    setLoading(true);
    setItems((prev) => [...prev, { id, question: trimmed }]);

    try {
      const { data } = await api.post(`/api/events/${eventId}/ask`, { question: trimmed });
      setItems((prev) => prev.map((item) => (item.id === id ? { ...item, answer: data.answer } : item)));
    } catch (err) {
      setItems((prev) =>
        prev.map((item) => (item.id === id ? { ...item, error: getErrorMessage(err) } : item)),
      );
    } finally {
      setLoading(false);
    }
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    ask(question);
  };

  return (
    <section className="assistant" aria-label="Ask about this event">
      <h2>Ask about this event</h2>
      <p className="ai-note">
        Answers come only from this event&apos;s details and EventHub&apos;s rules. AI can make
        mistakes, so check anything important with the organizer.
      </p>

      <div className="assistant-chips">
        {SUGGESTIONS.map((text) => (
          <button key={text} type="button" className="chip" onClick={() => ask(text)} disabled={loading}>
            {text}
          </button>
        ))}
      </div>

      <form className="assistant-form" onSubmit={handleSubmit}>
        <input
          value={question}
          onChange={(e) => setQuestion(e.target.value)}
          placeholder="Type your question"
          maxLength={300}
          aria-label="Your question"
        />
        <button type="submit" className="btn btn-primary" disabled={loading || question.trim().length < 3}>
          {loading ? 'Thinking...' : 'Ask'}
        </button>
      </form>

      <div className="qa" aria-live="polite">
        {items.map((item) => (
          <div key={item.id}>
            <div className="qa-question">{item.question}</div>
            {item.answer && <div className="qa-answer">{item.answer}</div>}
            {item.error && <div className="qa-error" role="alert">{item.error}</div>}
            {!item.answer && !item.error && <div className="ai-note">Thinking...</div>}
          </div>
        ))}
      </div>
    </section>
  );
}