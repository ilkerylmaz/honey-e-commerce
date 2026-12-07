---
name: new-endpoint
description: Checklist for adding or changing a REST endpoint in the backend. Use whenever a controller method is added or its contract changes.
---
1. Request/response DTO'ları `record` olarak `<modül>/api/dto` altında. Bean Validation anotasyonları ekle.
2. Controller: `/api/v1` (admin ise `/api/v1/admin`) altında. Yetki için `@PreAuthorize("hasAuthority('<perm>')")`.
3. İş kuralı hatası: `DomainException(code, status)` → ProblemDetail. Yeni kodu `ErrorCodes` ve docs/api-conventions.md'ye ekle.
4. OpenAPI: `@Operation` özeti ve hata yanıtları.
5. Entegrasyon testi: 200/201, 401, 403, 400 (validasyon), iş kuralı hatası (409/422), başkasının kaynağı (404).
6. `regen-api` skill'ini uygula.
7. Yeni hata kodunun `tr.json`'da karşılığı olsun.
