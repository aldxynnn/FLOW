import { expect, test, type Page } from '@playwright/test';

const MOCK_NOW = new Date().toISOString();
const MOCK_EARLIER = new Date(Date.now() - 5 * 60_000).toISOString();
const MOCK_EXPIRES = new Date(Date.now() + 7 * 86_400_000).toISOString();
const MOCK_HASH_1 = '8f4e2a19c7b603d41e9a5c8f2b1d7e304a6c9f0123456789abcdef0123456789';
const MOCK_HASH_2 = '3c7b91e04d5a82f619c3e7b4a0d8f1256e9a3c47890123456789abcdef987654';

const MOCK_TRIPS = [
  {
    id: 1,
    code: 'TRP-DEMO-001',
    origin: 'Tanjung Priok Logistics Hub, Jakarta Utara',
    destination: 'Kawasan Industri Cikarang, Bekasi',
    vehiclePlate: 'B 9101 FLW',
    driverUsername: 'demo_driver',
    status: 'IN_PROGRESS',
    etaMinutes: 42,
    startedAt: MOCK_EARLIER,
    completedAt: null,
    latitude: -6.2475,
    longitude: 106.8768,
    lastLocationAt: MOCK_NOW,
    trackingToken: 'demo-track-token-001',
    trackingTokenExpiresAt: MOCK_EXPIRES
  }
];

const MOCK_VEHICLES = [
  {
    id: 1,
    plateNumber: 'B 9101 FLW',
    model: 'Isuzu Elf NMR 71',
    type: 'TRUCK',
    status: 'ON_TRIP',
    lastMaintenanceAt: MOCK_EARLIER,
    nextMaintenanceAt: MOCK_EXPIRES,
    maintenanceNotes: null
  },
  {
    id: 2,
    plateNumber: 'B 9102 FLW',
    model: 'Mitsubishi Colt Diesel FE 74',
    type: 'VAN',
    status: 'AVAILABLE',
    lastMaintenanceAt: MOCK_EARLIER,
    nextMaintenanceAt: MOCK_EXPIRES,
    maintenanceNotes: 'Scheduled brake inspection'
  }
];

const MOCK_USERS = [
  { id: 1, username: 'demo_admin', role: 'ADMIN', enabled: true },
  { id: 2, username: 'demo_driver', role: 'DRIVER', enabled: true }
];

const MOCK_GEOFENCES = [
  {
    id: 1,
    name: 'Jakarta Logistics Hub',
    zoneType: 'HUB',
    active: true,
    polygon: [
      [106.855, -6.1],
      [106.95, -6.1],
      [106.95, -6.205],
      [106.855, -6.205],
      [106.855, -6.1]
    ],
    centerLat: -6.1525,
    centerLng: 106.9025,
    createdBy: 'system',
    createdAt: MOCK_EARLIER,
    updatedAt: MOCK_NOW
  },
  {
    id: 2,
    name: 'Cikarang Industrial Hub',
    zoneType: 'WAREHOUSE',
    active: true,
    polygon: [
      [107.115, -6.275],
      [107.205, -6.275],
      [107.205, -6.355],
      [107.115, -6.355],
      [107.115, -6.275]
    ],
    centerLat: -6.315,
    centerLng: 107.16,
    createdBy: 'system',
    createdAt: MOCK_EARLIER,
    updatedAt: MOCK_NOW
  }
];

