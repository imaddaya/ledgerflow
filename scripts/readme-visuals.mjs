import { chromium } from 'playwright';
import { mkdir, writeFile } from 'node:fs/promises';
const out = 'docs/screenshots';
await mkdir(out, { recursive: true });
const browser = await chromium.launch();
const context = await browser.newContext({ viewport: { width: 1280, height: 900 }, reducedMotion: 'reduce' });
const page = await context.newPage();
const captures = [];
async function shot(name, description) {
  await page.evaluate(() => document.fonts.ready);
  await page.screenshot({ path: `${out}/${name}.png`, fullPage: true, animations: 'disabled' });
  captures.push({ file: `${name}.png`, description });
}
try {
  await page.goto('http://127.0.0.1:4200');
  await page.getByRole('button', { name: 'Operator', exact: true }).waitFor();
  await shot('01-sign-in', 'Choose a seeded local demonstration role.');
  await page.getByRole('button', { name: 'Operator', exact: true }).click();
  await page.getByRole('button', { name: /Enter workspace/ }).click();
  await page.getByRole('button', { name: /New transfer/ }).first().waitFor();
  await shot('02-overview', 'Seeded merchant balances and payment dashboard.');
  await page.getByRole('button', { name: /New transfer/ }).first().click();
  const from = page.getByLabel('From account');
  const to = page.getByLabel('To account');
  await from.selectOption({ index: 1 });
  await to.selectOption({ index: 2 });
  await page.getByLabel('Amount').fill('125.50');
  await page.getByLabel('Description').fill('Invoice LF-DEMO-01');
  await shot('03-transfer', 'Prepare a payment request using synthetic merchants.');
  await page.getByRole('button', { name: /Create request/ }).click();
  await page.getByRole('dialog').waitFor({ state: 'hidden' });
  await page.getByRole('button', { name: 'Transfers', exact: true }).click();
  await page.getByText('Invoice LF-DEMO-01').waitFor();
  await shot('04-request', 'The new request appears in the transfer table.');
  await page.getByRole('button', { name: 'Sign out', exact: true }).click();
  await page.getByRole('button', { name: 'Approver', exact: true }).click();
  await page.getByRole('button', { name: /Enter workspace/ }).click();
  await page.getByRole('button', { name: 'Transfers', exact: true }).click();
  await page.getByText('Invoice LF-DEMO-01').waitFor();
  await page.getByText('Invoice LF-DEMO-01').locator('xpath=ancestor::tr').getByRole('button', { name: /^View/ }).click();
  await page.getByRole('button', { name: /Approve & post/ }).click();
  await page.getByRole('button', { name: /Approve & post/ }).waitFor({ state: 'hidden' });
  await page.getByRole('button', { name: 'Close dialog', exact: true }).click();
  await page.getByRole('button', { name: 'Journal', exact: true }).click();
  await page.getByRole('heading', { name: /journal/i }).waitFor();
  await shot('05-journal', 'Balanced journal entries after the approver posts the request.');

  await writeFile(`${out}/capture-manifest.json`, JSON.stringify({ capturedFrom: process.env.GITHUB_SHA || 'local checkout', data: 'Synthetic demonstration data', screens: captures }, null, 2) + '\n');
} finally { await browser.close(); }
