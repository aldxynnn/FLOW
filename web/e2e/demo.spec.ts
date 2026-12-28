import { expect, test } from '@playwright/test';

for (const width of [390, 1280]) {
  test('isolated dispatcher demo at ' + width, async ({ page }) => {
    test.setTimeout(60000);
    await page.setViewportSize({ width, height: width === 390 ? 844 : 800 });
    const requests: string[] = [];
    page.on('request', (r) => {
      if (r.url().includes('/api/')) requests.push(r.url());
    });
    page.on('websocket', (s) => requests.push(s.url()));
    await page.route('https://tiles.openfreemap.org/**', (r) =>
      r.fulfill({
        json: {
          version: 8,
          sources: {},
          layers: [{ id: 'base', type: 'background', paint: { 'background-color': '#f4f4f1' } }]
        }
      })
    );
    const check = async (name: string) => {
      expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(width);
      if (process.env.FLOW_VISUAL_QA)
        await page.screenshot({ path: test.info().outputPath(name + '.png') });
    };
    await page.goto('/demo');
    await expect(page.getByText('Sample data')).toBeVisible();
    await expect(page.getByText('GPS needs attention · 1')).toBeVisible();
    await expect(page.getByRole('cell', { name: 'aditya', exact: true })).toBeVisible();
    await check('dispatch');
    await page.getByRole('button', { name: /GPS needs attention/ }).click();
    await expect(page.locator('.fleet-active').getByText('FLW-2401')).toHaveCount(0);
    await expect(page.locator('.fleet-active').getByText('FLW-2402')).toBeVisible();
    await page.getByRole('button', { name: 'Locate' }).click();
    await page.getByRole('button', { name: 'Show fleet' }).click();
    await expect(page.getByRole('button', { name: 'Show fleet' })).toHaveCount(0);
    await page.keyboard.press('Control+k');
    const find = page.getByRole('dialog', { name: 'Find a trip' });
    await find.getByRole('textbox').fill('9204');
    await find.getByRole('textbox').press('Enter');
    const details = page.getByRole('dialog', { name: 'Trip details for FLW-2404' });
    await expect(details).toBeVisible();
    await details.getByRole('button', { name: 'Proof of Delivery' }).click();
    await expect(details.getByText(/Rama/)).toBeVisible();
    await check('receipt');
    await details.getByRole('button', { name: 'Waybill', exact: true }).click();
    await expect(details.getByText('Sample waybill')).toBeVisible();
    await expect(details.getByText('Recipient name')).toBeVisible();
    await page.emulateMedia({ media: 'print' });
    await expect(page.locator('.consignment-print')).toBeVisible();
    await expect(page.locator('.consignment-print')).toContainText('B 9204 FLW');
    await expect(page.locator('.consignment-print')).not.toContainText('Rama');
    await expect(page.locator('.ops')).toBeHidden();
    await page.emulateMedia({ media: 'screen' });
    await expect(page.locator('.consignment-print')).toBeHidden();
    await page.keyboard.press('Escape');
    await expect(details).toBeHidden();
    await check('trips');
    for (const name of ['Vehicles', 'Reports', 'Profile']) {
      await page.getByRole('navigation').getByRole('button', { name }).click();
      await expect(page.getByRole('heading', { name, exact: true })).toBeVisible();
      await check(name);
    }
    await page.goto('/demo/track/4');
    await expect(page.getByText(/Rama/)).toBeVisible();
    await expect(page.getByText('Sample shipment')).toBeVisible();
    await check('tracking');
    expect(requests).toEqual([]);
  });
}

for (const width of [360, 1280]) {
  test('dispatch shortcuts, safe cancellation and report filters at ' + width, async ({ page }) => {
    await page.setViewportSize({ width, height: 800 });
    await page.route('https://tiles.openfreemap.org/**', (r) =>
      r.fulfill({
        json: {
          version: 8,
          sources: {},
          layers: [{ id: 'base', type: 'background' }]
        }
      })
    );
    await page.goto('/demo');
    await page.getByRole('button', { name: /Assigned Trips/ }).click();
    await expect(page.getByRole('button', { name: 'Assigned', exact: true })).toHaveAttribute(
      'aria-pressed',
      'true'
    );
    await expect(page.locator('.trip-table tbody tr')).toHaveCount(1);
    await page.getByRole('button', { name: 'Cancel', exact: true }).click();
    const dialog = page.getByRole('dialog', { name: 'Cancel trip' });
    await expect(dialog).toContainText('FLW-2403');
    await dialog.getByRole('button', { name: 'Keep trip' }).click();
    await expect(dialog).toHaveCount(0);
    await expect(page.locator('.trip-table tbody tr')).toContainText('FLW-2403');
    const nav = page.getByRole('navigation');
    await nav.getByRole('button', { name: 'Overview' }).click();
    await page.getByRole('button', { name: /Available Vehicles/ }).click();
    await expect(page.locator('.vehicle-table tbody tr')).toHaveCount(4);
    await page.getByLabel('Filter vehicles').fill('9204');
    await expect(page.locator('.vehicle-table tbody tr')).toHaveCount(1);
    await nav.getByRole('button', { name: 'Reports' }).click();
    if (width < 761) await page.getByRole('button', { name: 'Filters' }).click();
    await page.locator('.report-filters select').selectOption('COMPLETED');
    await expect(page.locator('.report-table tbody tr')).toHaveCount(2);
    await expect(page.locator('.report-stats strong').first()).toHaveText('2');
    await page.getByRole('button', { name: 'Clear filters' }).click();
    await expect(page.locator('.report-table tbody tr')).toHaveCount(5);
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(width);
  });
}
