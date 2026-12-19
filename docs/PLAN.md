# Kovan — Arı Ürünleri E-Ticaret Projesi · Proje Planı

> **Durum:** Taslak v1 · **Tarih:** 6 Aralık 2026
> **Yığın:** React + TypeScript (Vite) · Java 25 + Spring Boot 4.1 (Maven) · Supabase (Postgres + Storage) · iyzico Sandbox
> **Geliştirme modeli:** Tek geliştirici + Claude Code (subagent'lar, gerektiğinde agent teams)
>
> "Kovan" geçici bir proje adıdır. Paket adı (`com.kovan.shop`) ve marka adı daha sonra değiştirilebilir.

---

## İçindekiler

1. [Ürün tanımı ve kapsam](#1-ürün-tanımı-ve-kapsam)
2. [Alınan kararlar](#2-alınan-kararlar)
3. [Mimari](#3-mimari)
4. [Repo yapısı](#4-repo-yapısı)
5. [Backend tasarımı](#5-backend-tasarımı)
6. [Veri modeli](#6-veri-modeli)
7. [Kimlik doğrulama ve yetkilendirme](#7-kimlik-doğrulama-ve-yetkilendirme)
8. [Sepet, sipariş ve stok kuralları](#8-sepet-sipariş-ve-stok-kuralları)
9. [Ödeme: iyzico 3D Secure akışı](#9-ödeme-iyzico-3d-secure-akışı)
10. [Frontend tasarımı](#10-frontend-tasarımı)
11. [API sözleşmesi ve konvansiyonlar](#11-api-sözleşmesi-ve-konvansiyonlar)
12. [Güvenlik kontrol listesi](#12-güvenlik-kontrol-listesi)
13. [Test stratejisi](#13-test-stratejisi)
14. [Ortamlar, CI ve Git akışı](#14-ortamlar-ci-ve-git-akışı)
15. [Yol haritası (fazlar ve iş paketleri)](#15-yol-haritası-fazlar-ve-iş-paketleri)
16. [Claude Code ile çalışma modeli](#16-claude-code-ile-çalışma-modeli)
17. [Riskler ve önlemler](#17-riskler-ve-önlemler)
18. [Açık kararlar](#18-açık-kararlar)
19. [Ekler: hazır şablonlar](#19-ekler-hazır-şablonlar)

---

## 1. Ürün tanımı ve kapsam

### 1.1 Amaç
Gerçek bir mağaza gibi çalışabilecek kalitede, portföyde gösterilecek bir **arı ürünleri e-ticaret sitesi**. "Gerçeğe hazır" şu anlama geliyor: güvenlik, veri bütünlüğü, test ve dokümantasyon ciddi bir ekipte nasıl yapılıyorsa öyle yapılacak. Sadece ödeme sandbox ortamında çalışacak.

### 1.2 Ürün yelpazesi
| Ürün tipi | Örnekler | Varyant boyutu |
|---|---|---|
| `HONEY` | Çiçek balı, kestane balı, çam balı, petek bal | Ağırlık (250 g / 460 g / 850 g / 1 kg) ve ambalaj (cam / teneke) |
| `POLLEN` | Taze polen, kurutulmuş polen | Ağırlık |
| `PROPOLIS` | Propolis damla, ham propolis | Hacim veya ağırlık |
| `ROYAL_JELLY` | Arı sütü (ileride) | Ağırlık |
| `BEESWAX` / `OTHER` | Balmumu, hediye setleri (ileride) | — |

Ürüne özgü alanlar: menşe bölgesi, hasat yılı, analiz raporu (PDF, isteğe bağlı), saklama koşulları, kullanım uyarıları. Örneğin "1 yaşından küçük bebeklere bal verilmemelidir" ve propolis için alerji uyarısı bu alanlarda tutulur.

### 1.3 MVP kapsamı
**Var:**
- Çok sayfalı vitrin: ana sayfa, kategori listesi, arama, ürün detayı
- Misafir sepeti (tarayıcıda tutulur) ve giriş yapınca hesap sepetiyle birleşmesi
- Üyelik: kayıt, e-posta doğrulama, giriş, şifre sıfırlama, profil, adresler
- Favoriler
- Checkout: adres seçimi, kargo ücreti (sabit ücret ve ücretsiz kargo eşiği), yasal onaylar, **iyzico sandbox ile 3D Secure ödeme**
- Hesabım: siparişlerim ve sipariş detayı
- Admin paneli: dashboard, ürün/kategori/stok yönetimi, sipariş yönetimi (durum, iptal, iade), üye yönetimi, audit log, mağaza ayarları
- Türkçe arayüz, TL. Arayüz metinleri ve ürün içerikleri **baştan i18n'e hazır** yazılacak.

**Yok (sonraki fazlar):** İngilizce içerik, kupon ve kampanya, ürün yorumları ve puanlama, "stoğa gelince haber ver", lot/parti takibi, kargo firması entegrasyonu, fatura entegrasyonu.

**Hiç olmayacak:** Üye olmadan satın alma, çoklu para birimi.

### 1.4 Kullanıcı rolleri
- **Ziyaretçi:** Vitrini gezer, sepete ürün ekler. Satın almak için giriş yapması gerekir.
- **Müşteri (`CUSTOMER`):** Satın alır, siparişlerini takip eder, adreslerini ve favorilerini yönetir.
- **Admin (`ADMIN`):** Her şeyi yönetir. Altyapı **izin (permission) tabanlı** kurulur, ileride `CATALOG_MANAGER` veya `SUPPORT` gibi roller kod değişikliği olmadan eklenebilir.

---

## 2. Alınan kararlar

| # | Konu | Karar |
|---|---|---|
| K1 | Proje amacı | Gerçeğe hazır kalitede portföy projesi |
| K2 | Ürünler | Bal (ana ürün), polen, propolis. Varyant desteği baştan var |
| K3 | Misafir alışverişi | Misafir sepeti var, misafir checkout yok. Girişte sepetler birleşir |
| K4 | MVP ek özellikleri | Favoriler MVP'de. Kupon ve yorumlar sonraki faza |
| K5 | Kargo ve vergi | KDV dahil fiyat, sabit kargo ücreti ve ücretsiz kargo eşiği (admin'den ayarlanır) |
| K6 | Dil ve para | MVP'de Türkçe. İngilizce sonra eklenecek. Para birimi her zaman yalnızca TRY |
| K7 | Kimlik doğrulama | Spring Security ile kendi sistemimiz (Supabase Auth kullanılmıyor) |
| K8 | Ödeme | iyzico sandbox, 3D Secure |
| K9 | Build aracı | Maven (Maven Wrapper ile) |
| K10 | Deploy | Sonra karar verilecek. Mimari platformdan bağımsız kalacak (Docker imajı ve statik frontend) |
| K11 | Ekip | Tek geliştirici ve Claude Code. Hedef tarih yok |
| K12 | Roller | İzin tabanlı çoklu rol altyapısı. Şimdilik ADMIN ve CUSTOMER |
| K13 | Admin paneli | Dashboard ve sipariş yönetimi de dahil |

Bu kararların teknik gerekçeleri `docs/adr/` altında ADR (Architecture Decision Record) olarak tutulacak. Başlangıç ADR listesi:

| ADR | Başlık |
|---|---|
| 0001 | Modüler monolit ve feature bazlı paketleme |
| 0002 | Supabase sadece Postgres ve Storage olarak kullanılır, şemanın sahibi Flyway'dir, Data API'ye tablo açılmaz |
| 0003 | Kendi kimlik sistemimiz: kısa ömürlü JWT access token ve rotasyonlu refresh token (httpOnly cookie) |
| 0004 | iyzico 3DS direct API, `PaymentGateway` portunun arkasında (Checkout Form alternatifi değerlendirildi) |
| 0005 | Stok rezervasyonu sipariş oluşturulurken yapılır ve 15 dakika geçerlidir |
| 0006 | Para tipi: `numeric(12,2)` / `BigDecimal`. Tek para birimi, ama `currency` kolonu tutulur |
| 0007 | i18n: içerik çeviri tabloları baştan kurulur, MVP'de sadece `tr` |
| 0008 | OpenAPI'den TypeScript client üretimi (orval). Elle yazılan API tipi yok |
| 0009 | Kod, commit ve tanımlayıcılar İngilizce. UI metinleri i18n anahtarlarıyla. Dokümanlar Türkçe |
| 0010 | Modüllerin açık arayüzü (`<Modül>Api`) ve event'leri modülün kök paketinde durur |

---

## 3. Mimari

```
┌──────────────────────────┐        HTTPS / JSON (/api/v1)        ┌───────────────────────────────┐
│  React SPA (Vite + TS)   │ ───────────────────────────────────► │  Spring Boot API (modüler     │
│  - Vitrin                │ ◄─────────────────────────────────── │  monolit)                     │
│  - Hesabım               │   access token: bellekte             │  identity · catalog · cart ·  │
│  - Admin (lazy-load)     │   refresh token: httpOnly cookie     │  ordering · payment · admin · │
└────────────┬─────────────┘                                      │  audit · notification ·       │
             │ 3DS HTML render                                    │  storage                      │
             ▼                                                    └──┬──────────┬──────────┬──────┘
   ┌───────────────────┐   tarayıcı POST (callback)                  │ JDBC     │ HTTPS    │ SMTP
   │ iyzico 3DS sayfası│ ────────────────────────────────────────────┘          │          │
   └───────────────────┘                                              ┌─────────▼───┐ ┌────▼────────┐
                                                                      │ iyzico      │ │ Mailpit(dev)│
               ┌──────────────────────────────┐                       │ Sandbox API │ │ / SMTP(prod)│
               │ Supabase                     │◄──── JDBC (session ───└─────────────┘ └─────────────┘
               │  - Postgres (şema: shop)     │      pooler, 5432)
               │  - Storage (ürün görselleri) │◄──── HTTPS (secret key, sadece backend)
               └──────────────────────────────┘
```

### 3.1 Değişmez mimari kurallar
1. **Frontend iş verisi için yalnızca Spring Boot API'sine konuşur.** Frontend'de Supabase client'ı yoktur.
2. **Şemanın tek sahibi Flyway'dir.** Supabase dashboard'undan tablo oluşturulmaz veya değiştirilmez.
3. **Tablolar `shop` şemasındadır.** Bu şema Supabase Data API'ye açılmaz. Ek önlem olarak tüm tablolarda RLS açılır ve hiç policy tanımlanmaz. Bu sayede anon veya publishable key ile hiçbir veri okunamaz. Backend, RLS'i atlayan `postgres` (veya ayrı bir uygulama) rolüyle bağlanır.
4. **Para, fiyat, stok ve sipariş durumu yalnızca backend'de hesaplanır ve değiştirilir.**
5. **Modüller birbirinin repository'sine veya entity'sine doğrudan erişmez.** Erişim public servis arayüzü ya da domain event'leri üzerinden olur (Spring Modulith ile test edilir).
6. **Dış sistemler (ödeme, depolama, e-posta) port/adapter arkasındadır.** Testlerde ve lokalde mock implementasyon kullanılır.

### 3.2 Supabase bağlantısı
- Spring Boot uzun süre çalışan bir süreç olduğu için **Supavisor session mode (port 5432)** veya doğrudan bağlantı kullanılır. Session mode IPv4 uyumludur ve prepared statement'ları destekler.
- Transaction mode (6543) **kullanılmaz**, çünkü prepared statement desteklemez. Zorunlu kalınırsa JDBC URL'ine `prepareThreshold=0` eklenir.
- HikariCP havuzu küçük tutulur (`maximum-pool-size: 5`). Supabase'in ücretsiz planında bağlantı sayısı sınırlıdır.
- Lokal geliştirmede Supabase'e hiç gerek yoktur. Docker Compose ile ayağa kalkan düz bir Postgres kullanılır. Testler Testcontainers ile çalışır.

---

## 4. Repo yapısı

Tek repo (monorepo):

```
kovan/
├── CLAUDE.md                     # Claude Code için kısa proje hafızası (bkz. §19.1)
├── README.md
├── docker-compose.yml            # postgres, mailpit
├── .env.example                  # tüm ortam değişkenleri (gerçek değer içermez)
├── .worktreeinclude              # worktree'lere kopyalanacak gitignore'lu küçük dosyalar
├── .github/
│   ├── workflows/ci.yml
│   ├── pull_request_template.md
│   └── dependabot.yml
├── .claude/
│   ├── settings.json             # izinler ve hook'lar (repo'ya commit edilir)
│   ├── agents/                   # subagent tanımları (bkz. §16.4)
│   ├── skills/                   # tekrar eden prosedürler (bkz. §16.5)
│   └── rules/                    # path'e özel kurallar (backend.md, frontend.md, migrations.md)
├── scripts/
│   └── claude/                   # hook scriptleri
├── docs/
│   ├── PLAN.md                   # bu dosya
│   ├── architecture.md
│   ├── glossary.md               # Türkçe-İngilizce domain sözlüğü
│   ├── api-conventions.md
│   ├── adr/                      # 0001-modular-monolith.md ...
│   └── specs/                    # F1-auth.md, F2-catalog.md ... (her özellik için spec)
├── backend/
│   ├── pom.xml
│   ├── mvnw, .mvn/
│   └── src/
│       ├── main/java/com/kovan/shop/...
│       ├── main/resources/
│       │   ├── application.yml, application-local.yml, application-test.yml
│       │   ├── db/migration/     # Flyway: V1__baseline.sql ...
│       │   └── i18n/messages_tr.properties
│       └── test/java/...
├── frontend/
│   ├── package.json
│   ├── vite.config.ts, tsconfig.json, orval.config.ts
│   └── src/ (bkz. §10)
└── e2e/                          # Playwright testleri
```

---

## 5. Backend tasarımı

### 5.1 Teknoloji ve kütüphaneler
| Amaç | Seçim |
|---|---|
| Çalışma ortamı | Java 25 (LTS), Spring Boot 4.1.x, Maven Wrapper |
| Web | Spring MVC, Bean Validation, `ProblemDetail` hata yanıtları |
| Güvenlik | Spring Security 7, OAuth2 Resource Server (JWT doğrulama), `JwtEncoder` (Nimbus) |
| Veri | Spring Data JPA (Hibernate), Flyway, PostgreSQL driver |
| Modülerlik | Spring Modulith (modül sınırlarının testi ve uygulama içi event'ler) |
| Eşleme | MapStruct (entity ↔ DTO) |
| API dokümanı | springdoc-openapi |
| Rate limit | Bucket4j |
| Ödeme | iyzipay-java (Maven Central'daki güncel sürüm), bir adapter arkasında |
| Biçimlendirme | Spotless (palantir-java-format veya google-java-format) |
| Test | JUnit 5, AssertJ, Testcontainers (PostgreSQL), Spring Modulith test, ArchUnit, WireMock (iyzico taklidi) |
| Gözlemlenebilirlik | Actuator, yapılandırılmış JSON log (prod profilinde) |

> **AI uyarısı:** Spring Boot 4, Boot 3'e göre bazı starter adlarını ve Jackson'ın ana sürümünü (Jackson 3) değiştirdi. Modeller sık sık Boot 3 / Jackson 2 dönemi kod üretebilir. Bağımlılık ve import'lar her zaman resmi Boot 4.1 dokümanına göre doğrulanmalı. Bu not `CLAUDE.md` içinde de yer alıyor.

### 5.2 Modüller (paket yapısı)
```
com.kovan.shop
├── ShopApplication.java
├── common/          # config, error handling, security altyapısı, para/zaman yardımcıları, idempotency
├── identity/        # kayıt, giriş, token, kullanıcı, rol/izin, adres
├── catalog/         # kategori, ürün, varyant, görsel, çeviri, arama
├── cart/            # sepet, favoriler
├── ordering/        # checkout, sipariş, durum makinesi, stok rezervasyonu, kargo ayarları
├── payment/         # PaymentGateway portu, IyzicoGateway, MockGateway, callback, iade
├── admin/           # dashboard (diğer modüllerin kök arayüzlerinden birleştirir). Diğer modüllerin admin uçları kendi modüllerinde
├── audit/           # audit log (event dinleyicisi)
├── notification/    # e-posta (şablonlar, event dinleyicisi)
└── storage/         # FileStorage portu: LocalFileStorage, SupabaseStorage
```

Her modülün içi aynı düzende:
```
catalog/
├── api/             # @RestController, request/response DTO (record), mapper
├── application/     # servisler, use-case'ler, @Transactional sınırları
├── domain/          # entity, value object, enum, domain kuralları
└── infrastructure/  # repository'ler, dış adapter'lar
```

### 5.3 Modüller arası iletişim (domain event'leri)
| Event | Yayınlayan | Dinleyenler |
|---|---|---|
| `UserRegistered` | identity | notification (doğrulama e-postası) |
| `OrderPaid` | ordering | ordering (onay e-postası, event kayıt defteriyle) |
| `OrderStatusChanged` | ordering | ordering (kargo, teslim, iptal ve iade e-postaları, event kayıt defteriyle) |
| `UserBanned` | identity | ordering (ödenmemiş siparişi iptal eder) |
| `AdminAction` (ortak arayüz) | catalog, ordering, payment, identity, cart | audit |
| `StockLow` | catalog | (ileride) admin bildirimi |

Ödeme ve iade sonucu event değildir: `payment`, `OrderingApi`'yi aynı transaction içinde çağırır (F4 spec §3, F5 spec §3). Diğer kritik akışlarda event dinleyicisi **aynı transaction içinde** çalışır ya da Spring Modulith'in event publication registry'si kullanılır. Böylece event kaybolmaz.

### 5.4 Hata yönetimi
- Global `@RestControllerAdvice`, RFC 9457 `ProblemDetail` döner.
- Her hatada makine tarafından okunabilir bir `code` alanı bulunur (örneğin `CART_ITEM_OUT_OF_STOCK`, `AUTH_INVALID_CREDENTIALS`). **Frontend mesajı bu koddan, kendi i18n dosyasıyla üretir.** Backend kullanıcıya gösterilecek Türkçe cümle döndürmez.
- Validasyon hataları `errors: [{field, code}]` dizisiyle döner.

---

## 6. Veri modeli

> Kurallar: Tüm PK'ler `uuid`. Zaman alanları `timestamptz` (UTC, Java'da `Instant`). Para alanları `numeric(12,2)`. Eşzamanlı güncellenen tablolarda `version` kolonu bulunur (optimistic locking). Tablolar `shop` şemasındadır.

### 6.1 identity
| Tablo | Önemli kolonlar |
|---|---|
| `users` | id, email (citext, unique), password_hash, first_name, last_name, phone, status (`PENDING_VERIFICATION`/`ACTIVE`/`BANNED`), email_verified_at, failed_login_count, locked_until, created_at, updated_at, version |
| `roles` | id, code (unique: `ADMIN`, `CUSTOMER`), name |
| `permissions` | id, code (unique: `catalog:write`, `order:manage`, `user:manage`, `dashboard:read`, `settings:write`, `audit:read`) |
| `role_permissions` | role_id, permission_id |
| `user_roles` | user_id, role_id |
| `refresh_tokens` | id, user_id, token_hash, family_id, expires_at, revoked_at, replaced_by_id, created_ip, user_agent, created_at |
| `user_tokens` | id, user_id, type (`EMAIL_VERIFY`/`PASSWORD_RESET`), token_hash, expires_at, used_at |
| `addresses` | id, user_id, title, full_name, phone, city, district, address_line, postal_code, is_default, created_at |

### 6.2 catalog
| Tablo | Önemli kolonlar |
|---|---|
| `categories` | id, parent_id, sort_order, is_active |
| `category_translations` | category_id, locale, slug, name, description · PK(category_id, locale) · unique(locale, slug) |
| `products` | id, category_id, product_type, origin_region, harvest_year, tax_rate, is_active, is_featured, analysis_report_key, created_at, updated_at, version |
| `product_translations` | product_id, locale, slug, name, short_description, description (markdown), usage_warnings, storage_info, search_vector (generated, `turkish` text search konfigürasyonu) |
| `product_variants` | id, product_id, sku (unique), label_key, weight_grams, packaging, price, compare_at_price, stock_quantity (CHECK ≥ 0), low_stock_threshold, is_active, version |
| `product_images` | id, product_id, storage_key, alt_text, sort_order |

### 6.3 cart
| Tablo | Önemli kolonlar |
|---|---|
| `carts` | id, user_id (unique), updated_at |
| `cart_items` | cart_id, variant_id, quantity (1–10), added_at · PK(cart_id, variant_id) |
| `favorites` | user_id, product_id, created_at · PK(user_id, product_id) |

### 6.4 ordering
> Kesin şema: `docs/specs/F4-checkout-payment.md` §4; kargo ve iade kolonları `docs/specs/F5-admin.md` §4. `store_settings` `cart` modülündedir (F3 spec §3).

| Tablo | Önemli kolonlar |
|---|---|
| `orders` | id, order_number (unique, ör. `KV-2026-000123`), user_id, status, currency (`TRY`), subtotal, shipping_fee, tax_total, grand_total, shipping_address (jsonb snapshot), billing_address (jsonb snapshot), customer_note, reserved_until, placed_at, paid_at, cancelled_at, version |
| `order_items` | id, order_id, variant_id, sku, product_name, variant_label, unit_price, tax_rate, quantity, line_total. **Tüm alanlar sipariş anındaki halin kopyasıdır** |
| `order_status_history` | id, order_id, from_status, to_status, changed_by, reason, created_at |
| `legal_acceptances` | id, order_id, document_type (`PRE_INFO_FORM`/`DISTANCE_SALES`), document_version, accepted_at, ip |
| `store_settings` | key, value (jsonb), updated_by, updated_at. Örnek anahtarlar: `shipping.flat_fee`, `shipping.free_threshold` |

### 6.5 payment
> Kesin şema: `docs/specs/F4-checkout-payment.md` §4; `refunds` ve `refund_items` `docs/specs/F5-admin.md` §4.

| Tablo | Önemli kolonlar |
|---|---|
| `payments` | id, order_id, provider (`IYZICO`/`MOCK`), status (`INITIATED`/`THREEDS_PENDING`/`AUTHORIZING`/`SUCCEEDED`/`FAILED`), amount, conversation_id, provider_payment_id, card_last4, card_brand, card_association, failure_code, created_at, updated_at |
| `payment_transactions` | id, payment_id, order_item_id, provider_transaction_id, paid_price |
| `refunds` | id, payment_id, amount, provider_ref, status, reason, created_by, created_at |

### 6.6 audit
> Kesin şema: `docs/specs/F5-admin.md` §4.1. Yalnızca admin işlemleri kaydedilir.

| Tablo | Önemli kolonlar |
|---|---|
| `audit_logs` | id, actor_user_id, action (ör. `PRODUCT_UPDATED`), entity_type, entity_id, before (jsonb), after (jsonb), ip, created_at |

### 6.7 Kritik indeksler
`product_translations(locale, slug)`, `product_translations USING gin(search_vector)`, `product_variants(product_id)`, `orders(user_id, placed_at desc)`, `orders(status, placed_at desc)`, `payments(conversation_id)`, `refresh_tokens(token_hash)`, `audit_logs(entity_type, entity_id)`, `audit_logs(created_at desc)`

### 6.8 Migration kuralları
- İsimlendirme: `V{n}__{kısa_aciklama}.sql` (ör. `V3__catalog_tables.sql`). Seed verisi `R__seed_*.sql` (repeatable) veya `local` profiline özel bir konumda tutulur.
- **`main`'e girmiş bir migration asla değiştirilmez.** Düzeltme için yeni bir migration yazılır. Bu kural bir hook ile zorlanır (bkz. §19.4).
- Her migration önce Testcontainers üzerinde çalışmalı ve `mvn verify` geçmelidir.
- Yıkıcı değişiklikler (kolon silme, yeniden adlandırma) iki adımda yapılır: önce kodu güncelle, sonra kolonu sil (expand/contract).

---

## 7. Kimlik doğrulama ve yetkilendirme

### 7.1 Token modeli
| Token | Biçim | Ömür | Saklama |
|---|---|---|---|
| Access token | JWT, RS256 (backend'in özel anahtarıyla imzalanır) | 15 dakika | **Frontend belleğinde** (localStorage'da değil) |
| Refresh token | Opak, 256 bit rastgele değer. DB'de sadece SHA-256 hash'i tutulur | 30 gün | `httpOnly; Secure; SameSite=Strict; Path=/api/v1/auth` cookie |

- **Rotasyon:** Her `/auth/refresh` çağrısında yeni bir refresh token üretilir, eskisi `revoked` olarak işaretlenir. **Kullanılmış bir token tekrar gelirse** (çalınma işareti) aynı `family_id`'deki tüm token'lar iptal edilir ve kullanıcının yeniden giriş yapması gerekir.
- **Sayfa yenilendiğinde:** Uygulama açılırken `/auth/refresh` çağrılır ve access token belleğe alınır.
- **Claim'ler:** `sub` (user id), `roles`, `perms` (izin kodları), `iat`, `exp`, `iss`. Kullanıcı banlandığında access token'ın kısa ömrü yeterlidir. Ek olarak refresh token'ları iptal edilir.
- JWT imza anahtarları ortam değişkeninden veya secret store'dan okunur. Repo'da anahtar bulunmaz.

### 7.2 Uç noktalar
`POST /auth/register` · `POST /auth/verify-email` · `POST /auth/resend-verification` · `POST /auth/login` · `POST /auth/refresh` · `POST /auth/logout` · `POST /auth/logout-all` · `POST /auth/forgot-password` · `POST /auth/reset-password` · `GET /me` · `PATCH /me` · `POST /me/change-password` · `POST /me/deletion` · `GET|POST|PUT|DELETE /me/addresses` · `GET /locations/cities[/{id}/districts]`

Ayrıntılar ve Faz 1 kararları: [docs/specs/F1-auth.md](specs/F1-auth.md).

### 7.3 Kurallar
- Şifreler `DelegatingPasswordEncoder` ile saklanır (varsayılan bcrypt). Bu sayede ileride algoritma değişirse geçiş kolay olur.
- Şifre politikası: en az 10 karakter. Ek olarak sık kullanılan şifrelerden oluşan küçük bir kara liste.
- **Kullanıcı keşfine karşı koruma:** Giriş ve şifre sıfırlama yanıtları, e-postanın kayıtlı olup olmadığını belli etmez.
- **Brute-force koruması:** Bucket4j ile IP ve e-posta başına rate limit. 5 başarısız denemeden sonra hesap 15 dakika kilitlenir.
- E-posta doğrulanmadan giriş yapılabilir, ama **sipariş verilemez**.
- İlk admin hesabı ortam değişkenlerinden (`BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD`) uygulama ilk açıldığında bir kez oluşturulur. Koda sabit yazılmaz.
- **Yetkilendirme izin bazlıdır:** `@PreAuthorize("hasAuthority('catalog:write')")`. `ADMIN` rolü tüm izinlere sahiptir. Yeni bir rol eklemek için sadece DB'ye satır eklemek gerekir.
- Admin işlemlerinin hepsi audit log'a yazılır.

### 7.4 CSRF ve CORS
- API, `Authorization: Bearer` başlığıyla çalışır. Cookie sadece `/api/v1/auth/*` yolunda gönderilir. Bu uçlar `SameSite=Strict` cookie ve ek bir `X-Requested-With` başlığı kontrolüyle korunur.
- CORS: Sadece tanımlı frontend origin'lerine izin verilir. `allowCredentials=true` yalnızca auth uçları için açılır.

---

## 8. Sepet, sipariş ve stok kuralları

### 8.1 Sepet
- **Misafir sepeti:** Zustand `persist` ile localStorage'da `{variantId, quantity}[]` olarak tutulur. Fiyat bilgisi saklanmaz.
- **Görüntüleme:** Sepet sayfası `POST /cart/preview` ile varyant listesini gönderir. Backend güncel fiyat, stok durumu ve uyarıları döner (`PRICE_CHANGED`, `OUT_OF_STOCK`, `QUANTITY_REDUCED`, `UNAVAILABLE`).
- **Girişte birleştirme:** Giriş başarılı olunca frontend `POST /cart/merge` çağırır. Her satır için kural: `qty = min(misafirQty + sunucuQty, stok, 10)`. Pasif veya silinmiş varyantlar düşülür ve kullanıcıya bildirilir. Ardından localStorage temizlenir.
- Satır başına en fazla 10 adet. Bu değer bir ayar olarak tutulur.

### 8.2 Sipariş durum makinesi
```
                    ┌──────────── EXPIRED (rezervasyon süresi doldu, stok iade)
                    │
PENDING_PAYMENT ────┼──► PAID ──► PREPARING ──► SHIPPED ──► DELIVERED
                    │      │          │                         │
                    │      └──────────┴──► CANCELLED            └──► REFUNDED (MVP'de admin ile manuel)
                    │                     (iyzico iptal/iade + stok iade)
                    └──── (başarısız ödeme denemesi durumu değiştirmez,
                           süre dolana kadar yeniden denenebilir)
```
- Geçişler `OrderStatus` enum'unda tanımlıdır (`canTransitionTo`). Geçersiz bir geçiş `409 ORDER_INVALID_TRANSITION` döner.
- Her geçiş `order_status_history` tablosuna yazılır ve bir event yayınlanır.

### 8.3 Checkout ve stok rezervasyonu
`POST /checkout` (`Idempotency-Key` başlığı zorunlu) tek bir transaction içinde şunları yapar:
1. Kullanıcının e-postası doğrulanmış mı, kontrol edilir.
2. Sepet okunur. Fiyatlar, KDV, kargo ücreti ve toplam **sunucuda yeniden hesaplanır**.
3. Yasal onaylar (ön bilgilendirme formu, mesafeli satış sözleşmesi) kontrol edilir ve versiyonlarıyla kaydedilir.
4. Her satır için **`variant_id` sırasına göre** (deadlock'u önlemek için) atomik stok düşümü yapılır:
   ```sql
   UPDATE shop.product_variants
      SET stock_quantity = stock_quantity - :qty, version = version + 1
    WHERE id = :id AND is_active AND stock_quantity >= :qty;
   ```
   Etkilenen satır sayısı 0 ise transaction geri alınır ve `409 CART_ITEM_OUT_OF_STOCK` döner.
5. Sipariş `PENDING_PAYMENT` durumunda, `reserved_until = now() + 15 dk` ile oluşturulur. Fiyatlar satırlara kopyalanır.
6. Sepet **temizlenmez**. Ödeme başarılı olunca temizlenir.

- **Süre aşımı işi:** `@Scheduled` bir iş, her dakika süresi dolmuş `PENDING_PAYMENT` siparişleri `EXPIRED` durumuna çeker ve stoğu iade eder. Birden fazla instance çalışırsa iş `SELECT ... FOR UPDATE SKIP LOCKED` ile güvenli hale getirilir.
- **Idempotency:** Aynı anahtar ve aynı istek gövdesi gelirse aynı sipariş döner. Aynı anahtar farklı bir gövdeyle gelirse `422` döner.
- Kullanıcı başına tek bekleyen sipariş olur; toplam, müşterinin gördüğünden farklıysa sipariş oluşmaz. Ayrıntı: F4 spec §5.1.

### 8.4 Fiyat ve vergi
- Fiyatlar KDV dahildir. KDV oranı **ürün bazında** (`products.tax_rate`) tutulur ve sipariş satırına kopyalanır. Gerçek oranlar bir mali müşavirle teyit edilmelidir. Sistem oranı sabit yazmaz.
- Kargo: Ara toplam `shipping.free_threshold` değerine eşit veya üstündeyse kargo 0, değilse `shipping.flat_fee`. İki değer de admin panelinden değiştirilebilir.
- Yuvarlama: `RoundingMode.HALF_UP`, 2 basamak. KDV tutarı satır bazında hesaplanıp toplanır.

### 8.5 Yasal gereklilikler (Türkiye)
Checkout'ta ön bilgilendirme formu ve mesafeli satış sözleşmesi gösterilir ve onaylatılır. Statik sayfalar: KVKK aydınlatma metni, çerez politikası, iade ve cayma koşulları, iletişim. Metinler versiyonlanır ve hangi versiyonun onaylandığı kaydedilir. *(Bu bir hukuki danışmanlık değildir. Gerçek satışa geçmeden önce metinler bir hukukçuya kontrol ettirilmelidir.)*

---

## 9. Ödeme: iyzico 3D Secure akışı

### 9.1 Neden direct 3DS API?
iyzico'nun iki entegrasyon yolu var:

| Seçenek | Artı | Eksi |
|---|---|---|
| **Checkout Form** (iyzico'nun barındırdığı form) | Kart verisi bizim sunucumuza hiç uğramaz, PCI yükü en az | Ödeme ekranı tasarımı iyzico'nun elinde |
| **Direct API + 3DS** (kendi kart formumuz) | Tamamen bize ait, gerçekçi bir ödeme ekranı. Portföy için daha etkileyici | Kart verisi backend'imizden geçer. Production'da PCI-DSS kapsamı genişler |

**Karar (ADR-0004):** Direct API + 3DS. Kart verisi **asla saklanmaz ve loglanmaz**, sadece iyzico'ya iletilir. `PaymentGateway` portu sayesinde gerçek satışa geçildiğinde Checkout Form adapter'ı eklenerek geçiş yapılabilir. Bu takas ADR'de açıkça yazılı olacak.

### 9.2 Port tanımı
```java
public interface PaymentGateway {
    ThreeDsInitResult initThreeDs(ThreeDsInitCommand cmd);      // kart, alıcı, sepet, callbackUrl
    PaymentResult completeThreeDs(ThreeDsCallback callback);   // imza doğrulama + auth
    CancelResult cancel(String providerPaymentId);              // aynı gün iptal
    RefundResult refund(String providerPaymentId, BigDecimal amount);
}
```
Implementasyonlar:
- `IyzicoPaymentGateway` (profil: `dev`, `prod`): **yalnızca iyzico sandbox, proje bittiğinde de** (kullanıcı kararı, ADR-0004). Başka bir iyzico adresiyle uygulama açılmaz
- `MockPaymentGateway` (profil: `local`, `test`, `e2e`): İnternet bağlantısı gerektirmez, iyzico'nun davranışını taklit eder. Belirli kart numaraları başarı, ret ve 3DS hatası senaryolarını tetikler. Kendi sahte 3DS sayfasını sunar.

### 9.3 Akış
> Ayrıntı ve hata durumları: F4 spec §5.3–§5.5. `auth`'tan önce sipariş kilitlenip süresi denetlenir; süresi dolduysa `auth` çağrılmaz.

```
Frontend                    Backend                         iyzico
   │ POST /orders/{id}/payments (kart bilgileri, Idempotency-Key)
   │──────────────────────────►│ sipariş PENDING_PAYMENT mı, süresi dolmamış mı?
   │                           │ payments: INITIATED (conversationId = orderNumber + deneme no)
   │                           │ POST /payment/3dsecure/initialize ──────────►│
   │                           │◄──────────── threeDSHtmlContent (base64) ────│
   │◄── { threeDsHtml }        │ payments: THREEDS_PENDING
   │ HTML'deki form okunur, aynı alanlarla banka/mock 3DS sayfasına gönderilir
   │  ── kullanıcı SMS kodunu girer ──►  banka sayfası tarayıcı üzerinden POST yapar:
   │                           │◄── POST /payments/iyzico/callback (status, paymentId, mdStatus, signature …)
   │                           │ imza doğrulanır, mdStatus == 1 mi?
   │                           │ POST /payment/3dsecure/auth ─────────────────►│
   │                           │◄──────────────────────────── sonuç ───────────│
   │                           │ payments: SUCCEEDED → OrderingApi → sipariş PAID, sepetten düşülür
   │◄── 303 → {FRONTEND}/odeme/sonuc?siparis=KV-2026-000123
   │ GET /orders/{number} ile sonuç gösterilir
```

### 9.4 Dikkat edilecek noktalar
- **Sepet tutarı tutarlılığı:** iyzico, sepet kalemlerinin toplamının `price` alanına eşit olmasını ister. Kargo ücreti ayrı bir sepet kalemi olarak eklenir. Toplamlar `BigDecimal` ile hesaplanır ve string olarak gönderilir.
- **Alıcı bilgileri:** iyzico, alıcı için kimlik numarası, IP ve adres gibi alanlar ister. Sandbox'ta test değerleri kullanılabilir. Gerçek satışta hangi alanların zorunlu olduğu ve nasıl toplanacağı ayrıca değerlendirilecek (açık karar, bkz. §18).
- **Callback güvenliği:** Callback'teki hiçbir değere doğrudan güvenilmez. İmza doğrulanır, `conversationId` DB'deki ödemeyle eşleştirilir, tutar ve para birimi karşılaştırılır. Aynı callback iki kez gelirse işlem idempotent olmalıdır (`THREEDS_PENDING` dışındaki bir durumdaysa tekrar işlenmez).
- **Callback URL ve lokal geliştirme:** Callback, kullanıcının tarayıcısı üzerinden yapılan bir POST'tur. Bu nedenle lokalde genellikle çalışır. iyzico HTTPS zorunlu tutarsa geçici bir tünel (cloudflared veya ngrok) kullanılır.
- **Test kartları:** iyzico dokümanındaki test kartları kullanılır. Gerçek kartlar sandbox'ta çalışmaz. Son kullanma tarihi ileri bir tarih, CVC rastgele olabilir. Hata üreten kartlarla ret senaryoları test edilir.
- **Loglama:** Kart numarası, CVC ve son kullanma tarihi hiçbir log'a, exception mesajına veya `raw_response` alanına yazılmaz. Bir log maskeleme filtresi ve bunu doğrulayan bir test eklenir.
- **İptal ve iade:** Admin bir siparişi iptal ettiğinde, ödeme aynı gün yapıldıysa `cancel`, sonraki günlerde yapıldıysa `refund` çağrılır. Sonuç `refunds` tablosuna yazılır; sipariş ancak iade kesinleşince kapanır. Ayrıntı: F5 spec §5.3.
- **Frontend kart formu:** Luhn kontrolü, kart markası tespiti (BIN ilk haneleri), maskeli giriş, son kullanma tarihi ve CVC doğrulaması yapılır. Kart verisi **hiçbir state'e kalıcı olarak yazılmaz** (persist edilmez) ve gönderimden sonra formdan temizlenir.

---

## 10. Frontend tasarımı

### 10.1 Teknoloji
| Amaç | Seçim |
|---|---|
| Build | Vite, React 19, TypeScript (`strict: true`, `noUncheckedIndexedAccess: true`) |
| Routing | React Router (data router, lazy route'lar) |
| Sunucu state'i | TanStack Query |
| İstemci state'i | Zustand (sepet `persist` ile, UI state'i) |
| API client | **orval** ile OpenAPI'den otomatik üretilir (TanStack Query hook'ları + tipler) |
| Formlar | React Hook Form + Zod |
| UI | Tailwind CSS + shadcn/ui |
| i18n | react-i18next (MVP'de sadece `tr.json`) |
| SEO | React 19'un `<title>`/`<meta>` desteği. SPA olduğu için SEO sınırlıdır (bkz. §17) |
| Test | Vitest, Testing Library, MSW (API taklidi), Playwright (E2E) |
| Kalite | ESLint (typescript-eslint, react-hooks, jsx-a11y), Prettier |

### 10.2 Klasör yapısı
```
frontend/src/
├── app/
│   ├── router.tsx               # tüm route'lar, lazy import'lar, guard'lar
│   ├── providers.tsx            # QueryClient, i18n, tema
│   └── layouts/                 # StoreLayout, AccountLayout, AdminLayout, AuthLayout
├── features/
│   ├── auth/                    # login, register, verify, forgot/reset, auth store, refresh mantığı
│   ├── catalog/                 # ürün listesi, filtreler, ürün detayı, arama
│   ├── cart/                    # sepet store, mini sepet, sepet sayfası, merge
│   ├── checkout/                # adres, özet, yasal onaylar, kart formu, 3DS, sonuç
│   ├── account/                 # profil, adresler, siparişlerim, favoriler
│   └── admin/
│       ├── dashboard/
│       ├── products/  categories/  orders/  users/  audit/  settings/
├── shared/
│   ├── api/                     # orval çıktısı (generated/, elle düzenlenmez) + http client
│   ├── ui/                      # shadcn bileşenleri ve ortak bileşenler
│   ├── lib/                     # money formatı, tarih formatı, luhn, yardımcılar
│   └── hooks/
├── i18n/
│   └── locales/tr.json          # + en.json (sonraki faz)
└── main.tsx
```
**Kural:** Bir `features/x` klasörü başka bir feature'ın içini import etmez. Ortak olan her şey `shared/` altına taşınır. Bu kural ESLint ile (`import/no-restricted-paths`) zorlanır.

### 10.3 Sayfalar
**Vitrin:** `/` · `/kategori/:slug` · `/urun/:slug` · `/arama?q=` · `/sepet` · `/hakkimizda` · `/sss` · `/kvkk` · `/mesafeli-satis` · `/iade-kosullari` · `/iletisim`
**Kimlik:** `/giris` · `/kayit` · `/eposta-dogrula` · `/sifremi-unuttum` · `/sifre-sifirla`
**Checkout (giriş zorunlu):** `/odeme/adres` → `/odeme/ozet` → `/odeme/kart` → (3DS) → `/odeme/sonuc`
**Hesabım:** `/hesabim` · `/hesabim/adresler` · `/hesabim/siparisler` · `/hesabim/siparisler/:no` · `/hesabim/favoriler`
**Admin (`dashboard:read` izni gerekir, lazy-load):** `/admin` · `/admin/urunler` · `/admin/urunler/yeni` · `/admin/urunler/:id` · `/admin/kategoriler` · `/admin/siparisler` · `/admin/siparisler/:no` · `/admin/uyeler` · `/admin/uyeler/:id` · `/admin/islem-kayitlari` · `/admin/ayarlar`

> URL'ler Türkçe. İngilizce desteği geldiğinde `/en/...` öneki ve çeviri tablolarındaki slug'lar kullanılacak.

### 10.4 Auth istemci mantığı
- Access token bir Zustand store'da (persist **edilmeden**) bellekte tutulur.
- HTTP katmanında 401 yanıtı gelirse **tek bir** refresh isteği yapılır (single-flight; eşzamanlı istekler bu isteği bekler) ve orijinal istek tekrarlanır. Refresh de başarısız olursa çıkış yapılır.
- Route guard'ları: `RequireAuth` ve `RequirePermission(perm)`. **Asıl yetki kontrolü her zaman backend'dedir.** Guard'lar yalnızca kullanıcı deneyimi içindir.

### 10.5 Admin dashboard metrikleri
Bugün ve son 7 / 30 günün ciro ve sipariş sayısı, durumlara göre sipariş dağılımı, ortalama sepet tutarı, en çok satan 5 ürün, düşük stok listesi, son 10 sipariş, son 30 günün günlük ciro grafiği. Sorgular verinin sahibi olan modüldedir, `admin` birleştirir. Tanımlar: F5 spec §5.6.

---

## 11. API sözleşmesi ve konvansiyonlar

- Temel yol: `/api/v1`. Kaynak adları İngilizce ve çoğul: `/products`, `/orders`.
- Admin uçları ayrı bir önek altındadır: `/api/v1/admin/...` (güvenlik kuralı tek yerden yazılır).
- **Sayfalama:** `?page=0&size=20&sort=price,asc`. Yanıt biçimi: `{ content: [...], page: { number, size, totalElements, totalPages } }`.
- **Tarihler:** ISO-8601, UTC. Gösterim frontend'de `Europe/Istanbul` saat dilimiyle yapılır.
- **Para:** JSON'da string olarak gönderilir (`"349.90"`). Hassasiyet kaybını önler. Frontend `Intl.NumberFormat('tr-TR', {style:'currency', currency:'TRY'})` ile gösterir.
- **Hata:** `ProblemDetail` ve `code` alanı (bkz. §5.4).
- **Idempotency:** `POST /checkout` ve `POST /orders/{number}/payments` uçlarında `Idempotency-Key` başlığı zorunlu.
- **Sözleşme akışı:** Backend DTO'ları ve controller imzaları yazılır → springdoc `openapi.json` üretir → `npm run api:generate` (orval) frontend client'ını üretir. CI, üretilen client ile repo'daki client arasında fark varsa build'i kırar (bkz. §14).
- **DTO'lar** Java `record` olarak yazılır. Entity'ler asla doğrudan API'den dönmez.

---

## 12. Güvenlik kontrol listesi

Faz 6.5'te denetlendi (2026-12-19); kanıtlar `docs/specs/F6-hardening-test-matrix.md` §2'de. İşaretli bir maddenin "Faz 7" notu, yayınla birlikte yapılacak kısmıdır.

- [x] Gizli bilgiler (secret) sadece ortam değişkeninde. `.env` dosyaları gitignore'da. `.env.example` güncel. Claude Code'un `.env` okuması deny kuralıyla engelli
- [x] JWT özel anahtarı, iyzico anahtarları, Supabase secret key ve DB şifresi yalnızca backend ortamında
- [x] Supabase: `shop` şeması Data API'ye kapalı, RLS açık, policy yok (Faz 7: `anon` ve `authenticated` için `REVOKE`, Data API ayarı)
- [x] Şifreler bcrypt ile hash'leniyor. Token'ların sadece hash'leri saklanıyor
- [x] Rate limit: login, register, forgot-password, ödeme uçları (Faz 7: proxy arkasında gerçek istemci IP'si)
- [x] Hesap kilitleme ve kullanıcı keşfine (user enumeration) karşı koruma
- [x] CORS allowlist. Cookie `httpOnly`, `Secure`, `SameSite=Strict` (Faz 7: prod adresleri)
- [x] Tüm girdiler Bean Validation ile doğrulanıyor. Sorgular parametreli (JPA). Native SQL'e kullanıcı girdisi birleştirilmiyor, yalnızca sabit parçalar birleşir
- [x] Ürün açıklaması markdown olarak tutuluyor ve sanitize edilerek render ediliyor. `dangerouslySetInnerHTML` kullanılmıyor; 3DS HTML'inden yalnızca form alanları okunuyor (F6 spec §6.1)
- [x] Görsel yükleme: boyut sınırı (5 MB), içerik tipi kontrolü (magic bytes), dosya adı sunucuda üretiliyor (Faz 7: EXIF temizliği)
- [x] Kart verisi saklanmıyor ve loglanmıyor (bunu doğrulayan test var)
- [x] Admin uçları izin bazlı korunuyor. Her admin işlemi audit log'a yazılıyor
- [x] Başka kullanıcının kaynağına erişim (IDOR) testleri: başka birinin siparişi veya adresi → 404
- [x] Güvenlik başlıkları: API'de CSP, X-Content-Type-Options, Referrer-Policy; frontend'de CSP ve Referrer-Policy meta etiketiyle (Faz 7: HSTS, frontend host'unda `frame-ancestors` ve X-Content-Type-Options)
- [x] Dependabot ve `npm audit` CI'da (Faz 7: backend CVE taraması)
- [x] Actuator uçları dışarıya kapalı (sadece `health` açık)

---

## 13. Test stratejisi

| Seviye | Araç | Ne test edilir | Hedef |
|---|---|---|---|
| Birim (domain) | JUnit, AssertJ | Fiyat ve KDV hesabı, kargo kuralı, durum makinesi geçişleri, sepet birleştirme, Luhn | Kritik domain kodunda yüksek kapsam (≈%90) |
| Entegrasyon | Spring Boot Test, Testcontainers (Postgres) | Repository'ler, migration'lar, controller'lar (güvenlik dahil), transaction davranışı | Her uç için başarı, yetkisiz, validasyon hatası ve iş kuralı hatası senaryoları |
| Eşzamanlılık | Testcontainers, `ExecutorService` | Son 1 ürünü 10 eşzamanlı checkout isteği → sadece 1'i başarılı olmalı | Zorunlu (F4) |
| Mimari | Spring Modulith `verify()`, ArchUnit | Modül sınırları, katman kuralları (controller → repository doğrudan erişim yok) | Her build'de |
| Dış servis | WireMock | iyzico yanıtları: başarı, ret, zaman aşımı, imza hatası | Ödeme modülü |
| Frontend birim/bileşen | Vitest, Testing Library, MSW | Formlar, sepet store'u, guard'lar, kart formu | Kritik akışlar |
| E2E | Playwright (`e2e` profili, MockPaymentGateway) | Kayıt → doğrulama → ürün ekleme → giriş → sepet birleştirme → checkout → 3DS → sonuç. Admin: ürün ekle → vitrinde gör | Her PR'da (F6 spec §4) |
| Manuel / sandbox | iyzico sandbox | Gerçek 3DS sayfası ve test kartlarıyla uçtan uca akış | Her ödeme değişikliğinden sonra |

**Kural:** Bir hata düzeltilmeden önce, o hatayı yakalayan bir test yazılır.

---

## 14. Ortamlar, CI ve Git akışı

### 14.1 Ortamlar
| Ortam | Veritabanı | Ödeme | E-posta | Depolama |
|---|---|---|---|---|
| `local` | Docker Postgres | MockPaymentGateway | Mailpit | LocalFileStorage |
| `test` (CI) | Testcontainers | Mock / WireMock | Bellek içi | Bellek içi |
| `dev` | Supabase dev projesi | iyzico sandbox | Mailpit veya SMTP | Supabase Storage |
| `prod` (sonra) | Ayrı Supabase projesi | iyzico sandbox (portföy) | SMTP sağlayıcı | Supabase Storage |

### 14.2 CI (GitHub Actions)
Her PR'da paralel çalışan job'lar:
1. **backend:** `./mvnw -B verify` (Spotless kontrolü, testler, Testcontainers, Modulith/ArchUnit)
2. **frontend:** `npm ci && npm run lint && npm run typecheck && npm run test && npm run build`
3. **api-contract:** Backend ayağa kaldırılır → `openapi.json` üretilir → orval çalıştırılır → `git diff --exit-code frontend/src/shared/api/generated`
4. **e2e:** Docker Compose + Playwright, üretim derlemesine karşı (F6 spec §4)

`main` korumalıdır: PR ve yeşil CI zorunludur.

### 14.3 Git akışı
- Trunk-based geliştirme: kısa ömürlü branch'ler, örneğin `feat/F2-catalog-api`, `fix/F3-cart-merge-limit`.
- **Conventional Commits** (İngilizce): `feat(catalog): add variant stock endpoint`
- Her PR **dikey bir dilim** olmalı: küçük, incelenebilir, kendi testleriyle birlikte. Yaklaşık üst sınır 400 satır değişiklik.
- Merge stratejisi: squash merge.
- PR şablonunda şunlar yer alır: ilgili spec, test kanıtı, ekran görüntüsü (UI değişikliği varsa), migration var mı, güvenlik etkisi var mı.

---

## 15. Yol haritası (fazlar ve iş paketleri)

> Boyut: **S** (yarım gün veya daha az), **M** (1–2 gün), **L** (3 gün veya daha fazla). Süreler tek geliştirici ve Claude Code için kabaca tahmindir.
> **Paralel:** Aynı fazdaki diğer paketlerle aynı anda yürütülebilir mi?
> **Agent:** Önerilen subagent (bkz. §16.4). "Ana oturum" = koordinasyonu yaptığın ana Claude Code oturumu.

### Faz 0 — Temel ve iskelet
**Amaç:** Tek komutla çalışan, CI'ı yeşil, AI çalışma düzeni kurulmuş boş bir proje.
**Çalışma şekli:** **Sıralı, tek oturum.** Temel kararlar tutarlı olmalı, burada paralelleşme yapılmaz.

| ID | İş | Boyut | Paralel | Agent |
|---|---|---|---|---|
| 0.1 | Repo, monorepo düzeni, `.gitignore`, `.editorconfig`, README iskeleti, `docs/` klasörü, bu planın `docs/PLAN.md` olarak eklenmesi | S | — | Ana oturum |
| 0.2 | ADR 0001–0009, `glossary.md`, `api-conventions.md` | S | — | Ana oturum |
| 0.3 | Backend iskeleti: Boot 4.1, Java 25, modül paketleri, Spotless, Actuator, springdoc, `ProblemDetail` handler, profiller | M | — | backend-dev |
| 0.4 | `docker-compose.yml` (postgres, mailpit), Flyway `V1__baseline.sql` (`shop` şeması), Testcontainers temel test sınıfı, Modulith ve ArchUnit testleri | M | — | backend-dev |
| 0.5 | Frontend iskeleti: Vite, strict TS, ESLint/Prettier, Tailwind ve shadcn kurulumu, router ve layout'lar, TanStack Query, i18n, orval yapılandırması, health sayfası | M | 0.3 ile paralel | frontend-dev |
| 0.6 | CI iş akışı (3 job), Dependabot, PR şablonu | S | — | Ana oturum |
| 0.7 | Claude Code altyapısı: `CLAUDE.md`, `.claude/rules`, `agents`, `skills`, `settings.json` ve hook'lar (§19 şablonları) | S | — | Ana oturum |
| 0.8 | Supabase dev projesi, session pooler bağlantısı, `shop` şemasının Data API'ye kapatılması. iyzico sandbox hesabı ve anahtarların `.env`'e eklenmesi | S | — | **Sen (manuel)** |

**Bitti sayılması için:** `docker compose up` + `./mvnw spring-boot:run` + `npm run dev` ile frontend'deki health sayfası backend'den "UP" bilgisini alıyor. CI yeşil. `dev` profili Supabase'e bağlanıp migration'ı çalıştırıyor.

### Faz 1 — Kimlik ve yetki
**Çalışma şekli:** Önce backend (güvenlik çekirdeği tek elden yazılmalı), ardından frontend ve testler paralel.

| ID | İş | Boyut | Paralel | Agent |
|---|---|---|---|---|
| 1.0 | Spec: `docs/specs/F1-auth.md` | S | — | Ana oturum (mülakat) |
| 1.1 | Migration'lar: users, roles, permissions, tokens, addresses. Rol ve izin seed'i | S | — | backend-dev |
| 1.2 | SecurityConfig, JWT encoder/decoder, register/login/refresh/logout, refresh rotasyonu ve yeniden kullanım tespiti | L | — | backend-dev |
| 1.3 | E-posta doğrulama ve şifre sıfırlama, notification modülü ve Mailpit | M | 1.4 ile paralel | backend-dev |
| 1.4 | Rate limit, hesap kilitleme, ilk admin hesabının oluşturulması | S | 1.3 ile paralel | backend-dev |
| 1.5 | `/me` ve adres CRUD | S | — | backend-dev |
| 1.6 | Frontend: auth sayfaları, auth store, 401 → refresh (single-flight), guard'lar | M | 1.7 ile paralel (sözleşme hazır olunca) | frontend-dev |
| 1.7 | Frontend: Hesabım → profil, şifre değiştirme, adresler | M | 1.6 ile paralel | frontend-dev |
| 1.8 | Testler: token rotasyonu, kilitleme, IDOR, izinler | M | 1.6/1.7 ile paralel | test-engineer |
| 1.9 | **Güvenlik incelemesi** (zorunlu kapı) | S | — | security-reviewer |

**Bitti sayılması için:** Kayıt → e-posta doğrulama → giriş → sayfa yenilendiğinde oturum devam ediyor → çıkış akışı çalışıyor. Admin olmayan kullanıcı `/api/v1/admin/**` uçlarından 403 alıyor. security-reviewer'ın kritik bulgusu kalmadı.

### Faz 2 — Katalog
**Çalışma şekli:** Sözleşme (DTO'lar ve OpenAPI) belirlendikten sonra **3 paralel iş kolu**: backend, vitrin ve admin ürün yönetimi. Agent teams için ilk uygun faz.

| ID | İş | Boyut | Paralel | Agent |
|---|---|---|---|---|
| 2.0 | Spec: `F2-catalog.md` (filtreler, sıralama, arama davranışı, ürün tipine özel alanlar) | S | — | Ana oturum |
| 2.1 | Migration'lar: kategori, ürün, varyant, görsel, çeviri tabloları, arama vektörü ve indeksler | M | — | backend-dev |
| 2.2 | **Sözleşme:** Public ve admin catalog DTO'ları ile controller imzaları (gövdesiz), OpenAPI çıktısı, orval ile client üretimi | S | — | backend-dev |
| 2.3 | Backend: listeleme (filtre, sıralama, sayfalama), detay, arama (FTS ve trigram), admin CRUD, stok güncelleme | L | 2.4/2.5 ile paralel | backend-dev |
| 2.4 | Storage modülü: FileStorage portu, Local ve Supabase adapter'ları, görsel yükleme | M | 2.3 ile paralel | backend-dev (2. örnek) |
| 2.5 | Vitrin: ana sayfa, kategori sayfası, filtreler, ürün detayı, varyant seçimi, arama | L | 2.3 ile paralel | frontend-dev |
| 2.6 | Admin: ürün listesi ve formu (varyantlar, görseller, çeviri alanları), kategori yönetimi | L | 2.5 ile paralel (farklı klasör) | frontend-dev (2. örnek) |
| 2.7 | Seed: gerçekçi bal, polen ve propolis kataloğu (local profili) | S | Paralel | Herhangi biri (haiku yeterli) |
| 2.8 | Testler, ardından spec'e göre inceleme | M | — | test-engineer, spec-reviewer |

**Bitti sayılması için:** Admin bir ürün ekliyor (görsel ve 3 varyantla) ve ürün vitrinde görünüyor. Arama "kestne" gibi yazım hatalarında da sonuç buluyor. Listeleme sayfasında N+1 sorgu yok (sorgu sayısını kontrol eden test var).

### Faz 3 — Sepet ve favoriler
| ID | İş | Boyut | Paralel | Agent |
|---|---|---|---|---|
| 3.0 | Spec: `F3-cart.md` (birleştirme kuralı, limitler, uyarı kodları) | S | — | Ana oturum |
| 3.1 | Backend: preview, sunucu sepeti CRUD, merge, favoriler | M | 3.2 ile paralel (sözleşmeden sonra) | backend-dev |
| 3.2 | Frontend: misafir sepeti store'u, mini sepet, sepet sayfası, girişte birleştirme, favoriler | M | 3.1 ile paralel | frontend-dev |
| 3.3 | Testler: birleştirme kenar durumları (stok, limit, pasif varyant) | S | — | test-engineer |

**Bitti sayılması için:** Misafir olarak 2 ürün eklenip giriş yapıldığında, hesapta zaten bulunan sepetle kurallara uygun şekilde birleşiyor. Fiyat değiştiğinde sepette uyarı görünüyor.

### Faz 4 — Checkout, sipariş ve ödeme
**Çalışma şekli:** En riskli faz. **Ödeme ve stok kodu tek elden yazılır.** Paketler sırayla gider, paralel çalışma yok (kullanıcı kararı).

| ID | İş | Boyut | Paralel | Agent |
|---|---|---|---|---|
| 4.0 | Spec: `F4-checkout-payment.md` ve ADR-0004/0005'in son hali | M | — | Ana oturum (Opus, plan mode) |
| 4.1 | Modül arayüzleri: `IdentityApi`, `CartApi`, `CatalogApi` ekleri; sepette kendi rezervasyonunun hesaba katılması | M | — | Ana oturum |
| 4.2 | `V10`, ordering: checkout, siparişler, stok rezervasyonu, durum makinesi, süre aşımı işi, eşzamanlılık testleri | L | — | Ana oturum |
| 4.3a | `V11`, payment: port, mock (sahte 3DS sayfasıyla), callback, mutabakat işi | L | — | Ana oturum |
| 4.3b | iyzico adapter'ı: kimlik başlığı, imza doğrulama, hata eşlemesi | M | — | Ana oturum |
| 4.4 | Sipariş onay e-postası, event kayıt defteri | S | — | backend-dev |
| 4.5a | Frontend: checkout adımları, yasal onaylar, kart formu, 3DS, sonuç sayfası | L | — | frontend-dev |
| 4.5b | Frontend: Siparişlerim ve sipariş detayı | M | — | frontend-dev |
| 4.6 | Kalan testler ve kapsam matrisi; kart verisinin log'lara ve tablolara düşmediğini doğrulayan test | M | — | test-engineer |
| 4.7 | Sandbox ile manuel uçtan uca test (test kartları, ret senaryoları) | S | — | **Sen** |
| 4.8 | **Güvenlik incelemesi** (zorunlu kapı) | M | — | security-reviewer |

**Bitti sayılması için:** Sandbox'ta 3DS ile başarılı bir sipariş tamamlanıyor. Ret kartıyla sipariş `PENDING_PAYMENT` durumunda kalıyor ve ödeme yeniden denenebiliyor. 15 dakika sonra sipariş `EXPIRED` oluyor ve stok geri dönüyor. Eşzamanlılık testi geçiyor.

### Faz 5 — Admin paneli
**Çalışma şekli:** Paketler sırayla yapılır, paralel değil (kullanıcı kararı). Kayıt altyapısı önce gelir ki sonraki paketler ona yazabilsin. Ayrıntı: [docs/specs/F5-admin.md](specs/F5-admin.md) §12.

| ID | İş | Boyut | Agent |
|---|---|---|---|
| 5.0 | Spec: `F5-admin.md` | S | Ana oturum |
| 5.4a | Audit altyapısı, katalog işlemlerinin kaydı | S | backend-dev |
| 5.1a | Sipariş yönetimi backend: liste ve filtreler, detay, durum geçişleri, kargo bilgisi, e-postalar | M | backend-dev |
| 5.1b | İptal ve iade (mock, iyzico) | L | Ana oturum |
| 5.1c | Frontend: sol menü, sipariş sayfaları, müşteri sipariş detayı | M | frontend-dev |
| 5.2 | Üye yönetimi: liste, detay (siparişleriyle), engelleme, admin rolü | M | backend-dev + frontend-dev |
| 5.3 | Dashboard: metrik sorguları ve grafik | M | backend-dev + frontend-dev |
| 5.4b | Audit log görüntüleyici, tüm admin işlemlerini kapsadığının testi | S | backend-dev + frontend-dev |
| 5.5 | Mağaza ayarları (kargo ücreti ve eşik), vitrindeki eşik yazıları | S | backend-dev + frontend-dev |
| 5.6 | Testler, spec ve güvenlik incelemesi, sandbox'ta elle iade | M | test-engineer, spec-reviewer, security-reviewer |

**Bitti sayılması için:** Admin bir siparişi `SHIPPED` durumuna geçiriyor, müşteri bunu Hesabım sayfasında görüyor. İptal edilen siparişin iadesi sandbox'ta görünüyor. Her admin işlemi audit log'da listeleniyor.

### Faz 6 — Sağlamlaştırma
**Çalışma şekli:** Paketler sırayla yapılır. E2E önce gelir ki sonraki paketlerin bir şeyi bozup bozmadığı görülsün. Ayrıntı: [docs/specs/F6-hardening.md](specs/F6-hardening.md).

| ID | İş | Boyut | Agent |
|---|---|---|---|
| 6.0 | Spec: `F6-hardening.md` | S | Ana oturum |
| 6.1 | Playwright E2E kritik akışları ve CI'a eklenmesi | M | test-engineer |
| 6.2a | Backend performansı: N+1 testleri, indeks kontrolü, katalog için HTTP cache başlıkları | M | backend-dev |
| 6.2b | Frontend paketinin küçültülmesi ve CI'da boyut sınırı | S | frontend-dev |
| 6.3a | 3DS formunun güvenli gönderimi, CSP, API güvenlik başlıkları, sandbox'ta elle deneme | M | Ana oturum |
| 6.3b | Hata sayfaları (404/500) ve bilgi sayfaları (hakkımızda, SSS, iletişim, iade, KVKK) | S | frontend-dev |
| 6.3c | Erişilebilirlik (a11y) taraması ve düzeltmeleri | M | frontend-dev |
| 6.4 | Gözlemlenebilirlik: istek kimliği, istek logu, health check'ler | S | backend-dev |
| 6.5 | Genel güvenlik incelemesi (tek inceleyici), §12 kontrol listesinin kapatılması | S | security-reviewer |
| 6.6 | README (İngilizce ve Türkçe), mimari doküman, demo verisi ve ekran görüntüleri | M | Ana oturum |

**Bitti sayılması için:** E2E akışları her PR'da üretim derlemesine karşı geçiyor. 3DS ödemesi CSP açıkken sandbox'ta tamamlanıyor. §12'nin her maddesi işaretli ya da Faz 7'ye bırakıldığı yazılı. README'yi izleyen biri projeyi çalıştırabiliyor.

### Faz 7 — Yayın *(deploy kararından sonra)*
Platform seçimi (bkz. §18), backend Dockerfile (çok aşamalı build, root olmayan kullanıcı), prod profili, Supabase prod projesi, alan adı ve HTTPS, yedekleme, izleme.

### Faz 8 — Sonraki özellikler
İngilizce dil desteği (`en.json`, `en` çeviri satırları, `/en` route'ları, dil seçici) · kupon ve kampanyalar · ürün yorumları ve puanlama · "stoğa gelince haber ver" · lot/parti takibi ve analiz raporlarının partiye bağlanması · ek admin rolleri.

---

## 16. Claude Code ile çalışma modeli

### 16.1 Temel ilkeler
1. **Önce spec, sonra kod.** Her özellik `docs/specs/` altında kabul kriterleri olan bir dokümanla başlar. Spec, hem uygulamayı yapan hem de inceleyen agent'ın referansıdır.
2. **Önce sözleşme, sonra paralel çalışma.** Backend ve frontend'in aynı anda yazılabilmesinin tek güvenli yolu, önce DTO'ları ve OpenAPI'yi sabitlemektir.
3. **Her işin bir doğrulama komutu vardır.** Claude kendi işini kontrol edebilmeli: test, typecheck, lint. Bu komutlar `CLAUDE.md`'de bulunur ve kritik olanlar hook ile zorlanır.
4. **Kuralın türüne göre yer seçilir:**
   - Tercihler ve konvansiyonlar → `CLAUDE.md` veya `.claude/rules/` (model bunları büyük olasılıkla uygular, ama garanti değildir)
   - İstisnası olmayan kurallar → hook veya `permissions.deny` (Claude Code bunları her seferinde uygular)
5. **Yazan ve inceleyen farklı olmalı.** Kodu yazan oturumun gerekçelerini görmemiş bir inceleyici daha çok hata yakalar.
6. **Küçük dikey dilimler.** Her PR kendi başına çalışan ve test edilen bir parçadır. AI'ya devasa görevler verilmez.
7. **İnsan kontrol noktaları zorunlu.** Migration'lar, güvenlik yapılandırması, ödeme kodu ve yeni bağımlılıklar merge'den önce **senin tarafından** okunur.

### 16.2 Özellik başına standart döngü
```
 ┌──────────────┐   ┌──────────────┐   ┌───────────────┐   ┌──────────────────┐   ┌──────────────┐   ┌───────────┐
 │ 1. SPEC      │──►│ 2. PLAN      │──►│ 3. SÖZLEŞME   │──►│ 4. UYGULAMA      │──►│ 5. DOĞRULAMA │──►│ 6. PR     │
 │ mülakat →    │   │ plan mode,   │   │ DTO + OpenAPI │   │ subagent'lar /   │   │ test + spec  │   │ CI + senin│
 │ docs/specs/  │   │ onay         │   │ + orval       │   │ agent team       │   │ incelemesi + │   │ okuman +  │
 │              │   │              │   │               │   │ (worktree)       │   │ güvenlik     │   │ merge     │
 └──────────────┘   └──────────────┘   └───────────────┘   └──────────────────┘   └──────────────┘   └───────────┘
        ▲                                                                                                │
        └──────────────────────── /clear · ADR ve docs güncellenir · sonraki özellik ◄───────────────────┘
```

**1. Spec (yeni ve temiz bir oturum):**
```
docs/PLAN.md'deki Faz 2 (Katalog) için beni mülakat et. Netleşmemiş noktaları
(filtreler, sıralama, arama davranışı, ürün tipine özel alanlar, admin form
alanları, kenar durumları) çoktan seçmeli sorularla sor. Yeterince netleşince
docs/specs/F2-catalog.md dosyasını yaz: amaç, kapsam dışı olanlar, API uçları,
kabul kriterleri (Given/When/Then), kenar durumları, test listesi.
```

**2. Plan (yeni oturum, plan mode):**
```
docs/specs/F2-catalog.md'yi uygulamak için bir plan çıkar. Hangi dosyalar
oluşturulacak veya değişecek, migration içeriği, iş paketleri ve aralarındaki
bağımlılıklar, hangi paketlerin paralel yapılabileceği. Kod yazma.
```

**3. Sözleşme:**
```
Spec'e göre catalog modülünün request/response DTO'larını ve controller
imzalarını yaz. Metot gövdeleri şimdilik UnsupportedOperationException fırlatsın.
OpenAPI'yi üret, `npm run api:generate` ile frontend client'ını yenile,
derlemenin geçtiğini doğrula ve commit et.
```

**4. Uygulama:** Paralellik seçeneği için bkz. §16.3.

**5. Doğrulama:**
```
spec-reviewer subagent'ı ile bu branch'teki diff'i docs/specs/F2-catalog.md ile
karşılaştır. Her kabul kriteri uygulanmış mı ve testi var mı? Doğruluğu
etkileyen eksikleri raporla, stil yorumlarını atla.
```
Ek olarak `/code-review` komutu diff'i, konuşmayı hiç görmemiş yeni bir subagent'a inceletir. F1, F4 ve ödeme/güvenlik dokunan her PR'da `security-reviewer` de çalıştırılır.

**6. PR:** CI yeşil, PR şablonu dolu, sen diff'i okudun. Merge edildikten sonra `/clear` ile oturum temizlenir.

### 16.3 Paralelleştirme seçenekleri: hangisi ne zaman?

| Yöntem | Nasıl | Ne zaman | Maliyet |
|---|---|---|---|
| **Tek oturum** | Normal kullanım | Faz 0, sıralı işler, aynı dosyalara dokunan işler, ödeme ve güvenlik çekirdeği | En düşük |
| **Subagent'lar** (`.claude/agents/`) | Ana oturum iş dağıtır, sonuç ana oturuma özetlenir. `isolation: worktree` ile her biri ayrı bir checkout'ta çalışır | **Varsayılan yöntem.** Test yazdırma, inceleme, keşif, birbirinden bağımsız küçük paketler | Düşük–orta |
| **Paralel oturumlar ve worktree** (`claude -w <ad>`) | Sen birden fazla oturum açarsın, her biri kendi worktree'sinde çalışır. Masaüstü uygulamasında yan yana görülebilir | Uzun süren, birbirinden tamamen bağımsız iş kolları (ör. F5'te dashboard ve üye yönetimi) | Orta, koordinasyon sende |
| **Agent teams** (deneysel) | Bir lider oturum ekip üyelerini başlatır. Üyeler ortak bir görev listesi üzerinden çalışır ve birbirine doğrudan mesaj atabilir | Sözleşmesi belli, katmanlar arası özellikler (F2, F3, F5). Paralel inceleme | **Yüksek.** Her üye ayrı bir Claude örneği |

**Agent teams kullanım notları:**
- Deneysel bir özellik ve varsayılan olarak kapalı. `settings.json` içinde `env.CLAUDE_CODE_EXPERIMENTAL_AGENT_TEAMS = "1"` ile açılır. Açıkken Claude'un adlandırdığı subagent'lar da takım üyesi olarak başlayabilir. Bu yüzden sadece ekip kullanacağın oturumlarda açık tut.
- **3 ekip üyesiyle başla.** Belgelere göre çoğu iş için 3–5 üye önerilir. Üye başına 5–6 görev iyi bir dengedir.
- **Dosya sahipliği net olmalı.** İki üye aynı dosyayı düzenlerse birbirinin işinin üzerine yazar. Her üyeye klasör bazında sorumluluk ver.
- Ekip üyeleri liderin konuşma geçmişini **görmez**. `CLAUDE.md`, MCP ve skill'leri otomatik yükler, ama görev bağlamı başlatma isteminde verilmelidir. Spec dosyasının yolunu her zaman ver.
- Kalite kapıları için `TaskCompleted` ve `TeammateIdle` hook'ları kullanılabilir. Örneğin testler geçmeden bir görev "tamamlandı" olarak işaretlenemez.
- Ekip üyelerinin izin istekleri lider oturumda görünür. Sık kullanılan komutları (`./mvnw *`, `npm *`) önceden izinli hale getir.

**Örnek: F2 için agent team başlatma istemi (sözleşme commit edildikten sonra):**
```
Agent team kur. Spec: docs/specs/F2-catalog.md. Sözleşme (DTO'lar ve üretilmiş
client) zaten commit edildi, DTO'ları değiştirme. Değişiklik gerekirse önce
bana sor.

Üyeler:
1. "api" (backend-dev tipinde): Sadece backend/src/main/java/com/kovan/shop/catalog/
   ve storage/ altında çalışır. Controller gövdelerini, servisleri,
   repository'leri ve arama sorgusunu yazar.
2. "storefront" (frontend-dev tipinde): Sadece frontend/src/features/catalog/
   altında çalışır. Vitrin sayfalarını yazar, geliştirirken MSW ile mock'lar.
3. "admin-ui" (frontend-dev tipinde): Sadece frontend/src/features/admin/products/
   ve admin/categories/ altında çalışır.

Kurallar: Her üye kendi klasörünün dışına dokunmaz. Ortak bir bileşen gerekirse
lidere mesaj atar, shared/ klasörünü lider düzenler. Her görev testleri yeşil
olmadan tamamlanmış sayılmaz. Bitince ben test-engineer ve spec-reviewer'ı
ayrıca çalıştıracağım.
```

### 16.4 Subagent kadrosu (`.claude/agents/`)

| Agent | Sorumluluk | Araçlar | Model önerisi |
|---|---|---|---|
| `backend-dev` | Spring Boot özelliklerini konvansiyonlara uygun yazar. Testlerini de yazar ve `./mvnw verify` çalıştırır | Tümü | inherit (ana oturumun modeli) |
| `frontend-dev` | React özelliklerini yazar. Üretilmiş API client'ını kullanır, elle tip yazmaz | Tümü | inherit |
| `test-engineer` | Spec'teki kabul kriterlerinden test yazar. Kodu yazan agent değildir, gözü taze | Tümü | inherit |
| `spec-reviewer` | Diff'i spec ile karşılaştırır, eksikleri raporlar, **düzenleme yapamaz** | Read, Grep, Glob, Bash (sadece git diff/log) | Güçlü model (opus) |
| `security-reviewer` | Auth, ödeme, IDOR, girdi doğrulama, gizli bilgi sızıntısı, OWASP Top 10 kontrolü. **Düzenleme yapamaz** | Read, Grep, Glob | Güçlü model (opus) |

- Seed verisi veya doküman düzeltmesi gibi rutin işler daha ucuz bir modelle (haiku) yapılabilir.
- İnceleyicilerin araçları **kısıtlanır**. Kısıtlama Claude Code tarafından uygulandığı için, inceleyicinin istemesine rağmen dosya değiştirmesi mümkün olmaz.
- Agent tanımlarının `description` alanı kısa tutulur. Ayrıntılar dosyanın gövdesine yazılır, gövde sadece agent çalıştığında yüklenir.
- Şablonlar için bkz. §19.2.

### 16.5 Skill'ler (`.claude/skills/`)
Tekrar eden prosedürler skill olarak yazılır. Skill'ler, `CLAUDE.md`'nin aksine sadece ilgili görevde yüklenir.

| Skill | İçerik | Kim başlatır |
|---|---|---|
| `new-migration` | Migration numarasını bulma, isimlendirme, expand/contract kuralı, Testcontainers ile doğrulama | Claude kendisi |
| `new-endpoint` | Kontrol listesi: DTO record, validasyon, `@PreAuthorize`, ProblemDetail kodları, OpenAPI anotasyonları, entegrasyon testi (başarı, 401, 403, 400, iş kuralı), client'ın yeniden üretilmesi | Claude kendisi |
| `regen-api` | Backend'i başlatma → `openapi.json` → orval → typecheck | Claude kendisi |
| `new-feature-slice` | §16.2 döngüsünün kontrol listesi | Sen (`/new-feature-slice`) |
| `release` *(Faz 7)* | Sürüm etiketleme, migration kontrolü, deploy adımları. `disable-model-invocation: true` ile sadece sen başlatabilirsin | Sen |

### 16.6 Kontekst ve maliyet yönetimi
- **Her özellik yeni bir oturumda başlar.** Spec yazımı, uygulama ve inceleme ayrı oturumlarda yapılır. Spec dosyası bu oturumlar arasındaki köprüdür.
- Birbirinden bağımsız işler arasında `/clear` kullanılır. Aynı hata iki düzeltmeye rağmen devam ediyorsa: `/clear` ve öğrendiklerini içeren yeni, daha iyi bir istem.
- Uzun bir oturumda `/compact` komutuna odak verilebilir, örneğin `/compact API değişikliklerini ve test komutlarını tut`.
- Kullanım `/usage` ile takip edilir. Agent teams token tüketimini üye sayısıyla orantılı olarak artırır. Sadece paralelliğin gerçekten fayda sağladığı fazlarda kullanılır.
- Kalıcı hafıza sırası: `CLAUDE.md` (her oturumda yüklenir, kısa tutulur, 200 satırın altında) → `.claude/rules/*.md` (sadece ilgili path'lerde yüklenir) → skill'ler (sadece gerektiğinde yüklenir) → `docs/` (gerektiğinde okunur).

### 16.7 AI'nın yapmaması gerekenler (deny kuralları ve hook'larla zorlanır)
- `.env` dosyalarını okumak → `permissions.deny`
- `git push --force`, `git push origin main` → `permissions.deny`
- `main`'e girmiş bir migration'ı değiştirmek → `PreToolUse` hook (§19.4)
- Üretilmiş API client dosyalarını elle düzenlemek → `PreToolUse` hook
- Testleri silerek veya `@Disabled` ekleyerek "yeşil" yapmak → `CLAUDE.md` kuralı ve spec-reviewer kontrolü

### 16.8 İsteğe bağlı araçlar
- **GitHub CLI (`gh`):** Claude, PR açma ve review yorumlarını okuma işlerini `gh` üzerinden yapabilir. Kurulu ve oturum açılmış olması yeterli.
- **Playwright MCP:** Claude'un frontend'i gerçek bir tarayıcıda açıp kontrol etmesini sağlar. UI işlerinde faydalı.
- **Supabase MCP:** Kullanılacaksa **salt okunur modda ve sadece dev projesine** bağlanmalı. Şema değişiklikleri her zaman Flyway ile yapılır.

---

## 17. Riskler ve önlemler

| Risk | Etki | Önlem |
|---|---|---|
| AI'nın eski Spring Boot 3 veya Jackson 2 kodu üretmesi | Derleme hataları, gizli uyumsuzluklar | `CLAUDE.md` uyarısı, derleme ve test zorunluluğu, sürümlerin dokümandan doğrulanması |
| AI'nın iyzico SDK sınıflarını veya alanlarını uydurması | Ödeme hataları | Adapter katmanı, WireMock testleri, resmi dokümana ve SDK örneklerine referans, sandbox'ta manuel test |
| Sözleşmenin backend ve frontend arasında kayması | Çalışma zamanında hatalar | Client'ın OpenAPI'den üretilmesi ve CI'daki diff kontrolü |
| Paralel agent'ların aynı dosyalarda çakışması | Kaybolan iş | Klasör bazlı sahiplik, worktree, ortak `shared/` klasörünü sadece liderin düzenlemesi |
| Aşırı soyutlama (inceleyicilerin her şeyde bir sorun bulması) | Karmaşık kod | İnceleme istemlerinde "stil yorumlarını atla, sadece doğruluğu etkileyen bulgular". Bulgular sen onaylamadan uygulanmaz |
| Eşzamanlı satın almada stoğun eksiye düşmesi | Satılmış ama stokta olmayan ürün | Koşullu `UPDATE`, `CHECK ≥ 0` kısıtı, eşzamanlılık testi |
| Kart verisinin sızması | Ciddi güvenlik sorunu | Saklamama, log maskeleme ve bunun testi, güvenlik incelemesi kapısı |
| SPA'nın SEO'da zayıf olması | Gerçek mağazada organik trafik kaybı | Meta etiketleri, sitemap. İleride gerekirse SSR/prerender (ayrı bir ADR). Portföy için kabul edilebilir |
| Supabase ücretsiz planının sınırları (bağlantı sayısı, kullanılmayan projenin duraklatılması) | Dev ortamının kesintiye uğraması | Küçük Hikari havuzu. Lokal geliştirme Docker Postgres ile yapılır, Supabase'e bağımlı değildir |
| Tek geliştiricinin kod incelemesini atlaması | Kalite düşüşü | Zorunlu CI, AI inceleme kapıları, PR şablonu kontrol listesi |

---

## 18. Açık kararlar

| Konu | Ne zaman karar verilmeli | Not |
|---|---|---|
| Deploy platformu | Faz 7 (F6 platformdan bağımsız yapılır) | Frontend: Vercel, Netlify veya Cloudflare Pages. Backend: Render, Fly.io, Railway veya bir VPS üzerinde Docker |
| Marka ve proje adı, alan adı | Faz 2 (seed içeriği ve tasarım) öncesi | "Kovan" geçici bir isim |
| Görsel kimlik (renkler, logo, fontlar) | Faz 2 öncesi | shadcn teması buna göre ayarlanır |
| Ürün KDV oranları | Faz 4 öncesi | Mali müşavirle teyit edilmeli |
| iyzico alıcı alanları (kimlik numarası vb.) | Faz 4 spec'i sırasında | Sandbox'ta test değeri kullanılır. Gerçek satış için politika belirlenir |
| Prod ortamı için e-posta sağlayıcısı | Faz 7 | SMTP, Resend, Amazon SES vb. |
| Yasal metinler | Gerçek satıştan önce | Hukuki inceleme |

---

## 19. Ekler: hazır şablonlar

> Bu şablonlar Faz 0.7'de repo'ya eklenecek. Komutlar ve yollar iskelet oluştuktan sonra gerçek değerlerle güncellenmeli.

### 19.1 `CLAUDE.md` (kök dizin, kısa tutulmalı)
```markdown
# Kovan — arı ürünleri e-ticaret (monorepo)
Plan: docs/PLAN.md · Kararlar: docs/adr/ · Özellik spec'leri: docs/specs/ · Terimler: docs/glossary.md

# Commands
- Altyapı: docker compose up -d   (postgres:5432, mailpit UI: http://localhost:8025)
- Backend çalıştır: cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
- Backend tüm testler: cd backend && ./mvnw verify
- Tek test sınıfı: cd backend && ./mvnw test -Dtest=CheckoutServiceTest
- Backend format: cd backend && ./mvnw spotless:apply
- Frontend: cd frontend && npm run dev | npm run lint | npm run typecheck | npm test
- API client yenile (backend çalışırken): cd frontend && npm run api:generate

# Conventions
- Kod, tanımlayıcılar ve commit mesajları İngilizce (Conventional Commits). UI metni sadece i18n anahtarıyla.
- Backend: modül/{api,application,domain,infrastructure}. Modüller birbirinin repository'sine erişmez, servis veya event kullanır.
- Para: BigDecimal / numeric(12,2), JSON'da string. double kullanma.
- Hatalar: ProblemDetail + `code`. Kullanıcıya gösterilecek Türkçe metin backend'den dönmez.
- Frontend API tipleri yalnızca src/shared/api/generated'dan gelir. Elle tip yazma, generated'ı düzenleme.
- Bir feature klasörü başka bir feature'ın içini import etmez. Ortak kod shared/ altına.
- Testi silmek veya @Disabled eklemek yasak. Test yanlışsa nedenini yazıp bana sor.

# Gotchas
- Spring Boot 4.1 + Jackson 3 + Spring Security 7. Boot 3 dönemi örnekleri birebir kopyalama, import ve starter adlarını doğrula.
- Supabase'e session pooler (5432) ile bağlan. 6543 transaction mode'u prepared statement desteklemez.
- Tablolar `shop` şemasında. Supabase dashboard'undan şema değiştirme, sadece Flyway.
- main'e girmiş migration değiştirilmez, yeni V{n} yaz (hook bunu engeller).
- Kart verisi (PAN, CVC, SKT) asla loglanmaz veya saklanmaz.
- Worktree'de ilk iş: cd frontend && npm ci
```

### 19.2 Subagent örnekleri
`.claude/agents/backend-dev.md`
```markdown
---
name: backend-dev
description: Implements Spring Boot backend features in backend/ following project conventions. Use for any backend implementation task.
model: inherit
---
You implement backend features for the Kovan shop (Spring Boot 4.1, Java 25).

Before coding: read the spec file you were given and the relevant ADRs in docs/adr/.
Rules:
- Stay inside the module(s) named in your task. Cross-module access only via public services or events.
- Every endpoint follows the new-endpoint skill checklist.
- Schema changes only via a new Flyway migration (new-migration skill).
- Write integration tests (Testcontainers) for every endpoint: success, 401, 403, validation error, business-rule error.
- Finish only when `./mvnw verify` passes. Report: files changed, tests added, open questions.
```

`.claude/agents/spec-reviewer.md`
```markdown
---
name: spec-reviewer
description: Reviews a branch diff against its spec in docs/specs/. Use after implementing a feature, before opening the PR.
tools: Read, Grep, Glob, Bash
model: opus
---
You review code you did not write. Run `git diff main...HEAD` to see the changes.
Compare them against the spec you are given. For each acceptance criterion report:
implemented? tested? (file:line). Then list gaps that affect correctness, security or data integrity.
Skip style and naming comments. Do not suggest new abstractions unless a bug requires it.
Do not edit files.
```

`.claude/agents/security-reviewer.md`
```markdown
---
name: security-reviewer
description: Security review for auth, payment, admin and any code handling user input or secrets. Use before merging F1, F4 and security-sensitive PRs.
tools: Read, Grep, Glob
model: opus
---
Review for: broken access control / IDOR, authn/token handling (rotation, reuse detection, cookie flags),
injection, mass assignment, sensitive data in logs (card data, tokens, passwords), secrets in code,
rate limiting gaps, payment callback verification (signature, amount, idempotency), CORS/CSRF.
Output a table: severity (critical/high/medium/low), file:line, issue, concrete fix. No style comments.
```

### 19.3 `.claude/settings.json`
```json
{
  "permissions": {
    "allow": [
      "Bash(./mvnw *)",
      "Bash(npm run *)",
      "Bash(npx prettier *)",
      "Bash(docker compose *)",
      "Bash(git status)",
      "Bash(git diff *)",
      "Bash(git log *)"
    ],
    "deny": [
      "Read(./.env)",
      "Read(./.env.local)",
      "Read(./.env.dev)",
      "Read(./.env.prod)",
      "Read(./backend/.env*)",
      "Read(./frontend/.env*)",
      "Bash(git push --force*)",
      "Bash(git push -f*)",
      "Bash(git push origin main*)"
    ]
  },
  "hooks": {
    "PreToolUse": [
      {
        "matcher": "Edit|Write",
        "hooks": [
          { "type": "command", "command": "\"$CLAUDE_PROJECT_DIR\"/scripts/claude/protect-files.sh" }
        ]
      }
    ],
    "PostToolUse": [
      {
        "matcher": "Edit|Write",
        "hooks": [
          { "type": "command", "command": "\"$CLAUDE_PROJECT_DIR\"/scripts/claude/format-frontend.sh" }
        ]
      }
    ],
    "Stop": [
      {
        "hooks": [
          { "type": "command", "command": "\"$CLAUDE_PROJECT_DIR\"/scripts/claude/stop-check.sh" }
        ]
      }
    ]
  }
}
```
> - Kökteki `.env.example` bilerek deny listesinde değil. Claude hangi değişkenlerin gerektiğini oradan okur. Gerçek değerler sadece `.env*` dosyalarında durur.
> - Deny kuralları bir güvenlik ağıdır, tek savunma hattı değildir. Asıl koruma GitHub'daki branch protection (`main`'e doğrudan push ve force push kapalı) ve secret'ların repo dışında tutulmasıdır.
> - İzin kuralı sözdizimi Claude Code sürümüne göre değişebilir. Faz 0.7'de `/permissions` ve `/hooks` ile kuralların gerçekten yüklendiği kontrol edilmeli.

### 19.4 Hook scriptleri (gereksinim: `jq`)
`scripts/claude/protect-files.sh`: main'e girmiş migration'ların ve üretilmiş client'ın düzenlenmesini engeller.
```bash
#!/usr/bin/env bash
set -euo pipefail
f=$(jq -r '.tool_input.file_path // empty')
[ -z "$f" ] && exit 0
rel="${f#"$CLAUDE_PROJECT_DIR"/}"

case "$rel" in
  frontend/src/shared/api/generated/*)
    echo "Üretilmiş API client'ı elle düzenlenmez. Backend DTO'sunu değiştirip 'npm run api:generate' çalıştır." >&2
    exit 2 ;;
  backend/src/main/resources/db/migration/V*.sql)
    if git -C "$CLAUDE_PROJECT_DIR" cat-file -e "main:$rel" 2>/dev/null; then
      echo "Bu migration main'e girmiş, değiştirilemez. Yeni bir V{n}__aciklama.sql oluştur." >&2
      exit 2
    fi ;;
esac
exit 0
```

`scripts/claude/format-frontend.sh`: düzenlenen frontend dosyasını Prettier ile biçimlendirir.
```bash
#!/usr/bin/env bash
f=$(jq -r '.tool_input.file_path // empty')
case "$f" in
  */frontend/src/*.ts|*/frontend/src/*.tsx|*/frontend/src/*.css|*/frontend/src/*.json)
    cd "$CLAUDE_PROJECT_DIR/frontend" && npx prettier --write "$f" >/dev/null 2>&1 ;;
esac
exit 0
```

`scripts/claude/stop-check.sh`: Claude turu bitirmeden önce hızlı bir kontrol yapar (derleme ve typecheck). Tüm testler CI'da çalışır.
```bash
#!/usr/bin/env bash
cd "$CLAUDE_PROJECT_DIR"
changed=$(git status --porcelain)
if echo "$changed" | grep -q " frontend/"; then
  if ! out=$(cd frontend && npm run -s typecheck 2>&1); then
    echo "Frontend typecheck başarısız:" >&2; echo "$out" | tail -40 >&2; exit 2
  fi
fi
if echo "$changed" | grep -q " backend/"; then
  if ! out=$(cd backend && ./mvnw -q -o compile 2>&1); then
    echo "Backend derlenmiyor:" >&2; echo "$out" | tail -40 >&2; exit 2
  fi
fi
exit 0
```

### 19.5 Path'e özel kural örneği: `.claude/rules/migrations.md`
```markdown
---
paths:
  - "backend/src/main/resources/db/migration/**"
---
- Tablolar `shop` şemasında. Her yeni tabloda `ALTER TABLE ... ENABLE ROW LEVEL SECURITY;` olmalı.
- PK uuid, zaman alanları timestamptz, para alanları numeric(12,2).
- Kolon silme veya yeniden adlandırma: önce expand (yeni kolon + kod), ayrı bir PR'da contract.
- Her FK için index ekle.
```

### 19.6 Skill örneği: `.claude/skills/new-endpoint/SKILL.md`
```markdown
---
name: new-endpoint
description: Checklist for adding or changing a REST endpoint in the backend. Use whenever a controller method is added or its contract changes.
---
1. Request/response DTO'ları `record` olarak <modül>/api/dto altında. Bean Validation anotasyonları ekle.
2. Controller: /api/v1 (admin ise /api/v1/admin) altında. Yetki için @PreAuthorize("hasAuthority('<perm>')").
3. İş kuralı hataları: DomainException(<CODE>) → ProblemDetail. Yeni kodu docs/api-conventions.md'deki listeye ekle.
4. OpenAPI: @Operation summary ve hata yanıtları.
5. Entegrasyon testi: 200/201, 401, 403, 400 (validasyon), iş kuralı hatası (409/422), başkasının kaynağı (404).
6. Backend'i çalıştır → cd frontend && npm run api:generate → npm run typecheck.
7. Yeni hata kodunun tr.json'da bir karşılığı olsun.
```

### 19.7 İlk oturum için istem (Faz 0)
```
docs/PLAN.md dosyasını oku (özellikle §2, §3, §4, §5, §10, §14, §15 Faz 0, §19).
Faz 0'ı 0.1'den 0.7'ye kadar sırayla uygula. Her paketten sonra durup bana
özet ver ve doğrulama komutunun çıktısını göster. Spring Boot 4.1 ve Java 25
kullan. Bağımlılık sürümlerini tahmin etme, Maven Central veya resmi dokümandan
doğrula. 0.8'i ben manuel yapacağım, bana adım adım ne yapacağımı yaz.
```

---

*Bu plan yaşayan bir dokümandır. Her faz sonunda güncellenir. Önemli değişiklikler ADR olarak kaydedilir.*
