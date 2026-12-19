import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it, onTestFinished, vi } from 'vitest';
import { trAdmin } from '@/i18n/admin';
import tr from '@/i18n/locales/tr.json';
import type {
  AdminImageResponse,
  AdminProductResponse,
  ImageOrderRequest,
} from '@/shared/api/generated/model';
import { problem } from '@/test/auth';
import { server } from '@/test/server';
import { MAX_IMAGE_BYTES } from '../lib/images';
import {
  ADMIN_API,
  categoriesApi,
  image,
  product,
  productApi,
  fill,
  renderAdminCatalog,
  validationFailed,
} from '../test-utils';

// The route loads this page lazily; importing it here transforms it before the tests start, so
// the first test does not spend its time budget on that.
import './ProductFormPage';

const text = trAdmin.adminCatalog.images;

const first = image();
const second = image({
  id: 'i2',
  url: '/media/products/p1/i2.png',
  altText: 'Petek',
  sortOrder: 1,
});

/** Opens a saved product on its images tab. File inputs take any type, like a real drop would. */
async function openImages(value: AdminProductResponse) {
  const user = userEvent.setup({ applyAccept: false });
  categoriesApi();
  productApi(value);
  renderAdminCatalog(`/admin/urunler/${value.id}`);
  await user.click(
    await screen.findByRole('tab', { name: trAdmin.adminCatalog.productForm.tabs.images }),
  );
  return user;
}

/**
 * Answers POST /admin/products/p1/images and keeps the FormData it was given. Under jsdom, MSW
 * cannot read a multipart body built from jsdom's File (undici rejects its content length before
 * any handler runs), so this one request is answered at `fetch`, like http-client.test.ts does.
 */
function uploadEndpoint(respond: () => Response) {
  const bodies: FormData[] = [];
  const original = globalThis.fetch;
  const spy = vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
    const url = input instanceof Request ? input.url : String(input);
    if (init?.method === 'POST' && url === `${ADMIN_API}/products/p1/images`) {
      if (init.body instanceof FormData) {
        bodies.push(init.body);
      }
      return Promise.resolve(respond());
    }
    return original(input, init);
  });
  onTestFinished(() => spy.mockRestore());
  return bodies;
}

const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json' },
  });

const fileInput = () => screen.getByLabelText(text.file);
const items = () =>
  within(screen.getByRole('list', { name: text.list }))
    .getAllByRole('listitem')
    .map((item) => item.querySelector('img')?.getAttribute('alt'));

function sized(file: File, size: number) {
  Object.defineProperty(file, 'size', { value: size });
  return file;
}

