import { fileURLToPath } from 'node:url';
import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { cn } from 'cn/vite';
import { loadEnv, type Plugin } from 'vite';
import { defineConfig } from 'vitest/config';
import { contentSecurityPolicy } from './src/shared/lib/content-security-policy.ts';

/** Reads an address from the build's variables. It must be a URL, and over HTTPS in production. */
function readUrl(env: Record<string, string>, name: string, mode: string): string | undefined {
  const value = env[name]?.trim();
  if (!value) {
    return undefined;
  }
  const protocols = mode === 'production' ? ['https:'] : ['https:', 'http:'];
  if (!URL.canParse(value) || !protocols.includes(new URL(value).protocol)) {
    throw new Error(
      `${name} must be ${mode === 'production' ? 'an https://' : 'a'} URL for a ${mode} build (got "${value}").`,
    );
  }
  return value;
}

/**
 * Writes the Content Security Policy into the built index.html (spec F6 §6.2). Not for the dev server, which needs
 * inline scripts.
 *
 * A build must name its API. Without this check it would silently fall back to http://localhost:8080
 * (src/shared/api/api-url.ts), which only dev and test may use.
 */
function contentSecurityPolicyMeta(mode: string): Plugin {
  const env = loadEnv(mode, fileURLToPath(new URL('.', import.meta.url)), 'VITE_');
  const apiUrl = readUrl(env, 'VITE_API_BASE_URL', mode);
  if (!apiUrl) {
    throw new Error('VITE_API_BASE_URL must be set for a build.');
  }
  const content = contentSecurityPolicy({
    mode,
    apiUrl,
    mediaUrl: readUrl(env, 'VITE_MEDIA_ORIGIN', mode),
  });
  return {
    name: 'content-security-policy',
    transformIndexHtml: () => [
      {
        tag: 'meta',
        attrs: { 'http-equiv': 'Content-Security-Policy', content },
        // A policy only covers what comes after it.
        injectTo: 'head-prepend',
      },
    ],
  };
}

export default defineConfig(({ command, mode }) => {
  return {
    plugins: [
      react(),
      tailwindcss(),
      // The rules of `cn` (src/shared/lib/utils.ts) with the sizes and radii of index.css. The result is
      // committed, so that the type check works without a build. `full` keeps the rules of every class
      // and not only of those in use.
      cn({ full: true, css: 'src/index.css', out: 'src/shared/lib/cn-tables.ts' }),
      command === 'build' && contentSecurityPolicyMeta(mode),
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
