import { expect, type APIRequestContext } from '@playwright/test';
import { FRONTEND_URL, MAILPIT_URL } from './env.ts';

type Found = { messages: { ID: string; Subject: string }[] };

/**
 * The plain text of the mail with this subject, once it is there. Mailpit is shared with the developer's own backend:
 * mails are found by their recipient, whose address is new in every test, and never deleted.
 */
export async function mailText(
  request: APIRequestContext,
  to: string,
  subject: string,
): Promise<string> {
  let id: string | undefined;
  await expect(async () => {
    const response = await request.get(`${MAILPIT_URL}/api/v1/search`, {
      params: { query: `to:"${to}"` },
    });
    const { messages } = (await response.json()) as Found;
    id = messages.find((message) => message.Subject === subject)?.ID;
    expect(id, `the mail "${subject}" to ${to}`).toBeDefined();
  }).toPass({ timeout: 20_000 });
  const response = await request.get(`${MAILPIT_URL}/api/v1/message/${id}`);
  return ((await response.json()) as { Text: string }).Text;
}

/** The link to a page of the shop in a mail. */
export function linkIn(text: string, path: string): string {
  const start = `${FRONTEND_URL}${path}`;
  const link = text.split(/\s+/).find((word) => word.startsWith(start));
  if (!link) {
    throw new Error(`The mail has no link to ${path}`);
  }
  return link;
}
