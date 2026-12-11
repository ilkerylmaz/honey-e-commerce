/** Spec F2 §3 "Görsel": at most 8 images per product, 5 MB each, JPEG / PNG / WebP. */
export const MAX_IMAGES = 8;
export const MAX_IMAGE_BYTES = 5 * 1024 * 1024;
export const IMAGE_TYPES: readonly string[] = ['image/jpeg', 'image/png', 'image/webp'];

/**
 * A quick check before uploading, returning the error code the backend would answer with. The
 * backend decides by the file's first bytes, so it still checks every upload.
 */
export function imageFileProblem(file: File): 'IMAGE_UNSUPPORTED_TYPE' | 'IMAGE_TOO_LARGE' | null {
  const unsupported =
    file.type === '' ? hasOtherExtension(file.name) : !IMAGE_TYPES.includes(file.type);
  if (unsupported) {
    return 'IMAGE_UNSUPPORTED_TYPE';
  }
  if (file.size > MAX_IMAGE_BYTES) {
    return 'IMAGE_TOO_LARGE';
  }
  return null;
}

const IMAGE_EXTENSIONS: readonly string[] = ['jpg', 'jpeg', 'png', 'webp'];

/**
 * The browser leaves `type` empty when the system knows no type for the file (WebP on some
 * systems, a name without an extension). Then only an extension that is clearly another format
 * is refused; anything else is left to the server, which reads the first bytes.
 */
function hasOtherExtension(name: string): boolean {
  const dot = name.lastIndexOf('.');
  return dot > 0 && !IMAGE_EXTENSIONS.includes(name.slice(dot + 1).toLowerCase());
}

/** Moves the item at `from` to `to`, keeping the others in order. */
export function moveItem<T>(items: readonly T[], from: number, to: number): T[] {
  const result = [...items];
  const [moved] = result.splice(from, 1);
  if (moved !== undefined) {
    result.splice(to, 0, moved);
  }
  return result;
}
