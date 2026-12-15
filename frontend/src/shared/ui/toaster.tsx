import { CircleAlert, Info, X } from 'lucide-react';
import { Toast } from 'radix-ui';
import { useTranslation } from 'react-i18next';
import { cn } from '@/shared/lib/utils';
import { useToastStore } from './toast-store';

const DURATION_MS = 10_000;

/** Renders the messages of `showToast`. Mounted once, in the app's root. */
export function Toaster() {
  const { t } = useTranslation();
  const toasts = useToastStore((state) => state.toasts);
  const remove = useToastStore((state) => state.remove);

  return (
    <Toast.Provider duration={DURATION_MS} label={t('common.notification')} swipeDirection="right">
      {toasts.map(({ id, tone, title, lines }) => {
        const Icon = tone === 'error' ? CircleAlert : Info;
        return (
          <Toast.Root
            key={id}
            onOpenChange={(open) => {
              if (!open) {
                remove(id);
              }
            }}
            className={cn(
              'grid grid-cols-[auto_1fr_auto] gap-x-3 gap-y-1 rounded-control border bg-surface p-4 text-sm text-ink shadow-lg data-[state=open]:animate-in data-[state=open]:slide-in-from-right-10 data-[swipe=move]:translate-x-(--radix-toast-swipe-move-x)',
              tone === 'error' ? 'border-danger/40' : 'border-line',
            )}
          >
            <Icon
              aria-hidden="true"
              className={cn('mt-0.5 size-4', tone === 'error' ? 'text-danger' : 'text-forest')}
            />
            <Toast.Title className="font-semibold">{title}</Toast.Title>
            <Toast.Close
              aria-label={t('common.close')}
              className="-m-2 inline-flex size-9 items-center justify-center rounded-control hover:bg-cream"
            >
              <X aria-hidden="true" className="size-4" />
            </Toast.Close>
            {lines.length > 0 && (
              <Toast.Description asChild>
                <ul className="col-start-2 flex flex-col gap-1 text-muted-foreground">
                  {lines.map((line) => (
                    <li key={line}>{line}</li>
                  ))}
                </ul>
              </Toast.Description>
            )}
          </Toast.Root>
        );
      })}
      <Toast.Viewport className="fixed right-0 bottom-0 z-[60] flex w-full flex-col gap-3 p-4 outline-none sm:max-w-md" />
    </Toast.Provider>
  );
}
