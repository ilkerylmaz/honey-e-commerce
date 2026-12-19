import { apiUrl } from '@/shared/api/api-url';
import { bankOrigins } from '@/shared/lib/content-security-policy';

type BankForm = { action: string; method: 'get' | 'post'; fields: [name: string, value: string][] };

/**
 * Takes the customer to the bank's 3D Secure page (spec F6 §6.1). The payment provider answers with an HTML document
 * that would send itself there; it never becomes part of this page, where its scripts could use the customer's
 * session. Only its form is read, and a form of our own with the same fields is sent. The whole page leaves rather
 * than a frame, because banks refuse to be framed.
 *
 * @returns false, with nothing sent, when the document is not one form to an address we know
 */
export function openBankPage(html: string): boolean {
  const form = readBankForm(html);
  if (!form) {
    return false;
  }
  // Going back may bring this page back from the browser's cache as it was before the payment.
  window.addEventListener('pageshow', (event) => {
    if (event.persisted) {
      window.location.reload();
    }
  });
  const element = document.createElement('form');
  element.hidden = true;
  element.setAttribute('action', form.action);
  element.setAttribute('method', form.method);
  for (const [name, value] of form.fields) {
    const input = document.createElement('input');
    input.type = 'hidden';
    input.name = name;
    input.value = value;
    element.append(input);
  }
  document.body.append(element);
  // Not element.submit(): a field called "submit" would be in its place.
  HTMLFormElement.prototype.submit.call(element);
  return true;
}

function readBankForm(html: string): BankForm | null {
  // Runs no scripts and loads nothing.
  const forms = new DOMParser().parseFromString(html, 'text/html').querySelectorAll('form');
  const [form] = forms;
  if (!form || forms.length > 1) {
    return null;
  }
  // Attributes, not properties: a field called "action" would hide the property.
  const action = form.getAttribute('action')?.trim() ?? '';
  const method = (form.getAttribute('method') ?? 'get').toLowerCase();
  if (
    !URL.canParse(action) ||
    !bankOrigins(import.meta.env.MODE, apiUrl('')).includes(new URL(action).origin) ||
    (method !== 'get' && method !== 'post')
  ) {
    return null;
  }
  const inputs = form.querySelectorAll<HTMLInputElement>('input[type="hidden"][name]');
  return {
    action,
    method,
    fields: Array.from(inputs, (input) => [input.name, input.value]),
  };
}
