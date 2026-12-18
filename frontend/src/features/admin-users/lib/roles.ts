import type { TFunction } from 'i18next';

/** The roles there are so far; the API may know more (PLAN §7.3). */
export const ROLES = ['ADMIN', 'CUSTOMER'] as const;

export type Role = (typeof ROLES)[number];

export const isAdmin = ({ roles }: { roles: string[] }) => roles.includes('ADMIN');

/** A role without a name of its own is shown by its code. */
export const roleName = (t: TFunction, code: string): string => {
  const role = ROLES.find((known) => known === code);
  return role ? t(`adminUsers.role.${role}`) : code;
};
