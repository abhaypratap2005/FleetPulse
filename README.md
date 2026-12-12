# FleetPulse

FleetPulse is a real-time fleet tracking, telemetry ingestion, and delivery dispatch platform. It combines an event-driven Spring Boot backend (`FleetPulse-backend`) with a live React operations dashboard (`fleetpulse-frontend`), backed by PostgreSQL, Redis GEO, Apache Kafka, STOMP WebSockets, Prometheus, Grafana, and Kubernetes deployment manifests.

---

## Architecture Overview

```text
+-----------------------+        HTTPS / REST        +----------------------------------+
|  fleetpulse-frontend  | -------------------------> |       FleetPulse-backend         |
|  React 19 + Vite      | <------------------------- |  Spring Boot 4.1.1 / Java 17     |
|  Leaflet + STOMP WS   |   /ws/live (SockJS/STOMP)  |  Spring Security + JWT + Flyway  |
+-----------------------+                            +----+------------+------------+---+
                                                          |            |            |
                                                          v            v            v
                                                    +----------+  +--------+  +-----------+
                                                    |PostgreSQL|  | Redis  |  |  Kafka    |
                                                    |   17.2   |  |  7.4   |  |   3.9.0   |
                                                    | ACID +   |  |  GEO   |  | Outbox +  |
                                                    | Flyway   |  | Index  |  |   DLQ     |
                                                    +----------+  +--------+  +-----------+
                                                                                    |
                                                     +------------------------------+
                                                     v
                                              +--------------+     +---------------+
                                              |  Prometheus  | --> |    Grafana    |
                                              |  + Exporter  |     |  Dashboards   |
                                              +--------------+     +---------------+
```

### Design Highlights

- **Relational Source of Truth**: PostgreSQL stores fleet, delivery, telemetry, auth, outbox, and idempotency state via Flyway migrations (`V1` through `V4`). Assignment correctness is enforced inside database transactions using pessimistic `SELECT FOR UPDATE` vehicle locking and PostgreSQL partial unique active-assignment indexes.
- **Idempotent Dispatch**: `POST /api/v1/deliveries/{id}/assignments` supports persistent `Idempotency-Key` replay protection (`idempotency_keys`) to prevent duplicate dispatch under retries or network partitions.
- **Transactional Outbox and Kafka**: Domain events are written atomically to `event_outbox`, relayed asynchronously to Kafka (`fleetpulse.telemetry.events`, `fleetpulse.dispatch.events`), deduplicated by consumers via `processed_events`, and routed to `.dlq` topics upon failure.
- **Spatial Candidate Lookup**: Redis `GEOADD` and `GEOSEARCH` power low-latency proximity candidate search, with an automatic PostgreSQL Haversine fallback when Redis is disabled or unavailable.
- **Real-Time Streaming and Resync**: Ingested telemetry validates monotonic sequence numbers and stale/future timestamp windows, broadcasts updates over STOMP (`/ws/live` with SockJS and `/ws/live-raw` for native WebSocket clients) to `/topic/vehicles` and `/topic/deliveries`, and supports snapshot resync on reconnect via `GET /api/v1/telemetry/locations/latest`.

---

## Repository Structure

