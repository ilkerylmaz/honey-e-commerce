import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { openBankPage } from './open-bank-page';

/** What was sent: the form as it was at that moment. */
let sent: { action: string | null; method: string | null; fields: [string, string][] }[];

beforeEach(() => {
  sent = [];
  vi.spyOn(HTMLFormElement.prototype, 'submit').mockImplementation(function (
    this: HTMLFormElement,
  ) {
    expect(this.isConnected).toBe(true);
    sent.push({
      action: this.getAttribute('action'),
      method: this.getAttribute('method'),
      fields: Array.from(this.querySelectorAll('input'), ({ name, value }) => [name, value]),
    });
  });
});

afterEach(() => {
  vi.restoreAllMocks();
  document.body.replaceChildren();
});

const SANDBOX = 'https://sandbox-api.iyzipay.com/payment/mock/init3ds';

const page = (body: string) => `<!doctype html><html><head><title>3D</title></head>
  <body>${body}</body></html>`;

it('sends the fields of iyzico’s form, and nothing else of its page', () => {
  const opened = openBankPage(
    page(`
      <style>body { display: none }</style>
      <form id="iyzico-3ds-form" action="${SANDBOX}" method="post">
        <input type="hidden" name="orderId" value="mock12-1">
        <input type="hidden" name="PaReq" value="a+b/c= &amp; ş">
        <input type="text" name="typed" value="x">
        <input type="submit" value="Devam">
      </form>
      <script>window.hacked = true; document.getElementById("iyzico-3ds-form").submit();</script>`),
  );

  expect(opened).toBe(true);
  expect(sent).toEqual([
    {
      action: SANDBOX,
      method: 'post',
      fields: [
        ['orderId', 'mock12-1'],
        ['PaReq', 'a+b/c= & ş'],
      ],
    },
  ]);
  expect(document.querySelector('script, style')).toBeNull();
  expect(window).not.toHaveProperty('hacked');
});

it('sends the simulated bank’s form', () => {
  const action = 'http://localhost:8080/api/v1/payments/mock/3ds';
  openBankPage(
    page(`<form id="bank" method="get" action="${action}">
      <input type="hidden" name="paymentId" value="42"></form>`),
  );
  expect(sent).toEqual([{ action, method: 'get', fields: [['paymentId', '42']] }]);
});

it('is not confused by fields named like parts of a form', () => {
  openBankPage(
    page(`<form method="post" action="${SANDBOX}">
      <input type="hidden" name="submit" value="1">
      <input type="hidden" name="action" value="https://evil.example"></form>`),
  );
  expect(sent).toEqual([
    {
      action: SANDBOX,
      method: 'post',
      fields: [
        ['submit', '1'],
        ['action', 'https://evil.example'],
      ],
    },
  ]);
});

const form = (action: string, method = 'post') =>
  `<form method="${method}" action="${action}"><input type="hidden" name="a" value="1"></form>`;

it.each([
  ['nothing', ''],
  ['no form', page('<p>Bakımdayız</p>')],
  ['two forms', page(form(SANDBOX) + form(SANDBOX))],
  ['no address', page('<form method="post"></form>')],
  ['a relative address', page(form('/payment/mock/init3ds'))],
  ['an unknown address', page(form('https://evil.example/init3ds'))],
  [
    'an address that only starts like a known one',
    page(form(`${SANDBOX.replace('.com', '.com.evil.example')}`)),
  ],
  ['the real iyzico', page(form('https://api.iyzipay.com/payment/init3ds'))],
  ['another protocol', page(form(SANDBOX.replace('https', 'http')))],
  ['a script as address', page(form('javascript:alert(1)'))],
  ['an unknown method', page(form(SANDBOX, 'dialog'))],
])('sends nothing for %s', (_, html) => {
  expect(openBankPage(html)).toBe(false);
  expect(sent).toEqual([]);
  expect(document.querySelector('form')).toBeNull();
});