describe('ProductFormPage: images', () => {
  it('lists the images in order with the first as the cover', async () => {
    await openImages(product({ images: [second, first] }));

    expect(items()).toEqual(['Kavanozda kestane balı', 'Petek']);
    const cover = screen.getByRole('listitem', { name: '1. görsel' });
    expect(within(cover).getByText(text.cover)).toBeInTheDocument();
    expect(
      within(screen.getByRole('listitem', { name: '2. görsel' })).queryByText(text.cover),
    ).toBeNull();
    // Root paths are loaded from the API.
    expect(screen.getByRole('img', { name: 'Petek' })).toHaveAttribute(
      'src',
      'http://localhost:8080/media/products/p1/i2.png',
    );
  });

  it.each([
    ['a GIF', new File(['gif'], 'a.gif', { type: 'image/gif' }), tr.errors.IMAGE_UNSUPPORTED_TYPE],
    [
      'an SVG',
      new File(['<svg/>'], 'a.svg', { type: 'image/svg+xml' }),
      tr.errors.IMAGE_UNSUPPORTED_TYPE,
    ],
    [
      'a file over 5 MB',
      sized(new File(['x'], 'big.jpg', { type: 'image/jpeg' }), MAX_IMAGE_BYTES + 1),
      tr.errors.IMAGE_TOO_LARGE,
    ],
  ])('refuses %s before uploading', async (_, file, message) => {
    let uploaded = false;
    server.use(
      http.post(`${ADMIN_API}/products/p1/images`, () => {
        uploaded = true;
        return HttpResponse.json(image());
      }),
    );
    const user = await openImages(product());

    await user.upload(fileInput(), file);
    await user.click(screen.getByRole('button', { name: text.upload }));

    expect(await screen.findByText(message)).toBeInTheDocument();
    expect(fileInput()).toHaveAccessibleDescription(`${text.fileHint} ${message}`);
    expect(uploaded).toBe(false);
  });

  it('uploads an image with its alt text and adds it at the end', async () => {
    const bodies = uploadEndpoint(() =>
      json(201, image({ id: 'i3', altText: 'Yeni', sortOrder: 1 })),
    );
    const user = await openImages(product({ images: [first] }));

    await user.upload(fileInput(), new File(['png'], 'bal.png', { type: 'image/png' }));
    await fill(user, screen.getAllByRole('textbox', { name: text.altText })[0]!, 'Yeni');
    await user.click(screen.getByRole('button', { name: text.upload }));

    expect(await screen.findByText(text.uploaded)).toBeInTheDocument();
    expect(bodies).toHaveLength(1);
    const file = bodies[0]?.get('file');
    expect(file instanceof File ? file.name : file).toBe('bal.png');
    expect(bodies[0]?.get('altText')).toBe('Yeni');
    expect(items()).toEqual(['Kavanozda kestane balı', 'Yeni']);
  });

  it('shows the answer of a refused upload', async () => {
    uploadEndpoint(() => json(415, { status: 415, code: 'IMAGE_UNSUPPORTED_TYPE' }));
    const user = await openImages(product());

    // The type looks right; the backend reads the first bytes and disagrees.
    await user.upload(fileInput(), new File(['%PDF'], 'fake.jpg', { type: 'image/jpeg' }));
    await user.click(screen.getByRole('button', { name: text.upload }));

    expect(await screen.findByRole('alert')).toHaveTextContent(tr.errors.IMAGE_UNSUPPORTED_TYPE);
  });

  it('stops uploads at 8 images and says why', async () => {
    const images = Array.from({ length: 8 }, (_, index) =>
      image({ id: `i${index}`, altText: `Görsel ${index}`, sortOrder: index }),
    );
    await openImages(product({ images }));

    expect(screen.getByText(text.limitReached)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: text.upload })).toBeDisabled();
    expect(fileInput()).toBeDisabled();
  });

  it('sends the full list of ids when an image moves', async () => {
    const sent: ImageOrderRequest[] = [];
    server.use(
      http.put(`${ADMIN_API}/products/p1/images/order`, async ({ request }) => {
        const body = (await request.json()) as ImageOrderRequest;
        sent.push(body);
        const byId: Record<string, AdminImageResponse> = { i1: first, i2: second };
        return HttpResponse.json(
          body.imageIds.map((id, sortOrder) => ({ ...byId[id]!, sortOrder })),
        );
      }),
    );
    const user = await openImages(product({ images: [first, second] }));

    expect(
      screen.getByRole('button', { name: text.moveUp.replace('{{position}}', '1') }),
    ).toBeDisabled();
    await user.click(screen.getByRole('button', { name: '2. görseli öne al' }));

    expect(await screen.findByText(text.reordered)).toBeInTheDocument();
    expect(sent).toEqual([{ imageIds: ['i2', 'i1'] }]);
    expect(items()).toEqual(['Petek', 'Kavanozda kestane balı']);
    expect(
      within(screen.getByRole('listitem', { name: '1. görsel' })).getByText(text.cover),
    ).toBeInTheDocument();
  });

  it('offers a keyboard drag handle for every image', async () => {
    await openImages(product({ images: [first, second] }));

    const handle = screen.getByRole('button', { name: '2. görseli taşı' });
    expect(handle).toHaveAttribute('aria-roledescription', 'sortable');
    // dnd-kit's instructions for screen readers come from tr.json.
    expect(handle).toHaveAccessibleDescription(text.dnd.instructions);
  });

  it('puts the order back when the backend refuses it', async () => {
    server.use(
      http.put(`${ADMIN_API}/products/p1/images/order`, () => problem(400, 'VALIDATION_FAILED')),
    );
    const user = await openImages(product({ images: [first, second] }));

    await user.click(screen.getByRole('button', { name: '1. görseli geriye al' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(tr.errors.VALIDATION_FAILED);
    expect(items()).toEqual(['Kavanozda kestane balı', 'Petek']);
  });

  it('reads the images again after a refused order, so the next move sends the current list', async () => {
    const third = image({ id: 'i3', url: '/media/products/p1/i3.webp', altText: 'Çerçeve' });
    const sent: ImageOrderRequest[] = [];
    server.use(
      http.put(`${ADMIN_API}/products/p1/images/order`, async ({ request }) => {
        const body = (await request.json()) as ImageOrderRequest;
        sent.push(body);
        if (body.imageIds.length < 3) {
          return validationFailed([{ field: 'imageIds', code: 'IMAGE_ORDER_MISMATCH' }]);
        }
        const byId: Record<string, AdminImageResponse> = { i1: first, i2: second, i3: third };
        return HttpResponse.json(
          body.imageIds.map((id, sortOrder) => ({ ...byId[id]!, sortOrder })),
        );
      }),
    );
    const user = await openImages(product({ images: [first, second] }));
    // Another admin adds an image after this one opened the product.
    productApi(product({ images: [first, second, { ...third, sortOrder: 2 }] }));

    await user.click(screen.getByRole('button', { name: '2. görseli öne al' }));

    // The code's own text once tr.json has it (validation.IMAGE_ORDER_MISMATCH), else the general one.
    const mismatch =
      (tr.validation as Record<string, string>)['IMAGE_ORDER_MISMATCH'] ??
      tr.errors.VALIDATION_FAILED;
    expect(await screen.findByRole('alert')).toHaveTextContent(mismatch);
    await waitFor(() => expect(items()).toEqual(['Kavanozda kestane balı', 'Petek', 'Çerçeve']));

    await user.click(screen.getByRole('button', { name: '3. görseli öne al' }));

    expect(await screen.findByText(text.reordered)).toBeInTheDocument();
    expect(sent).toEqual([{ imageIds: ['i2', 'i1'] }, { imageIds: ['i1', 'i3', 'i2'] }]);
    expect(items()).toEqual(['Kavanozda kestane balı', 'Çerçeve', 'Petek']);
  });

  it('changes the alt text and deletes an image after confirmation', async () => {
    let patched: unknown;
    let deleted = '';
    server.use(
      http.patch(`${ADMIN_API}/images/i2`, async ({ request }) => {
        patched = await request.json();
        return HttpResponse.json({ ...second, altText: 'Petek dilimi' });
      }),
      http.delete(`${ADMIN_API}/images/:id`, ({ params }) => {
        deleted = String(params.id);
        return new HttpResponse(null, { status: 204 });
      }),
    );
    const user = await openImages(product({ images: [first, second] }));
    const item = screen.getByRole('listitem', { name: '2. görsel' });

    const alt = within(item).getByRole('textbox', { name: text.altText });
    await user.clear(alt);
    await fill(user, alt, 'Petek dilimi');
    await user.click(within(item).getByRole('button', { name: text.saveAlt }));
    expect(await screen.findByText(text.altSaved)).toBeInTheDocument();
    expect(patched).toEqual({ altText: 'Petek dilimi' });

    await user.click(within(item).getByRole('button', { name: '2. görseli sil' }));
    const dialog = await screen.findByRole('alertdialog', { name: text.deleteTitle });
    await user.click(within(dialog).getByRole('button', { name: text.deleteConfirm }));

    expect(await screen.findByText(text.deleted)).toBeInTheDocument();
    expect(deleted).toBe('i2');
    await waitFor(() => expect(items()).toEqual(['Kavanozda kestane balı']));
  });
});
