import type { AdminUserResponse } from '@/shared/api/generated/model';
import { isAdmin } from './roles';

export type UserAction = 'ban' | 'unban' | 'grantAdmin' | 'revokeAdmin';

/** What can be done with an account (spec F5 §5.4). Nothing with one's own. */
export function availableActions(user: AdminUserResponse, ownId: string | undefined): UserAction[] {
  if (user.status === 'DELETED' || ownId === undefined || user.id === ownId) {
    return [];
  }
  const actions: UserAction[] = [];
  if (isAdmin(user)) {
    actions.push('revokeAdmin');
  } else if (user.status === 'ACTIVE') {
    actions.push('grantAdmin');
  }
  actions.push(user.status === 'BANNED' ? 'unban' : 'ban');
  return actions;
}
