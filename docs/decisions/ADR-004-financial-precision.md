# ADR-004: Money and rounding

**Status:** accepted

## Decision
- Prices are `NUMERIC(12,2)` and `BigDecimal`. No `float` or `double` touches money.
- Input with more than two decimals is rejected, not rounded.
- All amounts are calculated exactly. Nothing is rounded between steps.
- `total` is the exact sum rounded once to cents with `HALF_UP`.
- Breakdown lines are shown rounded to cents. If they do not add up to the total, a `ROUNDING` line
  carries the difference.

## Example
Base 10.10, wood +5% (0.505), India +19% (1.919), before shipping. Exact total 12.524 → **12.52**. The rounded lines
10.10 + 0.51 + 1.92 = 12.53, so the response adds `ROUNDING -0.01`.

## Alternative
Rounding each line and summing them needs no extra line but can differ from the exact total by a
cent, and the exercise is checked to the cent.
