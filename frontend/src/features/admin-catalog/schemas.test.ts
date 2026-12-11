// @vitest-environment node
import { describe, expect, it } from 'vitest';
import tr from '@/i18n/locales/tr.json';
import { fieldErrorKey } from '@/shared/api/field-errors';
import {
  categorySchema,
  emptyNewVariant,
  type NewVariantInput,
  newVariantSchema,
  productSchema,
  stockSchema,
  suggestedTaxRate,
  variantUpdateSchema,
} from './schemas';

const validVariant = (overrides: Partial<NewVariantInput> = {}): NewVariantInput => ({
  ...emptyNewVariant(),
  sku: 'BAL-KST-250',
  weightGrams: '250',
  price: '349,90',
  ...overrides,
});

/** The first error code per field. */
function errorsOf(result: { error?: { issues: { path: PropertyKey[]; message: string }[] } }) {
  const errors: Record<string, string> = {};
  for (const issue of result.error?.issues ?? []) {
    const path = issue.path.join('.');
    errors[path] ??= issue.message;
  }
  return errors;
}

describe('variant rules (spec F2 §6.2)', () => {
  it('accepts a valid variant and prepares it for the request', () => {
    const result = newVariantSchema.safeParse(validVariant({ compareAtPrice: '399,9' }));

    expect(result.data).toEqual({
      sku: 'BAL-KST-250',
      weightGrams: 250,
      volumeMl: undefined,
      packaging: undefined,
      price: '349.90',
      compareAtPrice: '399.9',
      lowStockThreshold: 5,
      stockQuantity: 0,
    });
  });

  it.each([
    [{ sku: '' }, 'sku', 'NotBlank'],
    [{ sku: 'bal-250' }, 'sku', 'Pattern'],
    [{ sku: '-BAL' }, 'sku', 'Pattern'],
    [{ sku: 'A'.repeat(65) }, 'sku', 'Size'],
    [{ price: '' }, 'price', 'NotNull'],
    [{ price: '0' }, 'price', 'DecimalMin'],
    [{ price: '0,00' }, 'price', 'DecimalMin'],
    [{ price: '12,345' }, 'price', 'Digits'],
    [{ price: '10000000' }, 'price', 'Digits'],
    [{ price: 'bedava' }, 'price', 'Digits'],
    [{ compareAtPrice: '349,90' }, 'compareAtPrice', 'COMPARE_AT_PRICE_NOT_GREATER'],
    [{ compareAtPrice: '300' }, 'compareAtPrice', 'COMPARE_AT_PRICE_NOT_GREATER'],
    [{ weightGrams: '', volumeMl: '' }, 'weightGrams', 'VARIANT_SIZE_REQUIRED'],
    [{ weightGrams: '0' }, 'weightGrams', 'Positive'],
    [{ volumeMl: '-5' }, 'volumeMl', 'Positive'],
    [{ stockQuantity: '-1' }, 'stockQuantity', 'Min'],
    [{ stockQuantity: '1000001' }, 'stockQuantity', 'Max'],
    [{ stockQuantity: '2,5' }, 'stockQuantity', 'INVALID'],
    [{ lowStockThreshold: '' }, 'lowStockThreshold', 'NotNull'],
  ])('reports %j on %s as %s', (overrides, field, code) => {
    const errors = errorsOf(newVariantSchema.safeParse(validVariant(overrides)));

    expect(errors[field]).toBe(code);
    // Every code reads as a message from tr.json, like the backend's codes do.
    expect(fieldErrorKey(code)).toBe(`validation.${code}`);
  });

  it('accepts a volume instead of a weight, and the stock limits', () => {
    expect(
      newVariantSchema.safeParse(validVariant({ weightGrams: '', volumeMl: '20' })).success,
    ).toBe(true);
    expect(newVariantSchema.safeParse(validVariant({ stockQuantity: '1000000' })).success).toBe(
      true,
    );
    expect(stockSchema.safeParse({ quantity: '0' }).data).toEqual({ quantity: 0 });
  });

  it('checks the same rules when a saved variant changes', () => {
    const errors = errorsOf(
      variantUpdateSchema.safeParse({
        ...validVariant({ weightGrams: '', volumeMl: '', compareAtPrice: '100' }),
        isActive: true,
      }),
    );

    expect(errors).toMatchObject({
      weightGrams: 'VARIANT_SIZE_REQUIRED',
      compareAtPrice: 'COMPARE_AT_PRICE_NOT_GREATER',
    });
  });
});

describe('product and category rules', () => {
  const emptyProduct = {
    name: '',
    slug: '',
    categoryId: '',
    productType: '' as const,
    taxRate: '' as const,
    isFeatured: false,
    shortDescription: '',
    description: '',
    originRegion: '',
    harvestYear: '',
    storageInfo: '',
    usageWarnings: '',
    variants: [],
  };

  it('requires the name, slug, category, type and tax rate', () => {
    expect(errorsOf(productSchema.safeParse(emptyProduct))).toEqual({
      name: 'NotBlank',
      slug: 'NotBlank',
      categoryId: 'NotNull',
      productType: 'NotNull',
      taxRate: 'NotNull',
    });
  });

  it('checks the slug format and the harvest year', () => {
    const errors = errorsOf(
      productSchema.safeParse({ ...emptyProduct, slug: 'Kestane Balı', harvestYear: '1850' }),
    );

    expect(errors.slug).toBe('Pattern');
    expect(errors.harvestYear).toBe('Min');
  });

  it('reports the variants of a new product by index', () => {
    const errors = errorsOf(
      productSchema.safeParse({
        ...emptyProduct,
        variants: [validVariant(), validVariant({ sku: '' })],
      }),
    );

    expect(errors['variants.1.sku']).toBe('NotBlank');
    expect(errors['variants.0.sku']).toBeUndefined();
  });

  it('checks a category', () => {
    expect(
      errorsOf(
        categorySchema.safeParse({
          name: '',
          slug: 'bal_',
          description: '',
          sortOrder: '-1',
          isActive: true,
        }),
      ),
    ).toEqual({ name: 'NotBlank', slug: 'Pattern', sortOrder: 'Min' });
  });
});

describe('suggestedTaxRate (spec F2 §3 "KDV")', () => {
  it('suggests 1 % for honey, pollen and propolis only', () => {
    expect(suggestedTaxRate('HONEY')).toBe('1');
    expect(suggestedTaxRate('POLLEN')).toBe('1');
    expect(suggestedTaxRate('PROPOLIS')).toBe('1');
    expect(suggestedTaxRate('BEESWAX')).toBeUndefined();
    expect(suggestedTaxRate('')).toBeUndefined();
  });
});

describe('messages', () => {
  it('has a text for every code the client schemas report', () => {
    for (const code of ['INVALID', 'Positive', 'DecimalMin', 'Digits', 'Min', 'Max']) {
      expect(Object.keys(tr.validation)).toContain(code);
    }
  });
});
