import { useEffect, useState } from 'react';
import { isCancel } from 'axios';
import { Link } from 'react-router-dom';
import api from '../api/client';
import { getErrorMessage } from '../api/errors';
import { CommentIcon, PinIcon, ThumbUpIcon } from '../components/Icons';
import Pagination from '../components/Pagination';
import usePageTitle from '../hooks/usePageTitle';
import { formatDateTime } from '../utils/format';
import { imageSrc } from '../utils/image';

function PastCard({ item }) {
  const { event, likes, comments } = item;
  const [broken, setBroken] = useState(false);
  const start = new Date(event.startTime);
  const day = start.getDate();
  const month = start.toLocaleString('en-IN', { month: 'short' });
  const place = [event.venue, event.city].filter(Boolean).join(', ');

  return (
    <Link to={`/past-events/${event.id}`} className="pe-card">
      <div className="pe-cover">
        {/* {event.imageUrl ? (
          <img src={event.imageUrl} alt="" loading="lazy" />
        ) : ( */}
        {event.imageUrl && !broken ? (
          <img src={imageSrc(event.imageUrl)} alt="" loading="lazy" onError={() => setBroken(true)} />
        ) : (
          <span className="pe-cover-initial" aria-hidden="true">
            {event.title.trim().charAt(0).toUpperCase()}
          </span>
        )}
        <div className="pe-date">
          <span>{day}</span>
          <small>{month}</small>
        </div>
        {event.category && <span className="pe-tag">{event.category}</span>}
      </div>

      <div className="pe-body">
        <h3 className="pe-title">{event.title}</h3>
        {place && (
          <p className="pe-meta"><PinIcon /> {place}</p>
        )}
        <p className="pe-meta">{formatDateTime(event.startTime)}</p>
      </div>

      <div className="pe-foot">
        <span className="pe-stats">
          <span title="Likes"><ThumbUpIcon /> {likes}</span>
          <span title="Comments"><CommentIcon /> {comments}</span>
        </span>
        <span className="pe-link">View photos &rarr;</span>
      </div>
    </Link>
  );
}

export default function PastEvents() {
  usePageTitle('Past events');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ page: null, data: null, error: '' });

  useEffect(() => {
    const controller = new AbortController();
    api
      .get('/api/past-events', { params: { page }, signal: controller.signal })
      .then(({ data }) => setResult({ page, data, error: '' }))
      .catch((err) => {
        if (isCancel(err)) return;
        setResult({ page, data: null, error: getErrorMessage(err) });
      });
    return () => controller.abort();
  }, [page]);

  const loading = result.page !== page;
  const { data, error } = result;

  return (
    <div className="container page">
      <Link to="/" className="back-link">&larr; Upcoming events</Link>
      <h1>Past events</h1>
      <p className="muted">Photos, reactions and comments from events that already happened.</p>

      {loading && <p className="muted">Loading...</p>}
      {!loading && error && <div className="alert-error" role="alert">{error}</div>}

      {!loading && !error && data && (
        <>
          {data.content.length === 0 ? (
            <p className="muted">No past events yet.</p>
          ) : (
            <div className="pe-grid">
              {data.content.map((item) => (
                <PastCard key={item.event.id} item={item} />
              ))}
            </div>
          )}
          <Pagination page={data.page} totalPages={data.totalPages} onChange={setPage} />
        </>
      )}
    </div>
  );
}