import { Link, NavLink, useNavigate } from 'react-router-dom';
import AdminNavLink from './AdminNavLink';
import useAuth from '../hooks/useAuth';

export default function Navbar() {
  const { user, isAuthenticated, isOrganizer, logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = () => {
    logout();
    navigate('/');
  };

  return (
    <header className="navbar">
      <div className="container navbar-inner">
        <Link to="/" className="brand">
          <span className="brand-mark" aria-hidden="true" />
          EventHub
        </Link>

        <nav className="nav-links">
          <NavLink to="/" end>Events</NavLink>
          <NavLink to="/past-events">Past events</NavLink>
          <NavLink to="/clubs">Clubs</NavLink>

          {isAuthenticated && <NavLink to="/my-tickets">My tickets</NavLink>}

          {isOrganizer && (
            <>
              <NavLink to="/organizer/events">My events</NavLink>
              <NavLink to="/organizer/club">My club</NavLink>
            </>
          )}

          <AdminNavLink />

          {isAuthenticated ? (
            <>
              <span className="nav-user">Hi, {user.name}</span>
              <button type="button" className="btn btn-outline" onClick={handleLogout}>
                Logout
              </button>
            </>
          ) : (
            <>
              <NavLink to="/login">Login</NavLink>
              <NavLink to="/register" className="btn btn-primary">Register</NavLink>
            </>
          )}
        </nav>
      </div>
    </header>
  );
}