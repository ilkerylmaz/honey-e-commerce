import { describe, expect, it } from 'vitest';
import i18n from '@/i18n';
import { CartNoticeCode } from '@/shared/api/generated/model';
import { cartNoticeText } from './cart-notice-text';

describe('cartNoticeText', () => {
  it.each(Object.values(CartNoticeCode))('has a text for %s', (code) => {
    const text = cartNoticeText({ code, productName: 'Çam Balı', quantity: 3 }, i18n.t);
    expect(text).toContain('Çam Balı');
    expect(text).not.toContain('{{');
  });

  it('does without the name of an unknown product', () => {
    expect(cartNoticeText({ code: 'UNAVAILABLE' }, i18n.t)).toMatch(/^Bir ürün artık/);
  });
});
