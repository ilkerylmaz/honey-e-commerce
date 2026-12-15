import { http, HttpResponse } from 'msw';
import type {
  CartItemRequest,
  CartLineResponse,
  CartMergeRequest,
  CartNoticeResponse,
  CartPreviewRequest,
  CartResponse,
} from '@/shared/api/generated/model';
import { API, problem } from './auth';
import { server } from './server';

/** Fixed uuids: the guest cart store refuses anything else. */
export const V1 = '10000000-0000-4000-8000-000000000001';
export const V2 = '10000000-0000-4000-8000-000000000002';
export const V3 = '10000000-0000-4000-8000-000000000003';

export type FakeVariant = {
  name: string;
  price: number;
  stock: number;
  sellable?: boolean;
  weightGrams?: number;
};

export const chestnut: FakeVariant = { name: 'Kestane Balı', price: 300, stock: 50 };
export const pine: FakeVariant = { name: 'Çam Balı', price: 200, stock: 50 };

const money = (amount: number) => amount.toFixed(2);

/**
 * A stand-in for the backend's cart (spec F3 §5.1, §5.2) over `variants`, which a test may change
 * at any time. `stored` is the account's cart. `calls` lists the requests as "POST /cart/items".
 */
export function cartApi(variants: Record<string, FakeVariant>, stored: CartItemRequest[] = []) {
  const state = {
    variants,
    stored,
    lastMergeId: null as string | null,
    calls: [] as string[],
    bodies: [] as unknown[],
  };

  function calculate(items: CartItemRequest[], earlier: CartNoticeResponse[] = []): CartResponse {
    const lines: CartLineResponse[] = [];
    const notices = [...earlier];
    for (const { variantId, quantity: asked } of items) {
      const variant = state.variants[variantId];
      if (!variant || variant.sellable === false) {
        notices.push({ code: 'UNAVAILABLE', variantId, productName: variant?.name });
        continue;
      }
      const { name: productName, price, stock } = variant;
      const quantity = Math.min(asked, 10, stock > 0 ? stock : 10);
      if (quantity < asked) {
        notices.push({ code: 'QUANTITY_REDUCED', variantId, productName, quantity });
      }
      if (stock === 0) {
        notices.push({ code: 'OUT_OF_STOCK', variantId, productName });
      }
      lines.push({
        variantId,
        productId: `product-${variantId}`,
        productSlug: 'kestane-bali',
        productName,
        weightGrams: variant.weightGrams ?? 450,
        originRegion: 'Zonguldak',
        unitPrice: money(price),
        quantity,
        lineTotal: money(stock > 0 ? price * quantity : 0),
        stockStatus: stock > 0 ? 'IN_STOCK' : 'OUT_OF_STOCK',
      });
    }
    const counted = lines.filter((line) => line.stockStatus !== 'OUT_OF_STOCK');
    const subtotal = counted.reduce((sum, line) => sum + Number(line.lineTotal), 0);
    const shippingFee = subtotal === 0 || subtotal >= 750 ? 0 : 49;
    return {
      lines,
      notices,
      summary: {
        itemCount: counted.reduce((sum, line) => sum + line.quantity, 0),
        subtotal: money(subtotal),
        shippingFee: money(shippingFee),
        total: money(subtotal + shippingFee),
        freeShippingThreshold: '750.00',
        freeShippingRemaining: money(Math.max(750 - subtotal, 0)),
      },
    };
  }

  /** Stores the corrected lines, as the backend does. */
  function answerStored(earlier?: CartNoticeResponse[]) {
    const cart = calculate(state.stored, earlier);
    state.stored = cart.lines.map(({ variantId, quantity }) => ({ variantId, quantity }));
    return HttpResponse.json(cart);
  }

  function add(item: CartItemRequest) {
    const existing = state.stored.find((other) => other.variantId === item.variantId);
    state.stored = existing
      ? state.stored.map((other) =>
          other === existing ? { ...other, quantity: other.quantity + item.quantity } : other,
        )
      : [...state.stored, item];
  }

  async function record(request: Request) {
    const url = new URL(request.url);
    state.calls.push(`${request.method} ${url.pathname.replace('/api/v1', '')}`);
    const text = await request.text();
    const body: unknown = text === '' ? undefined : JSON.parse(text);
    state.bodies.push(body);
    return body;
  }

  server.use(
    http.post(`${API}/cart/preview`, async ({ request }) => {
      const { items } = (await record(request)) as CartPreviewRequest;
      return HttpResponse.json(calculate(items));
    }),
    http.get(`${API}/cart`, async ({ request }) => {
      await record(request);
      return answerStored();
    }),
    http.post(`${API}/cart/items`, async ({ request }) => {
      const item = (await record(request)) as CartItemRequest;
      const variant = state.variants[item.variantId];
      if (!variant || variant.sellable === false) {
        return problem(409, 'CART_ITEM_UNAVAILABLE');
      }
      if (variant.stock === 0) {
        return problem(409, 'CART_ITEM_OUT_OF_STOCK');
      }
      add(item);
      return answerStored();
    }),
    http.put(`${API}/cart/items/:variantId`, async ({ request, params }) => {
      const { quantity } = (await record(request)) as { quantity: number };
      if (!state.stored.some((item) => item.variantId === params.variantId)) {
        return problem(404, 'RESOURCE_NOT_FOUND');
      }
      state.stored = state.stored.map((item) =>
        item.variantId === params.variantId ? { ...item, quantity } : item,
      );
      return answerStored();
    }),
    http.delete(`${API}/cart/items/:variantId`, async ({ request, params }) => {
      await record(request);
      state.stored = state.stored.filter((item) => item.variantId !== params.variantId);
      return answerStored();
    }),
    http.post(`${API}/cart/merge`, async ({ request }) => {
      const { mergeId, items } = (await record(request)) as CartMergeRequest;
      if (mergeId !== state.lastMergeId) {
        state.lastMergeId = mergeId;
        items.forEach(add);
      }
      return answerStored();
    }),
  );
  return state;
}
