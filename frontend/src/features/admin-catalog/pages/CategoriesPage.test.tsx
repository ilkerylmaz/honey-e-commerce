import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { trAdmin } from '@/i18n/admin';
import tr from '@/i18n/locales/tr.json';
import type {
  AdminCategoryResponse,
  CategoryCreateRequest,
  CategoryUpdateRequest,
} from '@/shared/api/generated/model';
import { problem } from '@/test/auth';
import { server } from '@/test/server';
import { ADMIN_API, category, fill, renderAdminCatalog, validationFailed } from '../test-utils';

// The route loads this page lazily; importing it here transforms it before the tests start, so
// the first test does not spend its time budget on that.
import './CategoriesPage';

const text = trAdmin.adminCatalog.categories;

const honey = category({ productCount: 3 });
const pollen = category({
  id: 'c2',
  sortOrder: 4,
  isActive: false,
  productCount: 0,
  version: 2,
  translations: { tr: { slug: 'polen', name: 'Polen' } },
});

/** GET /admin/categories answers with `list()`; counts the calls. */
function listApi(list: () => AdminCategoryResponse[]) {
  const calls = { count: 0 };
  server.use(
    http.get(`${ADMIN_API}/categories`, () => {
      calls.count += 1;
      return HttpResponse.json(list());
    }),
  );
  return calls;
}

const row = (name: string) => screen.getByRole('row', { name: new RegExp(`^${name}`) });
const dialogField = (name: string) =>
  within(screen.getByRole('dialog')).getByRole('textbox', { name });

