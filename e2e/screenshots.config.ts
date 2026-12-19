import { defineConfig, devices } from '@playwright/test';
import tests from './playwright.config.ts';

/*
 * Takes the pictures of the READMEs (spec F6 §9): npm run screenshots. The same servers as for the tests, on their empty
 * database, plus the sample orders.
 */

const servers = [tests.webServer ?? []].flat();

export default defineConfig({
  ...tests,
  testDir: './screenshots',
  retries: 0,
  // One after the other: a picture must not show what another one has just ordered.
  workers: 1,
  fullyParallel: false,
  reporter: [['list']],
  projects: [
    {
      name: 'screenshots',
      use: { ...devices['Desktop Chrome'], viewport: { width: 1280, height: 960 } },
    },
  ],
  webServer: servers.map((server) =>
    server.name === 'backend' ? { ...server, env: { E2E_SAMPLE_ORDERS: 'true' } } : server,
  ),
});
