interface ImportMetaEnv {
  readonly VITE_API_BASE_URL?: string;
  /** Only read by the build (vite.config.ts). */
  readonly VITE_MEDIA_ORIGIN?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
