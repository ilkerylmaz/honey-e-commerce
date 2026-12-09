import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import type { AddressRequest, AddressResponse } from '@/shared/api/generated/model';
import { API, problem } from '@/test/auth';
import { server } from '@/test/server';
import { renderAccount } from '../test-utils';

const form = tr.account.addresses.form;

function address(overrides: Partial<AddressResponse> = {}): AddressResponse {
  return {
    id: 'a1',
    title: 'Ev',
    fullName: 'Deniz Kaya',
    phone: '+905321234567',
    districtId: 3401,
    districtName: 'Kadıköy',
    cityId: 34,
    cityName: 'İstanbul',
    addressLine: 'Moda Mah. Örnek Sok. No: 12, D: 5',
    isDefault: true,
    ...overrides,
  };
}

const home = address();
const work = address({
  id: 'a2',
  title: 'İş',
  districtId: 3402,
  districtName: 'Şişli',
  addressLine: 'Merkez Mah. Örnek Cad. No: 8, Kat: 2',
  postalCode: '34380',
  isDefault: false,
});

const DISTRICTS: Record<string, { id: number; name: string }[]> = {
  '6': [{ id: 601, name: 'Çankaya' }],
  '34': [
    { id: 3401, name: 'Kadıköy' },
    { id: 3402, name: 'Şişli' },
  ],
};

/** Provinces and districts; records which provinces' districts were asked for. */
function locationsApi() {
  const districtRequests: string[] = [];
  server.use(
    http.get(`${API}/locations/cities`, () =>
      HttpResponse.json([
        { id: 6, name: 'Ankara' },
        { id: 34, name: 'İstanbul' },
      ]),
    ),
    http.get(`${API}/locations/cities/:id/districts`, ({ params }) => {
      const id = String(params.id);
      districtRequests.push(id);
      return HttpResponse.json(DISTRICTS[id] ?? []);
    }),
  );
  return districtRequests;
}

function listApi(list: AddressResponse[]) {
  server.use(http.get(`${API}/me/addresses`, () => HttpResponse.json(list)));
}

const cards = () => screen.getAllByRole('article');
const card = (title: string) => screen.getByRole('article', { name: title });

describe('AddressesPage', () => {
  it('lists the addresses in the backend order, the default one marked', async () => {
    listApi([home, work]);
    renderAccount('/hesabim/adresler');

    await screen.findByRole('article', { name: 'Ev' });
    expect(cards().map((element) => within(element).getByRole('heading').textContent)).toEqual([
      'Ev',
      'İş',
    ]);
    expect(within(card('Ev')).getByText(tr.account.addresses.default)).toBeInTheDocument();
    expect(within(card('İş')).queryByText(tr.account.addresses.default)).not.toBeInTheDocument();
    expect(within(card('Ev')).getByText(/Kadıköy \/ İstanbul/)).toBeInTheDocument();

    // Every card can be edited and deleted; only the others can become the default.
    expect(within(card('Ev')).getByRole('link', { name: /Düzenle/ })).toHaveAttribute(
      'href',
      '/hesabim/adresler/a1/duzenle',
    );
    expect(within(card('Ev')).getByRole('link', { name: /Adresi sil/ })).toHaveAttribute(
      'href',
      '/hesabim/adresler/a1/sil',
    );
    expect(
      within(card('Ev')).queryByRole('button', { name: /Varsayılan yap/ }),
    ).not.toBeInTheDocument();
    expect(
      within(card('İş')).getByRole('button', { name: `${tr.account.addresses.makeDefault}: İş` }),
    ).toBeInTheDocument();
  });

  it('makes an address the default by sending the whole address with isDefault true', async () => {
    let list = [home, work];
    let sent: { id: string; body: AddressRequest } | undefined;
    server.use(
      http.get(`${API}/me/addresses`, () => HttpResponse.json(list)),
      http.put(`${API}/me/addresses/:id`, async ({ params, request }) => {
        const body = (await request.json()) as AddressRequest;
        sent = { id: String(params.id), body };
        list = [
          { ...work, isDefault: true },
          { ...home, isDefault: false },
        ];
        return HttpResponse.json(list[0]);
      }),
    );
    renderAccount('/hesabim/adresler');

    await userEvent
      .setup()
      .click(
        await screen.findByRole('button', { name: `${tr.account.addresses.makeDefault}: İş` }),
      );

    expect(await screen.findByRole('status')).toHaveTextContent(
      tr.account.addresses.defaultChanged,
    );
    expect(sent).toEqual({
      id: 'a2',
      body: {
        title: 'İş',
        fullName: 'Deniz Kaya',
        phone: '+905321234567',
        districtId: 3402,
        addressLine: 'Merkez Mah. Örnek Cad. No: 8, Kat: 2',
        postalCode: '34380',
        isDefault: true,
      },
    });
    await waitFor(() => expect(within(cards()[0]!).getByRole('heading')).toHaveTextContent('İş'));
    expect(within(card('İş')).getByText(tr.account.addresses.default)).toBeInTheDocument();
  });

  it('offers no new address at the limit of 10 and says why', async () => {
    listApi(
      Array.from({ length: 10 }, (_, index) =>
        address({ id: `a${index}`, title: `Adres ${index}`, isDefault: index === 0 }),
      ),
    );
    renderAccount('/hesabim/adresler');

    const add = await screen.findByRole('button', { name: tr.account.addresses.add });
    expect(add).toBeDisabled();
    expect(add).toHaveAccessibleDescription(tr.account.addresses.limitReached);
    expect(screen.queryByRole('link', { name: tr.account.addresses.add })).not.toBeInTheDocument();
  });

  it('says so when there is no address yet', async () => {
    listApi([]);
    renderAccount('/hesabim/adresler');

    expect(await screen.findByText(tr.account.addresses.empty)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: tr.account.addresses.add })).toHaveAttribute(
      'href',
      '/hesabim/adresler/yeni',
    );
  });
});