```text
FleetPulse/
|-- FleetPulse-backend/                 # Spring Boot REST API, WebSocket broker, Kafka relay, Flyway
|   |-- src/main/java/com/ord/ordsystem/
|   |   |-- api/                        # REST controllers, DTOs, and global exception handling
|   |   |-- config/                     # Kafka, Redis, WebSocket, OpenAPI, and Micrometer metrics
|   |   |-- domain/                     # JPA entities and enums
|   |   |-- events/                     # EventEnvelope definitions
|   |   |-- repository/                 # Spring Data JPA repositories
|   |   |-- security/                   # JWT auth filter, token provider, RBAC, STOMP auth interceptor
|   |   `-- service/                    # Dispatch, telemetry, Redis GEO, outbox relay, broadcaster
|   |-- src/main/resources/
|   |   |-- application.properties      # Environment-driven configuration
|   |   `-- db/migration/               # Flyway migrations (V1-V4)
|   |-- src/test/                       # Unit, web slice, and Testcontainers integration tests
|   |-- k8s/fleetpulse/                 # Helm chart (Deployments, Services, HPA, Ingress, Secrets)
|   |-- monitoring/                     # Prometheus scrape config & Grafana provisioning/dashboards
|   |-- compose.yaml                    # Full-stack Docker Compose definition
|   |-- Dockerfile                      # Multi-stage Maven + Temurin JRE 17 container build
|   |-- Jenkinsfile                     # End-to-end CI/CD pipeline (build, test, Docker, Helm)
|   `-- pom.xml                         # Maven build descriptor
|-- fleetpulse-frontend/                # React + Vite SPA served by Nginx in production
|   |-- src/
|   |   |-- api/                        # Axios client with JWT refresh interceptor & endpoint wrappers
|   |   |-- components/                 # Navbar, VehicleMarker, FreshnessIndicator
|   |   |-- hooks/                      # useWebSocket (STOMP reconnect/resync), useFreshness
|   |   `-- pages/                      # LoginPage, LiveMapPage, DispatchBoardPage, FleetManagementPage
|   |-- scripts/lint.mjs                # esbuild-based JSX/JS syntax check
|   |-- Dockerfile                      # Multi-stage Node 22 + unprivileged Nginx 1.27 build
|   |-- nginx.conf                      # Reverse proxy for /api/* and /ws/* + SPA fallback
|   |-- vite.config.js                  # Dev server & proxy configuration
|   `-- package.json                    # Frontend dependencies and scripts
`-- LICENSE                             # MIT License
```

---

## Technology Stack

| Layer | Technologies |
| --- | --- |
| **Backend** | Java 17 (Java 21 LTS compatible), Spring Boot 4.1.1, Spring Web, Spring Data JPA, Spring Security, Spring WebSocket (STOMP), Spring Kafka, Spring Data Redis, Flyway, JJWT 0.12.6, Springdoc OpenAPI 2.8.9 |
| **Frontend** | React 19, Vite 6, React Router 7, TanStack React Query 5, Axios, Leaflet, `@stomp/stompjs`, `sockjs-client`, Lucide React |
| **Data & Messaging** | PostgreSQL 17.2, Redis 7.4, Apache Kafka 3.9.0 (KRaft mode) |
| **Observability** | Micrometer Prometheus Registry, Prometheus v3.2.0, `kafka-exporter` v1.8.0, Grafana v11.5.2 |
| **Container & Delivery** | Docker, Docker Compose, Nginx 1.27 (unprivileged), Kubernetes Helm Chart, Jenkins |
| **Testing** | JUnit 5, Spring Boot Test, H2 (unit/slice tests), Testcontainers PostgreSQL 1.20.4 (`*IT` integration tests) |

---

## Core Capabilities

### Authentication and Role-Based Access Control

Stateless JWT access tokens paired with rotating SHA-256 hashed refresh tokens stored in PostgreSQL (`refresh_tokens`). Five roles govern API access:

- `ADMIN`: Full user management, role assignment, fleet, telemetry health, and read access.
- `FLEET_MANAGER`: Vehicle registration/updates, fleet visibility, and telemetry freshness monitoring.
- `DISPATCHER`: Delivery creation/updates, candidate lookup, vehicle assignment/unassignment, and lifecycle transitions.
- `DRIVER`: Delivery execution transitions (`start`, `complete`, `fail`).
- `TELEMETRY_DEVICE`: Single and batch GPS location ingestion.

### Live Dashboard (`fleetpulse-frontend`)

- **Live Map (`/`)**: Interactive Leaflet map plotting vehicle markers, status, speed, heading, and per-vehicle telemetry freshness indicators with manual and automatic reconnect snapshot resync.
- **Dispatch Board (`/dispatch`)**: Create deliveries, query proximity-ranked vehicle candidates, assign/unassign vehicles, and advance delivery states.
- **Fleet Management (`/fleet`)**: Register and manage vehicles, capacity, type, availability status, and latest telemetry readings.
- **Authentication (`/login`)**: JWT login flow with automatic token refresh on `401` responses via Axios interceptors.

---

## Quick Start (Docker Compose)

