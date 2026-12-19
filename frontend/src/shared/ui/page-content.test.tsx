import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { createMemoryRouter, Link, Outlet } from 'react-router';
import { RouterProvider } from 'react-router/dom';
import { describe, expect, it } from 'vitest';
import { Dialog, DialogContent, DialogDescription, DialogTitle } from './dialog';
import { PageContent } from './page-content';
import { PAGE_HEADING } from './page-focus';

/** Opened by state, as most dialogs here: Radix does not know the buttons. */
function Dialogs() {
  const [open, setOpen] = useState(false);
  const [deleted, setDeleted] = useState(false);
  return (
    <>
      <button onClick={() => setOpen(true)}>Open</button>
      {!deleted && <button onClick={() => setOpen(true)}>Delete</button>}
      <Dialog open={open} onOpenChange={setOpen}>
        <DialogContent showCloseButton={false}>
          <DialogTitle>Dialog</DialogTitle>
          <DialogDescription>Text</DialogDescription>
          <Link to="/plain" onClick={() => setOpen(false)}>
            Leave
          </Link>
          <button
            onClick={() => {
              setDeleted(true);
              setOpen(false);
            }}
          >
            Confirm
          </button>
        </DialogContent>
      </Dialog>
    </>
  );
}

function renderShop() {
  const router = createMemoryRouter(
    [
      {
        element: (
          <PageContent>
            <Outlet />
          </PageContent>
        ),
        children: [
          {
            path: '/',
            element: (
              <>
                <h1>Home</h1>
                <Dialogs />
              </>
            ),
          },
          {
            path: '/section',
            element: (
              <>
                <h1>Account</h1>
                <h2 {...PAGE_HEADING}>Addresses</h2>
              </>
            ),
          },
          { path: '/plain', element: <h1>Plain</h1> },
          { path: '/loading', element: <p>Loading</p> },
        ],
      },
    ],
    { initialEntries: ['/'] },
  );
  render(<RouterProvider router={router} />);
  return router;
}

const heading = (name: string) => screen.findByRole('heading', { name });

describe('PageContent', () => {
  // Has to stay the first one: the component remembers the page for as long as the tab lives.
  it('leaves the focus alone on the first page', async () => {
    renderShop();

    await heading('Home');
    expect(document.body).toHaveFocus();
  });

  it('moves the focus to the heading of the next page', async () => {
    const router = renderShop();

    await router.navigate('/plain');
    expect(await heading('Plain')).toHaveFocus();
    await router.navigate('/section');
    expect(await heading('Addresses')).toHaveFocus();
  });

  it('moves the focus to the content while there is no heading', async () => {
    const router = renderShop();

    await router.navigate('/loading');
    await waitFor(() => expect(screen.getByRole('main')).toHaveFocus());
  });

  it('keeps the focus when only the query changes', async () => {
    const router = renderShop();
    const button = screen.getByRole('button', { name: 'Open' });
    button.focus();

    await router.navigate('/?sort=price');
    expect(button).toHaveFocus();
  });
});

describe('useModalFocus', () => {
  it('gives the focus back to the button that opened the dialog', async () => {
    renderShop();
    await userEvent.click(screen.getByRole('button', { name: 'Open' }));
    await userEvent.keyboard('{Escape}');

    await waitFor(() => expect(screen.getByRole('button', { name: 'Open' })).toHaveFocus());
  });

  it('leaves the focus on the page a link in the dialog leads to', async () => {
    renderShop();
    await userEvent.click(screen.getByRole('button', { name: 'Open' }));
    await userEvent.click(screen.getByRole('link', { name: 'Leave' }));

    const plain = await heading('Plain');
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    await waitFor(() => expect(plain).toHaveFocus());
  });

  it('moves the focus to the heading when the button is gone', async () => {
    renderShop();
    await userEvent.click(screen.getByRole('button', { name: 'Delete' }));
    await userEvent.click(screen.getByRole('button', { name: 'Confirm' }));

    await waitFor(() => expect(screen.getByRole('heading', { name: 'Home' })).toHaveFocus());
  });
});
