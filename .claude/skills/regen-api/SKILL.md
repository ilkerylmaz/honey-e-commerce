---
name: regen-api
description: Regenerate the TypeScript API client from the backend OpenAPI document. Use after any controller or DTO change.
---
1. `docker compose up -d --wait postgres`
2. Backend'i arka planda başlat: `cd backend && ./mvnw spring-boot:run`; health UP olana kadar bekle.
3. `cd frontend && npm run api:generate && npm run typecheck`
4. Backend'i durdur. Windows'ta Java alt süreci açık kalabilir: 8080 portunu dinleyen süreci kontrol et.
5. `frontend/src/shared/api/generated` değişikliklerini aynı commit'e dahil et (CI aksi halde kırılır).
