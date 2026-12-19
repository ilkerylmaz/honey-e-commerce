# Mimari

Sistemin bugünkü hâlinin haritası. Kararların gerekçeleri [ADR'lerde](adr/), kuralların ayrıntısı [spec'lerde](specs/) durur; burada yalnızca parçaların nasıl birleştiği anlatılır. Terimler: [glossary.md](glossary.md).

## Genel görünüm

```mermaid
flowchart LR
    tarayici["Tarayıcı<br/>React SPA"]
    backend["Backend<br/>Spring Boot, tek uygulama"]
    db[("PostgreSQL<br/>shop şeması")]
    depo["Görsel deposu<br/>yerel disk / Supabase Storage"]
    iyzico["iyzico sandbox<br/>ya da taklit ödeme"]
    banka["Bankanın 3DS sayfası"]
    smtp["SMTP<br/>yerelde Mailpit"]

    tarayici -->|"REST, /api/v1"| backend
    tarayici -->|"3DS formu"| banka
    banka -->|"callback"| backend
    backend --> db
    backend --> depo
    backend --> iyzico
    backend --> smtp
```

- Frontend'in API tipleri ve istekleri backend'in OpenAPI dokümanından üretilir ([ADR-0008](adr/0008-openapi-client-uretimi.md)). Üretilen kod güncel değilse CI düşer.
- Supabase yalnızca Postgres ve dosya deposudur; Data API ve Supabase Auth kullanılmaz ([ADR-0002](adr/0002-supabase-sadece-postgres-ve-storage.md)).
- Dış dünyaya açılan her yer bir portun arkasındadır: `PaymentGateway` (iyzico, taklit) ve `FileStorage` (yerel disk, Supabase). Seçim ayarla yapılır.

## Modüller

Backend bir modüler monolittir ([ADR-0001](adr/0001-moduler-monolit.md)). Ok, "kök paketindeki arayüzü ya da event'i kullanır" demektir.

```mermaid
flowchart TD
    admin["admin<br/>özet ekranı"]
    payment["payment<br/>ödeme, iade"]
    ordering["ordering<br/>sipariş, rezervasyon"]
    cart["cart<br/>sepet, favori, kargo ücreti"]
    catalog["catalog<br/>ürün, stok, arama"]
    identity["identity<br/>hesap, oturum, adres"]
    audit["audit<br/>işlem kayıtları"]
    notification["notification<br/>e-posta"]
    storage["storage<br/>dosyalar"]

    admin --> ordering
    admin --> catalog
    payment --> ordering
    payment --> identity
    ordering --> cart
    ordering --> catalog
    ordering --> identity
    ordering --> notification
    cart --> catalog
    cart --> identity
    catalog --> identity
    catalog --> storage
    identity --> notification
    audit --> identity
```

`common` her modüle açıktır ve çizimde yoktur: güvenlik ayarları, hata yanıtları, hız sınırı, istek logu, saat.

- **Sınır.** Bir modülün dışarıya açtığı her şey kök paketindedir ([ADR-0010](adr/0010-modul-acik-arayuzu-kok-pakette.md)). `ModularityTest` başka bir pakete uzanan importu ve döngüyü, `ArchitectureRulesTest` katman ihlalini yakalar.
- **Katmanlar.** Her modülün içi aynıdır: `api` (REST) → `application` (iş akışı, transaction) → `domain` (kurallar), yanda `infrastructure` (veritabanı, dış servisler).
- **Çağrı mı, event mi?** Sonucu hemen gereken iş doğrudan çağrıdır: `payment`, siparişi `OrderingApi` ile aynı transaction'da değiştirir. Yayınlayanın bilmesi gerekmeyen iş event'tir:

