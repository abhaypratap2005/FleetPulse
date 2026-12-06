import { useEffect, useMemo, useRef, useState } from 'react';
import L from 'leaflet';
import { RefreshCw, Search } from 'lucide-react';
import { FreshnessIndicator } from '../components/FreshnessIndicator';
import { VehicleMarker } from '../components/VehicleMarker';
import { computeFreshness, useNowTick } from '../hooks/useFreshness';

export function LiveMapPage({ snapshots, onRefreshSnapshot }) {
  const mapContainerRef = useRef(null);
  const [mapInstance, setMapInstance] = useState(null);
  const [selectedId, setSelectedId] = useState(null);
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const nowMs = useNowTick(1000);

  useEffect(() => {
    if (!mapContainerRef.current || mapInstance) return;
    const map = L.map(mapContainerRef.current, {
      center: [12.9716, 77.5946],
      zoom: 12,
      zoomControl: true,
    });
    L.tileLayer('https://{s}.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}{r}.png', {
      attribution: '&copy; OpenStreetMap &copy; CARTO',
      maxZoom: 19,
    }).addTo(map);
    setMapInstance(map);

    return () => {
      map.remove();
      setMapInstance(null);
    };
  }, []);

  const vehicleList = useMemo(() => {
    return Object.values(snapshots)
      .filter((v) => statusFilter === 'ALL' || v.status === statusFilter)
      .filter(
        (v) =>
          !query.trim() ||
          v.registrationNo.toLowerCase().includes(query.trim().toLowerCase())
      )
      .sort((a, b) => a.registrationNo.localeCompare(b.registrationNo));
  }, [snapshots, statusFilter, query]);

  const counts = useMemo(() => {
    const all = Object.values(snapshots);
    const fresh = all.filter((v) => computeFreshness(v.eventTime, nowMs).isFresh).length;
    return { total: all.length, fresh, stale: all.length - fresh };
  }, [snapshots, nowMs]);

  const handleFocusVehicle = (v) => {
    setSelectedId(v.vehicleId);
    mapInstance?.flyTo([v.latitude, v.longitude], 15, { duration: 0.6 });
  };

  return (
    <div className="map-layout">
      <div className="map-pane">
        <div ref={mapContainerRef} className="leaflet-container-full" />
        {mapInstance &&
          vehicleList.map((snapshot) => (
            <VehicleMarker
              key={snapshot.vehicleId}
              map={mapInstance}
              snapshot={snapshot}
              nowMs={nowMs}
              selected={selectedId === snapshot.vehicleId}
              onSelect={setSelectedId}
            />
          ))}
      </div>

      <aside className="map-sidebar">
        <div className="sidebar-header">
          <div>
            <h2>Live Fleet Telemetry</h2>
            <p className="muted">
              {counts.fresh} fresh · {counts.stale} stale · {counts.total} tracked
            </p>
          </div>
          <button type="button" className="btn btn-ghost btn-sm" onClick={onRefreshSnapshot}>
            <RefreshCw size={14} />
            <span>Sync</span>
          </button>
        </div>

        <div className="filter-row">
          <div className="search-box">
            <Search size={14} />
            <input
              type="text"
              placeholder="Search registration..."
              value={query}
              onChange={(e) => setQuery(e.target.value)}
            />
          </div>
          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
          >
            <option value="ALL">All Status</option>
            <option value="AVAILABLE">AVAILABLE</option>
            <option value="ASSIGNED">ASSIGNED</option>
            <option value="ON_TRIP">ON_TRIP</option>
            <option value="MAINTENANCE">MAINTENANCE</option>
            <option value="OFFLINE">OFFLINE</option>
          </select>
        </div>

        <div className="vehicle-feed">
          {vehicleList.length === 0 ? (
            <div className="empty-state">
              No live vehicle telemetry yet. Send a telemetry point via API or filter reset.
            </div>
          ) : (
            vehicleList.map((v) => (
              <button
                key={v.vehicleId}
                type="button"
                className={
                  selectedId === v.vehicleId ? 'vehicle-card selected' : 'vehicle-card'
                }
                onClick={() => handleFocusVehicle(v)}
              >
                <div className="vehicle-card-top">
                  <strong>{v.registrationNo}</strong>
                  <span className={`status-pill status-${v.status.toLowerCase()}`}>
                    {v.status}
                  </span>
                </div>
                <div className="vehicle-card-meta">
                  <span>{v.vehicleType}</span>
                  <span>{v.speedKph.toFixed(1)} km/h</span>
                  <span className="mono">
                    {v.latitude.toFixed(4)}, {v.longitude.toFixed(4)}
                  </span>
                </div>
                <FreshnessIndicator observedAt={v.eventTime} nowMs={nowMs} />
              </button>
            ))
          )}
        </div>
      </aside>
    </div>
  );
}
