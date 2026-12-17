import { test, expect } from '@playwright/test';

test('invalid references and missing tokens prevent submission', async ({ page }) => {
  await page.goto('/');
  const submit = page.getByRole('button', { name: 'Submit verification' });
  await page.getByLabel('Synthetic reference').fill('DEMO-1234');
  await expect(submit).toBeDisabled();
  await page.getByLabel('Development access token').fill('mock-token');
  await page.getByLabel('Synthetic reference').fill('bad');
  await expect(submit).toBeDisabled();
  await page.getByLabel('Synthetic reference').fill('DEMO-1234');
  await expect(submit).toBeEnabled();
});

test('submission uses bearer token and displays result', async ({ page }) => {
  await page.route('**/api/verifications', async route => {
    expect(route.request().headers()['authorization']).toBe('Bearer mock-token');
    expect(route.request().postDataJSON()).toEqual({reference: 'DEMO-1234', documentPresent: true});
    await route.fulfill({json: {reference: 'DEMO-1234', status: 'DOCUMENT_PRESENT'}});
  });
  await page.goto('/');
  await page.getByLabel('Development access token').fill('mock-token');
  await page.getByLabel('Synthetic reference').fill('DEMO-1234');
  await page.getByRole('button', {name: 'Submit verification'}).click();
  await expect(page.locator('dd').last()).toHaveText('Document present');
  await page.getByRole('button', {name: 'Clear', exact: true}).click();
  await expect(page.getByLabel('Development access token')).toHaveValue('');
  await expect(page.getByText('No verification selected.')).toBeVisible();
});

test('API errors are shown without exposing response bodies', async ({ page }) => {
  await page.route('**/api/verifications/*', route => route.fulfill({status: 401, json: {detail: 'internal detail'}}));
  await page.goto('/');
  await page.getByLabel('Development access token').fill('expired-token');
  await page.getByLabel('Reference', {exact: true}).fill('DEMO-1234');
  await page.getByRole('button', {name: 'Find result'}).click();
  await expect(page.getByRole('alert')).toHaveText('Token missing, invalid or expired. Generate a new token.');
  await expect(page.getByText('internal detail')).toHaveCount(0);
});
