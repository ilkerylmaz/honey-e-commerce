import { useEffect, useState } from 'react';
import { useLocation, useNavigation } from 'react-router';
import hive from '@/assets/brand/hive-loader.svg';
import { cn } from '@/shared/lib/utils';

/** Long enough to see the hive fill; a page that takes longer keeps it up until it is there. */
const SHOWN_MS = 600;

/**
 * A small hive over the slightly blurred shop on the way to another page. It holds nothing up: the page
 * changes underneath as soon as it can, and clicks go through to it. Only for another path, so not for
 * a filter or the next page of a list. Screen readers hear the new page itself (PageContent).
 */
export function PageTransition() {
  const { pathname } = useLocation();
  const navigation = useNavigation();
  const target = navigation.location?.pathname ?? pathname;
  const [shownFor, setShownFor] = useState(target);
  const [held, setHeld] = useState(false);

  if (target !== shownFor) {
    setShownFor(target);
    setHeld(true);
  }

  useEffect(() => {
    if (!held) {
      return;
    }
    const timer = setTimeout(() => setHeld(false), SHOWN_MS);
    return () => clearTimeout(timer);
  }, [held, shownFor]);

  return (
    <div
      aria-hidden="true"
      data-testid="page-transition"
      className={cn(
        'pointer-events-none fixed inset-0 z-40 place-items-center bg-paper/30 backdrop-blur-[2px] transition-all transition-discrete duration-200 starting:opacity-0',
        held || target !== pathname ? 'grid' : 'hidden opacity-0',
      )}
    >
      {/* A new element for every page, so that the hive fills from the start. */}
      <picture key={shownFor}>
        <source media="(prefers-reduced-motion: no-preference)" srcSet={`${hive}#quick`} />
        <img src={hive} alt="" className="size-36" />
      </picture>
    </div>
  );
}
