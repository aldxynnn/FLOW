import { expect, test } from '@playwright/test';

for (const width of [390, 1280]) {
  test('journey navigation and tracking links at ' + width, async ({ page }) => {
    test.setTimeout(90000);
    await page.setViewportSize({ width, height: width === 390 ? 844 : 740 });
    const errors: string[] = [];
    page.on('pageerror', (err) => errors.push(err.message));
    await page.goto('/');
    await expect(page.getByRole('heading', { name: /freight/i })).toBeVisible();
    const next = page.getByRole('button', { name: 'Next chapter' });
    const chapters = ['Dispatch', 'In transit', 'Offline', 'Delivery', 'Overview'];
    for (const [step, name] of chapters.entries()) {
      await next.click();
      await expect(page.getByRole('button', { name, exact: true })).toHaveAttribute(
        'aria-current',
        'step',
        { timeout: 20000 }
      );
      await expect
        .poll(
          () => page.locator('.tour-stage').evaluate((e) => e.style.getPropertyValue('--journey')),
          { timeout: 15000 }
        )
        .toBe(String((step + 1) % chapters.length));
      expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(width);
      if (process.env.FLOW_VISUAL_QA) {
        await expect(page.locator('.tour-stage')).toHaveClass(/with-studio/, { timeout: 16000 });
        await page.screenshot({ path: test.info().outputPath(name + '.png') });
        if (name === 'Overview') {
          const light = page.getByRole('button', { name: 'Dark mode' });
          await light.click();
          await expect(light).toHaveAttribute('aria-pressed', 'true');
          await page.locator('.tour-object canvas').press('ArrowLeft');
          await page.getByRole('button', { name: 'Reset view' }).click();
          await light.click();
          await expect(light).toHaveAttribute('aria-pressed', 'false');
        }
      }
    }
    if (width === 390) await page.getByRole('button', { name: 'Menu' }).click();
    await page.getByRole('button', { name: 'Track shipment' }).click();
    const dialog = page.getByRole('dialog');
    await dialog.getByRole('textbox').fill('https://example.invalid/track/test');
    await dialog.getByRole('button', { name: 'Track shipment' }).click();
    await expect(dialog.getByRole('alert')).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(dialog).toBeHidden();
    expect(errors).toEqual([]);
  });
}

test('reduced motion keeps tour navigation and delivery actions', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.goto('/');
  await page.getByRole('button', { name: 'Driver app' }).click();
  const apkLink = page.getByRole('link', { name: 'Get the Android app' });
  await expect(apkLink).toBeVisible();
  await expect(apkLink).toHaveAttribute(
    'href',
    'https://github.com/aldxynnn/FLOW/releases/latest/download/FLOW-Android.apk'
  );
  await page.getByRole('button', { name: 'Delivery', exact: true }).click();
  await expect(page.getByRole('link', { name: 'View sample delivery' })).toHaveAttribute(
    'href',
    '/demo/track/4'
  );
  await page.getByRole('link', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible();
  if (process.env.FLOW_VISUAL_QA)
    await page.screenshot({ path: test.info().outputPath('login.png') });
});

test('without WebGL, the printed waybill and every scene stay available', async ({ page }) => {
  await page.addInitScript(() =>
    Object.defineProperty(window, 'WebGL2RenderingContext', { value: undefined })
  );
  await page.setViewportSize({ width: 320, height: 568 });
  await page.goto('/');
  await expect(page.locator('.tour-object img')).toHaveJSProperty('complete', true);
  await page.getByRole('button', { name: 'Delivery', exact: true }).click();
  const link = page.getByRole('link', { name: 'View sample delivery' });
  await expect(link).toBeInViewport({ ratio: 1 });
  await expect(page.locator('.tour-object img')).toHaveAttribute('src', '/assets/stage-4.webp');
  await expect
    .poll(() =>
      page.locator('.tour-object img').evaluate((img) => (img as HTMLImageElement).naturalWidth)
    )
    .toBeGreaterThan(0);
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(320);
  await link.click();
  await expect(page).toHaveURL(/demo\/track\/4$/);
});

