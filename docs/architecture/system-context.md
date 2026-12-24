# System context

```mermaid
flowchart TB
    clerk([Warehouse user])
    consumer([Order-pricing consumer<br/>another application or a developer])
    system[[Duck Store]]
    db[(PostgreSQL)]
    clerk -- manages inventory in a browser --> system
    consumer -- REST: price an order --> system
    system -- stores ducks --> db
```

There are no other external systems: no payment, shipping carrier or identity provider.
