# ADR-003: Pricing as small strategies over an immutable context

**Status:** accepted

## Decision
- `PackagingPolicy` maps size to package type: a fixed table, so an `EnumMap`, not a class per size.
- `ProtectionStrategy` and `ShippingChargeStrategy` have one implementation per shipping mode,
  looked up in a registry that fails at start-up if a mode is missing or registered twice.
- `PriceAdjustment` implementations (quantity discount, packaging, destination) each return at most
  one signed line computed from the base cost. `PricingEngine` runs them in order.
- The engine is free of web and database code, so it is tested with plain objects.

## Alternatives
- **One service method with `if`/`switch`:** shortest, but the exercise asks for patterns and every
  new rule edits the same method.
- **Rules engine or database-driven rates:** nothing requires changing rules without a deployment.

## Consequences
A new percentage rule is one new class. A new shipping mode is an enum value plus two strategies; the
start-up check catches a missing one. Rates are constants in code.

## Ambiguous prices
When a color and size have several active, in-stock prices, the API answers `409` instead of
picking one. The business effect is that such a product cannot be quoted until the warehouse settles
on a price. "Cheapest" or "newest" are policies a business owner should choose, not a query's
accidental row order.
