import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Compass, Play, Plus, XCircle } from 'lucide-react';
import {
  assignVehicle,
  cancelAssignment,
  completeDelivery,
  createDelivery,
  failDelivery,
  listDeliveries,
  searchCandidates,
  startDelivery,
  updateDelivery,
} from '../api/fleet';

export function DispatchBoardPage() {
  const qc = useQueryClient();
  const [statusFilter, setStatusFilter] = useState('');
  const [selectedDelivery, setSelectedDelivery] = useState(null);
  const [candidates, setCandidates] = useState([]);
  const [radiusMeters, setRadiusMeters] = useState(5000);
  const [showCreate, setShowCreate] = useState(false);
  const [error, setError] = useState(null);

  const [reference, setReference] = useState('');
  const [priority, setPriority] = useState('NORMAL');
  const [pickupLat, setPickupLat] = useState('12.9716');
  const [pickupLon, setPickupLon] = useState('77.5946');
  const [dropoffLat, setDropoffLat] = useState('12.9352');
  const [dropoffLon, setDropoffLon] = useState('77.6245');
  const [reqType, setReqType] = useState('');
  const [notes, setNotes] = useState('');

  const { data: deliveriesPage, isLoading } = useQuery({
    queryKey: ['deliveries', statusFilter],
    queryFn: () =>
      listDeliveries({
        status: statusFilter || undefined,
        page: 0,
        size: 50,
      }),
    refetchInterval: 15000,
  });

  const refreshDeliveries = () => {
    void qc.invalidateQueries({ queryKey: ['deliveries'] });
    void qc.invalidateQueries({ queryKey: ['vehicles'] });
  };

  const createMut = useMutation({
    mutationFn: createDelivery,
    onSuccess: (created) => {
      setShowCreate(false);
      setReference('');
      setNotes('');
      setSelectedDelivery(created);
      refreshDeliveries();
    },
    onError: (err) => {
      setError(err?.response?.data?.message ?? 'Failed to create delivery');
    },
  });

  const candidateMut = useMutation({
    mutationFn: (d) =>
      searchCandidates(d.id, {
        pickupLatitude: d.pickupLatitude,
        pickupLongitude: d.pickupLongitude,
        radiusMeters,
        limit: 10,
        requiredVehicleType: d.requiredVehicleType,
      }),
    onSuccess: (list) => {
      setError(null);
      setCandidates(list);
    },
    onError: (err) => {
      setError(err?.response?.data?.message ?? 'Candidate search failed');
    },
  });

  const assignMut = useMutation({
    mutationFn: ({ deliveryId, vehicleId }) => assignVehicle(deliveryId, vehicleId),
    onSuccess: () => {
      setError(null);
      setCandidates([]);
      refreshDeliveries();
    },
    onError: (err) => {
      setError(err?.response?.data?.message ?? 'Assignment failed');
    },
  });

  const patchMut = useMutation({
    mutationFn: ({ id, payload }) => updateDelivery(id, payload),
    onSuccess: (updated) => {
      setError(null);
      setSelectedDelivery(updated);
      refreshDeliveries();
    },
    onError: (err) => {
      setError(err?.response?.data?.message ?? 'Update delivery failed');
    },
  });

  const transitionMut = useMutation({
    mutationFn: async ({ id, action }) => {
      if (action === 'start') return startDelivery(id);
      if (action === 'complete') return completeDelivery(id);
      if (action === 'fail') return failDelivery(id);
      await cancelAssignment(id);
      return null;
    },
    onSuccess: (updated) => {
      setError(null);
      if (updated) setSelectedDelivery(updated);
      refreshDeliveries();
    },
    onError: (err) => {
      setError(err?.response?.data?.message ?? 'Status transition failed');
    },
  });

  const handleCreate = (e) => {
    e.preventDefault();
    setError(null);
    createMut.mutate({
      reference,
      priority,
      pickupLatitude: Number(pickupLat),
      pickupLongitude: Number(pickupLon),
      dropoffLatitude: Number(dropoffLat),
      dropoffLongitude: Number(dropoffLon),
      requiredVehicleType: reqType || null,
      notes: notes || undefined,
    });
  };

  const deliveries = deliveriesPage?.content ?? [];

  return (
    <div className="page-shell">
      <div className="page-header">
        <div>
          <h1>Dispatch Board</h1>
          <p className="muted">Queue management, Redis GEO candidate search &amp; transactional assignment</p>
        </div>
        <div className="header-actions">
          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
          >
            <option value="">All Statuses</option>
            <option value="PENDING">PENDING</option>
            <option value="ASSIGNED">ASSIGNED</option>
            <option value="IN_PROGRESS">IN_PROGRESS</option>
            <option value="COMPLETED">COMPLETED</option>
            <option value="FAILED">FAILED</option>
          </select>
          <button type="button" className="btn btn-primary" onClick={() => setShowCreate((v) => !v)}>
            <Plus size={16} />
            <span>New Delivery</span>
          </button>
        </div>
      </div>

      {error && <div className="alert-error">{error}</div>}

      {showCreate && (
        <form onSubmit={handleCreate} className="panel create-form">
          <h3>Create Delivery Task</h3>
          <div className="form-grid">
            <label className="field">
              <span>Reference</span>
              <input value={reference} onChange={(e) => setReference(e.target.value)} placeholder="ORD-2026-001" required />
            </label>
            <label className="field">
              <span>Priority</span>
              <select value={priority} onChange={(e) => setPriority(e.target.value)}>
                <option value="LOW">LOW</option>
                <option value="NORMAL">NORMAL</option>
                <option value="HIGH">HIGH</option>
                <option value="URGENT">URGENT</option>
              </select>
            </label>
            <label className="field">
              <span>Vehicle Type (Optional)</span>
              <select value={reqType} onChange={(e) => setReqType(e.target.value)}>
                <option value="">Any</option>
                <option value="BIKE">BIKE</option>
                <option value="VAN">VAN</option>
                <option value="TRUCK">TRUCK</option>
              </select>
            </label>
            <label className="field">
              <span>Pickup Lat / Lon</span>
              <div className="split-inputs">
                <input value={pickupLat} onChange={(e) => setPickupLat(e.target.value)} required />
                <input value={pickupLon} onChange={(e) => setPickupLon(e.target.value)} required />
              </div>
            </label>
            <label className="field">
              <span>Dropoff Lat / Lon</span>
              <div className="split-inputs">
                <input value={dropoffLat} onChange={(e) => setDropoffLat(e.target.value)} required />
                <input value={dropoffLon} onChange={(e) => setDropoffLon(e.target.value)} required />
              </div>
            </label>
            <label className="field">
              <span>Notes</span>
              <input value={notes} onChange={(e) => setNotes(e.target.value)} placeholder="Fragile / priority handling" />
            </label>
          </div>
          <div className="form-actions">
            <button type="button" className="btn btn-ghost" onClick={() => setShowCreate(false)}>Cancel</button>
            <button type="submit" className="btn btn-primary" disabled={createMut.isPending}>
              {createMut.isPending ? 'Creating...' : 'Create Delivery'}
            </button>
          </div>
        </form>
      )}

      <div className="dispatch-grid">
        <div className="panel">
          <h3>Delivery Queue ({deliveries.length})</h3>
          {isLoading ? (
            <p className="muted">Loading deliveries...</p>
          ) : deliveries.length === 0 ? (
            <div className="empty-state">No deliveries match this filter.</div>
          ) : (
            <table className="data-table">
              <thead>
                <tr>
                  <th>Reference</th>
                  <th>Priority</th>
                  <th>Status</th>
                  <th>Req Type</th>
                  <th>Pickup</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {deliveries.map((d) => (
                  <tr
                    key={d.id}
                    className={selectedDelivery?.id === d.id ? 'row-selected' : ''}
                    onClick={() => {
                      setSelectedDelivery(d);
                      setCandidates([]);
                    }}
                  >
                    <td className="mono">{d.reference}</td>
                    <td>
                      {d.status === 'PENDING' ? (
                        <select
                          value={d.priority}
                          onClick={(e) => e.stopPropagation()}
                          onChange={(e) =>
                            patchMut.mutate({ id: d.id, payload: { priority: e.target.value } })
                          }
                        >
                          <option value="LOW">LOW</option>
                          <option value="NORMAL">NORMAL</option>
                          <option value="HIGH">HIGH</option>
                          <option value="URGENT">URGENT</option>
                        </select>
                      ) : (
                        <span className={`priority-${d.priority.toLowerCase()}`}>{d.priority}</span>
                      )}
                    </td>
                    <td><span className={`status-pill status-${d.status.toLowerCase()}`}>{d.status}</span></td>
                    <td>{d.requiredVehicleType ?? 'ANY'}</td>
                    <td className="mono">{d.pickupLatitude.toFixed(4)}, {d.pickupLongitude.toFixed(4)}</td>
                    <td className="action-cell" onClick={(e) => e.stopPropagation()}>
                      {d.status === 'PENDING' && (
                        <button
                          type="button"
                          className="btn btn-primary btn-xs"
                          onClick={() => {
                            setSelectedDelivery(d);
                            candidateMut.mutate(d);
                          }}
                        >
                          <Compass size={13} />
                          <span>Find Candidates</span>
                        </button>
                      )}
                      {d.status === 'ASSIGNED' && (
                        <>
                          <button
                            type="button"
                            className="btn btn-primary btn-xs"
                            onClick={() => transitionMut.mutate({ id: d.id, action: 'start' })}
                          >
                            <Play size={13} /> Start
                          </button>
                          <button
                            type="button"
                            className="btn btn-ghost btn-xs"
                            onClick={() => transitionMut.mutate({ id: d.id, action: 'cancel' })}
                          >
                            Release
                          </button>
                        </>
                      )}
                      {d.status === 'IN_PROGRESS' && (
                        <>
                          <button
                            type="button"
                            className="btn btn-primary btn-xs"
                            onClick={() => transitionMut.mutate({ id: d.id, action: 'complete' })}
                          >
                            <CheckCircle2 size={13} /> Complete
                          </button>
                          <button
                            type="button"
                            className="btn btn-danger btn-xs"
                            onClick={() => transitionMut.mutate({ id: d.id, action: 'fail' })}
                          >
                            <XCircle size={13} /> Fail
                          </button>
                        </>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>

        <div className="panel">
          <h3>Candidate Search &amp; Assignment</h3>
          {!selectedDelivery ? (
            <div className="empty-state">Select a PENDING delivery to search nearby vehicles via Redis GEO.</div>
          ) : (
            <div className="stack">
              <div className="selected-summary">
                <div>
                  <strong className="mono">{selectedDelivery.reference}</strong>
                  <p className="muted">
                    Pickup: {selectedDelivery.pickupLatitude.toFixed(4)}, {selectedDelivery.pickupLongitude.toFixed(4)}
                  </p>
                  {selectedDelivery.notes && (
                    <p className="muted">Notes: {selectedDelivery.notes}</p>
                  )}
                </div>
                <span className={`status-pill status-${selectedDelivery.status.toLowerCase()}`}>
                  {selectedDelivery.status}
                </span>
              </div>

              <div className="filter-row">
                <label className="field">
                  <span>Search Radius (meters)</span>
                  <input
                    type="number"
                    min={500}
                    max={50000}
                    step={500}
                    value={radiusMeters}
                    onChange={(e) => setRadiusMeters(Number(e.target.value))}
                  />
                </label>
                <button
                  type="button"
                  className="btn btn-primary"
                  disabled={selectedDelivery.status !== 'PENDING' || candidateMut.isPending}
                  onClick={() => candidateMut.mutate(selectedDelivery)}
                >
                  <Compass size={15} />
                  <span>{candidateMut.isPending ? 'Searching...' : 'Search Nearby'}</span>
                </button>
              </div>

              {candidates.length === 0 ? (
                <div className="empty-state">
                  No candidate results loaded. Click "Search Nearby" for a PENDING delivery.
                </div>
              ) : (
                <div className="candidate-list">
                  {candidates.map((c) => (
                    <div key={c.vehicleId} className="candidate-card">
                      <div>
                        <strong>{c.registrationNo}</strong>
                        <p className="muted">
                          {c.vehicleType} · {Math.round(c.distanceMeters)} m away
                        </p>
                      </div>
                      <button
                        type="button"
                        className="btn btn-primary btn-sm"
                        disabled={assignMut.isPending}
                        onClick={() =>
                          assignMut.mutate({
                            deliveryId: selectedDelivery.id,
                            vehicleId: c.vehicleId,
                          })
                        }
                      >
                        Assign
                      </button>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
