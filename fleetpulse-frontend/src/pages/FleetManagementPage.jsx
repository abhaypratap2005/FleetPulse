import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus } from 'lucide-react';
import { createVehicle, listVehicles, updateVehicle } from '../api/fleet';
import { FreshnessIndicator } from '../components/FreshnessIndicator';
import { useNowTick } from '../hooks/useFreshness';

export function FleetManagementPage({ snapshots }) {
  const qc = useQueryClient();
  const nowMs = useNowTick(1000);
  const [statusFilter, setStatusFilter] = useState('');
  const [typeFilter, setTypeFilter] = useState('');
  const [regNo, setRegNo] = useState('');
  const [newType, setNewType] = useState('VAN');
  const [capacity, setCapacity] = useState('500');
  const [showAdd, setShowAdd] = useState(false);
  const [error, setError] = useState(null);

  const { data: vehicles = [], isLoading } = useQuery({
    queryKey: ['vehicles', statusFilter, typeFilter],
    queryFn: () =>
      listVehicles({
        status: statusFilter || undefined,
        vehicleType: typeFilter || undefined,
      }),
    refetchInterval: 15000,
  });

  const createMut = useMutation({
    mutationFn: createVehicle,
    onSuccess: () => {
      setError(null);
      setRegNo('');
      setShowAdd(false);
      void qc.invalidateQueries({ queryKey: ['vehicles'] });
    },
    onError: (err) => {
      setError(
        err?.response?.data?.message ??
          'Failed to register vehicle (requires FLEET_MANAGER or ADMIN role)'
      );
    },
  });

  const patchMut = useMutation({
    mutationFn: ({ id, status }) => updateVehicle(id, { status }),
    onSuccess: () => {
      setError(null);
      void qc.invalidateQueries({ queryKey: ['vehicles'] });
    },
    onError: (err) => {
      setError(
        err?.response?.data?.message ??
          'Failed to update vehicle status (requires FLEET_MANAGER or ADMIN role)'
      );
    },
  });

  const handleCreate = (e) => {
    e.preventDefault();
    createMut.mutate({
      registrationNo: regNo,
      vehicleType: newType,
      capacity: Number(capacity),
    });
  };

  return (
    <div className="page-shell">
      <div className="page-header">
        <div>
          <h1>Fleet Management</h1>
          <p className="muted">Vehicle inventory, capabilities, live freshness &amp; status controls</p>
        </div>
        <div className="header-actions">
          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
          >
            <option value="">All Statuses</option>
            <option value="AVAILABLE">AVAILABLE</option>
            <option value="ASSIGNED">ASSIGNED</option>
            <option value="ON_TRIP">ON_TRIP</option>
            <option value="MAINTENANCE">MAINTENANCE</option>
            <option value="OFFLINE">OFFLINE</option>
          </select>
          <select
            value={typeFilter}
            onChange={(e) => setTypeFilter(e.target.value)}
          >
            <option value="">All Types</option>
            <option value="BIKE">BIKE</option>
            <option value="VAN">VAN</option>
            <option value="TRUCK">TRUCK</option>
          </select>
          <button type="button" className="btn btn-primary" onClick={() => setShowAdd((v) => !v)}>
            <Plus size={16} />
            <span>Register Vehicle</span>
          </button>
        </div>
      </div>

      {error && <div className="alert-error">{error}</div>}

      {showAdd && (
        <form onSubmit={handleCreate} className="panel create-form">
          <h3>Register New Vehicle</h3>
          <div className="form-grid">
            <label className="field">
              <span>Registration No</span>
              <input value={regNo} onChange={(e) => setRegNo(e.target.value)} placeholder="KA-01-FP-1001" required />
            </label>
            <label className="field">
              <span>Vehicle Type</span>
              <select value={newType} onChange={(e) => setNewType(e.target.value)}>
                <option value="BIKE">BIKE</option>
                <option value="VAN">VAN</option>
                <option value="TRUCK">TRUCK</option>
              </select>
            </label>
            <label className="field">
              <span>Capacity (kg)</span>
              <input type="number" min={1} value={capacity} onChange={(e) => setCapacity(e.target.value)} required />
            </label>
          </div>
          <div className="form-actions">
            <button type="button" className="btn btn-ghost" onClick={() => setShowAdd(false)}>Cancel</button>
            <button type="submit" className="btn btn-primary" disabled={createMut.isPending}>
              {createMut.isPending ? 'Saving...' : 'Save Vehicle'}
            </button>
          </div>
        </form>
      )}

      <div className="panel">
        {isLoading ? (
          <p className="muted">Loading fleet...</p>
        ) : vehicles.length === 0 ? (
          <div className="empty-state">No vehicles found.</div>
        ) : (
          <table className="data-table">
            <thead>
              <tr>
                <th>Registration</th>
                <th>Type</th>
                <th>Capacity</th>
                <th>Status</th>
                <th>Last Coords</th>
                <th>Telemetry Freshness</th>
                <th>Change Status</th>
              </tr>
            </thead>
            <tbody>
              {vehicles.map((v) => {
                const snap = snapshots[v.id];
                return (
                  <tr key={v.id}>
                    <td className="mono"><strong>{v.registrationNo}</strong></td>
                    <td>{v.vehicleType}</td>
                    <td>{v.capacity} kg</td>
                    <td>
                      <span className={`status-pill status-${v.status.toLowerCase()}`}>{v.status}</span>
                    </td>
                    <td className="mono">
                      {snap ? `${snap.latitude.toFixed(4)}, ${snap.longitude.toFixed(4)}` : '—'}
                    </td>
                    <td>
                      <FreshnessIndicator observedAt={snap?.eventTime} nowMs={nowMs} />
                    </td>
                    <td>
                      <select
                        value={v.status}
                        disabled={patchMut.isPending}
                        onChange={(e) =>
                          patchMut.mutate({ id: v.id, status: e.target.value })
                        }
                      >
                        <option value="AVAILABLE">AVAILABLE</option>
                        <option value="ASSIGNED">ASSIGNED</option>
                        <option value="ON_TRIP">ON_TRIP</option>
                        <option value="MAINTENANCE">MAINTENANCE</option>
                        <option value="OFFLINE">OFFLINE</option>
                      </select>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        )}
      </div>
    </div>
  );
}