Run the entire stack (PostgreSQL, Redis, Kafka, Backend, Frontend, Kafka Exporter, Prometheus, Grafana) from `FleetPulse-backend`:

```powershell
cd FleetPulse-backend
docker compose up --build -d
```

Once healthy, access the services at:

| Service | URL | Notes |
| --- | --- | --- |
| **Frontend Dashboard** | `http://localhost:3000` | Nginx proxies `/api` and `/ws` to `backend:8080` |
| **Backend API** | `http://localhost:8080` | Base path `/api/v1` |
| **Swagger UI / OpenAPI** | `http://localhost:8080/swagger-ui/index.html` | Raw spec at `/v3/api-docs` |
| **Actuator Health & Metrics** | `http://localhost:8080/actuator/health` | Prometheus scrape at `/actuator/prometheus` |
| **Prometheus** | `http://localhost:9090` | Scrapes backend and `kafka-exporter` |
| **Grafana** | `http://localhost:3001` | Default credentials: `admin` / `admin` (override via `GRAFANA_ADMIN_PASSWORD`) |

To stop and remove containers (keep `-v` if you also want to wipe database/Kafka volumes):

```powershell
docker compose down
```

---

## Local Development Setup

### Prerequisites

- JDK 17 or higher
- Node.js 20+ (Node 22 recommended) and npm
- Docker Desktop (for infrastructure services and Testcontainers `*IT` integration tests)

### 1. Start Infrastructure Dependencies

Start PostgreSQL, Redis, and Kafka using Docker Compose:

```powershell
cd FleetPulse-backend
docker compose up -d postgres redis kafka
```

### 2. Run the Backend

From `FleetPulse-backend`:

```powershell
# Windows (PowerShell)
.\mvnw.cmd spring-boot:run

# macOS / Linux
./mvnw spring-boot:run
```

If running without Redis or Kafka locally, disable them via environment variables:

```powershell
$env:REDIS_ENABLED="false"
$env:KAFKA_ENABLED="false"
.\mvnw.cmd spring-boot:run
```

> Note: The default PostgreSQL credentials in `application.properties` are `postgres` / `1234` on `jdbc:postgresql://localhost:5432/fleetpulse`. If using the `compose.yaml` Postgres container directly, set `DATABASE_USERNAME=fleetpulse` and `DATABASE_PASSWORD=fleetpulse`.

### 3. Run the Frontend

From `fleetpulse-frontend`:

```powershell
npm install
npm run dev
```

The Vite dev server runs on `http://localhost:5173` and automatically proxies `/api` and `/ws` requests to `http://localhost:8080`.

---

## Configuration Reference

| Variable | Default (`application.properties`) | Description |
| --- | --- | --- |
| `PORT` | `8080` | Backend HTTP port |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/fleetpulse` | PostgreSQL JDBC URL |
| `DATABASE_USERNAME` | `postgres` (`fleetpulse` in Compose) | Database username |
| `DATABASE_PASSWORD` | `1234` (`fleetpulse` in Compose) | Database password |
| `FLYWAY_ENABLED` | `true` | Enables schema migrations on startup |
| `JWT_SECRET` | Dev-only Base64 default | Base64-encoded HMAC signing key (must override in production) |
| `JWT_ACCESS_EXPIRY_SECONDS` | `900` | Access token TTL in seconds (15 minutes) |
| `JWT_REFRESH_EXPIRY_SECONDS` | `604800` | Refresh token TTL in seconds (7 days) |
| `JWT_ISSUER` | `fleetpulse` | JWT `iss` claim |
| `REDIS_ENABLED` | `true` | Enables Redis GEO indexing/lookup |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Redis connection settings |
| `KAFKA_ENABLED` | `true` | Enables outbox relay and Kafka consumers |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka broker address |
| `KAFKA_CONSUMER_GROUP` | `fleetpulse-telemetry-consumers` | Kafka consumer group ID |
| `OUTBOX_POLL_MS` / `OUTBOX_BATCH_SIZE` | `1000` / `50` | Outbox relay polling interval and batch size |
| `TELEMETRY_MAX_AGE_SECONDS` | `300` | Maximum allowed age of incoming telemetry timestamps |
| `TELEMETRY_FUTURE_SKEW_SECONDS` | `30` | Allowed future clock skew for telemetry timestamps |
| `TELEMETRY_FRESHNESS_SECONDS` | `120` | Threshold marking vehicle telemetry as fresh vs. stale |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://localhost:3000,http://localhost` | Allowed CORS origins |
| `GRAFANA_ADMIN_PASSWORD` | `admin` | Grafana admin password when using `compose.yaml` |