async function installMockBackend(page: Page) {
  let wsConnectionCount = 0;
  let account = { username: 'demo_admin', role: 'ADMIN' };
  const driverTrip = { ...MOCK_TRIPS[0], code: 'TRP-DRIVER-001', trackingToken: null };
  const unexpectedApiCalls: string[] = [];

  await page.routeWebSocket('**/ws/ops**', (ws) => {
    wsConnectionCount += 1;
    ws.onMessage(() => {});
  });

  await page.route('https://tiles.openfreemap.org/**', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({ version: 8, sources: {}, layers: [] })
    })
  );
  await page.route('https://tile.openstreetmap.org/**', (route) =>
    route.fulfill({ status: 204, body: '' })
  );

  await page.route('**/api/**', async (route) => {
    const url = new URL(route.request().url());
    const path = url.pathname;
    const method = route.request().method();

    const json = (body: unknown, status = 200) =>
      route.fulfill({
        status,
        contentType: 'application/json',
        body: JSON.stringify(body)
      });

    if (method === 'POST' && path.endsWith('/api/auth/logout')) {
      return route.fulfill({ status: 204 });
    }
    if (method === 'POST' && path.endsWith('/api/auth/login')) {
      if (route.request().postDataJSON().username === 'demo_driver') {
        account = { username: 'demo_driver', role: 'DRIVER' };
      }
      return json({
        accessToken: 'e2e-mock-access-token',
        refreshToken: 'e2e-mock-refresh-token',
        tokenType: 'Bearer',
        expiresIn: 900,
        ...account
      });
    }
    if (method === 'GET' && path.endsWith('/api/auth/me')) {
      return json(account);
    }
    if (method === 'POST' && path.endsWith('/api/auth/ws-ticket')) {
      return json({ ticket: 'e2e-mock-ws-ticket', expiresIn: 30 });
    }
    if (account.role === 'DRIVER') {
      if (method === 'GET' && path === '/api/trips') return json([driverTrip]);
      if (method === 'GET' && path === '/api/trips/1') return json(driverTrip);
      if (method === 'GET' && path === '/api/trips/1/route') return json({ points: [] });
      unexpectedApiCalls.push(`${method} ${path}`);
      return json({ message: 'Not available to drivers' }, 403);
    }
    if (method === 'GET' && path.endsWith('/api/dashboard/summary')) {
      return json({
        activeTrips: 1,
        assignedTrips: 0,
        completedTrips: 1,
        totalTrips: 2,
        availableVehicles: 2,
        activeVehicles: 1,
        activeDrivers: 1
      });
    }
    if (method === 'GET' && path.endsWith('/api/trips')) {
      return json(MOCK_TRIPS);
    }
    if (method === 'GET' && path.endsWith('/api/vehicles')) {
      return json(MOCK_VEHICLES);
    }
    if (method === 'GET' && path.endsWith('/api/drivers')) {
      return json([{ username: 'demo_driver', role: 'DRIVER', enabled: true }]);
    }
    if (method === 'GET' && path.endsWith('/api/drivers/safety-scores')) {
      return json([
        {
          driverUsername: 'demo_driver',
          safetyScore: 94,
          rating: 'EXCELLENT',
          harshBrakingCount: 1,
          rapidAccelerationCount: 0,
          overspeedCount: 0,
          totalTelemetryPings: 320,
          lastEventAt: MOCK_NOW,
          updatedAt: MOCK_NOW
        }
      ]);
    }
    if (method === 'GET' && path.endsWith('/api/users')) {
      return json(MOCK_USERS);
    }
    if (method === 'GET' && path.endsWith('/api/geofences')) {
      return json(MOCK_GEOFENCES);
    }
    if (method === 'GET' && path.endsWith('/api/geofences/events')) {
      return json([]);
    }
    if (method === 'GET' && path.endsWith('/api/audit-logs')) {
      return json({
        items: [
          {
            id: 2,
            actorUsername: 'demo_admin',
            actorRole: 'ADMIN',
            action: 'TRIP_ASSIGNED',
            entityType: 'TRIP',
            entityId: '1',
            details: 'Assigned TRP-DEMO-001 to demo_driver',
            ipAddress: '127.0.0.1',
            createdAt: MOCK_NOW,
            prevHash: MOCK_HASH_1,
            entryHash: MOCK_HASH_2,
            criticalEvent: true
          },
          {
            id: 1,
            actorUsername: 'demo_admin',
            actorRole: 'ADMIN',
            action: 'AUTH_LOGIN',
            entityType: 'USER',
            entityId: '1',
            details: 'User logged in',
            ipAddress: '127.0.0.1',
            createdAt: MOCK_EARLIER,
            prevHash: 'GENESIS',
            entryHash: MOCK_HASH_1,
            criticalEvent: false
          }
        ],
        page: 0,
        size: 25,
        totalElements: 2,
        totalPages: 1
      });
    }
    if (method === 'GET' && path.endsWith('/api/audit/verify-chain')) {
      return json({
        valid: true,
        totalRecordsChecked: 2,
        verifiedAt: MOCK_NOW,
        firstBrokenRecordId: null,
        latestEntryHash: MOCK_HASH_2,
        failureReason: null
      });
    }
    if (method === 'GET' && path.includes('/api/public/track/')) {
      return json({
        tripCode: 'TRP-DEMO-001',
        origin: 'Tanjung Priok Logistics Hub, Jakarta Utara',
        destination: 'Kawasan Industri Cikarang, Bekasi',
        status: 'IN_PROGRESS',
        etaMinutes: 42,
        progressPercent: 65,
        startedAt: MOCK_EARLIER,
        completedAt: null,
        latitude: -6.2475,
        longitude: 106.8768,
        lastLocationAt: MOCK_NOW,
        routeCoordinates: [
          [106.8805, -6.1045],
          [106.8768, -6.2475]
        ],
        timeline: [
          {
            step: 'DISPATCHED',
            label: 'Order Dispatched',
            status: 'COMPLETED',
            timestamp: MOCK_EARLIER
          },
          {
            step: 'IN_TRANSIT',
            label: 'In Transit to Destination',
            status: 'CURRENT',
            timestamp: MOCK_NOW
          },
          {
            step: 'DELIVERED',
            label: 'Delivered & POD Verified',
            status: 'UPCOMING',
            timestamp: null
          }
        ],
        pod: {
          recipientName: 'Hendra Wijaya (Warehouse Supervisor)',
          submittedAt: MOCK_NOW,
          hasPhoto: false,
          photoUrl: null
        },
        expiresAt: MOCK_EXPIRES
      });
    }

    unexpectedApiCalls.push(`${method} ${path}`);
    return json({ message: `Unmocked E2E endpoint: ${method} ${path}` }, 500);
  });

  return {
    getWsConnectionCount: () => wsConnectionCount,
    getUnexpectedApiCalls: () => unexpectedApiCalls
  };
}