| Event | Yayınlayan | Ne olur |
|---|---|---|
| `AdminAction` | değişiklik yapan modül | `audit`, kaydı aynı transaction'da yazar: değişiklik varsa kaydı da vardır |
| `UserBanned`, `UserDeleted` | `identity` | `ordering` ödenmemiş siparişi kapatır; hesap silinince `cart` sepeti ve favorileri siler |
| `OrderPaid`, `OrderStatusChanged` | `ordering` | Müşteriye e-posta gider. Event veritabanına yazılır; gönderilemeyen e-posta sonra yeniden denenir |

## Sipariş

```mermaid
stateDiagram-v2
    [*] --> PENDING_PAYMENT: sipariş verildi, stok ayrıldı
    PENDING_PAYMENT --> PAID: kart çekildi
    PENDING_PAYMENT --> EXPIRED: 15 dakika doldu
    PENDING_PAYMENT --> CANCELLED: müşteri vazgeçti
    PAID --> PREPARING
    PAID --> CANCELLED: para iade edildi
    PREPARING --> SHIPPED
    PREPARING --> CANCELLED: para iade edildi
    SHIPPED --> DELIVERED
    DELIVERED --> REFUNDED: ürün ve para iade edildi
    EXPIRED --> [*]
    CANCELLED --> [*]
    REFUNDED --> [*]
```

Stok ödeme başarılı olunca değil, sipariş verilince düşer ([ADR-0005](adr/0005-stok-rezervasyonu.md)). `EXPIRED` ve `CANCELLED` stoğu geri verir; iadede buna admin karar verir. Satırlar her zaman aynı sırayla kilitlenir (kullanıcı, sepet, sipariş, ödeme, varyantlar), bu yüzden eşzamanlı siparişler birbirini kilitlemez. Sipariş; ürün adını, fiyatı, KDV'yi ve adresi kopyalar: katalogdaki sonraki değişiklikler eski siparişi etkilemez.

## Ödeme

Kart bilgisi backend'den geçer ama saklanmaz ve loglanmaz ([ADR-0004](adr/0004-iyzico-3ds-direct-api.md)).

```mermaid
sequenceDiagram
    actor M as Müşteri
    participant F as Frontend
    participant B as Backend
    participant I as iyzico
    participant K as Banka

    M->>F: Kart bilgisi
    F->>B: POST /orders/{no}/payments
    B->>I: 3DS başlat
    I-->>B: Banka formu (HTML)
    B-->>F: Banka formu
    Note over F: HTML sayfaya yazılmaz:<br/>alanları okunur, mağazanın formu gönderilir
    F->>K: Form
    M->>K: SMS kodu
    K->>B: Callback
    Note over B: İmza denetlenir, sipariş ve ödeme kilitlenir,<br/>ödeme AUTHORIZING olarak kaydedilir
    B->>I: Kartı çek
    alt Çekildi
        I-->>B: Başarılı
        Note over B: Tutar ve para birimi denetlenir,<br/>sipariş PAID olur
    else Reddedildi
        I-->>B: Hata
        Note over B: Sipariş süre dolana kadar yeniden ödenebilir
    else Yanıt yok
        Note over B: Sonuç açık kalır, mutabakat işi iyzico'ya sorar
    end
    B-->>M: Sonuç sayfasına yönlendirme
```

Akışı ayakta tutan kurallar:

- **Para yalnızca "kartı çek" çağrısıyla çekilir.** Süresi dolan siparişin geç gelen callback'i bu çağrıya hiç ulaşmaz.
- **Dış çağrı sırasında kilit tutulmaz.** Önce niyet kaydedilir ve commit edilir, sonra iyzico çağrılır.
- **Belirsiz sonuç tahmin edilmez.** Zaman aşımında kart yeniden çekilmez; sonuç sorulur. O sırada sipariş ne süre aşımına uğrar ne iptal edilebilir.
- **İki kez çekilemez.** Sipariş başına tek `AUTHORIZING` ya da `SUCCEEDED` ödeme olabilir; bunu kısmi unique indeks de engeller.

