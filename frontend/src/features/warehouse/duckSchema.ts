import { z } from 'zod';
import { COLORS, SIZES } from '../../api/ducks';

/** One add is limited; stock accumulated by several adds may be higher, and must stay editable. */
const MAX_QUANTITY = { add: 1_000_000_000, edit: 2_147_483_647 };

/**
 * Form validation, mirroring the backend limits. Numbers are validated as typed text so that
 * "1.005" or "1e3" are rejected instead of being silently converted.
 */
export function duckSchema(mode: 'add' | 'edit') {
  const minQuantity = mode === 'add' ? 1 : 0;
  return z.object({
    color: z.enum(COLORS, { error: 'Choose a color' }),
    size: z.enum(SIZES, { error: 'Choose a size' }),
    price: z
      .string()
      .trim()
      .regex(/^\d{1,10}(\.\d{1,2})?$/, 'Enter a price with at most 2 decimals')
      .refine((value) => Number(value) > 0, 'Price must be greater than 0'),
    quantity: z
      .string()
      .trim()
      .regex(/^\d+$/, 'Enter a whole number')
      .refine((value) => Number(value) >= minQuantity, `Quantity must be at least ${minQuantity}`)
      .refine((value) => Number(value) <= MAX_QUANTITY[mode], 'Quantity is too large'),
  });
}

export type DuckFormValues = z.input<ReturnType<typeof duckSchema>>;
