import { Check } from 'lucide-react';
import type { ReactNode } from 'react';
import { Alert, AlertDescription } from '@/shared/ui/alert';

/** The sage "done" band with a check mark (Figma "Adres kaydedildi"). Polite live region. */
export function SuccessNotice({ children }: { children: ReactNode }) {
  return (
    <Alert variant="success" role="status">
      <Check aria-hidden="true" className="text-forest" />
      <AlertDescription className="font-semibold text-ink">{children}</AlertDescription>
    </Alert>
  );
}

/** An error after an action. */
export function ErrorNotice({ children }: { children: ReactNode }) {
  return (
    <Alert variant="destructive" role="alert">
      <AlertDescription>{children}</AlertDescription>
    </Alert>
  );
}
