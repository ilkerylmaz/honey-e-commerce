import { Info } from 'lucide-react';
import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { cartNoticeText } from '@/shared/cart/cart-notice-text';
import { useCartUiStore } from '@/shared/cart/cart-ui-store';
import { Alert, AlertDescription, AlertTitle } from '@/shared/ui/alert';

/** What was corrected since the customer last looked; gone when they leave the cart (spec §3). */
export function CartNotices() {
  const { t } = useTranslation();
  const notices = useCartUiStore((state) => state.notices);
  const markSeen = useCartUiStore((state) => state.markNoticesSeen);

  useEffect(() => {
    if (notices.length > 0) {
      markSeen();
    }
  }, [notices, markSeen]);

  return (
    <div role="status">
      {notices.length > 0 && (
        <Alert className="mt-4">
          <Info aria-hidden="true" className="text-link" />
          <AlertTitle>{t('cart.notices.title')}</AlertTitle>
          <AlertDescription>
            <ul className="flex flex-col gap-1">
              {notices.map((notice) => (
                <li key={notice.variantId}>{cartNoticeText(notice, t)}</li>
              ))}
            </ul>
          </AlertDescription>
        </Alert>
      )}
    </div>
  );
}
