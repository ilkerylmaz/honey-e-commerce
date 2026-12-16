import { ArrowLeft } from 'lucide-react';
import { Link } from 'react-router';

export function BackLink({ to, children }: { to: string; children: string }) {
  return (
    <Link to={to} className="link-text inline-flex min-h-11 items-center gap-2 text-sm">
      <ArrowLeft aria-hidden="true" className="size-4.5" />
      {children}
    </Link>
  );
}
