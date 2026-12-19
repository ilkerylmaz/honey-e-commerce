/*
 * What the pages of a build may load and talk to (spec F6 §6.2). vite.config.ts runs this to write the policy into
 * index.html; the card page asks it which addresses a bank's form may have. One list for both, so that a form the
 * page accepts is never stopped by the browser.
 */

/** iyzico's sandbox, the only environment the shop uses (ADR-0004). It serves the bank's page itself. */
const IYZICO_SANDBOX = 'https://sandbox-api.iyzipay.com';

/**
 * The origins a 3D Secure form may be sent to. Outside production also the API: with simulated payments the
 * backend plays the bank.
 */
export function bankOrigins(mode: string, apiUrl: string): string[] {
  return mode === 'production' ? [IYZICO_SANDBOX] : [new URL(apiUrl).origin, IYZICO_SANDBOX];
}

type PolicyInput = {
  mode: string;
  apiUrl: string;
  /** Where product images come from, if not from the API. */
  mediaUrl?: string;
};

export function contentSecurityPolicy({ mode, apiUrl, mediaUrl }: PolicyInput): string {
  const api = new URL(apiUrl).origin;
  const media = mediaUrl ? new URL(mediaUrl).origin : api;
  return [
    `default-src 'none'`,
    `script-src 'self'`,
    // Dialogs lock the scrolling of the page with a <style> element they add.
    `style-src 'self' 'unsafe-inline'`,
    `font-src 'self'`,
    `img-src 'self' data: ${[...new Set([api, media])].join(' ')}`,
    `connect-src 'self' ${api}`,
    `form-action 'self' ${bankOrigins(mode, apiUrl).join(' ')}`,
    `base-uri 'none'`,
    `object-src 'none'`,
  ].join('; ');
}
