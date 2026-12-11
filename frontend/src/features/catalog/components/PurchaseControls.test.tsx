import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { renderWithProviders } from '@/test/render';
import { PurchaseControls } from './PurchaseControls';

const texts = tr.catalog.product;
const addToCart = () => screen.getByRole('button', { name: texts.addToCart });

describe('PurchaseControls', () => {
  it('stays off until the cart exists, and says so', () => {
    renderWithProviders(<PurchaseControls soldOut={false} cartEnabled={false} />);

    expect(addToCart()).toBeDisabled();
    expect(addToCart()).toHaveAccessibleDescription(texts.cartSoon);
  });

  it('never adds a sold-out variant, even with the cart enabled', () => {
    renderWithProviders(<PurchaseControls soldOut cartEnabled />);

    expect(addToCart()).toBeDisabled();
    expect(addToCart()).toHaveAccessibleDescription(texts.soldOutNote);
    expect(screen.getByRole('button', { name: texts.increase })).toBeDisabled();
  });

  it('adds a variant in stock once the cart is enabled', async () => {
    const onAddToCart = vi.fn();
    renderWithProviders(<PurchaseControls soldOut={false} cartEnabled onAddToCart={onAddToCart} />);

    expect(addToCart()).toBeEnabled();
    expect(screen.queryByText(texts.cartSoon)).not.toBeInTheDocument();
    await userEvent.setup().click(addToCart());
    expect(onAddToCart).toHaveBeenCalledOnce();
  });
});
