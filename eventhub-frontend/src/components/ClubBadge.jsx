import { useEffect, useState } from 'react';
import { isCancel } from 'axios';
import api from '../api/client';

export default function ClubBadge({ eventId }) {
  const [club, setClub] = useState(null);

  useEffect(() => {
    const controller = new AbortController();
    api
      .get(`/api/events/${eventId}/club`, { signal: controller.signal })
      .then(({ data }) => setClub(data && data.name ? data : null))
      .catch((err) => {
        if (!isCancel(err)) setClub(null);
      });
    return () => controller.abort();
  }, [eventId]);

  if (!club) return null;
  return <p className="club-badge">✔ Verified club: {club.name}</p>;
}