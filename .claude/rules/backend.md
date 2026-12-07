---
paths:
  - "backend/**"
---
- Katmanlar: `api` → `application` → `domain`; `api` doğrudan `infrastructure`'a erişmez (ArchUnit denetler).
- DTO'lar `record`; entity API'den dönmez. Yetki: `@PreAuthorize("hasAuthority('<perm>')")`.
- İş kuralı hatası: `DomainException(code, status)`. Yeni kodu `ErrorCodes`, docs/api-conventions.md ve tr.json'a ekle.
- Entegrasyon testleri `IntegrationTest`'ten türer; veritabanının boş olduğunu varsayma.
- Postgres imaj etiketi `docker-compose.yml` ve `IntegrationTest`'te aynı kalmalı.
