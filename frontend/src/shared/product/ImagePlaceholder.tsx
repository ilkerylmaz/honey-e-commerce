import { Hexagon } from 'lucide-react';
import { cn } from '@/shared/lib/utils';

/** Stands in for a product without a picture. */
export function ImagePlaceholder({ className }: { className?: string }) {
  return (
    <div className={cn('flex size-full items-center justify-center bg-cream', className)}>
      <Hexagon aria-hidden="true" className="size-12 text-line" strokeWidth={1.5} />
    </div>
  );
}