describe('AddressFormPage: new address', () => {
  async function fillNewAddress() {
    const user = userEvent.setup();
    await user.type(screen.getByLabelText(form.title), 'Yazlık');
    await user.type(screen.getByLabelText(form.fullName), 'Deniz Kaya');
    await screen.findByRole('option', { name: 'Ankara' });
    await user.selectOptions(screen.getByLabelText(form.city), 'Ankara');
    const district = screen.getByLabelText(form.district);
    await waitFor(() => expect(district).toBeEnabled());
    await user.selectOptions(district, 'Çankaya');
    await user.type(screen.getByLabelText(form.phone), '0505 111 22 33');
    await user.type(screen.getByLabelText(form.addressLine), 'Kızılay Mah. Örnek Sok. No: 3');
    return user;
  }

  it('loads the districts of the chosen province and saves the address', async () => {
    const districtRequests = locationsApi();
    let list = [home];
    let body: unknown;
    server.use(
      http.get(`${API}/me/addresses`, () => HttpResponse.json(list)),
      http.post(`${API}/me/addresses`, async ({ request }) => {
        body = await request.json();
        const created = address({ id: 'a3', title: 'Yazlık', isDefault: false });
        list = [home, created];
        return HttpResponse.json(created, { status: 201 });
      }),
    );
    const { router } = renderAccount('/hesabim/adresler/yeni');
    expect(
      await screen.findByRole('heading', { level: 2, name: form.addTitle }),
    ).toBeInTheDocument();
    expect(screen.getByLabelText(form.district)).toBeDisabled();

    const user = await fillNewAddress();
    expect(districtRequests).toEqual(['6']);
    await user.click(screen.getByRole('button', { name: form.submit }));

    expect(await screen.findByRole('status')).toHaveTextContent(tr.account.addresses.saved);
    expect(router.state.location.pathname).toBe('/hesabim/adresler');
    expect(body).toEqual({
      title: 'Yazlık',
      fullName: 'Deniz Kaya',
      phone: '+905051112233',
      districtId: 601,
      addressLine: 'Kızılay Mah. Örnek Sok. No: 3',
    });
    expect(card('Yazlık')).toBeInTheDocument();
  });

  it('asks for the district again when the province changes', async () => {
    locationsApi();
    listApi([]);
    renderAccount('/hesabim/adresler/yeni');
    const user = userEvent.setup();

    await screen.findByRole('option', { name: 'İstanbul' });
    await user.selectOptions(screen.getByLabelText(form.city), 'İstanbul');
    const district = screen.getByLabelText(form.district);
    await waitFor(() => expect(district).toBeEnabled());
    await user.selectOptions(district, 'Şişli');
    await user.selectOptions(screen.getByLabelText(form.city), 'Ankara');

    expect(district).toHaveValue('');
    await waitFor(() =>
      expect(within(district).getByRole('option', { name: 'Çankaya' })).toBeInTheDocument(),
    );
    expect(within(district).queryByRole('option', { name: 'Şişli' })).not.toBeInTheDocument();
  });

  it('checks the fields before sending anything', async () => {
    locationsApi();
    listApi([]);
    let called = false;
    server.use(
      http.post(`${API}/me/addresses`, () => {
        called = true;
        return HttpResponse.json({}, { status: 201 });
      }),
    );
    renderAccount('/hesabim/adresler/yeni');
    const user = userEvent.setup();
    await screen.findByRole('option', { name: 'Ankara' });

    await user.type(screen.getByLabelText(form.addressLine), 'Kısa');
    await user.type(screen.getByLabelText(form.phone), '0532');
    await user.click(screen.getByRole('button', { name: form.submit }));

    // Title and recipient (NotBlank), province and district (NotNull) read the same.
    expect(tr.validation.NotNull).toBe(tr.validation.NotBlank);
    expect(await screen.findAllByText(tr.validation.NotBlank)).toHaveLength(4);
    expect(screen.getByText(tr.validation.Phone)).toBeInTheDocument();
    expect(screen.getByText(tr.validation.Size)).toBeInTheDocument();
    expect(screen.getByLabelText(form.city)).toHaveAttribute('aria-invalid', 'true');
    expect(called).toBe(false);
  });

  it('puts the backend field errors on the fields', async () => {
    locationsApi();
    listApi([home]);
    server.use(
      http.post(`${API}/me/addresses`, () =>
        HttpResponse.json(
          {
            status: 400,
            code: 'VALIDATION_FAILED',
            errors: [
              { field: 'districtId', code: 'DISTRICT_NOT_FOUND' },
              { field: 'addressLine', code: 'ADDRESS_INVALID_CHARACTERS' },
            ],
          },
          { status: 400 },
        ),
      ),
    );
    renderAccount('/hesabim/adresler/yeni');
    await screen.findByRole('option', { name: 'Ankara' });

    const user = await fillNewAddress();
    await user.click(screen.getByRole('button', { name: form.submit }));

    expect(await screen.findByText(tr.validation.DISTRICT_NOT_FOUND)).toBeInTheDocument();
    expect(screen.getByText(tr.validation.ADDRESS_INVALID_CHARACTERS)).toBeInTheDocument();
    expect(screen.getByLabelText(form.district)).toHaveAttribute('aria-invalid', 'true');
  });

  it('rejects a line break or an invisible character in the address on the client', async () => {
    locationsApi();
    listApi([]);
    renderAccount('/hesabim/adresler/yeni');
    const user = userEvent.setup();
    await screen.findByRole('option', { name: 'Ankara' });

    // U+202E (right-to-left override) is a format character.
    await user.type(screen.getByLabelText(form.title), 'Ev‮');
    await user.click(screen.getByRole('button', { name: form.submit }));

    expect(await screen.findByText(tr.validation.ADDRESS_INVALID_CHARACTERS)).toBeInTheDocument();
  });

  it('says so when the address limit is reached', async () => {
    locationsApi();
    listApi([home]);
    server.use(http.post(`${API}/me/addresses`, () => problem(409, 'ADDRESS_LIMIT_REACHED')));
    renderAccount('/hesabim/adresler/yeni');
    await screen.findByRole('option', { name: 'Ankara' });

    const user = await fillNewAddress();
    await user.click(screen.getByRole('button', { name: form.submit }));

    expect(await screen.findByRole('alert')).toHaveTextContent(tr.errors.ADDRESS_LIMIT_REACHED);
  });
});

