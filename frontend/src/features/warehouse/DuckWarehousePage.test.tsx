import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { Duck } from '../../api/ducks';
import { DuckWarehousePage } from './DuckWarehousePage';

const red: Duck = { id: 1, color: 'Red', size: 'XLarge', price: 200, quantity: 10000, version: 3 };

const json = (body: unknown, status = 200) =>
  new Response(status === 204 ? null : JSON.stringify(body), { status });

const pageOf = (...content: Duck[]) =>
  json({ content, page: 0, size: 10, totalElements: content.length, totalPages: 1 });

// fetch is the only thing faked, so the API client and its error mapping are exercised too.
const fetchMock = vi.fn<(url: string, init?: RequestInit) => Promise<Response>>();

const calls = (method: string) =>
  fetchMock.mock.calls.filter(([, init]) => (init?.method ?? 'GET') === method);

/** GETs return the given ducks; other methods are answered by `write`. */
function server(ducks: Duck[], write: () => Response = () => json({})) {
  fetchMock.mockImplementation(async (_url, init) => (init?.method ? write() : pageOf(...ducks)));
}

beforeEach(() => {
  fetchMock.mockReset();
  vi.stubGlobal('fetch', fetchMock);
});

async function choose(user: ReturnType<typeof userEvent.setup>, label: string, option: string) {
  await user.click(screen.getByRole('combobox', { name: label }));
  await user.click(await screen.findByRole('option', { name: option }));
}

describe('listing', () => {
  it('shows a loading indicator, then the rows', async () => {
    server([red]);
    render(<DuckWarehousePage />);

    expect(screen.getByRole('progressbar', { name: 'Loading ducks' })).toBeInTheDocument();
    const row = await screen.findByRole('row', { name: /XLarge/ });
    expect(within(row).getByText('200.00 USD')).toBeInTheDocument();
    expect(within(row).getByText('10000')).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByRole('progressbar')).not.toBeInTheDocument());
  });

  it('shows an empty state', async () => {
    server([]);
    render(<DuckWarehousePage />);

    expect(await screen.findByText(/No ducks in the warehouse yet/)).toBeInTheDocument();
  });

  it('shows the failure and recovers on retry', async () => {
    fetchMock.mockRejectedValueOnce(new TypeError('offline'));
    fetchMock.mockImplementation(async () => pageOf(red));
    const user = userEvent.setup();
    render(<DuckWarehousePage />);

    expect(await screen.findByText(/Cannot reach the server/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Retry' }));

    expect(await screen.findByRole('row', { name: /XLarge/ })).toBeInTheDocument();
  });

  it('asks the server for the opposite order when the quantity header is clicked', async () => {
    server([red]);
    const user = userEvent.setup();
    render(<DuckWarehousePage />);

    await user.click(await screen.findByRole('button', { name: 'Quantity' }));

    await waitFor(() => expect(fetchMock.mock.calls.at(-1)?.[0]).toContain('direction=desc'));
  });
});

