# Warehouse & Inventory Management System (WMS)

A backend REST API for running a warehouse: products (SKUs), warehouses and bin locations,
stock levels, inbound receiving and putaway, outbound order allocation, picking and shipping,
stock adjustments with approval, bulk CSV uploads and inventory reports.

Built to apply real warehouse-management concepts from industry experience on an enterprise
SCM / DOMS / WMS platform.

> Status: in progress. Phase 4 (inbound orders: create, receive, putaway) is done.

## Tech stack

| Area | Technology |
| --- | --- |
| Language | Java 25 |
| Framework | Spring Boot 4 (Web MVC, Data JPA, Validation, Actuator) |
| Database | PostgreSQL 16, schema managed by Flyway |
| API docs | springdoc-openapi (Swagger UI) |
| Build | Maven |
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

## API (so far)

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

Stock changes are transactional and logged. Concurrent updates use optimistic locking with one
retry, then return 409.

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

## Configuration

| Variable | Default | Purpose |
| --- | --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5433/wms` | JDBC URL |
| `DB_USER` | `wms_user` | Database user |
| `DB_PASS` | `wms_pass` | Database password |
| `SPRING_PROFILES_ACTIVE` | `dev` | `dev` (local) or `docker` |

## Roadmap

- [x] Phase 1: project setup, Flyway schema, Swagger, Docker Compose
- [x] Phase 2: warehouses, locations and products CRUD
- [x] Phase 3: inventory view, transfers, movement history
- [x] Phase 4: inbound receiving and putaway
- [ ] Phase 5: outbound allocate, pick, ship, cancel
- [ ] Phase 6: stock adjustments with approval
- [ ] Phase 7: JWT security and roles
- [ ] Phase 8: async bulk CSV upload
- [ ] Phase 9: reports and low-stock alerts
- [ ] Phase 10: unit and integration tests
- [ ] Phase 11: Dockerfile, deployment, seed data
