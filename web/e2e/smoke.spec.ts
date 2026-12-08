import { expect, test, type Page } from '@playwright/test';

const MOCK_NOW = new Date().toISOString();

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
    createdAt: MOCK_NOW,
    startedAt: MOCK_NOW,
    completedAt: null,
    cancelledAt: null,
    cancellationReason: null,
    latitude: -6.2475,
    longitude: 106.8768,
    lastLocationAt: MOCK_NOW
  }
];

const MOCK_VEHICLES = [
  {
    id: 1,
    plateNumber: 'B 9101 FLW',
    model: 'Isuzu Elf NMR 71',
    type: 'TRUCK',
    status: 'ON_TRIP',
    lastMaintenanceAt: MOCK_NOW,
    nextMaintenanceAt: MOCK_NOW,
    maintenanceNotes: null
  }
];

const MOCK_USERS = [
  {
    id: 1,
    username: 'demo_admin',
    role: 'ADMIN',
    enabled: true
  },
  {
    id: 2,
    username: 'demo_driver',
    role: 'DRIVER',
    enabled: true
  }
];

async function installMockBackend(page: Page) {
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

    if (method === 'POST' && path.endsWith('/api/auth/login')) {
      return json({
        accessToken: 'e2e-mock-access-token',
        refreshToken: 'e2e-mock-refresh-token',
        expiresIn: 900,
        username: 'demo_admin',
        role: 'ADMIN'
      });
    }
    if (method === 'GET' && path.endsWith('/api/auth/me')) {
      return json({ username: 'demo_admin', role: 'ADMIN' });
    }
    if (method === 'POST' && path.endsWith('/api/auth/ws-ticket')) {
      return json({ ticket: 'e2e-mock-ws-ticket', expiresIn: 30 });
    }
    if (method === 'GET' && path.endsWith('/api/dashboard/summary')) {
      return json({
        activeTrips: 1,
        assignedTrips: 0,
        completedTrips: 1,
        availableVehicles: 2,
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
      return json([{ id: 2, username: 'demo_driver', enabled: true }]);
    }
    if (method === 'GET' && path.endsWith('/api/users')) {
      return json(MOCK_USERS);
    }
    if (method === 'GET' && path.endsWith('/api/audit')) {
      return json({
        items: [
          {
            id: 1,
            actorUsername: 'demo_admin',
            actorRole: 'ADMIN',
            action: 'AUTH_LOGIN',
            entityType: 'USER',
            entityId: '1',
            details: 'User logged in',
            ipAddress: '127.0.0.1',
            createdAt: MOCK_NOW
          }
        ],
        page: 0,
        size: 20,
        totalElements: 1,
        totalPages: 1
      });
    }

    return json({});
  });

  // Prevent real WebSocket connection noise in headless smoke tests.
  await page.routeWebSocket('**/ws/ops**', (ws) => {
    ws.onMessage(() => {});
  });

  // Prevent external OSM tile requests from slowing down or failing offline CI runs.
  await page.route('https://tile.openstreetmap.org/**', (route) =>
    route.fulfill({ status: 204, body: '' })
  );
}

test('login page -> Demo Admin sign-in -> main console and navigation tabs render with zero errors', async ({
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

  if (!process.env.E2E_USE_LIVE_API) {
    await installMockBackend(page);
  }

  await page.goto('/');

  // 1. Login page renders cleanly
  await expect(page.getByRole('heading', { name: /Sign in/i })).toBeVisible();
  await expect(page.getByRole('button', { name: /Admin/i })).toBeVisible();

  // 2. Demo Admin login succeeds
  await page.getByRole('button', { name: /Admin/i }).click();
  await expect(page.getByLabel('Username')).toHaveValue('demo_admin');
  await page.getByRole('button', { name: /^Sign in$/i }).click();

  // 3. Main console shell renders cleanly (Overview KPIs + Live Fleet Map or 2D fallback)
  await expect(page.getByRole('heading', { name: 'Live Fleet Map' })).toBeVisible();
  await expect(page.getByText('Active Execution')).toBeVisible();
  await expect(page.getByText('TRP-DEMO-001').first()).toBeVisible();

  // 4. Key navigation tabs render cleanly
  const tabs = ['Trips', 'Vehicles', 'Reports', 'Audit Log', 'People', 'Profile'] as const;
  for (const tabLabel of tabs) {
    await page.getByRole('navigation').getByRole('button', { name: tabLabel }).click();
    await expect(page.locator('main')).toBeVisible();
  }

  expect(pageErrors, `Unexpected uncaught page errors: ${pageErrors.join('; ')}`).toEqual([]);
  expect(consoleErrors, `Unexpected console errors: ${consoleErrors.join('; ')}`).toEqual([]);
});
