# ADR-0009: Kod İngilizce, UI metinleri i18n anahtarlarıyla, dokümanlar Türkçe

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-07

## Karar
- Kod, tanımlayıcılar, DB adları, API yolları, hata kodları ve commit mesajları (Conventional Commits) **İngilizce**.
- Arayüzde sabit metin yazılmaz; her metin bir i18n anahtarıdır.
- Frontend sayfa URL'leri Türkçedir (`/sepet`, `/odeme/adres`).
- Dokümanlar (plan, ADR, spec) **Türkçe**.
- Domain terimlerinin karşılığı [sözlükte](../glossary.md) tutulur.

## Sonuçlar
- Artı: Kod tabanı tutarlı ve uluslararası okunabilir.
- Eksi: Türkçe domain terimleri için sözlüğün güncel tutulması gerekir.
