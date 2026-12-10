import { apiUrl } from '@/shared/api/api-url';

/**
 * Turns an image `url` from the API into something an `<img src>` can load. The backend returns an
 * absolute URL or a path from the backend's root (spec F2 §6.1); a root path is resolved against
 * the API, not the frontend's origin. Anything else (other schemes, relative paths) is refused.
 */
export function mediaUrl(url: string | null | undefined): string | undefined {
  if (!url) {
    return undefined;
  }
  if (/^https?:\/\//i.test(url)) {
    return url;
  }
  if (url.startsWith('/') && !url.startsWith('//')) {
    return apiUrl(url);
  }
  return undefined;
}
