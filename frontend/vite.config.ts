import { fileURLToPath } from 'node:url';
import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  plugins: [react(), tailwindcss()],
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
    // Pin the API address so a developer's .env.local cannot change test behaviour.
    env: {
      VITE_API_BASE_URL: 'http://localhost:8080',
    },
  },
});
