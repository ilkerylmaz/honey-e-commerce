---
name: new-migration
description: Checklist for creating a Flyway migration. Use whenever the database schema or seed data changes.
---
1. `backend/src/main/resources/db/migration/` içindeki en yüksek `V{n}`'i bul (açık dallarda da kullanılmış olabilir).
2. Dosya adı: `V{n+1}__kisa_aciklama.sql`. `main`'e girmiş dosyaya dokunma.
3. `.claude/rules/migrations.md` kurallarını uygula (shop şeması, RLS, tipler, FK index).
4. Yıkıcı değişiklikte expand/contract.
5. `cd backend && ./mvnw verify` (Testcontainers migration'ı çalıştırır, Hibernate `validate` eşlemeyi kontrol eder).