test('theme follows sign-in, demo, reload and customer tracking in a second tab', async ({
  page,
  context
}) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/');
  const nav = page.getByRole('navigation', { name: 'Product' });
  const offset = await nav.evaluate((el) => {
    const box = el.getBoundingClientRect();
    return Math.abs(box.left + box.width / 2 - document.documentElement.clientWidth / 2);
  });
  expect(offset).toBeLessThanOrEqual(1);
  const toggle = page.getByRole('button', { name: 'Dark mode' });
  await toggle.click();
  await expect(page.locator('.tour-stage')).toHaveAttribute('data-night', 'true');
  await page.getByRole('link', { name: 'Sign in' }).click();
  await expect(toggle).toHaveAttribute('aria-pressed', 'true');
  await page.route('https://tiles.openfreemap.org/**', (route) =>
    route.fulfill({ json: { version: 8, sources: {}, layers: [] } })
  );
  await page.getByRole('link', { name: /Try the demo/ }).click();
  await expect(page.getByText('Sample data')).toBeVisible();
  await page.reload();
  await expect(toggle).toHaveAttribute('aria-pressed', 'true');
  await page.setViewportSize({ width: 390, height: 844 });
  await expect(toggle).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(390);
  const customer = await context.newPage();
  await customer.goto('/demo/track/4');
  await expect(customer.locator('html')).toHaveAttribute('data-theme', 'dark');
  await customer.getByRole('button', { name: 'Dark mode' }).click();
  await expect(toggle).toHaveAttribute('aria-pressed', 'false');
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'light');
  await customer.close();
});

test('mobile swipes move the scene continuously with either motion preference', async ({ browser }) => {
  test.setTimeout(60000);
  const page = await browser.newPage({
    viewport: { width: 390, height: 844 },
    isMobile: true,
    hasTouch: true,
    reducedMotion: 'reduce'
  });
  const client = await page.context().newCDPSession(page);
  const stage = page.locator('.tour-stage');
  const journey = () => stage.evaluate((el) => Number(el.style.getPropertyValue('--journey')));
  await page.goto('/');
  await expect(stage).toBeVisible();
  await expect(stage).not.toHaveClass(/with-studio/);
  await client.send('Input.dispatchTouchEvent', {
    type: 'touchStart', touchPoints: [{ x: 190, y: 510 }]
  });
  for (const y of [480, 430, 360, 310]) {
    await client.send('Input.dispatchTouchEvent', {
      type: 'touchMove', touchPoints: [{ x: 190, y }]
    });
  }
  await expect.poll(journey).toBeGreaterThan(0.1);
  expect(await journey()).toBeLessThan(0.5);
  await client.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] });
  await expect(stage).toHaveClass(/with-studio/, { timeout: 25000 });
  for (const reducedMotion of ['no-preference', 'reduce'] as const) {
    await page.emulateMedia({ reducedMotion });
    const position = reducedMotion === 'reduce' ? 0.35 : 1.25;
    await page.evaluate((p) => window.scrollTo(0, innerHeight * p), position);
    await expect.poll(journey, { timeout: 10000 }).toBeCloseTo(position, 2);
    await expect(stage).toHaveClass(/with-studio/);
  }
  await page.close();
});

test('Play tour works on the first click before the model loads', async ({ page }) => {
  const requests: string[] = [];
  page.on('request', (request) => {
    if (/\/studio-[^/]+\.js$/.test(request.url())) requests.push(request.url());
  });
  await page.goto('/');
  const play = page.getByRole('button', { name: 'Play tour' });
  await expect(play).toBeVisible();
  await page.locator('.tour-object img').evaluate((img) => (img as HTMLImageElement).decode());
  expect(requests).toHaveLength(0);
  await play.click();
  const pause = page.getByRole('button', { name: 'Pause tour' });
  await expect(pause).toBeVisible({ timeout: 20000 });
  await pause.click();
  await expect(play).toBeVisible();
  await expect(page.locator('.tour-stage')).toHaveClass(/with-studio/);
  expect(requests).toHaveLength(1);
});
