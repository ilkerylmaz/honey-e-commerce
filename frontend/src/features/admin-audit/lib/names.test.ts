import { describe, expect, it } from 'vitest';
import { trAdmin } from '@/i18n/admin';
import { ACTION_GROUPS, ENTITY_TYPES } from './names';

describe('the filter of the audit log', () => {
  it('offers every action and entity type that has a name, once', () => {
    const offered = ACTION_GROUPS.flatMap((group) => group.actions);

    expect([...offered].sort()).toEqual(Object.keys(trAdmin.adminAudit.action).sort());
    expect([...ENTITY_TYPES].sort()).toEqual(Object.keys(trAdmin.adminAudit.entityType).sort());
  });
});
