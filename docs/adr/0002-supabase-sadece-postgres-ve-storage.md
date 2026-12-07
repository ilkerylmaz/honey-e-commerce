# ADR-0002: Supabase yalnızca Postgres ve Storage; şemanın sahibi Flyway

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-07

## Bağlam
Supabase; Auth, Data API (PostgREST), dashboard üzerinden şema düzenleme gibi ek özellikler sunuyor. İş kuralları backend'de olacağı için bu yollar veriye ikinci bir kapı açar.

## Karar
- Supabase sadece **yönetilen Postgres** ve **Storage** olarak kullanılır.
- Şemanın tek sahibi **Flyway**'dir. Dashboard'dan tablo oluşturulmaz veya değiştirilmez.
- Tablolar `shop` şemasındadır ve bu şema Data API'ye açılmaz. Ek önlem olarak tüm tablolarda RLS açılır, **hiç policy tanımlanmaz**.
- Frontend'de Supabase client'ı yoktur. Storage'a yalnızca backend secret key ile erişir.
- Bağlantı Supavisor **session mode (5432)** ile kurulur. Transaction mode (6543) prepared statement desteklemediği için kullanılmaz. Hikari havuzu en fazla 5 bağlantı.
- Lokal geliştirme düz Docker Postgres, testler Testcontainers ile çalışır.

## Sonuçlar
- Artı: Yetkilendirme tek yerde (backend). Supabase'e bağımlılık düşük, taşınabilir.
- Artı: Anon/publishable key ile hiçbir veri okunamaz.
- Eksi: Supabase'in hazır Auth ve anlık API özelliklerinden yararlanılmaz.
