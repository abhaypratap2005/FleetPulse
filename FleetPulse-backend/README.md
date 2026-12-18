# FleetPulse

FleetPulse is a real-time fleet tracking, telemetry ingestion, and dispatch platform built with Spring Boot, PostgreSQL, Redis GEO, Apache Kafka, STOMP WebSockets, and a React + Vite (JavaScript/JSX) dashboard.

## Project Structure

- `FleetPulse-backend/` (this directory) - Spring Boot backend, Flyway migrations (`V1`-`V4`), Docker/Compose stack (`compose.yaml`), Kubernetes Helm chart (`k8s/fleetpulse`), Jenkins CI/CD (`Jenkinsfile`), and Prometheus/Grafana monitoring (`monitoring/`).
- `../fleetpulse-frontend/` - React + Vite (`.js` / `.jsx`) live dashboard with Leaflet map, STOMP WebSocket streaming, freshness indicators, dispatch board, and fleet management.

For full-stack architecture, configuration reference, and API documentation, see the root [README.md](../README.md).

## Key Capabilities

- **Auth & RBAC**: Stateless JWT access tokens + rotating SHA-256 refresh tokens (`ADMIN`, `FLEET_MANAGER`, `DISPATCHER`, `DRIVER`, `TELEMETRY_DEVICE`).
- **Telemetry & Live Streaming**: Monotonic sequence validation, stale/future window checks, `/ws/live` STOMP over SockJS broadcasts to `/topic/vehicles` and `/topic/deliveries`, and `GET /api/v1/telemetry/locations/latest` snapshot resync.
- **Redis GEO + Kafka Outbox**: `GEOADD`/`GEOSEARCH` spatial candidate lookup (with PostgreSQL Haversine fallback), transactional `event_outbox` relay to Kafka, idempotent `processed_events` consumer deduplication, and Dead Letter Queues (`.dlq`).
- **Concurrency & Idempotency**: Pessimistic `SELECT FOR UPDATE` vehicle locking, PostgreSQL partial unique active-assignment indexes, and persistent `Idempotency-Key` replay protection on `POST /api/v1/deliveries/{id}/assignments`.
- **Observability**: Custom Micrometer counters exposed via `/actuator/prometheus`, Prometheus scrape config, and Grafana `fleet-ops` & `api-health` dashboards.

## Run Full Stack with Docker Compose

```powershell
docker compose up --build -d
```

- Frontend Dashboard: `http://localhost:3000`
- Backend API & Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- Prometheus: `http://localhost:9090`
- Grafana: `http://localhost:3001` (`admin` / `admin`)

## Local Development

```powershell
# Backend (requires Postgres, Redis, Kafka or set REDIS_ENABLED=false KAFKA_ENABLED=false)
.\mvnw.cmd spring-boot:run

# Frontend (from ../fleetpulse-frontend)
npm install
npm run dev
```

## Verification

```powershell
# Backend unit & web slice tests
.\mvnw.cmd test "-Dtest=!*IT"

# Full test suite including Testcontainers PostgreSQL integration tests (requires Docker)
.\mvnw.cmd test

# Frontend lint & build (from ../fleetpulse-frontend)
npm run lint
npm run build
```
