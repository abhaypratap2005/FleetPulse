import { useCallback, useEffect, useState } from 'react';
import { Navigate, Route, Routes, useNavigate } from 'react-router-dom';
import { useQueryClient } from '@tanstack/react-query';
import { fetchMe, logout } from './api/auth';
import { getAccessToken } from './api/client';
import { fetchLatestSnapshots } from './api/fleet';
import { Navbar } from './components/Navbar';
import { useWebSocket } from './hooks/useWebSocket';
import { DispatchBoardPage } from './pages/DispatchBoardPage';
import { FleetManagementPage } from './pages/FleetManagementPage';
import { LiveMapPage } from './pages/LiveMapPage';
import { LoginPage } from './pages/LoginPage';

export default function App() {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const [authed, setAuthed] = useState(() => Boolean(getAccessToken()));
  const [user, setUser] = useState(null);
  const [snapshots, setSnapshots] = useState({});

  const syncSnapshot = useCallback(async () => {
    if (!getAccessToken()) return;
    try {
      const list = await fetchLatestSnapshots();
      setSnapshots((prev) => {
        const next = { ...prev };
        for (const item of list) {
          const existing = next[item.vehicleId];
          if (!existing || item.sequence >= existing.sequence) {
            next[item.vehicleId] = item;
          }
        }
        return next;
      });
    } catch {
      // handled by axios interceptor if 401
    }
  }, []);

  useEffect(() => {
    if (!authed) {
      setUser(null);
      return;
    }
    fetchMe()
      .then(setUser)
      .catch(() => {
        setAuthed(false);
      });
    void syncSnapshot();
  }, [authed, syncSnapshot]);

  const wsState = useWebSocket({
    enabled: authed,
    onVehicleUpdate: useCallback((snap) => {
      setSnapshots((prev) => {
        const existing = prev[snap.vehicleId];
        if (existing && snap.sequence < existing.sequence) {
          return prev;
        }
        return { ...prev, [snap.vehicleId]: snap };
      });
    }, []),
    onDeliveryUpdate: useCallback(() => {
      void qc.invalidateQueries({ queryKey: ['deliveries'] });
      void qc.invalidateQueries({ queryKey: ['vehicles'] });
    }, [qc]),
    onReconnectSnapshot: useCallback(() => {
      void syncSnapshot();
      void qc.invalidateQueries({ queryKey: ['deliveries'] });
    }, [syncSnapshot, qc]),
  });

  const handleLogout = async () => {
    await logout();
    setAuthed(false);
    setSnapshots({});
    navigate('/login');
  };

  if (!authed) {
    return (
      <Routes>
        <Route
          path="/login"
          element={
            <LoginPage
              onAuthenticated={() => {
                setAuthed(true);
                navigate('/');
              }}
            />
          }
        />
        <Route path="*" element={<Navigate to="/login" replace />} />
      </Routes>
    );
  }

  return (
    <div className="app-shell">
      <Navbar user={user} wsState={wsState} onLogout={handleLogout} />
      <main className="app-main">
        <Routes>
          <Route
            path="/"
            element={<LiveMapPage snapshots={snapshots} onRefreshSnapshot={syncSnapshot} />}
          />
          <Route path="/dispatch" element={<DispatchBoardPage />} />
          <Route path="/fleet" element={<FleetManagementPage snapshots={snapshots} />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>
    </div>
  );
}
