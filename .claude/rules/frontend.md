---
paths:
  - "frontend/**"
---
- Yapı: `src/{app,features,shared,i18n}`. Feature'lar birbirini ve `app/`'i import etmez.
- `src/shared/api/generated` elle düzenlenmez: `npm run api:generate`.
- Metinler `src/i18n/locales/tr.json`'da. Hata mesajı ProblemDetail `code`'undan üretilir. Sayfa URL'leri Türkçe.
- Access token yalnızca bellekte. Kart verisi persist edilmez.
- TypeScript 6.0 hattında kalınır (typescript-eslint sınırı).
