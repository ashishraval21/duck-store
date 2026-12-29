import { expect, test, type Page } from '@playwright/test';

/** The path a warehouse user takes, through the real UI, API and database. */

/** A new price makes a new duck, so the tests can run again on the same database. */
const newPrice = () => (1 + Math.floor(Math.random() * 1e9) / 100).toFixed(2);

const rowWith = (page: Page, price: string) => page.getByRole('row').filter({ hasText: `${price} USD` });

async function addDuck(page: Page, price: string, quantity: string) {
  await page.getByRole('button', { name: 'Add duck' }).click();
  const form = page.getByRole('dialog');
  await form.getByLabel('Color').click();
  await page.getByRole('option', { name: 'Red' }).click();
  await form.getByLabel('Size').click();
  await page.getByRole('option', { name: 'XLarge' }).click();
  await form.getByLabel('Price (USD)').fill(price);
  await form.getByLabel('Quantity').fill(quantity);
  await form.getByRole('button', { name: 'Save' }).click();
  await expect(form).toBeHidden();
}

async function deleteDuck(page: Page, price: string) {
  await rowWith(page, price).getByRole('button', { name: /Delete/ }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Delete' }).click();
}

test('add, merge, edit and delete a duck', async ({ page }) => {
  const price = newPrice();
  await page.goto('/');

  await addDuck(page, price, '1');
  await addDuck(page, price, '2');
  await expect(rowWith(page, price)).toHaveCount(1);
  await expect(rowWith(page, price).getByRole('cell').nth(4)).toHaveText('3');

  await rowWith(page, price).getByRole('button', { name: /Edit/ }).click();
  await page.getByLabel('Quantity').fill('0');
  await page.getByRole('button', { name: 'Save' }).click();
  await expect(rowWith(page, price).getByRole('cell').nth(4)).toHaveText('0');

  await deleteDuck(page, price);
  await expect(page.getByText(/Duck \d+ deleted/)).toBeVisible();
  await expect(rowWith(page, price)).toHaveCount(0);
});

test('a delete is refused when stock arrived behind the open page', async ({ page, request }) => {
  const price = newPrice();
  await page.goto('/');
  await addDuck(page, price, '1');

  const added = await request.post('/api/v1/ducks', {
    data: { color: 'Red', size: 'XLarge', price: Number(price), quantity: 1 },
  });
  expect(added.status()).toBe(200);
  await deleteDuck(page, price);

  await expect(page.getByText(/changed by someone else/)).toBeVisible();
  await expect(rowWith(page, price).getByRole('cell').nth(4)).toHaveText('2');

  await deleteDuck(page, price);
  await expect(rowWith(page, price)).toHaveCount(0);
});
