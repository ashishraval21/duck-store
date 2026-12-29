import { defineConfig } from '@playwright/test';

/** Runs against a stack that is already up, by default the one from docker compose. */
export default defineConfig({
  testDir: 'e2e',
  use: {
    baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:3000',
    // The installed Chrome, so there is no browser to download.
    channel: 'chrome',
  },
});
