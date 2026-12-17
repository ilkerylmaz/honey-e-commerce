import {
  Check,
  Clock,
  Hourglass,
  type LucideIcon,
  Package,
  RotateCcw,
  Truck,
  X,
} from 'lucide-react';
import { useTranslation } from 'react-i18next';
import type { OrderStatus } from '@/shared/api/generated/model';
import { cn } from '@/shared/lib/utils';

const done = 'bg-sage text-forest';
const waiting = 'bg-honey text-ink';
const closed = 'bg-cream text-muted-foreground';

const STATUSES: Record<OrderStatus, { icon: LucideIcon; tone: string }> = {
  PENDING_PAYMENT: { icon: Hourglass, tone: waiting },
  PAID: { icon: Check, tone: done },
  PREPARING: { icon: Package, tone: done },
  SHIPPED: { icon: Truck, tone: done },
  DELIVERED: { icon: Check, tone: done },
  EXPIRED: { icon: Clock, tone: closed },
  CANCELLED: { icon: X, tone: closed },
  REFUNDED: { icon: RotateCcw, tone: closed },
};

/** Where an order stands, as an icon and a word (Figma "Durum etiketi"). */
export function OrderStatusBadge({ status }: { status: OrderStatus }) {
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
      {t(`order.status.${status}`)}
    </span>
  );
}