describe('AddressFormPage: editing', () => {
  it('fills in the address, province and district included, and saves it whole', async () => {
    locationsApi();
    let sent: { id: string; body: unknown } | undefined;
    server.use(
      http.get(`${API}/me/addresses`, () => HttpResponse.json([home, work])),
      http.put(`${API}/me/addresses/:id`, async ({ params, request }) => {
        sent = { id: String(params.id), body: await request.json() };
        return HttpResponse.json(work);
      }),
    );
    renderAccount('/hesabim/adresler/a2/duzenle');

    expect(
      await screen.findByRole('heading', { level: 2, name: form.editTitle }),
    ).toBeInTheDocument();
    expect(await screen.findByDisplayValue('İş')).toBe(screen.getByLabelText(form.title));
    expect(screen.getByLabelText(form.phone)).toHaveValue('0532 123 45 67');
    await waitFor(() => expect(screen.getByLabelText(form.city)).toHaveValue('34'));
    await waitFor(() => expect(screen.getByLabelText(form.district)).toHaveValue('3402'));
    expect(screen.getByRole('option', { name: 'Şişli', selected: true })).toBeInTheDocument();

    const user = userEvent.setup();
    await user.clear(screen.getByLabelText(form.title));
    await user.type(screen.getByLabelText(form.title), 'Ofis');
    await user.click(screen.getByRole('button', { name: form.submit }));

    expect(await screen.findByRole('status')).toHaveTextContent(tr.account.addresses.saved);
    expect(sent).toEqual({
      id: 'a2',
      body: {
        title: 'Ofis',
        fullName: 'Deniz Kaya',
        phone: '+905321234567',
        districtId: 3402,
        addressLine: 'Merkez Mah. Örnek Cad. No: 8, Kat: 2',
        postalCode: '34380',
        isDefault: false,
      },
    });
  });

  it('says so for an address that is not in the list', async () => {
    locationsApi();
    listApi([home]);
    renderAccount('/hesabim/adresler/baskasinin/duzenle');

    expect(await screen.findByRole('alert')).toHaveTextContent(tr.account.addresses.notFound);
    expect(screen.queryByLabelText(form.title)).not.toBeInTheDocument();
  });
});