---

## API and WebSocket Surface

### REST Endpoints (`/api/v1`)

- **Authentication (`/api/v1/auth`)**: `POST /register`, `POST /login`, `POST /refresh`, `POST /logout`
- **Users (`/api/v1/users`)**: `GET /me`, `GET /`, `PATCH /{id}/roles`
- **Vehicles (`/api/v1/vehicles`)**: `POST /`, `GET /`, `GET /{id}`, `PATCH /{id}`, `GET /{id}/location/latest`
- **Telemetry (`/api/v1/telemetry`)**: `POST /locations`, `POST /locations/batch`, `GET /vehicles/{vehicleId}/latest`, `GET /vehicles/{vehicleId}/history`, `GET /locations/latest`, `GET /health/freshness`
- **Deliveries & Dispatch (`/api/v1/deliveries`)**: `POST /`, `GET /`, `GET /{id}`, `PATCH /{id}`, `POST /{id}/candidates`, `POST /{id}/assignments`, `DELETE /{id}/assignment`, `POST /{id}/start`, `POST /{id}/complete`, `POST /{id}/fail`

Interactive schemas and request/response payloads are documented at `http://localhost:8080/swagger-ui/index.html`.

### WebSocket / STOMP

- **Endpoints**: `/ws/live` (SockJS) and `/ws/live-raw` (native WebSocket)
- **Authentication**: JWT validated on STOMP `CONNECT` frames by `WebSocketSecurityConfig`
- **Broadcast Topics**:
  - `/topic/vehicles` - Live vehicle telemetry updates
  - `/topic/deliveries` - Delivery and assignment state changes

---

## Observability

`FleetPulse-backend` exports JVM, HTTP, database, and custom business counters at `/actuator/prometheus`:

- `fleetpulse_telemetry_ingest_total`
- `fleetpulse_dispatch_attempts_total` (tagged by `outcome`: `success`, `conflict`, `error`)
- `fleetpulse_outbox_published_total`
- `fleetpulse_kafka_dlq_total`
- `fleetpulse_websocket_broadcast_total`

Pre-provisioned Grafana dashboards in `FleetPulse-backend/monitoring/grafana/dashboards/`:

- `fleet-ops.json` - Telemetry ingestion throughput, dispatch outcomes, outbox lag/publish rate, DLQ count, and WebSocket broadcasts
- `api-health.json` - HTTP latency, error rates, and JVM/HikariCP health

---

## Testing and Verification

### Backend Tests

From `FleetPulse-backend`:

```powershell
# Fast unit and web-slice tests (uses H2, no Docker required)
.\mvnw.cmd test "-Dtest=!*IT"

# Full test suite including Testcontainers PostgreSQL integration & concurrency tests (requires Docker)
.\mvnw.cmd test
```

### Frontend Verification

From `fleetpulse-frontend`:

```powershell
# Syntax and JSX check across all JS/JSX files
npm run lint

# Production bundle build
npm run build
```

---

## Deployment and CI/CD

- **Kubernetes (Helm)**: A production-ready chart is located at `FleetPulse-backend/k8s/fleetpulse/` with configurable replicas, HPA autoscaling, Nginx Ingress, ConfigMaps, and Secrets (`values.yaml`).
  ```bash
  helm upgrade --install fleetpulse ./FleetPulse-backend/k8s/fleetpulse \
    --namespace fleetpulse --create-namespace
  ```
- **Jenkins Pipeline**: `FleetPulse-backend/Jenkinsfile` defines a 9-stage CI/CD workflow covering checkout, Maven compilation, unit tests, frontend lint and build, JAR packaging, multi-image Docker builds, GHCR push, and Helm deployment on `main`.

---

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE) for details.