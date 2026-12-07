# ADR-0008: TypeScript API client'ı OpenAPI'den üretilir (orval)

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-07

## Bağlam
Elle yazılan API tipleri backend'den sessizce uzaklaşır. Backend ve frontend paralel yazılacaksa sabit bir sözleşme gerekir.

## Karar
Akış: DTO ve controller imzaları → springdoc `openapi.json` → `npm run api:generate` (orval) → TanStack Query hook'ları ve tipler.

- Çıktı `frontend/src/shared/api/generated/` altındadır, **repo'ya commit edilir** ve elle düzenlenmez (hook engeller).
- CI client'ı yeniden üretir; fark varsa build kırılır.

## Sonuçlar
- Artı: Sözleşme kayması derleme zamanında yakalanır.
- Eksi: OpenAPI anotasyonlarının doğru tutulması gerekir; CI'da backend'i ayağa kaldıran ek bir job vardır.
