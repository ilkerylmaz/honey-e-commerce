import { defineConfig, devices } from '@playwright/test';
import { BACKEND_URL, FRONTEND_DIR, FRONTEND_URL } from './support/env.ts';

const ci = Boolean(process.env.CI);

/** A build of its own: it talks to the test backend and must never be mistaken for the one that is deployed. */
const FRONTEND_BUILD = '../e2e/work/frontend';

export default defineConfig({
  testDir: './tests',
  fullyParallel: true,
  forbidOnly: ci,
  // A test that only passes the second time is reported as flaky.
  retries: ci ? 1 : 0,
  workers: ci ? 2 : 4,
  timeout: 60_000,
  expect: { timeout: 10_000 },
  reporter: ci
    ? [['github'], ['list'], ['html', { open: 'never' }]]
    : [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: FRONTEND_URL,
    locale: 'tr-TR',
    timezoneId: 'Europe/Istanbul',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    { name: 'desktop', use: { ...devices['Desktop Chrome'] } },
    // The same steps on a phone, for the tests that ask for it.
    { name: 'phone', use: { ...devices['Pixel 7'] }, grep: /@phone/ },
  ],
  // Never an already running server: every run starts with an empty database and a new build.
  webServer: [
    {
      name: 'backend',
      command: 'node scripts/start-backend.ts',
      url: `${BACKEND_URL}/actuator/health`,
      reuseExistingServer: false,
      timeout: 180_000,
    },
    {
      name: 'frontend',
      command: [
        `npx vite build --mode e2e --outDir ${FRONTEND_BUILD} --emptyOutDir --logLevel warn`,
        `npx vite preview --outDir ${FRONTEND_BUILD} --port ${new URL(FRONTEND_URL).port} --strictPort`,
      ].join(' && '),
      cwd: FRONTEND_DIR,
      // Wins over the developer's .env.local.
      env: { VITE_API_BASE_URL: BACKEND_URL, VITE_MEDIA_ORIGIN: '' },
      url: FRONTEND_URL,
      reuseExistingServer: false,
      timeout: 180_000,
    },
  ],
});
