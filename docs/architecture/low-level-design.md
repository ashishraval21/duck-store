# Low-level design

## Backend packages

```mermaid
flowchart TB
    subgraph warehouse
        wc[controller] --> ws[service]
        ws --> wr[repository]
        wr --> we[entity]
        ws --> wd[dto]
        wapi[api]
        ws -. implements .-> wapi
    end
    subgraph store
        sc[controller] --> ss[service]
        ss --> pk[packaging]
        ss --> pr[pricing]
        pk --> dom[domain]
        pr --> dom
    end
    ss --> wapi
```

`ArchitectureTest` fails the build if the store reaches past `warehouse.api`, if the warehouse
depends on the store, or if pricing or packaging touch web or persistence code.

## Pricing components

```mermaid
classDiagram
    class OrderPricingService
    class PackagingPolicy
    class ProtectionSelector
    class ProtectionStrategy {
        <<interface>>
    }
    class PricingEngine
    class PriceAdjustment {
        <<interface>>
    }
    class ShippingCharge {
        <<interface>>
    }
    OrderPricingService --> PackagingPolicy
    OrderPricingService --> ProtectionSelector
    OrderPricingService --> PricingEngine
    ProtectionSelector --> ProtectionStrategy
    ProtectionStrategy <|.. AirProtection
    ProtectionStrategy <|.. LandProtection
    ProtectionStrategy <|.. SeaProtection
    PricingEngine --> PriceAdjustment
    PricingEngine --> ShippingCharge
    PriceAdjustment <|.. QuantityDiscount
    PriceAdjustment <|.. PackagingAdjustment
    PriceAdjustment <|.. DestinationAdjustment
    ShippingCharge <|.. LandShipping
    ShippingCharge <|.. SeaShipping
    ShippingCharge <|.. AirShipping
```

## Database

```mermaid
erDiagram
    DUCK {
        bigint id PK
        varchar color
        varchar size
        numeric price
        int quantity
        boolean deleted
        bigint version
    }
    IDEMPOTENCY_KEY {
        varchar idempotency_key PK
        char request_hash
        boolean created
        text response_body
        timestamptz recorded_at
    }
```

## Sequence: add a duck

```mermaid
sequenceDiagram
    participant UI
    participant C as DuckController
    participant S as DuckService
    participant DB as PostgreSQL
    UI->>C: POST /api/v1/ducks
    C->>C: validate
    C->>S: add(request)
    S->>DB: INSERT ... ON CONFLICT DO UPDATE ... RETURNING
    DB-->>S: row (version 0 means inserted)
    S-->>C: duck, created
    C-->>UI: 201 created or 200 merged
```

## Sequence: two simultaneous adds

```mermaid
sequenceDiagram
    participant A as Request A
    participant B as Request B
    participant DB as PostgreSQL
    A->>DB: upsert Red/Large/10, +1
    Note over DB: A inserts, holds the index entry
    B->>DB: upsert Red/Large/10, +1
    Note over DB: B conflicts and waits for A
    A->>DB: commit
    Note over DB: B updates the committed row, quantity 2
    B->>DB: commit
```

## Sequence: retried add

```mermaid
sequenceDiagram
    participant UI
    participant API
    participant DB as PostgreSQL
    UI->>API: POST with Idempotency-Key k
    API->>DB: claim k, upsert, store response, commit
    Note over API,UI: response lost
    UI->>API: POST with key k again
    API->>DB: claim k (already taken), read stored response
    API-->>UI: same status and body, stock unchanged
```

## Sequence: price an order

```mermaid
sequenceDiagram
    participant Client
    participant S as OrderPricingService
    participant Cat as DuckPriceCatalog
    participant E as PricingEngine
    Client->>S: POST /api/v1/store/orders/price
    S->>Cat: availablePrices(color, size)
    alt no price
        S-->>Client: 404 PRICE_NOT_FOUND
    else several prices
        S-->>Client: 409 AMBIGUOUS_PRICE
    else one price
        S->>S: package, destination, protection
        S->>E: price(context)
        E-->>S: total and breakdown
        S-->>Client: 200
    end
```

## Sequence: stale edit

```mermaid
sequenceDiagram
    participant U as Editor
    participant API
    participant DB as PostgreSQL
    U->>API: GET (quantity 5, version 0)
    Note over DB: another request adds 100, version 1
    U->>API: PUT quantity 5, version 0
    API-->>U: 409 STALE_VERSION
    U->>API: GET (quantity 105, version 1)
```

## API contracts

The generated contract is [openapi.json](../api/openapi.json).

## Frontend

`DuckWarehousePage` owns the state. `useDucks` loads a page and aborts superseded requests.
`DuckTable` is presentational, `DuckFormDialog` serves both add and edit with a Zod schema mirroring
the backend limits, and `ConfirmDeleteDialog` guards deletion. `api/` is the only code calling `fetch`.
