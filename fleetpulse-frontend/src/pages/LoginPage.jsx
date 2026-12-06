import { useState } from 'react';
import { Navigation, ShieldCheck } from 'lucide-react';
import { login, register } from '../api/auth';

export function LoginPage({ onAuthenticated }) {
  const [mode, setMode] = useState('login');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [fullName, setFullName] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError(null);
    setLoading(true);
    try {
      if (mode === 'register') {
        await register(email, password, fullName);
      }
      await login(email, password);
      onAuthenticated();
    } catch (err) {
      const msg =
        err?.response?.data?.message ??
        'Authentication failed. Check your credentials and try again.';
      setError(msg);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="login-shell">
      <div className="login-card">
        <div className="login-header">
          <div className="brand brand-lg">
            <Navigation size={26} className="brand-icon" />
            <span>FleetPulse</span>
          </div>
          <p className="muted">Real-Time Fleet Dispatch &amp; Telemetry Platform</p>
        </div>

        <div className="tab-row">
          <button
            type="button"
            className={mode === 'login' ? 'tab active' : 'tab'}
            onClick={() => {
              setMode('login');
              setError(null);
            }}
          >
            Sign In
          </button>
          <button
            type="button"
            className={mode === 'register' ? 'tab active' : 'tab'}
            onClick={() => {
              setMode('register');
              setError(null);
            }}
          >
            Create Dispatcher Account
          </button>
        </div>

        <form onSubmit={handleSubmit} className="stack">
          {mode === 'register' && (
            <label className="field">
              <span>Full Name</span>
              <input
                type="text"
                placeholder="Alex Mercer"
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                required
              />
            </label>
          )}

          <label className="field">
            <span>Email</span>
            <input
              type="email"
              placeholder="dispatcher@fleetpulse.io"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              required
            />
          </label>

          <label className="field">
            <span>Password</span>
            <input
              type="password"
              placeholder="Minimum 8 characters"
              minLength={8}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
            />
          </label>

          {error && <div className="alert-error">{error}</div>}

          <button type="submit" className="btn btn-primary" disabled={loading}>
            <ShieldCheck size={16} />
            <span>{loading ? 'Authenticating...' : mode === 'login' ? 'Sign In' : 'Register & Sign In'}</span>
          </button>
        </form>
      </div>
    </div>
  );
}
