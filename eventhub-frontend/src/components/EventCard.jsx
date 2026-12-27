import { useState } from 'react';
import { Link } from 'react-router-dom';
import { PinIcon } from './Icons';
import { formatDateTime } from '../utils/format';
import { imageSrc } from '../utils/image';

export default function EventCard({ event }) {
  const [broken, setBroken] = useState(false);
  const start = new Date(event.startTime);
  const day = start.getDate();
  const month = start.toLocaleString('en-IN', { month: 'short' });
  const place = [event.venue, event.city].filter(Boolean).join(', ');

  return (
    <Link to={`/events/${event.id}`} className="pe-card">
      <div className="pe-cover">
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
        {place && <p className="pe-meta"><PinIcon /> {place}</p>}
        <p className="pe-meta">{formatDateTime(event.startTime)}</p>
      </div>

      <div className="pe-foot">
        <span className="muted">Tickets available</span>
        <span className="pe-link">Book now &rarr;</span>
      </div>
    </Link>
  );
}