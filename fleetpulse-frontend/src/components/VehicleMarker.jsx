import { useEffect, useRef } from 'react';
import L from 'leaflet';
import { computeFreshness } from '../hooks/useFreshness';

const STATUS_COLORS = {
  AVAILABLE: '#10b981',
  ASSIGNED: '#38bdf8',
  ON_TRIP: '#818cf8',
  MAINTENANCE: '#f59e0b',
  OFFLINE: '#64748b',
};

export function VehicleMarker({
  map,
  snapshot,
  nowMs,
  selected,
  onSelect,
}) {
  const markerRef = useRef(null);
  const freshness = computeFreshness(snapshot.eventTime, nowMs);
  const color = STATUS_COLORS[snapshot.status] ?? '#94a3b8';

  useEffect(() => {
    const iconHtml = `
      <div class="fp-marker ${freshness.isFresh ? 'fp-marker-fresh' : 'fp-marker-stale'} ${selected ? 'fp-marker-selected' : ''}"
           style="--marker-color: ${color}">
        <span class="fp-marker-core"></span>
        <span class="fp-marker-label">${snapshot.registrationNo}</span>
      </div>
    `;

    const icon = L.divIcon({
      className: 'fp-marker-wrapper',
      html: iconHtml,
      iconSize: [32, 32],
      iconAnchor: [16, 16],
    });

    const popupHtml = `
      <div class="fp-popup">
        <div class="fp-popup-title">${snapshot.registrationNo}</div>
        <div class="fp-popup-row"><span>Type</span><strong>${snapshot.vehicleType}</strong></div>
        <div class="fp-popup-row"><span>Status</span><strong>${snapshot.status}</strong></div>
        <div class="fp-popup-row"><span>Speed</span><strong>${snapshot.speedKph.toFixed(1)} km/h</strong></div>
        <div class="fp-popup-row"><span>Coords</span><strong>${snapshot.latitude.toFixed(5)}, ${snapshot.longitude.toFixed(5)}</strong></div>
        <div class="fp-popup-row"><span>Freshness</span><strong>${freshness.isFresh ? 'Fresh' : 'Stale'} (${freshness.label})</strong></div>
      </div>
    `;

    if (!markerRef.current) {
      const marker = L.marker([snapshot.latitude, snapshot.longitude], { icon });
      marker.bindPopup(popupHtml);
      marker.on('click', () => onSelect(snapshot.vehicleId));
      marker.addTo(map);
      markerRef.current = marker;
    } else {
      markerRef.current.setLatLng([snapshot.latitude, snapshot.longitude]);
      markerRef.current.setIcon(icon);
      markerRef.current.setPopupContent(popupHtml);
    }
  }, [map, snapshot, freshness.isFresh, freshness.label, color, selected, onSelect]);

  useEffect(() => {
    return () => {
      if (markerRef.current) {
        markerRef.current.remove();
        markerRef.current = null;
      }
    };
  }, []);

  return null;
}