async function expectNoHorizontalOverflow(page: Page, contextLabel: string) {
  const overflow = await page.evaluate(() => {
    return document.documentElement.scrollWidth - document.documentElement.clientWidth;
  });
  expect(
    overflow,
    `Horizontal overflow (${overflow}px) detected in ${contextLabel}`
  ).toBeLessThanOrEqual(1);
}

test('core fleet dispatch journey: Login -> Single WS -> Live Map -> Geofences -> Driver Safety -> Audit Chain', async ({
  page
}) => {
  const consoleErrors: string[] = [];
  const pageErrors: string[] = [];

  page.on('console', (msg) => {
    if (msg.type() === 'error') {
      consoleErrors.push(msg.text());
    }
  });
  page.on('pageerror', (err) => {
    pageErrors.push(err.message);
  });

  await page.setViewportSize({ width: 1280, height: 800 });

  const mock = !process.env.E2E_USE_LIVE_API ? await installMockBackend(page) : null;

  await page.goto('/');

  // 1. Login page -> sign in with credentials (works with or without VITE_DEMO_MODE)
  await expect(page).toHaveTitle('FLOW — Fleet Operations Console');
  const theme = page.getByRole('button', { name: 'Dark mode' });
  await theme.click();
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark');
  await page.getByRole('link', { name: 'Sign in' }).click();
  await expect(theme).toHaveAttribute('aria-pressed', 'true');
  await expect(page.getByRole('heading', { name: /Sign in/i })).toBeVisible();
  await page.getByLabel('Username').fill('demo_admin');
  await page.getByLabel('Password', { exact: true }).fill('mock-login-only');
  await page.getByRole('button', { name: /^Sign in$/i }).click();

  // 2. Live Fleet Map & zero horizontal overflow
  await expect(page.getByRole('heading', { name: 'Live Fleet Map' })).toBeVisible();
  await expect(page.getByText('Trips in motion')).toBeVisible();
  await expect(page.getByText('TRP-DEMO-001').first()).toBeVisible();
  await expect(page.getByText('Driver safety')).toBeVisible();
  await expectNoHorizontalOverflow(page, 'Overview @ 1280x800');
  await expect(theme).toHaveAttribute('aria-pressed', 'true');
  const offset = await page.getByRole('navigation', { name: 'Workspace' }).evaluate((nav) => {
    const box = nav.getBoundingClientRect();
    return Math.abs(box.left + box.width / 2 - document.documentElement.clientWidth / 2);
  });
  expect(offset).toBeLessThanOrEqual(1);

  if (mock) {
    expect(mock.getWsConnectionCount(), 'Expected a single WebSocket connection on login').toBe(1);
  }

  await page.setViewportSize({ width: 1920, height: 1080 });
  await expectNoHorizontalOverflow(page, 'Overview @ 1920x1080');
  await page.setViewportSize({ width: 1280, height: 800 });

  // 3. Geofences drawer opens and displays configured PostGIS zones
  await page.getByRole('button', { name: /Geofences/i }).click();
  const geofenceDialog = page.getByRole('dialog', { name: 'Manage geofences' });
  await expect(geofenceDialog).toBeVisible();
  await expect(geofenceDialog.getByText('Jakarta Logistics Hub')).toBeVisible();
  await page.keyboard.press('Escape');
  await expect(geofenceDialog).toBeHidden();

  // 4. Navigation tabs + SHA-256 Audit Chain Verification
  const tabs = ['Trips', 'Vehicles', 'Reports', 'Audit Log', 'People', 'Profile'] as const;
  for (const tabLabel of tabs) {
    await page.getByRole('navigation').getByRole('button', { name: tabLabel }).click();
    await expect(page.locator('header').getByText(tabLabel, { exact: true })).toBeVisible();
    await expectNoHorizontalOverflow(page, `${tabLabel} @ 1280x800`);
    if (tabLabel === 'Audit Log') {
      await page.getByRole('button', { name: /Verify Ledger Integrity/i }).click();
      await expect(page.getByTestId('audit-chain-verification-badge')).toContainText(
        'Cryptographic Chain Verified'
      );
      await expect(page.getByTestId('audit-chain-verification-badge')).toContainText('HEAD ');
    }
  }

  await page.setViewportSize({ width: 360, height: 780 });
  const mobileNav = page.getByRole('navigation', { name: 'Workspace' });
  await expect(mobileNav.getByRole('button')).toHaveCount(5);
  expect(await mobileNav.evaluate((el) => el.scrollWidth - el.clientWidth)).toBe(0);
  await mobileNav.getByRole('button', { name: 'More' }).click();
  const more = page.getByRole('dialog', { name: 'More options' });
  await more.getByRole('button', { name: 'People' }).click();
  await expect(more).toBeHidden();
  await expect(page.locator('header').getByText('People', { exact: true })).toBeVisible();
  await mobileNav.getByRole('button', { name: 'Trips' }).click();
  await page.getByRole('button', { name: 'New Trip' }).click();
  const form = page.getByRole('dialog', { name: 'Create trip' });
  await form.getByLabel('Origin').fill('   ');
  await form.getByLabel('Destination').fill('Bandung');
  await expect(form.getByRole('button', { name: 'Create trip' })).toBeDisabled();
  await page.keyboard.press('Escape');
  await expect(form).toBeHidden();

  if (mock) {
    expect(mock.getUnexpectedApiCalls(), 'Unexpected unmocked API routes called').toEqual([]);
    expect(mock.getWsConnectionCount(), 'Expected no duplicate WebSocket reconnects').toBe(1);
  }
  expect(pageErrors, `Unexpected uncaught page errors: ${pageErrors.join('; ')}`).toEqual([]);
  expect(consoleErrors, `Unexpected console errors: ${consoleErrors.join('; ')}`).toEqual([]);
});

