import { useEffect, useState } from 'react';
import { isCancel } from 'axios';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import api from '../api/client';
import { getErrorMessage } from '../api/errors';
import Pagination from '../components/Pagination';
import useAuth from '../hooks/useAuth';
import usePageTitle from '../hooks/usePageTitle';
import { formatDateTime } from '../utils/format';
import { ThumbDownIcon, ThumbUpIcon } from '../components/Icons';
import { imageSrc } from '../utils/image';

export default function PastEventDetail() {
  const { id } = useParams();
  const { isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const [refresh, setRefresh] = useState(0);
  const [result, setResult] = useState({ id: null, data: null, notFound: false, error: '' });
  const [commentPage, setCommentPage] = useState(0);
  const [comments, setComments] = useState({ key: null, data: null });
  const [text, setText] = useState('');
  const [posting, setPosting] = useState(false);
  const [actionError, setActionError] = useState('');
  const [viewing, setViewing] = useState(null);

  usePageTitle(result.data ? result.data.event.title : 'Past event');

  useEffect(() => {
    const controller = new AbortController();
    api
      .get(`/api/past-events/${id}`, { signal: controller.signal })
      .then(({ data }) => setResult({ id, data, notFound: false, error: '' }))
      .catch((err) => {
        if (isCancel(err)) return;
        setResult({
          id,
          data: null,
          notFound: err.response?.status === 404,
          error: getErrorMessage(err),
        });
      });
    return () => controller.abort();
  }, [id, refresh, isAuthenticated]);

  const commentsKey = `${id}:${commentPage}:${refresh}:${isAuthenticated}`;
  useEffect(() => {
    const controller = new AbortController();
    api
      .get(`/api/past-events/${id}/comments`, { params: { page: commentPage }, signal: controller.signal })
      .then(({ data }) => setComments({ key: commentsKey, data }))
      .catch((err) => {
        if (!isCancel(err)) setComments({ key: commentsKey, data: null });
      });
    return () => controller.abort();
  }, [id, commentPage, commentsKey]);

  const goToLogin = () => navigate('/login', { state: { from: location.pathname } });

  const react = async (type) => {
    if (!isAuthenticated) {
      goToLogin();
      return;
    }
    setActionError('');
    try {
      const { data } = await api.put(`/api/past-events/${id}/reaction`, { type });
      setResult((prev) => ({
        ...prev,
        data: { ...prev.data, likes: data.likes, dislikes: data.dislikes, myReaction: data.myReaction },
      }));
    } catch (err) {
      setActionError(getErrorMessage(err));
    }
  };

  const postComment = async (e) => {
    e.preventDefault();
    setActionError('');
    setPosting(true);
    try {
      await api.post(`/api/past-events/${id}/comments`, { text });
      setText('');
      setCommentPage(0);
      setRefresh((k) => k + 1);
    } catch (err) {
      setActionError(getErrorMessage(err));
    } finally {
      setPosting(false);
    }
  };

  const deleteComment = async (commentId) => {
    setActionError('');
    try {
      await api.delete(`/api/comments/${commentId}`);
      setRefresh((k) => k + 1);
    } catch (err) {
      setActionError(getErrorMessage(err));
    }
  };

  const loading = result.id !== id;
  const { data, notFound, error } = result;
  const commentsLoading = comments.key !== commentsKey;

  return (
    <div className="container page">
      <Link to="/past-events" className="back-link">&larr; Past events</Link>

      {loading && <p className="muted">Loading...</p>}
      {!loading && notFound && (
        <>
          <h1>Not found</h1>
          <p className="muted">This isn&apos;t a past event, or it is no longer available.</p>
        </>
      )}
      {!loading && !notFound && error && <div className="alert-error" role="alert">{error}</div>}

      {!loading && data && (
        <article className="detail">
          {data.event.category && <span className="badge">{data.event.category}</span>}
          <h1>{data.event.title}</h1>
          <p className="event-meta">{formatDateTime(data.event.startTime)}</p>
          <p className="event-meta">{[data.event.venue, data.event.city].filter(Boolean).join(', ')}</p>
          <p className="muted">Organized by {data.organizerName}</p>
          {data.event.description && <p className="detail-desc">{data.event.description}</p>}

          <h2>Photos</h2>
          {data.photos.length === 0 ? (
            <p className="muted">No photos yet.</p>
          ) : (
            <div className="photo-grid">
              {data.photos.map((photo) => (
                <button key={photo.id} type="button" className="photo-tile" onClick={() => setViewing(photo)}>
                  <img src={imageSrc(photo.url)} alt={photo.caption || data.event.title} loading="lazy" />
                </button>
              ))}
            </div>
          )}

          {/* <div className="reactions">
            <button type="button" onClick={() => react('LIKE')}
                    className={`btn btn-outline${data.myReaction === 'LIKE' ? ' is-active' : ''}`}>
              👍 {data.likes}
            </button>
            <button type="button" onClick={() => react('DISLIKE')}
                    className={`btn btn-outline${data.myReaction === 'DISLIKE' ? ' is-active' : ''}`}>
              👎 {data.dislikes}
            </button>
          </div> */}

          <div className="reactions">
          <button type="button" onClick={() => react('LIKE')}
                  aria-pressed={data.myReaction === 'LIKE'}
                  className={`btn btn-outline reaction-btn${data.myReaction === 'LIKE' ? ' is-active' : ''}`}>
            <ThumbUpIcon /> {data.likes}
          </button>
          <button type="button" onClick={() => react('DISLIKE')}
                  aria-pressed={data.myReaction === 'DISLIKE'}
                  className={`btn btn-outline reaction-btn${data.myReaction === 'DISLIKE' ? ' is-active' : ''}`}>
            <ThumbDownIcon /> {data.dislikes}
          </button>
        </div>
          {actionError && <div className="alert-error" role="alert">{actionError}</div>}

          <h2>Comments ({data.comments})</h2>
          {isAuthenticated ? (
            <form className="comment-form" onSubmit={postComment}>
              <textarea rows={3} maxLength={1000} value={text} onChange={(e) => setText(e.target.value)}
                        placeholder="Share your thoughts about this event" aria-label="Your comment" />
              <button type="submit" className="btn btn-primary" disabled={posting || text.trim().length === 0}>
                {posting ? 'Posting...' : 'Post comment'}
              </button>
            </form>
          ) : (
            <p className="muted"><button type="button" className="link-button" onClick={goToLogin}>Log in</button> to comment or react.</p>
          )}

          {commentsLoading && <p className="muted">Loading comments...</p>}
          {!commentsLoading && comments.data && (
            <>
              {comments.data.content.length === 0 && <p className="muted">No comments yet.</p>}
              <div className="comment-list">
                {comments.data.content.map((c) => (
                  <div key={c.id} className="comment">
                    <div className="comment-head">
                      <strong>{c.author}</strong>
                      <span>
                        {formatDateTime(c.createdAt)}
                        {c.canDelete && (
                          <>
                            {' '}
                            <button type="button" className="link-button" onClick={() => deleteComment(c.id)}>
                              Delete
                            </button>
                          </>
                        )}
                      </span>
                    </div>
                    <div className="comment-text">{c.text}</div>
                  </div>
                ))}
              </div>
              <Pagination page={comments.data.page} totalPages={comments.data.totalPages}
                          onChange={setCommentPage} />
            </>
          )}
        </article>
      )}

      {viewing && (
        <div className="lightbox" role="dialog" aria-modal="true" onClick={() => setViewing(null)}>
          <img src={imageSrc(viewing.url)} alt={viewing.caption || ''} />
          {viewing.caption && <p>{viewing.caption}</p>}
        </div>
      )}
    </div>
  );
}