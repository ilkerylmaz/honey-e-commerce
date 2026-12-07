import { render } from '@testing-library/react';
import type { ReactNode } from 'react';
import { Providers } from '@/app/providers';

/** Renders with the app's real providers. Lives here so feature tests need not import src/app. */
export function renderWithProviders(ui: ReactNode) {
  return render(<Providers>{ui}</Providers>);
}
