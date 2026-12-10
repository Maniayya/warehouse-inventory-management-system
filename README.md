# Warehouse & Inventory Management System (WMS)

A backend REST API for running a warehouse: products (SKUs), warehouses and bin locations,
stock levels, inbound receiving and putaway, outbound order allocation, picking and shipping,
stock adjustments with approval, bulk CSV uploads and inventory reports.

Built to apply real warehouse-management concepts from industry experience on an enterprise
SCM / DOMS / WMS platform.

> Status: in progress. Phase 10 (tests and Postman collection) is done.

## Tech stack

| Area | Technology |
| --- | --- |
| Language | Java 25 |
| Framework | Spring Boot 4 (Web MVC, Data JPA, Validation, Actuator) |
| Database | PostgreSQL 16, schema managed by Flyway |
| Security | Spring Security, stateless JWT (HS256), BCrypt, role hierarchy |
| API docs | springdoc-openapi (Swagger UI) |
| Build | Maven |
| Testing | JUnit, Mockito, Testcontainers (real PostgreSQL), JaCoCo |
| Local infra | Docker Compose |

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

Also: `users` (login and roles) and `upload_jobs` (async CSV upload tracking).

Key rules enforced in the database as well as in code: stock can never be negative,
reserved stock can never exceed stock on hand, and every inventory row carries a
`version` column for optimistic locking.

## Security and roles

Every endpoint except login, Swagger and health needs `Authorization: Bearer <token>`.
Get a token from `POST /api/v1/auth/login`. Tokens last 60 minutes.

| Role | Can do (and everything the roles below it can) |
| --- | --- |
| `OPERATOR` | Read everything; receive, put away, transfer, allocate, pick, ship, request adjustments |
| `MANAGER` | Approve and reject adjustments; reports and low-stock alerts |
| `ADMIN` | Manage users; upload CSV files; create, change and delete warehouses, locations and products |

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/v1/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"Admin@12345"}' | python3 -c "import sys,json;print(json.load(sys.stdin)['accessToken'])")
curl -H "Authorization: Bearer $TOKEN" localhost:8080/api/v1/products
```

In Swagger UI click **Authorize** and paste the token. In the `dev` profile the first admin is
`admin` / `Admin@12345`; other environments must set `JWT_SECRET` and `ADMIN_PASSWORD`.

## API (so far)

| Endpoint | What |
| --- | --- |
| `POST /api/v1/auth/login` | Log in, returns a JWT (public) |
| `GET /api/v1/auth/me` | The logged-in user |
| `GET/POST/PUT /api/v1/users` | Manage users (ADMIN) |

| Resource | Base path | Filters |
| --- | --- | --- |
| Warehouses | `/api/v1/warehouses` | `code`, `name`, `active` |
| Locations | `/api/v1/warehouses/{warehouseId}/locations` | `code`, `type`, `active` |
| Products | `/api/v1/products` | `sku`, `name`, `category`, `active` |

Each supports GET (list and by id), POST, PUT and DELETE (deactivates). Lists accept `page`,
`size` (max 100) and `sort`. Errors share one JSON format.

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

Stock changes are transactional and logged. Concurrent updates use optimistic locking with one
retry, then return 409.

### Bulk upload

A products CSV (max 2 MB / 5,000 rows) with the columns
`sku,name,unitOfMeasure,reorderLevel,unitPrice` and optionally `description,category,active`.
See [docs/sample-products.csv](docs/sample-products.csv) (its last row is wrong on purpose).

```bash
curl -H "Authorization: Bearer $TOKEN" -F file=@docs/sample-products.csv localhost:8080/api/v1/uploads/products
curl -H "Authorization: Bearer $TOKEN" localhost:8080/api/v1/uploads/1
```

The file is processed on a background thread. Good rows are saved even if others fail.

## Run locally

Prerequisites: Java 25, Docker Desktop.

```bash
# 1. Start PostgreSQL (exposed on port 5433)
docker compose up -d

# 2. Start the API (uses wms_user / wms_pass by default)
./mvnw spring-boot:run
```

Using your own PostgreSQL instead of Docker? Pass your credentials:

```bash
DB_USER=<user> DB_PASS=<password> ./mvnw spring-boot:run
```

Flyway creates all tables on the first start.

| URL | What |
| --- | --- |
| http://localhost:8080/swagger-ui.html | Swagger UI (API docs) |
| http://localhost:8080/v3/api-docs | OpenAPI spec (JSON) |
| http://localhost:8080/actuator/health | Health check |

## Tests

Docker must be running. The tests start their own throwaway PostgreSQL (Testcontainers), so they
never touch your data and do not need `docker compose up`.

```bash
./mvnw test      # all tests
./mvnw verify    # tests, jar, and a build failure if any service class is below 70% line coverage
open target/site/jacoco/index.html   # coverage report
```

## Postman

Import [postman/wms.postman_collection.json](postman/wms.postman_collection.json) and run the folders
in order against a running app. Logging in stores the token and created ids are saved automatically.

## Configuration

| Variable | Default | Purpose |
| --- | --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5433/wms` | JDBC URL |
| `DB_USER` | `wms_user` | Database user |
| `DB_PASS` | `wms_pass` | Database password |
| `JWT_SECRET` | dev profile only | Signs tokens, 32+ characters. The app will not start without it outside `dev` |
| `ADMIN_USERNAME` | `admin` | First admin, created only when no user exists |
| `ADMIN_PASSWORD` | dev profile only | Password of the first admin |
| `APP_TIME_ZONE` | `Asia/Kolkata` | Time zone for report days and the 08:00 low-stock job |
| `SPRING_PROFILES_ACTIVE` | `dev` | `dev` (local) or `docker` |

## Roadmap

- [x] Phase 1: project setup, Flyway schema, Swagger, Docker Compose
- [x] Phase 2: warehouses, locations and products CRUD
- [x] Phase 3: inventory view, transfers, movement history
- [x] Phase 4: inbound receiving and putaway
- [x] Phase 5: outbound allocate, pick, ship, cancel
- [x] Phase 6: stock adjustments with approval
- [x] Phase 7: JWT security and roles
- [x] Phase 8: async bulk CSV upload
- [x] Phase 9: reports and low-stock alerts
- [x] Phase 10: unit and integration tests
- [ ] Phase 11: Dockerfile, deployment, seed data
