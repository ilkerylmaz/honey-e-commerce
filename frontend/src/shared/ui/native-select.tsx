import { ChevronDown } from 'lucide-react';
import * as React from 'react';
import { cn } from '@/shared/lib/utils';

/**
 * The browser's own select, styled like Input. Native on purpose: it is labelled through FormField
 * like any input, works with the keyboard and on phones, and needs no portal.
 */
function NativeSelect({ className, ...props }: React.ComponentProps<'select'>) {
  return (
    <div className="relative">
      <select
        data-slot="native-select"
        className={cn(
          'h-12 w-full min-w-0 appearance-none rounded-control border border-control bg-surface pr-10 pl-3.5 text-body text-ink transition-colors outline-none',
          'focus-visible:border-focus focus-visible:outline-2 focus-visible:outline-offset-0 focus-visible:outline-focus',
          'disabled:cursor-not-allowed disabled:opacity-60',
          'aria-invalid:border-danger aria-invalid:focus-visible:outline-danger',
          // The empty placeholder option reads like an input placeholder.
          'has-[option[value=""]:checked]:text-muted-foreground *:text-ink',
          className,
        )}
        {...props}
      />
      <ChevronDown
        aria-hidden="true"
        className="pointer-events-none absolute top-1/2 right-3.5 size-4 -translate-y-1/2 text-muted-foreground"
      />
    </div>
  );
}

export { NativeSelect };
