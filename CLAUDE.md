# Kovan — arı ürünleri e-ticaret (monorepo)
Plan: docs/PLAN.md · Mimari: docs/architecture.md · Kararlar: docs/adr/ · Spec'ler: docs/specs/ · Terimler: docs/glossary.md · API: docs/api-conventions.md
Kullanıcıyla Türkçe konuş.

# Commands
Komutlar Git Bash içindir; PowerShell'de `.\mvnw`. Testler ve lokal çalıştırma için Docker açık olmalı.
- Altyapı: `docker compose up -d` (postgres:5432, mailpit UI: http://localhost:8025)
- Backend çalıştır: `cd backend && ./mvnw spring-boot:run` (varsayılan profil: local)
- Backend tüm kontroller: `cd backend && ./mvnw verify` · format: `./mvnw spotless:apply`
- Tek test sınıfı: `cd backend && ./mvnw test -Dtest=ModularityTest`
- Frontend: `cd frontend && npm run dev | lint | typecheck | test | build | format`
- E2E (Docker açık, jar güncel: `cd backend && ./mvnw package -DskipTests`): `cd e2e && npm test | run lint | run typecheck` · ilk sefer: `npm ci && npm run browser:install`
- API client yenile (backend çalışırken): `cd frontend && npm run api:generate`
- Örnek hesap ve siparişler: backend'i `APP_SEED_ORDERS=true` ile başlat (yalnızca `local`) · README görüntüleri: `cd e2e && npm run screenshots`
- Sağlık sayfası: http://localhost:5173/durum

# Git
- `main` korumalı. Her iş `main`'den kısa ömürlü bir dalda (`feat/F1-auth`, `fix/...`): push, PR, CI yeşil, squash merge. Merge'i kullanıcı yapar.
- Conventional Commits, İngilizce. Commit ve push yalnızca istendiğinde.

# Conventions
- Kod ve tanımlayıcılar İngilizce, dokümanlar Türkçe. UI metni yalnızca i18n anahtarıyla.
- Backend: `com.kovan.shop.<modül>/{api,application,domain,infrastructure}`. Modüller birbirinin repository veya entity'sine erişmez.
- Para: BigDecimal / numeric(12,2), JSON'da string. double kullanma.
- Hatalar: ProblemDetail + `code`. Backend kullanıcıya gösterilecek Türkçe cümle döndürmez.
- Frontend API tipleri yalnızca `src/shared/api/generated`'dan gelir. Bir feature başka bir feature'ı import etmez.
- Testi silmek veya `@Disabled` eklemek yasak. Test yanlışsa nedenini yazıp sor.

# Gotchas
- Spring Boot 4.1 + Jackson 3 (`tools.jackson`) + Spring Security 7. Boot 3 örneklerini kopyalama; sürüm tahmin etme, doğrula.
- `local` profili `DB_*` değişkenlerini bilerek yok sayar, compose veritabanına bağlanır. `.env` yalnızca local/dev'de ve `backend/`'den çalıştırınca okunur.
- Supabase: session pooler (5432). 6543 transaction mode kullanma. Şema yalnızca Flyway ile değişir.
- `main`'e girmiş migration değiştirilmez, yeni `V{n}` yazılır (hook engeller).
- Kart verisi (PAN, CVC, SKT) asla loglanmaz veya saklanmaz.
- Spring Modulith yalnızca modülün kök paketini dışarı açar: modüller arası servis arayüzü (`<Modül>Api`) ve event record'ları kök pakette durur (ADR-0010).
