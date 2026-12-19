import apiary1146 from '@/assets/brand/apiary-1146.webp';
import apiary660 from '@/assets/brand/apiary-660.webp';
import beeProducts460 from '@/assets/brand/category-bee-products-460.webp';
import beeProducts920 from '@/assets/brand/category-bee-products-920.webp';
import honey460 from '@/assets/brand/category-honey-460.webp';
import honey920 from '@/assets/brand/category-honey-920.webp';

export interface CategoryImage {
  src: string;
  srcSet: string;
  width: number;
  height: number;
}

const honey: CategoryImage = {
  src: honey460,
  srcSet: `${honey460} 460w, ${honey920} 920w`,
  width: 920,
  height: 518,
};
const beeProducts: CategoryImage = {
  src: beeProducts460,
  srcSet: `${beeProducts460} 460w, ${beeProducts920} 920w`,
  width: 920,
  height: 518,
};
const apiary: CategoryImage = {
  src: apiary660,
  srcSet: `${apiary660} 660w, ${apiary1146} 1146w`,
  width: 1146,
  height: 768,
};

/** Categories carry no picture in the API; known slugs get the Figma photo, others the apiary. */
const BY_SLUG: Record<string, CategoryImage> = {
  bal: honey,
  ballar: honey,
  'ari-urunleri': beeProducts,
  polen: beeProducts,
  propolis: beeProducts,
  'ari-sutu': beeProducts,
};

export function categoryImage(slug: string): CategoryImage {
  return BY_SLUG[slug] ?? apiary;
}
