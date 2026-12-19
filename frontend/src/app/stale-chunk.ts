/*
 * A tab that was open while a new version went live asks for files that no longer exist. Reloading the
 * page gets the new version (spec F6 §6.3).
 */

/** One entry per build that has been reloaded, in sessionStorage. */
const RELOADED_KEY = 'kovan.reloaded:';

const failures = new WeakSet<object>();

/** Vite reports here every import() that could not load its file, with the error the caller gets. */
export function watchChunkFailures(): void {
  window.addEventListener('vite:preloadError', (event) => failures.add(event.payload));
}

/**
 * Whether a reload may fix this error. Only once per tab and build: the name of the file this code is
 * in changes with every build, so a reload that brought nothing new is not repeated, and a later
 * version gets its own try.
 */
export function canReloadFor(error: unknown): boolean {
  if (typeof error !== 'object' || error === null || !failures.has(error) || !navigator.onLine) {
    return false;
  }
  try {
    return sessionStorage.getItem(RELOADED_KEY + import.meta.url) === null;
  } catch {
    // Without storage nothing would stop the next reload.
    return false;
  }
}

export function reloadOnce(): void {
  sessionStorage.setItem(RELOADED_KEY + import.meta.url, '1');
  window.location.reload();
}
