import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import type { ImageResponse } from '@/shared/api/generated/model';
import { mediaUrl } from '@/shared/lib/media-url';
import { cn } from '@/shared/lib/utils';
import { ImagePlaceholder } from '@/shared/product/ImagePlaceholder';

type GalleryImage = { key: string; src: string; alt: string };

/** The product's images in their order, cover first, with thumbnails to switch between them. */
export function ProductGallery({ images, name }: { images: ImageResponse[]; name: string }) {
  const { t } = useTranslation();
  const [selected, setSelected] = useState(0);

  const shown: GalleryImage[] = [...images]
    .sort((a, b) => a.sortOrder - b.sortOrder)
    .flatMap((image, index) => {
      const src = mediaUrl(image.url);
      return src
        ? [
            {
              key: image.id,
              src,
              alt: image.altText || t('catalog.product.imageAlt', { name, index: index + 1 }),
            },
          ]
        : [];
    });
  const current = shown[Math.min(selected, shown.length - 1)];

  return (
    <section aria-label={t('catalog.product.gallery')} className="flex flex-col gap-3">
      <div className="aspect-[4/3] overflow-hidden rounded-card border border-black/10 bg-cream">
        {current ? (
          <img
            src={current.src}
            alt={current.alt}
            width={800}
            height={600}
            // What the page is about, and the largest thing on it: before the other downloads.
            fetchPriority="high"
            className="size-full object-cover"
          />
        ) : (
          <ImagePlaceholder />
        )}
      </div>
      {shown.length > 1 && (
        <ul className="flex flex-wrap gap-2">
          {shown.map((image, index) => (
            <li key={image.key}>
              <button
                type="button"
                aria-label={t('catalog.product.showImage', { index: index + 1 })}
                aria-pressed={image === current}
                onClick={() => setSelected(index)}
                className={cn(
                  'block size-18 overflow-hidden rounded-control border-2 bg-cream',
                  image === current ? 'border-honey' : 'border-transparent hover:border-line',
                )}
              >
                <img
                  src={image.src}
                  alt=""
                  width={72}
                  height={72}
                  loading="lazy"
                  className="size-full object-cover"
                />
              </button>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
