/** What one tab tells the others about the session. */
export type AuthMessage =
  | { type: 'token'; accessToken: string }
  /** `skipRestore`: the server may not have ended the session, so do not restore it on reload. */
  | { type: 'logout'; skipRestore?: boolean }
  /** Sent before a refresh where Web Locks are missing, so the other tabs wait for its token. */
  | { type: 'refreshing'; id: string };

const CHANNEL_NAME = 'kovan-auth';

let channel: BroadcastChannel | null | undefined;

function getChannel(): BroadcastChannel | null {
  if (channel === undefined) {
    channel = typeof BroadcastChannel === 'undefined' ? null : new BroadcastChannel(CHANNEL_NAME);
  }
  return channel;
}

function isAuthMessage(data: unknown): data is AuthMessage {
  if (typeof data !== 'object' || data === null) {
    return false;
  }
  const message = data as Record<string, unknown>;
  switch (message.type) {
    case 'logout':
      return message.skipRestore === undefined || typeof message.skipRestore === 'boolean';
    case 'token':
      return typeof message.accessToken === 'string';
    case 'refreshing':
      return typeof message.id === 'string';
    default:
      return false;
  }
}

/** Sends to the other tabs of this origin; a tab never receives its own messages. */
export function postAuthMessage(message: AuthMessage): void {
  getChannel()?.postMessage(message);
}

export function subscribeAuthMessages(listener: (message: AuthMessage) => void): () => void {
  const target = getChannel();
  if (!target) {
    return () => {};
  }
  const handle = (event: MessageEvent<unknown>) => {
    if (isAuthMessage(event.data)) {
      listener(event.data);
    }
  };
  target.addEventListener('message', handle);
  return () => target.removeEventListener('message', handle);
}
