import { Link, Route, Routes } from 'react-router-dom';
import Navbar from './components/Navbar';
import RequireAuth from './components/RequireAuth';
import RequireOrganizer from './components/RequireOrganizer';
import Attendees from './pages/Attendees';
import EventDetail from './pages/EventDetail';
import EventForm from './pages/EventForm';
import Events from './pages/Events';
import Login from './pages/Login';
import ManageTickets from './pages/ManageTickets';
import MyTickets from './pages/MyTickets';
import OrganizerEvents from './pages/OrganizerEvents';
import Register from './pages/Register';
import Checkout from './pages/Checkout';
import PastEvents from './pages/PastEvents';
import PastEventDetail from './pages/PastEventDetail';
import OrganizerPhotos from './pages/OrganizerPhotos';
import Clubs from './pages/Clubs';
import OrganizerClub from './pages/OrganizerClub';
import AdminClubs from './pages/AdminClubs';
import NotFound from './pages/NotFound';

export default function App() {
  return (
    <>
      <Navbar />
      <main>
        <Routes>
          <Route path="/" element={<Events />} />
          <Route path="/events/:id" element={<EventDetail />} />
          <Route path="/login" element={<Login />} />
          <Route path="/register" element={<Register />} />

          <Route path="/past-events" element={<PastEvents />} />
          <Route path="/past-events/:id" element={<PastEventDetail />} />
          <Route path="/clubs" element={<Clubs />} />
          <Route path="/admin/clubs" element={<AdminClubs />} />

          <Route element={<RequireAuth />}>
            <Route path="/my-tickets" element={<MyTickets />} />
            <Route path="/checkout/:bookingId" element={<Checkout />} />
          </Route>

          <Route element={<RequireOrganizer />}>
            <Route path="/organizer/events" element={<OrganizerEvents />} />
            <Route path="/organizer/events/new" element={<EventForm />} />
            <Route path="/organizer/events/:id/edit" element={<EventForm />} />
            <Route path="/organizer/events/:id/tickets" element={<ManageTickets />} />
            <Route path="/organizer/events/:id/attendees" element={<Attendees />} />
            <Route path="/organizer/events/:id/photos" element={<OrganizerPhotos />} />
            <Route path="/organizer/club" element={<OrganizerClub />} />
          </Route>

          <Route path="*" element={<NotFound />} />
        </Routes>
      </main>

      <footer className="footer">
        <div className="container footer-inner">
          <span>© {new Date().getFullYear()} EventHub</span>
          <nav className="footer-links">
            <Link to="/">Events</Link>
            <Link to="/past-events">Past events</Link>
            <Link to="/clubs">Clubs</Link>
          </nav>
        </div>
      </footer>
    </>
  );
}