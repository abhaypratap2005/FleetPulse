import { apiClient } from './client';

export async function listVehicles(params) {
  const { data } = await apiClient.get('/api/v1/vehicles', { params });
  return data;
}

export async function createVehicle(payload) {
  const { data } = await apiClient.post('/api/v1/vehicles', payload);
  return data;
}

export async function updateVehicle(id, payload) {
  const { data } = await apiClient.patch(`/api/v1/vehicles/${id}`, payload);
  return data;
}

export async function fetchLatestSnapshots() {
  const { data } = await apiClient.get('/api/v1/telemetry/locations/latest');
  return data;
}

export async function fetchFreshnessHealth() {
  const { data } = await apiClient.get('/api/v1/telemetry/health/freshness');
  return data;
}

export async function listDeliveries(params) {
  const { data } = await apiClient.get('/api/v1/deliveries', { params });
  return data;
}

export async function createDelivery(payload) {
  const { data } = await apiClient.post('/api/v1/deliveries', payload);
  return data;
}

export async function updateDelivery(id, payload) {
  const { data } = await apiClient.patch(`/api/v1/deliveries/${id}`, payload);
  return data;
}

export async function searchCandidates(deliveryId, payload) {
  const { data } = await apiClient.post(
    `/api/v1/deliveries/${deliveryId}/candidates`,
    payload
  );
  return data;
}

export async function assignVehicle(deliveryId, vehicleId) {
  const { data } = await apiClient.post(
    `/api/v1/deliveries/${deliveryId}/assignments`,
    { vehicleId },
    {
      headers: {
        'Idempotency-Key': crypto.randomUUID(),
      },
    }
  );
  return data;
}

export async function cancelAssignment(deliveryId) {
  await apiClient.delete(`/api/v1/deliveries/${deliveryId}/assignment`);
}

export async function startDelivery(deliveryId) {
  const { data } = await apiClient.post(`/api/v1/deliveries/${deliveryId}/start`);
  return data;
}

export async function completeDelivery(deliveryId) {
  const { data } = await apiClient.post(`/api/v1/deliveries/${deliveryId}/complete`);
  return data;
}

export async function failDelivery(deliveryId) {
  const { data } = await apiClient.post(`/api/v1/deliveries/${deliveryId}/fail`);
  return data;
}