test('public customer tracking: /track/:token renders sanitized ETA, timeline, POD with zero driver PII', async ({
  page
}) => {
  const consoleErrors: string[] = [];
  const pageErrors: string[] = [];
  page.on('console', (msg) => {
    if (msg.type() === 'error') consoleErrors.push(msg.text());
  });
  page.on('pageerror', (err) => pageErrors.push(err.message));

  const mock = !process.env.E2E_USE_LIVE_API ? await installMockBackend(page) : null;

  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto('/track/demo-track-token-001');
  await expect(page.getByRole('heading', { name: 'TRP-DEMO-001' })).toBeVisible();
  await expect(page.getByText('42 min')).toBeVisible();
  await expect(page.getByText('65%')).toBeVisible();
  await expect(page.getByText('Shipment Progress Timeline')).toBeVisible();
  await expect(page.getByText('Hendra Wijaya (Warehouse Supervisor)')).toBeVisible();
  await expect(page.getByText('demo_driver')).toHaveCount(0);
  await expectNoHorizontalOverflow(page, '/track/:token @ 390x844');

  await page.setViewportSize({ width: 1280, height: 800 });
  await expectNoHorizontalOverflow(page, '/track/:token @ 1280x800');

  if (mock) {
    expect(mock.getUnexpectedApiCalls(), 'Unexpected unmocked API routes called').toEqual([]);
  }
  expect(pageErrors, `Unexpected uncaught page errors: ${pageErrors.join('; ')}`).toEqual([]);
  expect(consoleErrors, `Unexpected console errors: ${consoleErrors.join('; ')}`).toEqual([]);
});