describe('add form', () => {
  it('validates before calling the server', async () => {
    server([]);
    const user = userEvent.setup();
    render(<DuckWarehousePage />);

    await user.click(screen.getByRole('button', { name: 'Add duck' }));
    await user.type(screen.getByLabelText('Price (USD)'), '1.005');
    await user.type(screen.getByLabelText('Quantity'), '0');
    await user.click(screen.getByRole('button', { name: 'Save' }));

    expect(await screen.findByText('Choose a color')).toBeInTheDocument();
    expect(screen.getByText('Choose a size')).toBeInTheDocument();
    expect(screen.getByText('Enter a price with at most 2 decimals')).toBeInTheDocument();
    expect(screen.getByText('Quantity must be at least 1')).toBeInTheDocument();
    expect(calls('POST')).toHaveLength(0);
  });

  it('sends the duck and reports a merge', async () => {
    server([red], () => json({ ...red, quantity: 10005 }, 200));
    const user = userEvent.setup();
    render(<DuckWarehousePage />);

    await user.click(screen.getByRole('button', { name: 'Add duck' }));
    await choose(user, 'Color', 'Red');
    await choose(user, 'Size', 'XLarge');
    await user.type(screen.getByLabelText('Price (USD)'), '200');
    await user.type(screen.getByLabelText('Quantity'), '5');
    await user.click(screen.getByRole('button', { name: 'Save' }));

    expect(await screen.findByText('Stock added to duck 1, now 10005')).toBeInTheDocument();
    expect(JSON.parse(calls('POST')[0][1]!.body as string)).toEqual({
      color: 'Red',
      size: 'XLarge',
      price: 200,
      quantity: 5,
    });
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('keeps the form open and shows the server error', async () => {
    server([], () =>
      json({ detail: 'Request validation failed', code: 'VALIDATION_FAILED',
             errors: [{ field: 'price', message: 'numeric value out of bounds' }] }, 400),
    );
    const user = userEvent.setup();
    render(<DuckWarehousePage />);

    await user.click(screen.getByRole('button', { name: 'Add duck' }));
    await choose(user, 'Color', 'Green');
    await choose(user, 'Size', 'Small');
    await user.type(screen.getByLabelText('Price (USD)'), '3');
    await user.type(screen.getByLabelText('Quantity'), '1');
    await user.click(screen.getByRole('button', { name: 'Save' }));

    expect(await screen.findByText('Request validation failed')).toBeInTheDocument();
    expect(screen.getByText('numeric value out of bounds')).toBeInTheDocument();
    expect(screen.getByRole('dialog')).toBeInTheDocument();
  });
});

describe('retrying an add', () => {
  const keys = () =>
    calls('POST').map(([, init]) => (init?.headers as Record<string, string>)['Idempotency-Key']);

  it('reuses the key for the same values and takes a new one when they change', async () => {
    server([], () => json({ detail: 'The service is temporarily unavailable' }, 503));
    const user = userEvent.setup();
    render(<DuckWarehousePage />);
    await user.click(screen.getByRole('button', { name: 'Add duck' }));
    await choose(user, 'Color', 'Green');
    await choose(user, 'Size', 'Small');
    await user.type(screen.getByLabelText('Price (USD)'), '3');
    await user.type(screen.getByLabelText('Quantity'), '1');

    const save = screen.getByRole('button', { name: 'Save' });
    await user.click(save);
    await user.click(save);
    await user.type(screen.getByLabelText('Quantity'), '0');
    await user.click(save);

    await waitFor(() => expect(keys()).toHaveLength(3));
    const [first, retry, changed] = keys();
    expect(first).toMatch(/^[0-9a-f]{32}$/);
    expect(retry).toBe(first);
    expect(changed).not.toBe(first);
  });
});

describe('edit form', () => {
  it('locks color and size and sends the version it was opened with', async () => {
    server([red], () => json({ ...red, quantity: 0, version: 4 }));
    const user = userEvent.setup();
    render(<DuckWarehousePage />);

    await user.click(await screen.findByRole('button', { name: 'Edit duck 1' }));
    for (const name of ['Color', 'Size']) {
      await user.click(screen.getByRole('combobox', { name }));
      expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
    }
    expect(screen.getAllByText('Cannot be changed')).toHaveLength(2);
    await user.clear(screen.getByLabelText('Quantity'));
    await user.type(screen.getByLabelText('Quantity'), '0');
    await user.click(screen.getByRole('button', { name: 'Save' }));

    expect(await screen.findByText('Duck 1 updated')).toBeInTheDocument();
    const [url, init] = calls('PUT')[0];
    expect(url).toBe('/api/v1/ducks/1');
    expect(JSON.parse(init!.body as string)).toEqual({ price: 200, quantity: 0, version: 3 });
  });

  it('closes and reloads when someone else changed the duck', async () => {
    server([red], () =>
      json({ detail: 'The duck was changed by someone else.', code: 'STALE_VERSION' }, 409),
    );
    const user = userEvent.setup();
    render(<DuckWarehousePage />);

    await user.click(await screen.findByRole('button', { name: 'Edit duck 1' }));
    await user.click(screen.getByRole('button', { name: 'Save' }));

    expect(await screen.findByText('The duck was changed by someone else.')).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    await waitFor(() => expect(calls('GET')).toHaveLength(2));
  });
});

describe('delete', () => {
  it('does nothing when the confirmation is cancelled', async () => {
    server([red]);
    const user = userEvent.setup();
    render(<DuckWarehousePage />);

    await user.click(await screen.findByRole('button', { name: 'Delete duck 1' }));
    await user.click(screen.getByRole('button', { name: 'Cancel' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(calls('DELETE')).toHaveLength(0);
  });

  it('deletes after confirmation and reports it', async () => {
    server([red], () => json(null, 204));
    const user = userEvent.setup();
    render(<DuckWarehousePage />);

    await user.click(await screen.findByRole('button', { name: 'Delete duck 1' }));
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Delete' }));

    expect(await screen.findByText('Duck 1 deleted')).toBeInTheDocument();
    expect(calls('DELETE')[0][0]).toMatch(/^\/api\/v1\/ducks\/1\?version=\d+$/);
  });

  it('reports a failed delete', async () => {
    server([red], () => json({ detail: 'Duck 1 does not exist', code: 'DUCK_NOT_FOUND' }, 404));
    const user = userEvent.setup();
    render(<DuckWarehousePage />);

    await user.click(await screen.findByRole('button', { name: 'Delete duck 1' }));
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Delete' }));

    expect(await screen.findByText('Duck 1 does not exist')).toBeInTheDocument();
  });
});
