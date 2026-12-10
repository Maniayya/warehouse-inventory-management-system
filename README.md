# Warehouse & Inventory Management System (WMS)

A backend REST API for running a warehouse: products and bin locations, stock levels, inbound
receiving and putaway, FIFO order allocation, picking and shipping, stock adjustments with
approval, bulk CSV import and inventory reports.

Built to apply warehouse-management concepts from industry experience on an enterprise
SCM / DOMS / WMS platform.

![Swagger UI](docs/images/swagger-ui.png)

## What it shows

- **Stock that cannot go wrong:** every change is one transaction with an audit record, guarded by
  database constraints and optimistic locking (retry once, then HTTP 409).
- **Real warehouse flows:** receive → put away → allocate (first in, first out) → pick → ship.
- **Security:** stateless JWT, BCrypt, three roles in a hierarchy.
- **Background work:** CSV import on a bounded thread pool; a scheduled low-stock job.
- **Tests:** unit tests and integration tests against a real PostgreSQL (Testcontainers), with a
  coverage gate in the build.

## Quick start (only Docker needed)

```bash
cp .env.example .env      # then fill in JWT_SECRET, ADMIN_PASSWORD and DEMO_PASSWORD
docker compose --profile app up --build
```

Open http://localhost:8080/swagger-ui.html, call `POST /api/v1/auth/login`, then click
**Authorize** and paste the token.

The first start loads demo data: 2 warehouses, 20 locations and 50 products with stock (some of
them low).

| User | Role | Password |
| --- | --- | --- |
| `admin` | ADMIN | your `ADMIN_PASSWORD` |
| `manager` | MANAGER | your `DEMO_PASSWORD` |
| `operator` | OPERATOR | your `DEMO_PASSWORD` |

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/v1/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"manager","password":"<DEMO_PASSWORD>"}' | python3 -c "import sys,json;print(json.load(sys.stdin)['accessToken'])")
curl -H "Authorization: Bearer $TOKEN" localhost:8080/api/v1/reports/low-stock
```

## Tech stack

| Area | Technology |
| --- | --- |
| Language / framework | Java 25, Spring Boot 4 (Web MVC, Data JPA, Validation, Actuator) |
| Database | PostgreSQL 16, schema managed by Flyway |
| Security | Spring Security, JWT (HS256), BCrypt |
| API docs | springdoc-openapi (Swagger UI) |
| Testing | JUnit, Mockito, Testcontainers, JaCoCo |
| Build and run | Maven, Docker (multi-stage), Docker Compose |

## Architecture

Package by feature: each feature has its own controller, service, repository, DTOs and entities.

```mermaid
flowchart LR
    client([Client]) --> security[JWT and role check]
    security --> controller[Controllers<br/>validate DTOs]
    controller --> service[Services<br/>business rules, transactions]
    service --> stock[StockService<br/>the only way stock changes]
    service --> repo[Repositories]
    stock --> repo
    repo --> db[(PostgreSQL)]
    controller -. errors .-> handler[GlobalExceptionHandler<br/>one JSON error format]
    upload[Upload thread pool] --> service
    scheduler[Daily low-stock job] --> service
```

## Order flows

Inbound order:

```mermaid
stateDiagram-v2
    direction LR
    [*] --> CREATED
    CREATED --> RECEIVED: receive into the dock
    RECEIVED --> PUTAWAY_DONE: put away to storage
```

Outbound order:

```mermaid
stateDiagram-v2
    direction LR
    [*] --> CREATED
    CREATED --> ALLOCATED: allocate, reserve oldest stock
    ALLOCATED --> PICKED: pick, stock leaves the bin
    PICKED --> SHIPPED: ship
    CREATED --> CANCELLED: cancel
    ALLOCATED --> CANCELLED: cancel, release
```

Stock adjustment:

```mermaid
stateDiagram-v2
    direction LR
    [*] --> APPROVED: 10 units or fewer
    [*] --> PENDING: more than 10 units
    PENDING --> APPROVED: manager approves, stock changes
    PENDING --> REJECTED: manager rejects
