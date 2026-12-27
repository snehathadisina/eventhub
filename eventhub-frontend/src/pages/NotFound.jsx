import { Link } from 'react-router-dom';
import usePageTitle from '../hooks/usePageTitle';

export default function NotFound() {
  usePageTitle('Page not found');
  return (
    <div className="container page">
      <h1>Page not found</h1>
      <p className="muted">That page doesn&apos;t exist.</p>
      <Link to="/" className="btn btn-primary">Back to events</Link>
    </div>
  );
}