// @vitest-environment node
import { describe, expect, it } from 'vitest';
import { formFieldPath } from './form-errors';

describe('formFieldPath', () => {
  it.each([
    ['translations[tr].name', 'name'],
    ['translations.tr.slug', 'slug'],
    ['variants[0].price', 'variants.0.price'],
    ['variants[12].weightGrams', 'variants.12.weightGrams'],
    ['categoryId', 'categoryId'],
    ['translations', 'translations'],
  ])('maps %s to %s', (field, path) => {
    expect(formFieldPath(field)).toBe(path);
  });
});