```

## Business rules and where they live

| Rule | How it is enforced |
| --- | --- |
| Stock never goes negative; reserved never exceeds on hand | `Inventory` methods, plus database `CHECK` constraints |
| Every stock change is transactional and recorded | All changes go through `StockService`, which writes a `StockMovement` |
| Goods arrive in RECEIVING and are put away to STORAGE | `InboundOrderService` checks location types |
| Allocation is first in, first out and all or nothing | `StockService.reserveFifo` |
| Big adjustments need a manager | `StockAdjustmentService`, threshold in `application.yml` |
| Concurrent updates are safe | `@Version` columns, one retry, then 409 |
| Only valid status changes | Each service checks the current status (422) |

## Database design

```mermaid
erDiagram
    WAREHOUSES ||--o{ LOCATIONS : has
    PRODUCTS ||--o{ INVENTORY : stocked_as
    LOCATIONS ||--o{ INVENTORY : holds
    PRODUCTS ||--o{ STOCK_MOVEMENTS : moves
    LOCATIONS ||--o{ STOCK_MOVEMENTS : from_or_to
    WAREHOUSES ||--o{ INBOUND_ORDERS : receives
    INBOUND_ORDERS ||--|{ INBOUND_ORDER_LINES : contains
    PRODUCTS ||--o{ INBOUND_ORDER_LINES : expected
    WAREHOUSES ||--o{ OUTBOUND_ORDERS : ships
    OUTBOUND_ORDERS ||--|{ OUTBOUND_ORDER_LINES : contains
    PRODUCTS ||--o{ OUTBOUND_ORDER_LINES : ordered
    PRODUCTS ||--o{ STOCK_ADJUSTMENTS : corrected
    LOCATIONS ||--o{ STOCK_ADJUSTMENTS : at
    OUTBOUND_ORDER_LINES ||--o{ OUTBOUND_ALLOCATIONS : reserved_by
    INVENTORY ||--o{ OUTBOUND_ALLOCATIONS : reserved_from
    PRODUCTS ||--o{ LOW_STOCK_ALERTS : raises

    WAREHOUSES {
        bigint id PK
        varchar code UK
        varchar name
    }
    LOCATIONS {
        bigint id PK
        bigint warehouse_id FK
        varchar code
        varchar type "RECEIVING, STORAGE, PICKING, SHIPPING"
    }
    PRODUCTS {
        bigint id PK
        varchar sku UK
        varchar name
        int reorder_level
        numeric unit_price
    }
    INVENTORY {
        bigint id PK
        bigint product_id FK
        bigint location_id FK
        int quantity_on_hand
        int quantity_reserved
        bigint version "optimistic lock"
    }
    STOCK_MOVEMENTS {
        bigint id PK
        bigint product_id FK
        bigint from_location_id FK
        bigint to_location_id FK
        int quantity
        varchar movement_type
    }
    INBOUND_ORDERS {
        bigint id PK
        varchar order_no UK
        varchar status
    }
    INBOUND_ORDER_LINES {
        bigint id PK
        int expected_qty
        int received_qty
    }
    OUTBOUND_ORDERS {
        bigint id PK
        varchar order_no UK
        varchar status
    }
    OUTBOUND_ORDER_LINES {
        bigint id PK
        int ordered_qty
        int allocated_qty
    }
    STOCK_ADJUSTMENTS {
        bigint id PK
        int quantity_change
        varchar status
    }
```

Also: `users` (login and roles) and `upload_jobs` (CSV import tracking).

## Security and roles

Every endpoint except login, Swagger and health needs `Authorization: Bearer <token>`. Tokens last
60 minutes.

| Role | Can do (and everything the roles below it can) |
| --- | --- |
| `OPERATOR` | Read everything except users and reports; receive, put away, transfer, allocate, pick, ship, request adjustments |
| `MANAGER` | Approve and reject adjustments; reports and low-stock alerts |
| `ADMIN` | Manage users; upload CSV files; create, change and delete warehouses, locations and products |

## API

Full request and response details are in Swagger UI.

| Endpoint | Purpose |
| --- | --- |
| `POST /api/v1/auth/login`, `GET /api/v1/auth/me` | Log in; the logged-in user |
| `GET/POST/PUT /api/v1/users` | Manage users |

| Resource | Base path | Filters |
| --- | --- | --- |
| Warehouses | `/api/v1/warehouses` | `code`, `name`, `active` |
| Locations | `/api/v1/warehouses/{warehouseId}/locations` | `code`, `type`, `active` |
| Products | `/api/v1/products` | `sku`, `name`, `category`, `active` |

Each supports GET (list and by id), POST, PUT and DELETE (deactivates). Lists accept `page`,
`size` (max 100) and `sort` (low-stock is always sorted by shortage). Errors share one JSON format.

| Endpoint | Purpose |
| --- | --- |
| `GET /api/v1/inventory?productId=&warehouseId=&locationId=` | Stock by product, warehouse or location |
| `POST /api/v1/inventory/transfer` | Move stock between locations |
| `GET /api/v1/stock-movements?productId=&type=&from=&to=` | Stock movement history |

| Endpoint | Purpose |
| --- | --- |
| `POST /api/v1/inbound-orders` | Create an inbound order (CREATED) |
| `GET /api/v1/inbound-orders?status=&warehouseId=&orderNo=&supplier=` | List orders |
| `POST /api/v1/inbound-orders/{id}/receive` | Receive goods into a RECEIVING location (RECEIVED) |
| `POST /api/v1/inbound-orders/{id}/putaway` | Move goods to STORAGE locations (PUTAWAY_DONE) |

| Endpoint | Purpose |
| --- | --- |
| `POST /api/v1/outbound-orders` | Create a sales order (CREATED) |
| `GET /api/v1/outbound-orders?status=&warehouseId=&orderNo=&customer=` | List orders |
| `POST /api/v1/outbound-orders/{id}/allocate` | Reserve stock, oldest first (ALLOCATED) |
| `POST /api/v1/outbound-orders/{id}/pick` | Take reserved stock out (PICKED) |
| `POST /api/v1/outbound-orders/{id}/ship` | Close the order (SHIPPED) |
| `POST /api/v1/outbound-orders/{id}/cancel` | Release reservations (CANCELLED) |
| `POST /api/v1/adjustments` | Request a stock correction (+/-); applied at once up to the threshold, otherwise PENDING |
| `GET /api/v1/adjustments?status=&productId=&locationId=` | List adjustments |
| `POST /api/v1/adjustments/{id}/approve` | Approve a PENDING adjustment, stock changes now |
| `POST /api/v1/adjustments/{id}/reject` | Reject a PENDING adjustment |
| `POST /api/v1/uploads/products` | Bulk-create products from a CSV file; returns 202 and a job (ADMIN) |
| `GET /api/v1/uploads/{id}` | Job progress and the rows that failed |
| `GET /api/v1/uploads?status=` | List upload jobs |
| `GET /api/v1/reports/low-stock?warehouseId=&category=` | Products with free stock below their reorder level |
| `GET /api/v1/reports/stock-valuation?warehouseId=` | Value of stock on hand, by warehouse and category |
| `GET /api/v1/reports/top-moving?days=&limit=&warehouseId=` | Most picked products |
| `GET /api/v1/reports/daily-summary?date=&warehouseId=` | Movement totals for one day |
| `GET /api/v1/reports/low-stock/alerts?status=` | Alerts raised by the daily job |
| `POST /api/v1/reports/low-stock/check` | Run the low-stock check now |

### Bulk upload

A products CSV (max 2 MB / 5,000 rows) with the columns
`sku,name,unitOfMeasure,reorderLevel,unitPrice` and optionally `description,category,active`.
See [docs/sample-products.csv](docs/sample-products.csv) (its last row is wrong on purpose).

```bash
curl -H "Authorization: Bearer $TOKEN" -F file=@docs/sample-products.csv localhost:8080/api/v1/uploads/products
```

This needs an admin token. The file is processed in the background; good rows are saved even if
others fail.

## Develop locally

Prerequisites: Java 25 and Docker.

```bash
docker compose up -d        # PostgreSQL only, on port 5433
./mvnw spring-boot:run      # dev profile
```

The `dev` profile has built-in development credentials (`admin` / `Admin@12345`) and loads no demo
data unless you set `SEED_DEMO_DATA=true` and `DEMO_PASSWORD`.

## Tests

Docker must be running. The tests start their own throwaway PostgreSQL.

```bash
./mvnw test      # all tests
./mvnw verify    # tests, jar, and a failure if any service class is below 70% line coverage
open target/site/jacoco/index.html
```

A [Postman collection](postman/wms.postman_collection.json) walks through every flow.

## Configuration

| Variable | Default | Purpose |
| --- | --- | --- |
| `DB_URL` | local port 5433 | JDBC URL |
| `DB_USER` / `DB_PASS` | `wms_user` / `wms_pass` | Database login |
| `JWT_SECRET` | dev profile only | Signs tokens, 32+ characters; required otherwise |
| `ADMIN_USERNAME` / `ADMIN_PASSWORD` | `admin` / dev profile only | First admin, created only when no user exists |
| `SEED_DEMO_DATA` | `false` (`true` in Compose) | Load demo data |
| `DEMO_PASSWORD` | none | Password of the demo manager and operator |
| `APP_TIME_ZONE` | `Asia/Kolkata` | Report days and the 08:00 low-stock job |
| `PORT` | `8080` | HTTP port |
| `SPRING_PROFILES_ACTIVE` | `dev` | `dev` or `docker` |

## Deploying

The image runs on any container host with a PostgreSQL database. For example, Render (web service
built from the `Dockerfile`) with a Neon database: set `SPRING_PROFILES_ACTIVE=docker`, `DB_URL`
(`jdbc:postgresql://<host>/<database>?sslmode=require`), `DB_USER`, `DB_PASS`, `JWT_SECRET` and
`ADMIN_PASSWORD`, and use `/actuator/health` as the health check. These steps have not been tried
on a live host yet.

## Known limits

- One application instance: the upload queue is in memory and the daily job has no shared lock.
- No refresh tokens or logout; a deactivated user's token works until it expires.
- No partial picking or shipping.
