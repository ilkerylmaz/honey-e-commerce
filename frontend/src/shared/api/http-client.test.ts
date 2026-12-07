import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { server } from '@/test/server';
import { ApiError } from './api-error';
import { errorMessageKey } from './error-message-key';
import { httpClient } from './http-client';

const URL = 'http://localhost:8080/api/v1/things';

describe('httpClient', () => {
  it('resolves with the response body', async () => {
    server.use(http.get(URL, () => HttpResponse.json({ name: 'bal' })));

    await expect(httpClient('/api/v1/things')).resolves.toEqual({ name: 'bal' });
  });

  it('resolves with undefined for an empty response', async () => {
    server.use(http.delete(URL, () => new HttpResponse(null, { status: 204 })));

    await expect(httpClient('/api/v1/things', { method: 'DELETE' })).resolves.toBeUndefined();
  });

  it('rejects with the ProblemDetail code, which selects the message', async () => {
    server.use(
      http.get(URL, () =>
        HttpResponse.json(
          { status: 409, code: 'CART_ITEM_OUT_OF_STOCK' },
          { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );

    const error = await httpClient('/api/v1/things').catch((reason: unknown) => reason);

    expect(error).toBeInstanceOf(ApiError);
    expect(error).toMatchObject({ status: 409, code: 'CART_ITEM_OUT_OF_STOCK' });
    expect(errorMessageKey(error)).toBe('errors.CART_ITEM_OUT_OF_STOCK');
  });

  it('falls back to the generic message for a body without a known code', async () => {
    server.use(http.get(URL, () => new HttpResponse('Bad Gateway', { status: 502 })));

    const error = await httpClient('/api/v1/things').catch((reason: unknown) => reason);

    expect(error).toMatchObject({ status: 502, code: undefined });
    expect(errorMessageKey(error)).toBe('errors.UNKNOWN');
  });
});
