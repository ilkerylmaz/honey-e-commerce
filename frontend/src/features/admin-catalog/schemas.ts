import { z } from '@/shared/forms/zod';
import { Packaging, ProductType } from '@/shared/api/generated/model';
import { comparePrices, isPositivePrice, isPriceFormat, normalizePrice } from '@/shared/lib/price';
import { SLUG_MAX, SLUG_PATTERN } from './lib/slug';

/*
 * Client-side mirror of spec F2 §6.2. Every message is a backend error code, shown through
 * fieldErrorKey, so client and server errors read the same. Inputs are the strings the form
 * holds; outputs are ready for the request (numbers, undefined for empty optional fields).
 */

export const STOCK_MAX = 1_000_000;
const SKU_PATTERN = /^[A-Z0-9][A-Z0-9-]*$/;
const SKU_MAX = 64;
const INT_MAX = 2_147_483_647;

export const TAX_RATES = ['0', '1', '10', '20'] as const;
type TaxRateInput = (typeof TAX_RATES)[number];

/** Spec F2 §3 "KDV": honey, pollen and propolis suggest 1 %. To be confirmed by the accountant. */
const SUGGESTED_TAX_RATE: Partial<Record<ProductType, TaxRateInput>> = {
  HONEY: '1',
  POLLEN: '1',
  PROPOLIS: '1',
};

export function suggestedTaxRate(type: ProductType | ''): TaxRateInput | undefined {
  return type === '' ? undefined : SUGGESTED_TAX_RATE[type];
}

const requiredText = (max: number) => z.string().trim().min(1, 'NotBlank').max(max, 'Size');
const optionalText = (max: number) => z.string().trim().max(max, 'Size');

const slug = z
  .string()
  .trim()
  .min(1, 'NotBlank')
  .max(SLUG_MAX, 'Size')
  .regex(SLUG_PATTERN, 'Pattern');

/** A whole number typed as text; '' is "none". */
const optionalInteger = (min: number, max: number, minCode = 'Min') =>
  z
    .string()
    .trim()
    .refine((value) => value === '' || /^-?\d+$/.test(value), { message: 'INVALID', abort: true })
    .refine((value) => value === '' || Number(value) >= min, minCode)
    .refine((value) => value === '' || Number(value) <= max, 'Max')
    .transform((value) => (value === '' ? undefined : Number(value)));

const requiredInteger = (min: number, max: number, minCode = 'Min') =>
  z
    .string()
    .trim()
    .min(1, { message: 'NotNull', abort: true })
    .pipe(optionalInteger(min, max, minCode))
    .transform((value) => value ?? min);

/** A price typed as text, `349,90` or `349.90`; the output uses the dot. */
const optionalPrice = z
  .string()
  .transform(normalizePrice)
  .refine((value) => value === '' || isPriceFormat(value), { message: 'Digits', abort: true })
  .refine((value) => value === '' || isPositivePrice(value), 'DecimalMin');

const requiredPrice = z
  .string()
  .trim()
  .min(1, { message: 'NotNull', abort: true })
  .pipe(optionalPrice);

/** A select whose empty option means "none". */
const optionalChoice = <T extends Record<string, string>>(values: T) =>
  z.union([z.literal(''), z.enum(values)]).transform((value) => (value === '' ? undefined : value));

/** A select that must be chosen; its empty option reports NotNull. */
const requiredChoice = <T extends Record<string, string>>(values: T) =>
  z.union([z.literal(''), z.enum(values)]).transform((value, context) => {
    if (value === '') {
      context.addIssue({ code: 'custom', message: 'NotNull' });
      return z.NEVER;
    }
    return value;
  });

const variantShape = {
  sku: z.string().trim().min(1, 'NotBlank').max(SKU_MAX, 'Size').regex(SKU_PATTERN, 'Pattern'),
  weightGrams: optionalInteger(1, STOCK_MAX, 'Positive'),
  volumeMl: optionalInteger(1, STOCK_MAX, 'Positive'),
  packaging: optionalChoice(Packaging),
  price: requiredPrice,
  compareAtPrice: optionalPrice,
  lowStockThreshold: requiredInteger(0, STOCK_MAX),
};

type VariantRuleInput = {
  weightGrams?: number;
  volumeMl?: number;
  price: string;
  compareAtPrice: string;
};

/** The rules across fields: size required (VARIANT_SIZE_REQUIRED), old price above the price. */
function variantRules(variant: VariantRuleInput, context: z.RefinementCtx) {
  if (variant.weightGrams === undefined && variant.volumeMl === undefined) {
    context.addIssue({ code: 'custom', path: ['weightGrams'], message: 'VARIANT_SIZE_REQUIRED' });
  }
  if (
    isPriceFormat(variant.compareAtPrice) &&
    isPriceFormat(variant.price) &&
    comparePrices(variant.compareAtPrice, variant.price) <= 0
  ) {
    context.addIssue({
      code: 'custom',
      path: ['compareAtPrice'],
      message: 'COMPARE_AT_PRICE_NOT_GREATER',
    });
  }
}

/** A new variant, with the product or added later: it has a starting stock. */
export const newVariantSchema = z
  .object({ ...variantShape, stockQuantity: requiredInteger(0, STOCK_MAX) })
  .superRefine(variantRules);

/** PUT /variants/{id}: no stock (it has its own endpoint), but the active flag. */
export const variantUpdateSchema = z
  .object({ ...variantShape, isActive: z.boolean() })
  .superRefine(variantRules);

export const stockSchema = z.object({ quantity: requiredInteger(0, STOCK_MAX) });

export const productSchema = z.object({
  name: requiredText(200),
  slug,
  categoryId: z.string().min(1, 'NotNull'),
  productType: requiredChoice(ProductType),
  taxRate: z.union([z.literal(''), z.enum(TAX_RATES)]).transform((value, context) => {
    if (value === '') {
      context.addIssue({ code: 'custom', message: 'NotNull' });
      return z.NEVER;
    }
    return Number(value);
  }),
  isFeatured: z.boolean(),
  shortDescription: optionalText(300),
  description: optionalText(10_000),
  originRegion: optionalText(100),
  harvestYear: optionalInteger(1900, 2100),
  storageInfo: optionalText(1000),
  usageWarnings: optionalText(1000),
  /** Only on the new-product form; an existing product's variants are saved one by one. */
  variants: z.array(newVariantSchema).max(50, 'Size'),
});

export const categorySchema = z.object({
  name: requiredText(100),
  slug,
  description: optionalText(500),
  sortOrder: requiredInteger(0, INT_MAX),
  isActive: z.boolean(),
});

export type ProductFormInput = z.input<typeof productSchema>;
export type ProductFormOutput = z.output<typeof productSchema>;
export type NewVariantInput = z.input<typeof newVariantSchema>;
export type NewVariantOutput = z.output<typeof newVariantSchema>;
export type VariantUpdateInput = z.input<typeof variantUpdateSchema>;
export type VariantUpdateOutput = z.output<typeof variantUpdateSchema>;
export type CategoryFormInput = z.input<typeof categorySchema>;
export type CategoryFormOutput = z.output<typeof categorySchema>;

export const emptyNewVariant = (): NewVariantInput => ({
  sku: '',
  weightGrams: '',
  volumeMl: '',
  packaging: '',
  price: '',
  compareAtPrice: '',
  lowStockThreshold: '5',
  stockQuantity: '0',
});
