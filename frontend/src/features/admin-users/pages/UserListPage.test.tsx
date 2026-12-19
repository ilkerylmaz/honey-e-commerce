import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { trAdmin } from '@/i18n/admin';
import tr from '@/i18n/locales/tr.json';
import type { AdminUserSummaryResponse } from '@/shared/api/generated/model';
import { problem } from '@/test/auth';
import { server } from '@/test/server';
import { PAGE, renderAdminUsers, summary, USERS_API } from '../test-utils';

const text = trAdmin.adminUsers.list;
const LIST = '/admin/uyeler';

describe('UserListPage', () => {
  let asked: URLSearchParams[];

  function listApi(content: AdminUserSummaryResponse[], totalPages = 1) {
    server.use(
      http.get(USERS_API, ({ request }) => {
        asked.push(new URL(request.url).searchParams);
        return HttpResponse.json({
          content,
          page: { number: 0, size: 20, totalElements: content.length, totalPages },
        });
      }),
    );
  }

  const lastAsked = () => Object.fromEntries(asked.at(-1) ?? []);
  const rows = () => screen.findByRole('list', { name: text.title });

  beforeAll(() => import('./UserListPage'), 30_000);
  beforeEach(() => {
    asked = [];
  });

  it('lists the accounts', async () => {
    listApi([
      summary(),
      summary({
        id: 'b',
        firstName: undefined,
        lastName: undefined,
        email: undefined,
        status: 'DELETED',
        roles: [],
      }),
      summary({ id: 'c', status: 'BANNED', roles: ['ADMIN', 'SUPPORT'] }),
    ]);
    renderAdminUsers(LIST);

    const [first, second, third] = within(await rows()).getAllByRole('listitem');
    expect(within(first!).getByRole('link', { name: 'Deniz Kaya' })).toHaveAttribute('href', PAGE);
    expect(first).toHaveTextContent('deniz@example.com');
    expect(first).toHaveTextContent(trAdmin.adminUsers.role.CUSTOMER);
    expect(first).toHaveTextContent(trAdmin.adminUsers.status.ACTIVE);
    expect(first).toHaveTextContent('1 Aralık 2026');
    expect(second).toHaveTextContent(trAdmin.adminUsers.noName);
    expect(second).toHaveTextContent(trAdmin.adminUsers.noEmail);
    expect(third).toHaveTextContent(trAdmin.adminUsers.status.BANNED);
    // A role this page does not know is shown by its code.
    expect(third).toHaveTextContent(`${trAdmin.adminUsers.role.ADMIN}, SUPPORT`);
    expect(lastAsked()).toEqual({ page: '0', size: '20' });
  });

  it('reads every filter from the address bar', async () => {
    listApi([summary()]);
    renderAdminUsers(`${LIST}?q=kaya&status=BANNED&role=ADMIN&page=2`);

    await rows();
    expect(lastAsked()).toEqual({
      q: 'kaya',
      status: 'BANNED',
      role: 'ADMIN',
      page: '1',
      size: '20',
    });
    expect(screen.getByLabelText(text.searchLabel)).toHaveValue('kaya');
    expect(screen.getByLabelText(text.status)).toHaveValue('BANNED');
    expect(screen.getByLabelText(text.role)).toHaveValue('ADMIN');
  });

  it('leaves out what the address bar can not mean', async () => {
    listApi([summary()]);
    renderAdminUsers(`${LIST}?q=k&status=LOST&role=boss&page=-3`);

    await rows();
    expect(lastAsked()).toEqual({ page: '0', size: '20' });
  });

  it('keeps the filters in the address bar and starts again from the first page', async () => {
    const user = userEvent.setup();
    listApi([summary()], 4);
    const { router } = renderAdminUsers(`${LIST}?page=3`);
    const search = () => Object.fromEntries(new URLSearchParams(router.state.location.search));

    await rows();
    await user.selectOptions(screen.getByLabelText(text.status), 'ACTIVE');
    await waitFor(() => expect(search()).toEqual({ status: 'ACTIVE' }));
    await user.selectOptions(screen.getByLabelText(text.role), 'ADMIN');
    await waitFor(() => expect(search()).toEqual({ status: 'ACTIVE', role: 'ADMIN' }));
    await user.type(screen.getByLabelText(text.searchLabel), ' kaya {Enter}');
    await waitFor(() => expect(search()).toEqual({ status: 'ACTIVE', role: 'ADMIN', q: 'kaya' }));
    await user.click(screen.getByRole('button', { name: trAdmin.admin.pagination.next }));
    await waitFor(() => expect(search()).toMatchObject({ q: 'kaya', page: '2' }));
  });

  it('offers to clear the filters if nobody matches', async () => {
    const user = userEvent.setup();
    listApi([]);
    const { router } = renderAdminUsers(`${LIST}?status=BANNED`);

    expect(await screen.findByText(text.noResults)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: text.clearFilters }));
    await waitFor(() => expect(router.state.location.search).toBe(''));
  });

  it('says that the accounts could not be loaded', async () => {
    server.use(http.get(USERS_API, () => problem(400, 'VALIDATION_FAILED')));
    renderAdminUsers(LIST);

    expect(await screen.findByText(text.loadFailed)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: tr.common.retry })).toBeInTheDocument();
  });
});
