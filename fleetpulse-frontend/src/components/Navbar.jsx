import { NavLink } from 'react-router-dom';
import { Activity, LogOut, MapPin, Navigation, Truck } from 'lucide-react';

export function Navbar({ user, wsState, onLogout }) {
  const statusClass =
    wsState.status === 'CONNECTED'
      ? 'ws-pill ws-connected'
      : wsState.status === 'DISCONNECTED'
        ? 'ws-pill ws-disconnected'
        : 'ws-pill ws-reconnecting';

  const statusText =
    wsState.status === 'CONNECTED'
      ? 'Live Stream'
      : wsState.status === 'RECONNECTING'
        ? `Reconnecting (#${wsState.reconnectAttempt})`
        : wsState.status === 'CONNECTING'
          ? 'Connecting...'
          : 'Offline';

  return (
    <header className="navbar">
      <div className="navbar-left">
        <div className="brand">
          <Navigation size={20} className="brand-icon" />
          <span>FleetPulse</span>
        </div>

        <nav className="nav-links">
          <NavLink to="/" end className={({ isActive }) => (isActive ? 'nav-link active' : 'nav-link')}>
            <MapPin size={16} />
            <span>Live Map</span>
          </NavLink>
          <NavLink to="/dispatch" className={({ isActive }) => (isActive ? 'nav-link active' : 'nav-link')}>
            <Activity size={16} />
            <span>Dispatch Board</span>
          </NavLink>
          <NavLink to="/fleet" className={({ isActive }) => (isActive ? 'nav-link active' : 'nav-link')}>
            <Truck size={16} />
            <span>Fleet</span>
          </NavLink>
        </nav>
      </div>

      <div className="navbar-right">
        <div className={statusClass} title={wsState.nextRetryMs ? `Retry in ${wsState.nextRetryMs}ms` : undefined}>
          <span className="dot" />
          <span>{statusText}</span>
        </div>

        {user && (
          <div className="user-chip">
            <span className="user-email">{user.fullName || user.email}</span>
            <span className="user-role">{user.roles.join(', ')}</span>
          </div>
        )}

        <button type="button" className="btn btn-ghost btn-sm" onClick={onLogout} title="Sign out">
          <LogOut size={15} />
          <span>Logout</span>
        </button>
      </div>
    </header>
  );
}