test('a driver signing in after an admin only requests and sees their own trips', async ({
  page
}) => {
  const mock = await installMockBackend(page);
  const signIn = async (username: string) => {
    await page.getByLabel('Username').fill(username);
    await page.getByLabel('Password', { exact: true }).fill('mock-login-only');
    await page.getByRole('button', { name: 'Sign in', exact: true }).click();
  };
  await page.goto('/login');
  await signIn('demo_admin');
  await expect(page.getByText('TRP-DEMO-001').first()).toBeVisible();
  await page.getByRole('button', { name: 'Sign out' }).click();
  await signIn('demo_driver');
  await expect(page.getByRole('heading', { name: 'My trip map' })).toBeVisible();
  await expect(page.getByText('TRP-DRIVER-001').first()).toBeVisible();
  await expect(page.getByText('TRP-DEMO-001')).toHaveCount(0);
  await expect(page.getByText('Available Vehicles')).toHaveCount(0);
  await expect(page.getByText('Customer view')).toHaveCount(0);
  const active = page.getByRole('button', { name: /Active Trips/ });
  await expect(active).toContainText('1');
  await page.setViewportSize({ width: 360, height: 800 });
  await expectNoHorizontalOverflow(page, 'Driver overview');
  await active.click();
  await expect(page.locator('.trip-table')).toContainText('TRP-DRIVER-001');
  await expect(page.getByText('Customer view')).toHaveCount(0);
  await page.getByRole('button', { name: 'Inspect' }).click();
  const details = page.getByRole('dialog', { name: /TRP-DRIVER-001/ });
  await expect(details).toBeVisible();
  await expect(details.getByText('Customer view')).toHaveCount(0);
  expect(mock.getUnexpectedApiCalls()).toEqual([]);
});
