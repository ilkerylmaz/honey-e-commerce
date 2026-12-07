---
paths:
  - "backend/src/main/resources/db/migration/**"
---
- Tablolar `shop` şemasında. Her yeni tabloda `ALTER TABLE ... ENABLE ROW LEVEL SECURITY;` olmalı, policy tanımlanmaz.
- PK uuid, zaman alanları timestamptz, para alanları numeric(12,2).
- Kolon silme veya yeniden adlandırma: önce expand (yeni kolon + kod), ayrı bir PR'da contract.
- Her FK için index ekle.
- `flyway_schema_history` üzerinde migration içinde `ALTER TABLE` yazma (deadlock); bkz. afterMigrate.sql.
