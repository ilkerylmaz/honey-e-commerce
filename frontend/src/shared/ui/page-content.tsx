import { type ComponentProps, useEffect } from 'react';
import { useLocation } from 'react-router';
import { focusPage } from './page-focus';

/** The page the focus was last right for. Outside the component: every layout has a `<main>` of its own. */
let shownPath: string | null = null;

/** The `<main>` of a layout, where the skip link leads. Takes the focus when the page in it changes. */
export function PageContent(props: Omit<ComponentProps<'main'>, 'id' | 'tabIndex'>) {
  const { pathname } = useLocation();

  useEffect(() => {
    // The first page after a load: the browser starts at the top by itself.
    const changed = shownPath !== null && shownPath !== pathname;
    shownPath = pathname;
    if (changed) {
      focusPage();
    }
  }, [pathname]);

  return <main {...props} id="content" tabIndex={-1} />;
}
