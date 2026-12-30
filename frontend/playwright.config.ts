import { defineConfig } from '@playwright/test';

// Browser tests run the built shop against the in-memory stand-in API on its
// own port. They never reach Spring Boot or MySQL. To try a real test backend
// instead, see "Against the real API" in README.md.
const API = process.env.E2E_API ?? 'http://127.0.0.1:8099';
// Set E2E_BASE to test a site that is already running, such as the container.
const BASE = process.env.E2E_BASE;
export default defineConfig({
  testDir: './e2e',
  workers: 1,
  timeout: 45_000,
  use: {
    baseURL: BASE ?? 'http://127.0.0.1:4173',
    screenshot: 'only-on-failure',
    launchOptions: { executablePath: process.env.CHROME_PATH, args: ['--no-proxy-server'] },
  },
  projects: [
    { name: 'laptop', use: { viewport: { width: 1440, height: 900 } } },
    {
      name: 'phone',
      use: { viewport: { width: 390, height: 844 }, hasTouch: true, isMobile: true },
    },
    {
      name: 'calm',
      use: { viewport: { width: 1024, height: 768 }, contextOptions: { reducedMotion: 'reduce' } },
    },
  ],
  webServer: [
    {
      command: 'node tests/mock/serve.mjs',
      url: 'http://127.0.0.1:8099/products',
      reuseExistingServer: true,
    },
    ...(BASE
      ? []
      : [
          {
            command: 'npm run build && npm run preview -- --host 127.0.0.1',
            url: 'http://127.0.0.1:4173',
            env: { API_PROXY_TARGET: API },
            timeout: 120_000,
            reuseExistingServer: false,
          },
        ]),
  ],
});
