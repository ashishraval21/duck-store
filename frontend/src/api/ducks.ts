/** The warehouse endpoints and their contracts. */
import { request } from './client';

export const COLORS = ['Red', 'Green', 'Yellow', 'Black'] as const;
export const SIZES = ['XLarge', 'Large', 'Medium', 'Small', 'XSmall'] as const;

export type Color = (typeof COLORS)[number];
export type Size = (typeof SIZES)[number];
export type SortDirection = 'asc' | 'desc';

export interface Duck {
  id: number;
  color: Color;
  size: Size;
  price: number;
  quantity: number;
  version: number;
}

export interface DuckPage {
  content: Duck[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface NewDuck {
  color: Color;
  size: Size;
  price: number;
  quantity: number;
}

export interface DuckChange {
  price: number;
  quantity: number;
  version: number;
}

const BASE = '/api/v1/ducks';

export async function listDucks(
  page: number,
  size: number,
  direction: SortDirection,
  signal?: AbortSignal,
): Promise<DuckPage> {
  const query = new URLSearchParams({ page: String(page), size: String(size), direction });
  return (await request<DuckPage>(`${BASE}?${query}`, { signal })).data;
}

/** `created` is false when the stock was merged into an existing duck (HTTP 200 instead of 201). */
export async function addDuck(
  duck: NewDuck,
  idempotencyKey: string,
): Promise<{ duck: Duck; created: boolean }> {
  const { status, data } = await request<Duck>(BASE, {
    method: 'POST',
    headers: { 'Idempotency-Key': idempotencyKey },
    body: JSON.stringify(duck),
  });
  return { duck: data, created: status === 201 };
}

export async function updateDuck(id: number, change: DuckChange): Promise<Duck> {
  return (await request<Duck>(`${BASE}/${id}`, { method: 'PUT', body: JSON.stringify(change) })).data;
}

/** Refused with STALE_VERSION if the duck changed since `version` was read. */
export async function deleteDuck(id: number, version: number): Promise<void> {
  await request<void>(`${BASE}/${id}?version=${version}`, { method: 'DELETE' });
}
