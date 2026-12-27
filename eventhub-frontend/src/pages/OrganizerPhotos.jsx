// import { useEffect, useState } from 'react';
// import { isCancel } from 'axios';
// import { Link, useParams } from 'react-router-dom';
// import api from '../api/client';
// import { getErrorMessage } from '../api/errors';
// import usePageTitle from '../hooks/usePageTitle';

// export default function OrganizerPhotos() {
//   usePageTitle('Event photos');
//   const { id } = useParams();
//   const [refresh, setRefresh] = useState(0);
//   const [result, setResult] = useState({ key: null, photos: [], error: '' });
//   const [url, setUrl] = useState('');
//   const [caption, setCaption] = useState('');
//   const [error, setError] = useState('');
//   const [saving, setSaving] = useState(false);

//   const key = `${id}:${refresh}`;
//   useEffect(() => {
//     const controller = new AbortController();
//     api
//       .get(`/api/organizer/events/${id}/photos`, { signal: controller.signal })
//       .then(({ data }) => setResult({ key, photos: data, error: '' }))
//       .catch((err) => {
//         if (isCancel(err)) return;
//         setResult({ key, photos: [], error: getErrorMessage(err) });
//       });
//     return () => controller.abort();
//   }, [id, key]);

//   const add = async (e) => {
//     e.preventDefault();
//     setError('');
//     setSaving(true);
//     try {
//       await api.post(`/api/organizer/events/${id}/photos`, { url: url.trim(), caption: caption.trim() || null });
//       setUrl('');
//       setCaption('');
//       setRefresh((k) => k + 1);
//     } catch (err) {
//       setError(getErrorMessage(err));
//     } finally {
//       setSaving(false);
//     }
//   };

//   const remove = async (photoId) => {
//     setError('');
//     try {
//       await api.delete(`/api/organizer/photos/${photoId}`);
//       setRefresh((k) => k + 1);
//     } catch (err) {
//       setError(getErrorMessage(err));
//     }
//   };

//   const loading = result.key !== key;

//   return (
//     <div className="container page">
//       <Link to="/organizer/events" className="back-link">&larr; My events</Link>
//       <h1>Event photos</h1>
//       <p className="muted">
//         Paste links to images (for example from Google Photos or Imgur). Photos show on the event&apos;s
//         page once the event has started.
//       </p>

//       <form className="form-card" onSubmit={add}>
//         {error && <div className="alert-error" role="alert">{error}</div>}
//         <div className="field">
//           <label htmlFor="photo-url">Image link</label>
//           <input id="photo-url" type="url" maxLength={1000} value={url}
//                  onChange={(e) => setUrl(e.target.value)} placeholder="https://..." required />
//         </div>
//         <div className="field">
//           <label htmlFor="photo-caption">Caption (optional)</label>
//           <input id="photo-caption" type="text" maxLength={200} value={caption}
//                  onChange={(e) => setCaption(e.target.value)} />
//         </div>
//         <button type="submit" className="btn btn-primary" disabled={saving}>
//           {saving ? 'Adding...' : 'Add photo'}
//         </button>
//       </form>

//       {loading && <p className="muted">Loading...</p>}
//       {!loading && result.error && <div className="alert-error" role="alert">{result.error}</div>}
//       {!loading && !result.error && result.photos.length === 0 && <p className="muted">No photos yet.</p>}

//       <div className="photo-grid photo-admin">
//         {result.photos.map((photo) => (
//           <div key={photo.id} className="photo-admin-item">
//             <img src={photo.url} alt={photo.caption || 'Event photo'} loading="lazy" />
//             {photo.caption && <div className="muted">{photo.caption}</div>}
//             <button type="button" className="btn btn-outline btn-small" onClick={() => remove(photo.id)}>
//               Remove
//             </button>
//           </div>
//         ))}
//       </div>
//     </div>
//   );
// }

import { useEffect, useState } from 'react';
import { isCancel } from 'axios';
import { Link, useParams } from 'react-router-dom';
import api from '../api/client';
import { getErrorMessage } from '../api/errors';
import ImageUpload from '../components/ImageUpload';
import usePageTitle from '../hooks/usePageTitle';
import { imageSrc } from '../utils/image';

export default function OrganizerPhotos() {
  usePageTitle('Event photos');
  const { id } = useParams();
  const [refresh, setRefresh] = useState(0);
  const [result, setResult] = useState({ key: null, photos: [], error: '' });
  const [url, setUrl] = useState('');
  const [caption, setCaption] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  const key = `${id}:${refresh}`;
  useEffect(() => {
    const controller = new AbortController();
    api
      .get(`/api/organizer/events/${id}/photos`, { signal: controller.signal })
      .then(({ data }) => setResult({ key, photos: data, error: '' }))
      .catch((err) => {
        if (isCancel(err)) return;
        setResult({ key, photos: [], error: getErrorMessage(err) });
      });
    return () => controller.abort();
  }, [id, key]);

  const add = async (e) => {
    e.preventDefault();
    if (!url) {
      setError('Choose a picture first.');
      return;
    }
    setError('');
    setSaving(true);
    try {
      await api.post(`/api/organizer/events/${id}/photos`, { url, caption: caption.trim() || null });
      setUrl('');
      setCaption('');
      setRefresh((k) => k + 1);
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const remove = async (photoId) => {
    setError('');
    try {
      await api.delete(`/api/organizer/photos/${photoId}`);
      setRefresh((k) => k + 1);
    } catch (err) {
      setError(getErrorMessage(err));
    }
  };

  const loading = result.key !== key;

  return (
    <div className="container page">
      <Link to="/organizer/events" className="back-link">&larr; My events</Link>
      <h1>Event photos</h1>
      <p className="muted">
        Upload photos from the event. They show on the event&apos;s page once the event has started.
      </p>

      <form className="form-card" onSubmit={add}>
        {error && <div className="alert-error" role="alert">{error}</div>}
        <ImageUpload label="Photo" value={url} onChange={setUrl} />
        <div className="field">
          <label htmlFor="photo-caption">Caption (optional)</label>
          <input id="photo-caption" type="text" maxLength={200} value={caption}
                 onChange={(e) => setCaption(e.target.value)} />
        </div>
        <button type="submit" className="btn btn-primary" disabled={saving || !url}>
          {saving ? 'Adding...' : 'Add to gallery'}
        </button>
      </form>

      {loading && <p className="muted">Loading...</p>}
      {!loading && result.error && <div className="alert-error" role="alert">{result.error}</div>}
      {!loading && !result.error && result.photos.length === 0 && <p className="muted">No photos yet.</p>}

      <div className="photo-grid photo-admin">
        {result.photos.map((photo) => (
          <div key={photo.id} className="photo-admin-item">
            <img src={imageSrc(photo.url)} alt={photo.caption || 'Event photo'} loading="lazy" />
            {photo.caption && <div className="muted">{photo.caption}</div>}
            <button type="button" className="btn btn-outline btn-small" onClick={() => remove(photo.id)}>
              Remove
            </button>
          </div>
        ))}
      </div>
    </div>
  );
}