İade aynı fikirle çalışır ([F5 spec §5.3](specs/F5-admin.md)). Ödemenin yapıldığı gün tutarın tamamı iptal edilir, sonraki günlerde kalem kalem iade edilir. Sipariş ancak paranın tamamı kesin olarak geri dönünce kapanır. Sonuç belirsizse iade açık kalır ve bir admin yeniden dener ya da sonucu elle işler.

## Arka plan işleri

| İş | Sıklık | Ne yapar |
|---|---|---|
| Rezervasyon süresi | 1 dakika | Süresi dolan siparişi `EXPIRED` yapar, stoğu geri verir |
| Ödeme mutabakatı | 1 dakika | Sonucu açık kalan ödemeyi sağlayıcıya sorar |
| Event bakımı | 5 dakika | Başarısız e-postayı yeniden dener; bir haftadan eski tamamlanmış kayıtları siler |

İşler birden çok uygulama örneğinde aynı anda çalışabilir: satır kilidi işi bir kez yaptırır.

## Oturum

Access token 15 dakika geçerlidir ve tarayıcıda yalnızca bellekte durur. Refresh token `HttpOnly` cookie'dedir, her kullanımda değişir ve veritabanında hash'i saklanır; eski bir token yeniden kullanılırsa oturum kapatılır ([ADR-0003](adr/0003-kendi-kimlik-sistemi.md)). Yetki role değil izne bakar: `@PreAuthorize("hasAuthority('catalog:write')")`.

## Veri modeli

Yalnızca ana tablolar ve ilişkileri. Tamamı `backend/src/main/resources/db/migration` altındadır; şemayı yalnızca Flyway değiştirir.

```mermaid
erDiagram
    users ||--o{ addresses : ""
    users ||--o{ refresh_tokens : ""
    users }o--o{ roles : "user_roles"
    roles }o--o{ permissions : "role_permissions"
    users ||--o| carts : ""
    users ||--o{ favorites : ""
    products ||--o{ favorites : ""
    carts ||--o{ cart_items : ""
    product_variants ||--o{ cart_items : ""
    categories ||--o{ products : ""
    categories ||--o{ category_translations : ""
    products ||--o{ product_translations : ""
    products ||--o{ product_variants : ""
    products ||--o{ product_images : ""
    users ||--o{ orders : ""
    orders ||--o{ order_items : ""
    product_variants ||--o{ order_items : ""
    orders ||--o{ order_status_history : ""
    orders ||--o{ legal_acceptances : ""
    orders ||--o{ payments : ""
    payments ||--o{ payment_transactions : ""
    payments ||--o{ refunds : ""
    refunds ||--o{ refund_items : ""
```

- Para `numeric(12,2)`, Java'da `BigDecimal`, JSON'da string ([ADR-0006](adr/0006-para-tipi.md)).
- Metinler çeviri tablolarındadır; şimdilik yalnızca `tr` satırları var ([ADR-0007](adr/0007-i18n-ceviri-tablolari.md)).
- Stok varyanttadır ve `CHECK (stock_quantity >= 0)` ile korunur. İş kurallarının son savunması veritabanındadır: kullanıcı başına tek ödenmemiş sipariş, ödeme başına tek açık ya da başarılı iade.
- Sipariş, ödeme ve iade satırları silinmez. Silinen hesap anonimleştirilir.

## Testler

| Seviye | Nerede | Neyi güvence altına alır |
|---|---|---|
| Birim | `backend`, `frontend` | Fiyat, KDV, durum geçişleri, sepet birleştirme, formlar |
| Entegrasyon | `backend`, gerçek Postgres (Testcontainers) | Uçlar, yetki, eşzamanlı siparişler, SQL sayısı |
| Mimari | `ModularityTest`, `ArchitectureRulesTest` | Modül sınırları ve katmanlar |
| Uçtan uca | `e2e`, Playwright | Üretim derlemesine karşı kritik akışlar, CSP, erişilebilirlik |

Dördü de her PR'da çalışır.
