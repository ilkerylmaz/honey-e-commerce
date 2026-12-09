import { Package } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { Button } from '@/shared/ui/button';
import { AccountSection } from '../components/AccountSection';

/** /hesabim/siparisler: always empty until orders arrive (Faz 4). */
export function OrdersPage() {
  const { t } = useTranslation();

  return (
    <AccountSection title={t('account.orders.title')} lead={t('account.orders.lead')}>
      <div className="flex flex-col items-start gap-3 rounded-[20px] border border-line bg-paper p-6">
        <Package aria-hidden="true" className="size-6 text-link" />
        <h3 className="font-sans text-lg font-semibold text-ink">
          {t('account.orders.emptyTitle')}
        </h3>
        <p className="text-body text-muted-foreground">{t('account.orders.emptyText')}</p>
        <Button asChild size="lg" className="mt-1">
          <Link to="/ballar">{t('account.orders.browse')}</Link>
        </Button>
      </div>
    </AccountSection>
  );
}
