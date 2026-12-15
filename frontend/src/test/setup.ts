import '@testing-library/jest-dom/vitest';
import { cleanup, configure } from '@testing-library/react';
import { afterAll, afterEach, beforeAll, vi } from 'vitest';
import { useAuthStore } from '@/shared/auth/auth-store';
import { resetSessionForTests } from '@/shared/auth/session';
import { forgetCart } from '@/shared/cart/merge';
import { useToastStore } from '@/shared/ui/toast-store';
import { server } from './server';

// jsdom has no scrolling; the router's ScrollRestoration calls this.
if (typeof window !== 'undefined') {
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
}

// jsdom has no layout either; Radix measures some controls (e.g. Checkbox) with this.
if (typeof globalThis.ResizeObserver === 'undefined') {
  globalThis.ResizeObserver = class {
    observe() {}
    unobserve() {}
    disconnect() {}
  };
}

// Routes are lazy: the first test to open a page also imports its chunk (and zod), which can
// take several seconds when the whole suite runs in parallel on a busy machine.
configure({ asyncUtilTimeout: 15_000 });

// Any request a test did not describe is a bug in the test or in the code.
beforeAll(() => server.listen({ onUnhandledFrame: 'error' }));
afterEach(() => {
  cleanup();
  server.resetHandlers();
  // Every test starts before the start-up refresh, like a fresh page load.
  useAuthStore.setState({ accessToken: null, status: 'unknown', signOutFailed: false });
  resetSessionForTests();
  forgetCart();
  useToastStore.setState({ toasts: [] });
});
afterAll(() => server.close());
