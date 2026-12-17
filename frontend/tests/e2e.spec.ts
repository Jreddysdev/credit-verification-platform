import { test, expect } from '@playwright/test';
import { execFileSync } from 'node:child_process';
import { randomUUID } from 'node:crypto';

function token(role: 'READER' | 'WRITER') {
  return execFileSync('python3', ['../scripts/dev-token.py', role], {encoding: 'utf8'}).trim();
}
function reference() {
  return 'DEMO-' + randomUUID().replace(/-/g, '').slice(0, 16).toUpperCase();
}

test('writer submits, retries, sees conflict; reader retrieves stored result', async ({page}) => {
  const ref = reference();
  await page.goto('/');
  await page.getByLabel('Development access token').fill(token('WRITER'));
  await page.getByLabel('Synthetic reference').fill(ref);
  const submit = page.getByRole('button', {name: 'Submit verification'});
  await submit.click();
  await expect(page.locator('dd').last()).toHaveText('Document present');
  await submit.click();
  await expect(page.locator('dd').last()).toHaveText('Document present');
  await page.getByLabel('Document present', {exact: true}).uncheck();
  await submit.click();
  await expect(page.getByRole('alert')).toHaveText('Reference already exists with different input.');
  await page.reload();
  await page.getByLabel('Development access token').fill(token('READER'));
  await page.getByLabel('Reference', {exact: true}).fill(ref);
  await page.getByRole('button', {name: 'Find result'}).click();
  await expect(page.locator('dd').last()).toHaveText('Document present');
  await page.getByLabel('Reference', {exact: true}).fill(reference());
  await page.getByRole('button', {name: 'Find result'}).click();
  await expect(page.getByRole('alert')).toHaveText('No matching verification was found.');
});

test('reader cannot write and invalid token cannot read', async ({page}) => {
  await page.goto('/');
  await page.getByLabel('Development access token').fill(token('READER'));
  await page.getByLabel('Synthetic reference').fill(reference());
  await page.getByRole('button', {name: 'Submit verification'}).click();
  await expect(page.getByRole('alert')).toHaveText('This token does not have the required permission.');
  await page.getByLabel('Development access token').fill('invalid-token');
  await page.getByLabel('Reference', {exact: true}).fill(reference());
  await page.getByRole('button', {name: 'Find result'}).click();
  await expect(page.getByRole('alert')).toHaveText('Token missing, invalid or expired. Generate a new token.');
});
