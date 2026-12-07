const DEFAULT_BASE_URL = 'http://localhost:8080';

/** Turns a backend path such as `/api/v1/products` into an absolute URL. */
export function apiUrl(path: string): string {
  const baseUrl = import.meta.env.VITE_API_BASE_URL || DEFAULT_BASE_URL;
  return `${baseUrl.replace(/\/+$/, '')}${path}`;
}
