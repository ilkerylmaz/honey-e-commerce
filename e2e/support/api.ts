import { randomUUID } from 'node:crypto';
import { expect, type APIRequestContext, type APIResponse } from '@playwright/test';
import { ADMIN, BACKEND_URL } from './env.ts';
import { linkIn, mailText } from './mailpit.ts';

/*
 * What a test needs before it starts, made over the API: an account, a product. What a test is about is done in the
 * browser instead.
 */

export type Credentials = { email: string; password: string };
export type Customer = Credentials & { firstName: string; lastName: string };
export type Product = { id: string; name: string; slug: string };

type AdminProduct = { id: string; version: number; variants: { stockQuantity: number }[] };

const url = (path: string) => `${BACKEND_URL}/api/v1${path}`;

/** The backend takes this header as proof that the request does not come from another site. */
const AUTH_HEADERS = { 'X-Requested-With': 'XMLHttpRequest' };

async function body<T>(response: APIResponse): Promise<T> {
  expect(response.ok(), `${response.url()} answered ${response.status()}`).toBe(true);
  return (await response.json()) as T;
}

/** Short, and different in every test and every retry. */
export const unique = () => randomUUID().slice(0, 8);

/** Nobody's account yet. */
export function newCustomer(): Customer {
  return {
    email: `e2e-${unique()}@example.com`,
    password: `sifre-${randomUUID()}`,
    firstName: 'Deniz',
    lastName: 'Kaya',
  };
}

/** A new account with a verified e-mail address. */
export async function registerCustomer(request: APIRequestContext): Promise<Customer> {
  const customer = newCustomer();
  const registered = await request.post(url('/auth/register'), {
    headers: AUTH_HEADERS,
    data: { ...customer, acceptMembershipAgreement: true, acceptPrivacyNotice: true },
  });
  expect(registered.ok(), `registration answered ${registered.status()}`).toBe(true);
  const mail = await mailText(request, customer.email, 'E-posta adresinizi doğrulayın');
  const token = new URL(linkIn(mail, '/eposta-dogrula')).searchParams.get('token');
  const verified = await request.post(url('/auth/verify-email'), {
    headers: AUTH_HEADERS,
    data: { token, password: customer.password },
  });
  expect(verified.ok(), `verification answered ${verified.status()}`).toBe(true);
  return customer;
}

/**
 * Signs in and returns the access token. The session cookie goes to whom `request` belongs: with `page.request` the
 * page is signed in from its next load on.
 */
export async function signIn(
  request: APIRequestContext,
  { email, password }: Credentials,
): Promise<string> {
  const response = await request.post(url('/auth/login'), {
    headers: AUTH_HEADERS,
    data: { email, password },
  });
  return (await body<{ accessToken: string }>(response)).accessToken;
}

async function adminHeaders(request: APIRequestContext) {
  return { Authorization: `Bearer ${await signIn(request, ADMIN)}` };
}

/** A product on sale that no other test knows, with one variant of 450 g in glass for ₺250. */
export async function createProduct(
  request: APIRequestContext,
  { stock }: { stock: number },
): Promise<Product> {
  const headers = await adminHeaders(request);
  const categories = await body<{ id: string; slug: string }[]>(
    await request.get(url('/categories')),
  );
  const id = unique();
  const name = `Deneme kavanozu ${id}`;
  const slug = `deneme-kavanozu-${id}`;
  const product = await body<AdminProduct>(
    await request.post(url('/admin/products'), {
      headers,
      data: {
        categoryId: categories.find((category) => category.slug === 'bal')?.id,
        productType: 'HONEY',
        taxRate: 1,
        translations: { tr: { slug, name } },
        variants: [
          {
            sku: `E2E-${id.toUpperCase()}`,
            weightGrams: 450,
            packaging: 'GLASS',
            price: '250.00',
            stockQuantity: stock,
          },
        ],
      },
    }),
  );
  await body(
    await request.patch(url(`/admin/products/${product.id}/active`), {
      headers,
      data: { isActive: true, version: product.version },
    }),
  );
  return { id: product.id, name, slug };
}

export async function stockOf(request: APIRequestContext, product: Product): Promise<number> {
  const headers = await adminHeaders(request);
  const { variants } = await body<AdminProduct>(
    await request.get(url(`/admin/products/${product.id}`), { headers }),
  );
  return variants.reduce((sum, variant) => sum + variant.stockQuantity, 0);
}