describe('AddressDeletePage', () => {
  it('asks first, then deletes and names the deleted address on the list', async () => {
    let list = [home, work];
    let deleted: string | undefined;
    server.use(
      http.get(`${API}/me/addresses`, () => HttpResponse.json(list)),
      http.delete(`${API}/me/addresses/:id`, ({ params }) => {
        deleted = String(params.id);
        list = [home];
        return new HttpResponse(null, { status: 204 });
      }),
    );
    const { router } = renderAccount('/hesabim/adresler/a2/sil');

    const heading = await screen.findByRole('heading', {
      level: 2,
      name: tr.account.addresses.deletion.title.replace('{{title}}', 'İş'),
    });
    expect(heading).toHaveFocus();
    expect(screen.getByText(/Merkez Mah\. Örnek Cad\. No: 8, Kat: 2 · Şişli \/ İstanbul/));
    expect(
      screen.getByRole('link', { name: tr.account.addresses.deletion.cancel }),
    ).toHaveAttribute('href', '/hesabim/adresler');

    await userEvent
      .setup()
      .click(screen.getByRole('button', { name: tr.account.addresses.deletion.confirm }));

    expect(await screen.findByRole('status')).toHaveTextContent(
      tr.account.addresses.deleted.replace('{{title}}', 'İş'),
    );
    expect(deleted).toBe('a2');
    expect(router.state.location.pathname).toBe('/hesabim/adresler');
    expect(screen.queryByRole('article', { name: 'İş' })).not.toBeInTheDocument();
    expect(card('Ev')).toBeInTheDocument();
  });

  it('says so when the address is already gone', async () => {
    listApi([home, work]);
    server.use(http.delete(`${API}/me/addresses/:id`, () => problem(404, 'RESOURCE_NOT_FOUND')));
    renderAccount('/hesabim/adresler/a2/sil');

    await userEvent
      .setup()
      .click(await screen.findByRole('button', { name: tr.account.addresses.deletion.confirm }));

    expect(await screen.findByRole('alert')).toHaveTextContent(tr.account.addresses.notFound);
  });
});
