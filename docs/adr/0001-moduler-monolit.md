# ADR-0001: Modüler monolit ve feature bazlı paketleme

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-07

## Bağlam
Proje tek geliştirici ve Claude Code ile yazılıyor. Gerçeğe hazır kalitede olmalı, ama dağıtık sistem işletme yükü taşımamalı. Sipariş, stok ve ödeme gibi akışlar güçlü tutarlılık istiyor.

## Karar
Tek bir Spring Boot uygulaması (modüler monolit). Paketler katmana göre değil **iş alanına göre** ayrılır: `identity`, `catalog`, `cart`, `ordering`, `payment`, `admin`, `audit`, `notification`, `storage`, `common`.

Her modülün içi aynı düzendedir: `api/`, `application/`, `domain/`, `infrastructure/`.

Modüller birbirinin repository'sine veya entity'sine erişmez. İletişim public servis arayüzü ya da domain event'leriyle olur. Sınırlar Spring Modulith `verify()` ve ArchUnit testleriyle her build'de denetlenir.

## Sonuçlar
- Artı: Tek deploy birimi, tek veritabanı, transaction'lar basit.
- Artı: Net sınırlar paralel çalışmayı (klasör bazlı sahiplik) mümkün kılar.
- Eksi: Modüller arası okuma ihtiyaçlarında JPA ilişkisi kurulamaz; servis çağrısı veya okuma modeli gerekir.

## Alternatifler
- **Mikroservisler:** Bu ölçekte maliyeti faydasından büyük.
- **Katman bazlı monolit** (`controller/`, `service/`, `repository/`): Sınırlar zamanla erir.