describe('CategoriesPage', () => {
  it('lists the categories with slug, order, status and product count', async () => {
    listApi(() => [honey, pollen]);
    renderAdminCatalog('/admin/kategoriler');

    expect(await screen.findByRole('heading', { level: 1, name: text.title })).toBeInTheDocument();
    await screen.findByRole('rowheader', { name: 'Bal' });

    expect(within(row('Bal')).getByText(text.active)).toBeInTheDocument();
    expect(within(row('Bal')).getByText('3')).toBeInTheDocument();
    expect(within(row('Polen')).getByText(text.inactive)).toBeInTheDocument();
    expect(within(row('Polen')).getByText('polen')).toBeInTheDocument();
  });

  it('does not offer to delete a category with products, and says why', async () => {
    listApi(() => [honey, pollen]);
    renderAdminCatalog('/admin/kategoriler');
    await screen.findByRole('rowheader', { name: 'Bal' });

    const blocked = within(row('Bal')).getByRole('button', { name: `${text.delete}: Bal` });
    expect(blocked).toBeDisabled();
    expect(blocked).toHaveAccessibleDescription(text.deleteDisabled);
    expect(
      within(row('Polen')).getByRole('button', { name: `${text.delete}: Polen` }),
    ).toBeEnabled();
  });

  it('deletes an empty category after confirmation', async () => {
    const user = userEvent.setup();
    let list = [honey, pollen];
    listApi(() => list);
    let deleted = '';
    server.use(
      http.delete(`${ADMIN_API}/categories/:id`, ({ params }) => {
        deleted = String(params.id);
        list = [honey];
        return new HttpResponse(null, { status: 204 });
      }),
    );
    renderAdminCatalog('/admin/kategoriler');

    await user.click(await screen.findByRole('button', { name: `${text.delete}: Polen` }));
    const dialog = await screen.findByRole('alertdialog', { name: 'Polen silinsin mi?' });
    await user.click(within(dialog).getByRole('button', { name: text.deleteConfirm }));

    expect(await screen.findByText('Polen kategorisi silindi.')).toBeInTheDocument();
    expect(deleted).toBe('c2');
    await waitFor(() => expect(screen.queryByRole('rowheader', { name: 'Polen' })).toBeNull());
  });

  it('shows 409 CATEGORY_NOT_EMPTY when a product arrived meanwhile', async () => {
    const user = userEvent.setup();
    const calls = listApi(() => [pollen]);
    server.use(http.delete(`${ADMIN_API}/categories/c2`, () => problem(409, 'CATEGORY_NOT_EMPTY')));
    renderAdminCatalog('/admin/kategoriler');

    await user.click(await screen.findByRole('button', { name: `${text.delete}: Polen` }));
    await user.click(
      within(await screen.findByRole('alertdialog')).getByRole('button', {
        name: text.deleteConfirm,
      }),
    );

    expect(await screen.findByRole('alert')).toHaveTextContent(tr.errors.CATEGORY_NOT_EMPTY);
    await waitFor(() => expect(calls.count).toBe(2));
  });

  it('creates a category with the slug suggested from its name, after the last one', async () => {
    const user = userEvent.setup();
    let sent: CategoryCreateRequest | undefined;
    listApi(() => [honey, pollen]);
    server.use(
      http.post(`${ADMIN_API}/categories`, async ({ request }) => {
        sent = (await request.json()) as CategoryCreateRequest;
        return HttpResponse.json(category({ id: 'c3' }), { status: 201 });
      }),
    );
    renderAdminCatalog('/admin/kategoriler');

    await user.click(await screen.findByRole('button', { name: text.new }));
    expect(await screen.findByRole('dialog', { name: text.form.createTitle })).toBeInTheDocument();
    await fill(user, dialogField(text.form.name), 'Çiçek Ballarımız');
    expect(dialogField(text.form.slug)).toHaveValue('cicek-ballarimiz');
    await fill(user, dialogField(text.form.description), 'Yayla çiçeklerinden');
    await user.click(screen.getByRole('button', { name: text.form.submit }));

    expect(await screen.findByText('Çiçek Ballarımız kategorisi kaydedildi.')).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(sent).toEqual({
      sortOrder: 5,
      isActive: true,
      translations: {
        tr: {
          slug: 'cicek-ballarimiz',
          name: 'Çiçek Ballarımız',
          description: 'Yayla çiçeklerinden',
        },
      },
    });
  });

  it('checks the dialog before sending and maps backend field errors', async () => {
    const user = userEvent.setup();
    listApi(() => [honey]);
    server.use(
      http.post(`${ADMIN_API}/categories`, () =>
        validationFailed([{ field: 'translations[tr].slug', code: 'Size' }]),
      ),
    );
    renderAdminCatalog('/admin/kategoriler');

    await user.click(await screen.findByRole('button', { name: text.new }));
    await user.click(await screen.findByRole('button', { name: text.form.submit }));
    expect(dialogField(text.form.name)).toHaveAccessibleDescription(tr.validation.NotBlank);

    await fill(user, dialogField(text.form.name), 'Polen');
    await user.click(screen.getByRole('button', { name: text.form.submit }));
    expect(
      await within(screen.getByRole('dialog')).findByText(tr.validation.Size),
    ).toBeInTheDocument();
  });

  it('updates a category with its version and keeps the slug when the name changes', async () => {
    const user = userEvent.setup();
    let sent: CategoryUpdateRequest | undefined;
    listApi(() => [honey, pollen]);
    server.use(
      http.put(`${ADMIN_API}/categories/c2`, async ({ request }) => {
        sent = (await request.json()) as CategoryUpdateRequest;
        return HttpResponse.json(pollen);
      }),
    );
    renderAdminCatalog('/admin/kategoriler');

    await user.click(await screen.findByRole('button', { name: `${text.edit}: Polen` }));
    expect(await screen.findByRole('dialog', { name: text.form.editTitle })).toBeInTheDocument();
    await user.type(dialogField(text.form.name), ' ve arı ekmeği');
    expect(dialogField(text.form.slug)).toHaveValue('polen');
    await user.click(screen.getByRole('switch', { name: text.form.isActive }));
    await user.click(screen.getByRole('button', { name: text.form.submit }));

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(sent).toEqual({
      sortOrder: 4,
      isActive: true,
      translations: { tr: { slug: 'polen', name: 'Polen ve arı ekmeği' } },
      version: 2,
    });
  });

  it('keeps the open dialog and its version when a background read brings a newer copy', async () => {
    const user = userEvent.setup();
    let sent: CategoryUpdateRequest | undefined;
    let list = [pollen];
    listApi(() => list);
    server.use(
      http.put(`${ADMIN_API}/categories/c2`, async ({ request }) => {
        sent = (await request.json()) as CategoryUpdateRequest;
        return problem(409, 'CONCURRENT_MODIFICATION');
      }),
    );
    const { queryClient } = renderAdminCatalog('/admin/kategoriler');

    await user.click(await screen.findByRole('button', { name: `${text.edit}: Polen` }));
    await user.type(dialogField(text.form.name), ' ve arı ekmeği');
    // Another admin saved the category; a refetch (window focus, staleTime) brings their copy.
    list = [{ ...pollen, version: 3, translations: { tr: { slug: 'polen', name: 'Taze Polen' } } }];
    await queryClient.refetchQueries();
    // The table behind the modal dialog is hidden from assistive technology meanwhile.
    expect(
      await screen.findByRole('cell', { name: /Taze Polen/, hidden: true }),
    ).toBeInTheDocument();

    expect(dialogField(text.form.name)).toHaveValue('Polen ve arı ekmeği');
    await user.click(screen.getByRole('button', { name: text.form.submit }));

    expect(await within(screen.getByRole('dialog')).findByRole('alert')).toHaveTextContent(
      tr.errors.CONCURRENT_MODIFICATION,
    );
    expect(sent?.version).toBe(2);
  });

  it('shows 409 CATEGORY_SLUG_TAKEN on the slug', async () => {
    const user = userEvent.setup();
    listApi(() => [honey, pollen]);
    server.use(http.put(`${ADMIN_API}/categories/c2`, () => problem(409, 'CATEGORY_SLUG_TAKEN')));
    renderAdminCatalog('/admin/kategoriler');

    await user.click(await screen.findByRole('button', { name: `${text.edit}: Polen` }));
    await user.click(await screen.findByRole('button', { name: text.form.submit }));

    expect(await screen.findByText(tr.errors.CATEGORY_SLUG_TAKEN)).toBeInTheDocument();
    expect(dialogField(text.form.slug)).toHaveAttribute('aria-invalid', 'true');
  });

  it('asks for a reload after 409 CONCURRENT_MODIFICATION and reopens on the current copy', async () => {
    const user = userEvent.setup();
    let list = [pollen];
    listApi(() => list);
    server.use(
      http.put(`${ADMIN_API}/categories/c2`, () => {
        list = [
          { ...pollen, version: 3, translations: { tr: { slug: 'polen', name: 'Taze Polen' } } },
        ];
        return problem(409, 'CONCURRENT_MODIFICATION');
      }),
    );
    renderAdminCatalog('/admin/kategoriler');

    await user.click(await screen.findByRole('button', { name: `${text.edit}: Polen` }));
    await user.click(await screen.findByRole('button', { name: text.form.submit }));
    const alert = await within(screen.getByRole('dialog')).findByRole('alert');
    expect(alert).toHaveTextContent(tr.errors.CONCURRENT_MODIFICATION);

    await user.click(within(alert).getByRole('button', { name: trAdmin.adminCatalog.reload }));
    await waitFor(() => expect(dialogField(text.form.name)).toHaveValue('Taze Polen'));
    expect(within(screen.getByRole('dialog')).queryByRole('alert')).not.toBeInTheDocument();
  });
});
