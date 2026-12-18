import { Ban, Check, Hourglass, type LucideIcon, UserX } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import type { UserStatus } from '@/shared/api/generated/model';
import { cn } from '@/shared/lib/utils';

const STATUSES: Record<UserStatus, { icon: LucideIcon; tone: string }> = {
  ACTIVE: { icon: Check, tone: 'bg-sage text-forest' },
  PENDING_VERIFICATION: { icon: Hourglass, tone: 'bg-honey text-ink' },
  BANNED: { icon: Ban, tone: 'bg-danger/10 text-danger' },
  DELETED: { icon: UserX, tone: 'bg-cream text-muted-foreground' },
};

/** Where an account stands, as an icon and a word, like the badge of an order. */
export function UserStatusBadge({ status }: { status: UserStatus }) {
  const { t } = useTranslation();
  const { icon: Icon, tone } = STATUSES[status];

  return (
    <span
      className={cn(
        'inline-flex w-fit items-center gap-1 rounded-[8px] px-2 py-1 text-label font-semibold whitespace-nowrap',
        tone,
      )}
    >
      <Icon aria-hidden="true" className="size-3" />
      {t(`adminUsers.status.${status}`)}
    </span>
  );
}
