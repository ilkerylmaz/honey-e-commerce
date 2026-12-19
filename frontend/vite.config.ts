import { fileURLToPath } from 'node:url';
import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { cn } from 'cn/vite';
import { loadEnv } from 'vite';
import { defineConfig } from 'vitest/config';

/**
 * A production bundle must name its API, over HTTPS. Without this check it would silently fall
 * back to http://localhost:8080 (src/shared/api/api-url.ts), which only dev and test may use.
 */
function assertProductionApiUrl(mode: string): void {
  const env = loadEnv(mode, fileURLToPath(new URL('.', import.meta.url)), 'VITE_');
  const value = env.VITE_API_BASE_URL?.trim();
  let protocol: string | undefined;
  try {
    protocol = value ? new URL(value).protocol : undefined;
  } catch {
    protocol = undefined;
  }
  if (protocol !== 'https:') {
    throw new Error(
      `VITE_API_BASE_URL must be an https:// URL for a production build (got ${value ? `"${value}"` : 'nothing'}).`,
    );
  }
}

export default defineConfig(({ command, mode }) => {
  if (command === 'build' && mode === 'production') {
    assertProductionApiUrl(mode);
  }

  return {
    plugins: [
      react(),
      tailwindcss(),
      // The rules of `cn` (src/shared/lib/utils.ts) with the sizes and radii of index.css. The result is
      // committed, so that the type check works without a build. `full` keeps the rules of every class
      // and not only of those in use.
      cn({ full: true, css: 'src/index.css', out: 'src/shared/lib/cn-tables.ts' }),
    ],
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url)),
      },
    },
    server: {
      // The backend's CORS allowlist names this origin, so never fall back to another port.
      port: 5173,
      strictPort: true,
      // The frontend itself plus docs/, which src/i18n/error-codes.test.ts imports with ?raw. Without the explicit
      // entry Vite denies the file on Windows whenever its cached transform is stale.
      fs: {
        allow: [
          fileURLToPath(new URL('.', import.meta.url)),
          fileURLToPath(new URL('../docs', import.meta.url)),
        ],
      },
    },
    test: {
      environment: 'jsdom',
      setupFiles: ['./src/test/setup.ts'],
      // Above asyncUtilTimeout (15 s, src/test/setup.ts): a first lazy route import under parallel load must not
      // fail a test that is only waiting for it.
      testTimeout: 30_000,
      // Pin the API address so a developer's .env.local cannot change test behaviour.
      env: {
        VITE_API_BASE_URL: 'http://localhost:8080',
      },
    },
  };
});
