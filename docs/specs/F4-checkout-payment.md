# F4: Checkout, sipariş ve ödeme

- **Faz:** 4 (`docs/PLAN.md` §6.4, §6.5, §8, §9, §15)
- **Durum:** Onaylandı (4.0, 2026-12-15)
- **İlgili kararlar:** ADR-0004 (iyzico 3DS), ADR-0005 (stok rezervasyonu), ADR-0006 (para), ADR-0010 (modül arayüzü)
- **Dayanak:** PLAN §8, §9. Bu spec onlarla çelişirse spec geçerlidir (bkz. §3, "Plan'dan sapmalar").
- **Tasarım:** Figma `D9FQKaR02T5Rt722jYAnj8`, adres `84:58` (doğrulanmamış e-posta `84:623`, mobil `84:436`), özet `85:2`, kart `85:465` (hata `85:964`, mobil `85:799`), sonuç `85:1511`, `85:1797`, `85:2116`, `85:2420`, sipariş detayı `85:2742`, `85:2950`, `85:3158`, "Siparişlerim" `5:78`. Tasarımdan sapmalar §9'un sonunda.

## 1. Amaç

Giriş yapmış müşteri sepetindeki ürünler için adres seçer, özeti ve sözleşmeleri onaylar, kartıyla 3D Secure üzerinden öder ve siparişini Hesabım'da görür. Parası çekilen hiçbir sipariş stoksuz kalmaz; stoğu ya da süresi bitmiş hiçbir siparişten para çekilmez.

## 2. Kapsam dışı

| Konu | Ne zaman |
|---|---|
| Ödenmiş siparişin iptali, iyzico iptal ve iade, `refunds` tablosu | Faz 5.1 (admin). Müşteri yalnızca henüz ödemediği siparişten vazgeçer |
| Sipariş durumunun ilerletilmesi (`PREPARING` ve sonrası), kargo takip no | Faz 5.1 |
| Kargo ayarlarının admin ekranı | Faz 5.5 |
| Audit kaydı | Faz 5.4 |
| Misafir checkout | Yok (PLAN K3) |
| Taksit, kayıtlı kart, kupon | Yok |
| Kurumsal fatura, e-fatura | Yok |
| iyzico webhook'u | Yok. Sonucu mutabakat işi sorar (§5.5) |
| Checkout Form'a geçiş | Gerçek satıştan önce yeniden değerlendirilir (ADR-0004) |

## 3. Alınan kararlar

| Konu | Karar |
|---|---|
| Adımlar | Üç ayrı sayfa: adres → özet ve onaylar → kart (kullanıcı kararı) |
| Siparişin oluşması | Özet adımındaki "Siparişi onayla" ile. Stok bu anda ayrılır, 15 dakika geçerlidir |
| E-posta doğrulaması | Doğrulanmamış hesap sipariş veremez (PLAN §7.3) |
| Teslimat ve fatura | Kayıtlı adreslerden seçilir. Fatura adresi varsayılan olarak teslimat adresidir, müşteri başka bir kayıtlı adres seçebilir. Fatura bireyseldir |
| Tükenen satır | Siparişe girmez, sepette kalır. Özet adımı yalnızca sipariş edilecek satırları gösterir |
| Gösterilen tutar | İstek, müşterinin gördüğü toplamı taşır (`expectedTotal`). Sunucunun hesabı farklıysa sipariş oluşmaz. Sepette fiyat uyarısı olmadığı için (F3 §3) müşteriyi görmediği bir tutarı ödemekten bu koruma korur |
| Bekleyen sipariş | Kullanıcı başına en çok bir tane. Yeni checkout eskisini iptal eder |
| Sepet | Sipariş oluşunca değişmez. Ödeme başarılı olunca yalnızca sipariş edilen adetler düşer |
| Ödeme denemesi | Süre dolana kadar yeniden denenebilir. Aynı anda tek deneme geçerlidir |
| Para çekme | Yalnızca bizim `auth` çağrımızla olur. Süresi dolmuş siparişte `auth` çağrılmaz |
| Kimlik numarası | Müşteriye sorulmaz. Ayardaki sabit test değeri gönderilir (kullanıcı kararı) |
| Taksit | Yok, `installment = 1` |
| iyzico istemcisi | SDK yok, `RestClient` ile kendi ince adapter'ımız (`SupabaseFileStorage` kalıbı). Üç uç çağrılır; kart verisinin nerede dolaştığı tamamen bizim kodumuzda görünür |
| Sipariş listesi | Hiç ödenmeden kapanan siparişler (`EXPIRED`, ödenmemiş `CANCELLED`) listede görünmez, adresiyle açılır |

### Plan'dan sapmalar

- **`idempotency_keys` tablosu yok.** Checkout anahtarı `orders`'ta, ödeme anahtarı `payments`'ta durur. Saklanan yanıta gerek kalmaz: tekrarlanan checkout aynı siparişi okur.
- **Tekrarlanan ödeme isteği önceki yanıtı dönmez,** `409 PAYMENT_ALREADY_STARTED` döner. Yanıttaki 3DS HTML'i saklanmaz. Frontend yeni bir anahtarla yeniden başlar; `initialize` para çekmediği için bu güvenlidir.
- **`PaymentSucceeded` ve `PaymentFailed` event'leri yok.** `payment`, `OrderingApi`'yi aynı transaction'da doğrudan çağırır. `ordering` bu event'leri dinleseydi iki modül birbirine bağımlı olurdu.
- **`payments.raw_response` yok.** Gereken alanlar tek tek saklanır; maskelenmiş ham yanıt gereksiz bir risktir.
- **`payment_transactions` eklendi.** iyzico iadeyi sepet kalemi bazında yapar (`paymentTransactionId`); bu numaralar ödeme anında saklanmazsa Faz 5 iadesi zorlaşır.
- **Yollarda sipariş id'si değil numarası** kullanılır: `/orders/{number}`.
- **iyzico testlerinde WireMock yerine** projede zaten kullanılan `MockRestServiceServer`; zaman aşımı için JDK'nın `HttpServer`'ı. Yeni bağımlılık gelmez.

## 4. Veri modeli

Tüm tablolar `shop` şemasında, RLS açık, policy yok. Para `numeric(12,2)`, zaman `timestamptz`. Her FK'nin indeksi vardır (`ForeignKeyIndexTest`).

### 4.1 `V10__ordering_schema.sql`

| Tablo | Kolonlar ve kısıtlar |
|---|---|
| `orders` | `id` uuid PK · `order_number` varchar(20) **unique** · `user_id` FK → `users` · `status` (CHECK, §6) · `currency` varchar(3) CHECK `'TRY'` · `subtotal`, `shipping_fee`, `tax_total`, `grand_total` (CHECK `grand_total = subtotal + shipping_fee`, `grand_total > 0`) · `shipping_tax_rate` smallint · `shipping_address`, `billing_address` jsonb · `customer_note` varchar(500) NULL · `checkout_key` uuid, `checkout_request_hash` (**unique** `(user_id, checkout_key)`) · `placed_at`, `reserved_until` · `capture_started_at` NULL · `paid_at`, `cancelled_at` NULL · `last_payment_failure` varchar(40) NULL · `paid_card_last4`, `paid_card_association` NULL · `version` |
| `order_items` | `id` PK · `order_id` FK · `variant_id` FK · `line_no` · `sku`, `product_name`, `product_slug`, `weight_grams`, `volume_ml`, `packaging`, `origin_region` · `unit_price`, `tax_rate`, `quantity` (> 0), `line_total`, `tax_amount`. **Unique** `(order_id, variant_id)` |
| `order_status_history` | `id` PK · `order_id` FK · `from_status` NULL, `to_status` · `changed_by` NULL FK → `users` (sistem geçişinde boş) · `reason` varchar(40) · `created_at` |
| `legal_acceptances` | `id` PK · `order_id` FK · `document_type` (`PRE_INFO_FORM` / `DISTANCE_SALES`) · `document_version` varchar(20) · `accepted_at` · `ip` inet. **Unique** `(order_id, document_type)` |

- `order_number_seq` sequence'i. Numara `KV-{yıl}-{6 hane}`; yıl `Europe/Istanbul`'a göre. Sayaç yıl başında sıfırlanmaz, geri alınan transaction'lar boşluk bırakabilir.
- Kısmi unique indeks: `orders(user_id) WHERE status = 'PENDING_PAYMENT'`.
- İndeksler: `orders(user_id, placed_at DESC)`, `orders(status, placed_at DESC)`, `orders(reserved_until) WHERE status = 'PENDING_PAYMENT'`.
- Adres kopyası: `fullName`, `phone`, `cityName`, `districtName`, `addressLine`, `postalCode`.

### 4.2 `V11__payment_schema.sql`

| Tablo | Kolonlar ve kısıtlar |
|---|---|
| `payments` | `id` PK · `order_id` FK · `attempt_no` · `provider` (`IYZICO` / `MOCK`) · `status` (§5.3) · `amount`, `currency` · `idempotency_key` uuid (**unique** `(order_id, idempotency_key)`) · `conversation_id` varchar(40) **unique** (`{orderNumber}-{attemptNo}`) · `provider_payment_id` NULL · `card_last4`, `card_association`, `card_family` NULL · `failure_code` varchar(40) NULL (bizim kodumuz) · `provider_error_code` varchar(20) NULL · `authorizing_at`, `completed_at` NULL · `created_at`, `updated_at`, `version` |
| `payment_transactions` | `id` PK · `payment_id` FK · `order_item_id` NULL FK → `order_items` (kargo kaleminde boş) · `provider_transaction_id` · `paid_price` |

- Kısmi unique indeks: `payments(order_id) WHERE status IN ('AUTHORIZING', 'SUCCEEDED')`. Bir sipariş için iki kez para çekilmesini veritabanı da engeller.

**Hiçbir tabloda kart numarası, CVC, son kullanma tarihi, bunların özeti (hash) ya da 3DS HTML'i bulunmaz.** Kart numarasının özeti de saklanmaz: olası numara sayısı az olduğu için özetten geri bulunabilir.

### 4.3 `V12__event_publication.sql`

`event_publication`: Spring Modulith'in event kayıt defteri (§8). Kolonları ve indeksleri Modulith 2.2'nin kendi PostgreSQL şemasıdır; tabloyu Flyway oluşturur, Modulith'in tablo oluşturması kapalıdır. Event'ler yalnızca id taşır, kişisel veri içermez.

## 5. Uç noktalar ve kurallar

Hepsi `/api/v1` altında. Para alanları string. Giriş gerektirenler yalnızca kendi siparişini görür; başkasınınki `404`.

| Uç nokta | Erişim | Açıklama |
|---|---|---|
| `POST /checkout` | giriş | Başlık `Idempotency-Key` (uuid). Gövde §5.1. Yanıt `201` + `Order` |
| `GET /orders` | giriş | Sayfalı (varsayılan 10, en çok 50), en yeni önce: `number`, `placedAt`, `status`, `grandTotal`, `itemCount` |
| `GET /orders/{number}` | giriş | `Order` |
| `POST /orders/{number}/cancel` | giriş | Yalnızca `PENDING_PAYMENT`. Stok geri döner. Zaten `CANCELLED` ise `200` |
| `POST /orders/{number}/payments` | giriş | Başlık `Idempotency-Key`. Gövde: `cardHolderName`, `cardNumber`, `expireMonth`, `expireYear`, `cvc`. Yanıt `201` + `{threeDsHtml}` |
| `POST /payments/iyzico/callback` | public | Form POST. Yanıt her durumda `303` → `{frontend}/odeme/sonuc?siparis={number}`; ödeme bulunamazsa `siparis` olmadan |

**`Order` yanıtı:** `number`, `status`, `placedAt`, `paidAt`, `reservedUntil`, `items[]` (`productName`, `productSlug`, `coverImage`, `weightGrams`, `volumeMl`, `packaging`, `originRegion`, `unitPrice`, `quantity`, `lineTotal`), `subtotal`, `shippingFee`, `taxTotal`, `grandTotal`, `shippingAddress`, `billingAddress`, `customerNote`, `payment`. `coverImage` siparişte saklanmaz, katalogdan güncel hâliyle gelir, yoksa `null`.

**`payment`:** `state` = `AWAITING` (kart bekleniyor), `PROCESSING` (sonuç kesinleşiyor), `PAID`, `CLOSED` (ödenmeden kapandı); `lastFailure` (§7.2 kodu ya da `null`); `cardLast4`, `cardAssociation` (ödendiyse).

### 5.1 Checkout

Gövde: `shippingAddressId`, `billingAddressId` (boşsa teslimat adresi), `customerNote` (§5.8), `preInformationAccepted`, `distanceSalesAccepted` (ikisi de `true` olmalı), `expectedTotal`.

Tek transaction:

1. Müşteri okunur ve paylaşımlı kilitlenir; e-posta doğrulanmamışsa `409 CHECKOUT_EMAIL_NOT_VERIFIED`.
2. Sepet kilitlenir. Aynı kullanıcının checkout'ları böylece sıraya girer.
3. `Idempotency-Key` bu kullanıcıda varsa: gövde özeti aynıysa o siparişin güncel hâli döner (yine `201`); farklıysa `422 IDEMPOTENCY_KEY_REUSED`.
4. Son 1 saatte (`app.ordering.unpaid-order-window`) verilip ödenmemiş siparişlerinin sayısı 3'e (`app.ordering.max-unpaid-orders`) ulaştıysa `429 CHECKOUT_TOO_MANY_UNPAID_ORDERS` ve `Retry-After`; bekleyen sipariş olduğu gibi kalır. Sınır olmasaydı bir hesap ödemeden yeniden sipariş vererek stoğu sürekli ayrılmış tutabilirdi (4.8 güvenlik incelemesi).
4a. Kullanıcının bekleyen siparişi varsa: ödemesi işleniyorsa `409 PAYMENT_IN_PROGRESS`; değilse `CANCELLED` olur (`reason = REPLACED`).
5. Sepet F3 §5.1 kurallarıyla hesaplanır. Alınabilir satır yoksa `409 CHECKOUT_CART_EMPTY`.
6. KDV, kargo (`ShippingApi`) ve toplam hesaplanır; `expectedTotal` ile aynı değilse `409 CHECKOUT_TOTAL_CHANGED`.
7. Stok değişir: 4. adımda geri verilen ve şimdi ayrılan adetler varyant bazında netleştirilir, `variant_id` sırasıyla koşullu `UPDATE` ile uygulanır (`stock_quantity >= :qty`, `version + 1`, `updated_at`). Etkilenen satır 0 ise `409 CART_ITEM_OUT_OF_STOCK`.
8. Sipariş, satırlar, adres kopyaları, yasal onaylar (sürüm ayardan, IP istekten) ve durum geçmişi yazılır. `reserved_until = now + 15 dk` (ayar `app.ordering.reservation-ttl`).

Herhangi bir hata her şeyi geri alır: eski bekleyen sipariş ve sepet olduğu gibi kalır. Hatalı sonuç saklanmaz; aynı anahtarla yeniden denemek yeniden hesaplar.

### 5.2 Fiyat, KDV, sepet

- Satır KDV'si fiyatın içindedir: `taxAmount = lineTotal × oran / (100 + oran)`, 2 ondalık, `HALF_UP`. `taxTotal` = satırların ve kargonun KDV'si. Kargo oranı ayardır (`app.ordering.shipping-tax-rate`, varsayılan 20) ve siparişe kopyalanır.
- **Sepet, müşterinin kendi rezervasyonunu tükenmiş saymaz.** Stok sipariş anında düştüğü için, önlem alınmazsa `GET /cart` müşterinin ayırdığı ürünü "Tükendi" gösterir ya da adedini kalıcı olarak azaltır. Giriş yapmış kullanıcının sepet hesabında stok = `stockQuantity` + kullanıcının bekleyen siparişindeki adet. Bu toplam yalnızca sepette kullanılır: adet kuralları ve sepet satırının stok etiketi. Vitrin ve misafir önizlemesi gerçek stoğu gösterir. Önce rezervasyon, sonra stok okunur: arada siparişin süresi dolarsa adet en kötü ihtimalle iki kez sayılır (checkout'taki koşullu `UPDATE` yakalar), ters sırada ise hiç sayılmaz ve sepet kalıcı olarak azalırdı.
- Ödeme başarılı olunca her satırdan sipariş edilen adet düşülür; kalan 0 ya da altıysa satır silinir. Müşterinin sonradan eklediği ürünler kalır.

### 5.3 Ödeme denemesinin durumları

```
INITIATED ──► THREEDS_PENDING ──► AUTHORIZING ──► SUCCEEDED
    │               │                  │
    └───────────────┴──────────────────┴────────► FAILED
```

- `INITIATED`: kayıt açıldı, `initialize` henüz yanıtlamadı.
- `THREEDS_PENDING`: müşteri banka sayfasında. Para çekilmedi.
- `AUTHORIZING`: `auth` çağrılmak üzere ya da çağrıldı, sonuç kesin değil. Siparişte `capture_started_at` dolu: sipariş süre aşımına uğramaz, iptal edilemez, yeni ödeme ve yeni checkout kabul etmez.
- Durum yalnızca ileri gider. `AUTHORIZING`'den önceki her durumdan vazgeçmek güvenlidir, çünkü para çekilmemiştir.

### 5.4 Başlatma ve callback

**Başlatma** (`POST /orders/{number}/payments`):
1. Müşteri (paylaşımlı) ve sipariş kilitlenir. Bekleyen siparişte `capture_started_at` doluysa, süresi dolmuş olsa da `409 PAYMENT_IN_PROGRESS`; sipariş `PENDING_PAYMENT` değilse ya da süresi dolduysa `409 ORDER_NOT_PAYABLE`.
2. Anahtar bu siparişte kullanıldıysa `409 PAYMENT_ALREADY_STARTED`. Siparişteki `lastFailure` silinir: artık yeni denemeyi anlatır.
3. Siparişin `INITIATED` ve `THREEDS_PENDING` denemeleri `FAILED` (`SUPERSEDED`) olur; yeni deneme `INITIATED` açılır. Commit.
4. Transaction dışında `initialize` çağrılır. Başarılıysa `provider_payment_id` yazılır, `THREEDS_PENDING`. Kart reddedildiyse `FAILED` ve `422 PAYMENT_CARD_REJECTED`; iyzico'ya ulaşılamadıysa `FAILED` (`PROVIDER_UNAVAILABLE`) ve `502 PAYMENT_PROVIDER_UNAVAILABLE`. Yanıtın imzası doğrulanır. Yanıt beklenirken yeni bir deneme açıldıysa bu denemeye dokunulmaz; başarılı yanıtta `409 PAYMENT_ALREADY_STARTED` döner.

**Callback:**
1. Ödeme `conversationId` ile bulunur; imza sabit zamanlı karşılaştırmayla doğrulanır; `paymentId` geldiyse kayıtlı `provider_payment_id` ile aynı olmalıdır (iyzico onu yalnızca başarılı 3DS'te doldurur, o durumda zorunludur; başarısızlıkta alan boş gelir). Biri tutmazsa hiçbir şey değişmez, WARN loglanır, `303`.
2. Ödeme `THREEDS_PENDING` değilse hiçbir şey yapılmaz (ikinci callback, yerine yenisi açılmış deneme).
3. `mdStatus` 1 değilse ya da `status` `success` değilse `FAILED` (`THREEDS_FAILED`). Siparişin durumu değişmez, yalnızca `lastFailure` yazılır.
4. Sipariş kilitlenir. `PENDING_PAYMENT` değilse ya da süresi dolduysa ödeme `FAILED` (`ORDER_EXPIRED`) ve **`auth` çağrılmaz, para çekilmez**. Değilse `AUTHORIZING` ve `capture_started_at`. Commit.
5. Transaction dışında `auth` (v2) çağrılır. Sonuç §5.5'teki kurallarla tek transaction'da işlenir.

### 5.5 Sonucun işlenmesi ve mutabakat

| iyzico'nun yanıtı | Sonuç |
|---|---|
| Başarılı, `fraudStatus = 1`, imza, tutar, para birimi ve `basketId` doğru | `SUCCEEDED`; sipariş `PAID`; sepet düşülür; `payment_transactions` yazılır; onay e-postası için event |
| Banka reddi ya da `fraudStatus = -1` | `FAILED`; `capture_started_at` boşalır; sipariş yeniden ödenebilir |
| Zaman aşımı, bağlantı hatası, `5xx`, okunamayan yanıt | `AUTHORIZING` kalır |
| Bankanın net yanıt vermediğini söyleyen kodlar (10202, 10204, 10214, 10219, 10240–10242) ve banka reddi olmayan her hata kodu | `AUTHORIZING` kalır; para çekilmiş olabilir |
| `fraudStatus = 0` (inceleme) | `AUTHORIZING` kalır |
| Başarılı ama imza ya da tutar tutmuyor | `AUTHORIZING` kalır, ERROR loglanır, elle bakılır |

**Mutabakat işi** dakikada bir, 1 dakikadan eski `AUTHORIZING` ödemeleri `/payment/detail` ile sorar ve aynı tabloyla işler. iyzico ödemeyi hâlâ 3DS aşamasında gösteriyorsa (`INIT_THREEDS`, `CALLBACK_THREEDS`) `auth` oraya ulaşmamıştır; 10 dakika sonra `FAILED` (`PROVIDER_UNAVAILABLE`) sayılır. İş yalnızca seçili sağlayıcının ödemelerini sorar. 1 saati geçen her ödeme için ERROR loglanır, tahminle kapatılmaz. `auth` asla kendiliğinden ikinci kez çağrılmaz.

Uygulama `auth` sırasında kapanırsa ödeme `AUTHORIZING` kalır ve aynı iş çözer.

### 5.6 Süre aşımı

Dakikada bir: `PENDING_PAYMENT`, `reserved_until < now` ve `capture_started_at IS NULL` olan siparişler `FOR UPDATE SKIP LOCKED` ile alınır (en çok 100'lük gruplar), her biri kendi transaction'ında `EXPIRED` olur ve stoğu geri verilir. Bir siparişteki hata diğerlerini durdurmaz. Süresi dolmuş ama iş henüz çalışmamış sipariş de ödenemez (§5.4). Çalıştırma, hata veren siparişte takılmadan sıradakilerle devam eder; hata veren bir sonraki dakikada yeniden denenir. Zamanlanmış işler `app.scheduling.enabled=false` ile kapatılabilir (testlerde kapalıdır, işler doğrudan çağrılır).

### 5.7 Kilit sırası

Her akış kilitleri bu sırayla alır, gerekmeyeni atlar: **kullanıcı → sepet → sipariş → ödeme → varyant (id sırasıyla)**. Ödeme tamamlanırken önce sepet kilitlenir.

### 5.8 Validasyon ve hız sınırı

| Alan | Kural | Kod |
|---|---|---|
| `Idempotency-Key` | dolu uuid | `400 VALIDATION_FAILED` |
| adres id'leri | kullanıcının kendi adresi | `ADDRESS_NOT_FOUND` (alan kodu) |
| iki onay | `true` | `AssertTrue` |
| `customerNote` | en çok 500 karakter, tek satır: kontrol ve görünmez biçim karakteri yok (adres alanlarındaki kural) | `Size`, `NOTE_INVALID_CHARACTERS` |
| kart alanları | JSON'da string; sayı gelirse (baştaki sıfır kaybolurdu) | `400 VALIDATION_FAILED` |
| `cardNumber` | boşluklar atılır, 13–19 rakam, Luhn | `CARD_NUMBER_INVALID` |
| `expireMonth`, `expireYear` | 1–12, dört haneli yıl, geçmemiş | `CARD_EXPIRED` |
| `cvc` | 3 rakam, Amex'te 4 | `CARD_CVC_INVALID` |
| `cardHolderName` | 2–100 karakter, kontrol karakteri yok | `Size`, `CARD_HOLDER_INVALID` |

Hata yanıtı hiçbir kart alanının değerini içermez.

Hız sınırı (`429 RATE_LIMITED`): checkout kullanıcı başına 15 dakikada 20; ödeme başlatma kullanıcı başına 15 dakikada 10 (çalıntı kart denemesine karşı); callback'te yalnızca hiçbir şeyi değiştirmeyen istekler (sahte, bilinmeyen, tekrar) IP başına dakikada 60; işlenen callback sayılmaz ve sınıra takılmaz (4.8).

## 6. Durum makinesi

| Nereden | Nereye | Kim, neden |
|---|---|---|
| – | `PENDING_PAYMENT` | Checkout |
| `PENDING_PAYMENT` | `PAID` | Ödeme başarılı |
| `PENDING_PAYMENT` | `EXPIRED` | Süre doldu (`RESERVATION_EXPIRED`) |
| `PENDING_PAYMENT` | `CANCELLED` | Müşteri (`CUSTOMER`), yeni checkout (`REPLACED`), hesap silme (`ACCOUNT_DELETED`) |
| `PAID` | `PREPARING`, `CANCELLED` | Faz 5 |
| `PREPARING` | `SHIPPED`, `CANCELLED` | Faz 5 |
| `SHIPPED` | `DELIVERED` | Faz 5 |
| `DELIVERED` | `REFUNDED` | Faz 5 |

Geçişler `OrderStatus.canTransitionTo` ile tanımlıdır; tamamı bu fazda yazılır ve test edilir. Geçersiz geçiş `409 ORDER_INVALID_TRANSITION`. Her geçiş `order_status_history`'ye yazılır.

## 7. Hata kodları

### 7.1 API

| Kod | HTTP | Ne zaman |
|---|---|---|
| `CHECKOUT_EMAIL_NOT_VERIFIED` | 409 | E-posta doğrulanmamış |
| `CHECKOUT_CART_EMPTY` | 409 | Alınabilir satır yok |
| `CHECKOUT_TOTAL_CHANGED` | 409 | Güncel toplam `expectedTotal`'dan farklı |
| `CART_ITEM_OUT_OF_STOCK` | 409 | Stok ayrılamadı (var olan kod) |
| `CHECKOUT_TOO_MANY_UNPAID_ORDERS` | 429 | Ödenmemiş sipariş sınırı aşıldı (§5.1) |
| `IDEMPOTENCY_KEY_REUSED` | 422 | Aynı anahtar, farklı gövde |
| `ORDER_NOT_PAYABLE` | 409 | Sipariş ödeme beklemiyor ya da süresi doldu |
| `ORDER_INVALID_TRANSITION` | 409 | Geçersiz durum geçişi, ör. ödenmiş siparişi iptal |
| `PAYMENT_IN_PROGRESS` | 409 | Önceki ödemenin sonucu kesinleşiyor |
| `PAYMENT_ALREADY_STARTED` | 409 | Bu anahtarla ödeme zaten başlatıldı |
| `PAYMENT_CARD_REJECTED` | 422 | Kart `initialize` sırasında reddedildi |
| `PAYMENT_PROVIDER_UNAVAILABLE` | 502 | iyzico'ya ulaşılamadı; para çekilmedi |

### 7.2 Ödeme başarısızlık kodları (`payment.lastFailure`)

| Kod | iyzico |
|---|---|
| `THREEDS_FAILED` | `mdStatus` ≠ 1; banka 3DS'i hiç başlatmadı: 5099 |
| `INSUFFICIENT_FUNDS` | 10051; kart limiti aşıldı: 10224, 10248 |
| `CARD_EXPIRED` | 10054, 10229; iyzico'nun kendi denetimi: 13, 14 |
| `CVC_INVALID` | 10084, 15 |
| `CARD_NOT_PERMITTED` | 10057, 10058, 10093, 10201, 10221, 10225 |
| `CARD_DECLINED` | 10005, 10012, 10034, 10041, 10043, 12, 6001 ve bankanın (10xxx) diğer net retleri. Kayıp, çalıntı ve sahtecilik ayrıntısı müşteriye söylenmez |

`SUPERSEDED`, `ORDER_EXPIRED` ve `PROVIDER_UNAVAILABLE` yalnızca `payments.failure_code`'da durur; müşteriye `lastFailure` olarak gösterilmez. Kodlar `docs/api-conventions.md` ve `tr.json`'a girdikleri PR'da eklenir.

## 8. Modüller

Bağımlılık yönü: `payment → ordering → cart → catalog`; `ordering` ayrıca `catalog`, `identity`, `notification`'a bağlıdır. Döngü yoktur (`ModularityTest`).

| Kök arayüz | İçerik |
|---|---|
| `identity.IdentityApi` (yeni) | Müşteri (ad, soyad, e-posta, doğrulandı mı; paylaşımlı kilitle; silinmiş hesap `401`, banlı hesap `403`), kilitsiz müşteri okuma (silinmiş hesapta boş), kullanıcının tek bir adresi |
| `catalog.CatalogApi` (ek) | `VariantSnapshot`'a `sku`, `taxRate`, `productType`, `lowStockThreshold` (sepet stok etiketini yeniden hesaplar); stok değişimi: varyant başına net adet, id sırasıyla, yetersizse hata |
| `cart.CartApi` (yeni) | Sepeti kilitle; alınabilir satırları ver; sipariş edilen adetleri düş. Alınabilir satırlar, bekleyen sipariş iptal edilmeden **önce** istenir (§5.1 adım 4–5, kriter 9) ve sepette hiçbir düzeltmeyi kaydetmez: müşteri bildirimi bir sonraki sepet isteğinde görür |
| `cart.ReservedStock` (yeni) | Kullanıcının bekleyen siparişindeki adetler. **Arayüzü `cart` tanımlar, `ordering` uygular**: `cart` `ordering`'e bağımlı olmaz |
| `ordering.OrderingApi` (yeni) | Yeni deneme için siparişi kilitle ve ver (alıcı ve adreslerle), sepeti ve siparişi kilitle, çekimi başlat, ödendi, ödeme başarısız |

- `UserDeleted` dinleyicisi (aynı transaction): bekleyen sipariş iptal olur, stok döner. Kilit sırası (§5.7) için sepetin dinleyicisinden sonra çalışır. Ödeme kesinleşiyorsa hesap silme `409 PAYMENT_IN_PROGRESS` ile reddedilir. Geçmiş siparişler ve adres kopyaları kalır.
- **Onay e-postası** `PAID` olunca gider: sipariş no, satırlar, toplamlar, teslimat adresi, sipariş linki. Spring Modulith event kayıt defteri kullanılır: event siparişle aynı transaction'da yazılır, gönderim commit'ten sonradır, başarısız olan periyodik olarak yeniden denenir. Bu yüzden `NotificationApi`'ye hatayı çağırana bildiren senkron bir metot eklenir; dinleyici `ordering`'dedir. Aynı e-postanın nadiren iki kez gitmesi kabul edilir.
  - Kütüphane: `spring-modulith-events-jdbc` (JPA ile aynı transaction'a katılır). Event `ordering.OrderPaid`'dir ve yalnızca sipariş id'sini taşır; sipariş ve alıcı gönderim anında okunur. Dinleyici transaction'sızdır: SMTP beklenirken veritabanı bağlantısı tutulmaz.
  - Başarısız olanlar 5 dakikada bir yeniden denenir. 864 denemeden (yaklaşık 3 gün) sonra vazgeçilir; kayıt `ABANDONED` olarak tabloda kalır.
  - Uygulama gönderim bitmeden kapanırsa kayıt 15 dakika sonra başarısız sayılır ve yeniden denenir.
  - Tamamlanan kayıtlar 7 gün sonra silinir.
  - Hesap bu arada silindiyse e-posta gitmez. Banlı hesabın ödenmiş siparişinin e-postası gider.
  - SMTP hatasının mesajı loglanmaz (müşterinin adresini içerebilir), yalnızca hata tipleri loglanır.

### 8.1 `PaymentGateway`

- `initialize`, `authorize`, `retrieve`, `verifyCallback`. İptal ve iade Faz 5.1'de eklenir.
- Seçim: `app.payment.provider` = `mock` (varsayılan: `local`, `test`) ya da `iyzico` (`dev`, `prod`). `prod` başka bir değerle açılmaz (depolamadaki `required-provider` kalıbı). `local` profili `.env` anahtarlarıyla iyzico sandbox'a bağlanabilir (4.7).
- Ayarlar: `IYZICO_BASE_URL`, `IYZICO_API_KEY`, `IYZICO_SECRET_KEY`, kimlik numarası (`app.payment.iyzico.identity-number`), callback için backend'in dış adresi (`APP_BACKEND_URL`, local `http://localhost:8080`, prod'da zorunlu ve https).
- **Yalnızca sandbox** (ADR-0004): `IYZICO_BASE_URL` `https://sandbox-api.iyzipay.com` değilse uygulama hiçbir profilde açılmaz. iyzico seçiliyken anahtarların eksik olması da açılışı durdurur.
- Bağlantı zaman aşımı 5 sn, okuma 30 sn (iyzico öneri vermiyor; deneme sonrası ayarlanır).

**iyzico ayrıntıları** (resmi doküman, 2026-12-15):

| Konu | Değer |
|---|---|
| Uçlar | `POST /payment/3dsecure/initialize`, `/payment/v2/3dsecure/auth`, `/payment/detail` |
| Kimlik başlığı | `IYZWSv2 ` + base64(`apiKey:…&randomKey:…&signature:…`), imza = HMAC-SHA256(`randomKey + path + body`) hex. İmzalanan gövde, gönderilen baytların aynısı olmalıdır |
| Yanıt imzası | HMAC-SHA256 hex, alanlar `:` ile birleşir, tutarların sondaki sıfırları atılır (`50.00` → `50`, `10.50` → `10.5`) |
| İmza alanları | initialize: `paymentId, conversationId` · callback: `conversationData, conversationId, mdStatus, paymentId, status` · auth ve detail: `paymentId, currency, basketId, conversationId, paidPrice, price` |
| Sepet | `basketItems` toplamı `price`'a eşit olmalı. Her sipariş satırı bir kalem (`lineTotal`), kargo > 0 ise ayrı kalem. `price = paidPrice = grandTotal`, `basketId = orderNumber` |
| `auth` v2 | `paymentId` yanında `paidPrice`, `basketId`, `currency` ister; hepsi bizim ödeme kaydımızdan gelir. Callback'teki `conversationData` varsa aynen geri gönderilir |
| Alıcı | Ad, soyad, e-posta hesaptan (hesapta ad yoksa teslimat adresindeki isim); telefon ve adres teslimat adresinden; IP istekten |
| Idempotency | iyzico anahtar desteklemiyor, aynı `conversationId`'yi reddetmiyor. Tekrar koruması bizdedir |

**Sandbox'ta görülenler** (4.3b, 2026-12-16):
- Callback bir form POST'udur ve `http://localhost:8080` kabul edilir; lokalde tünel gerekmez.
- `Accept-Encoding` iki ayrı başlık olarak gelirse iyzico `200` ve boş gövde döner. Spring'in JDK istemcisi böyle gönderdiği için sıkıştırma kapalıdır.
- `/payment/detail`: yanıtı kaybolan çekimde `SUCCESS`, reddedilende `FAILURE` ve aynı hata kodu, bankaya hiç gidilmemişse `INIT_THREEDS`, SMS girilmiş ama `auth` çağrılmamışsa `CALLBACK_THREEDS`.
- "General error" kartı (`4130111111111118`) `10202` döner: sonuç önce belirsiz kalır, mutabakat işi `FAILURE` görüp kapatır.

**Mock:** aynı form alanları ve imzayla callback üretir, böylece callback kodu ikisinde aynıdır. 3DS sayfasını backend sunar (kod `283126` başarı, diğerleri hata). iyzico'nun sandbox kart numaralarını tanır: `5528790000000008` başarı, `4111111111111129` yetersiz bakiye, `4129111111111111` ret, `4131111111111117` `mdStatus` 0. Ayrıca `374427000000003` Amex başarı, `4125111111111115` süresi dolmuş, `4124111111111116` hatalı CVC, `4123111111111117` izin verilmeyen işlem. Başka her numara `initialize`'da reddedilir. Mock uçları `iyzico` seçiliyken yoktur ve API dokümanına girmez (callback de). `provider` ayarının kodda varsayılanı yoktur: unutulursa uygulama açılmaz.

### 8.2 Güvenlik

- Kart DTO'su ve komutları `toString`'de hiçbir alan göstermez. HTTP gövde loglaması açılmaz. iyzico'dan gelen hata metni loglanmaz, yalnızca kodu loglanır. Kart alanları, yazdırılınca `***` görünen bir tiptir (`SensitiveText`); böylece kütüphane logları da numarayı göremez. Okunamayan JSON gövdesinin Jackson mesajı gövdeden parça içerdiği için, tüm uçlarda içeriksiz bir mesajla değiştirilir.
- **Callback'in CORS'u:** tarayıcı, iyzico ya da banka sayfasından gelen form POST'una `Origin` başlığı ekler; `/api/v1/**` kuralı bunu `403` ile keserdi. Callback yolu (ve mock sayfası) için, kimlik bilgisi taşımayan ayrı bir CORS kuralı, genel kuraldan **önce** kaydedilir.
- Callback `Authorization` başlığını yok sayar (`CART_PREVIEW` kalıbı). Yönlendirme adresi ayardaki frontend'dir, istekten hiçbir değer alınmaz; sipariş numarası veritabanından gelir.

## 9. Frontend

Rotalar (giriş zorunlu, vitrin layout'u): `/odeme/adres`, `/odeme/ozet`, `/odeme/kart/:no`, `/odeme/sonuc`, `/hesabim/siparisler`, `/hesabim/siparisler/:no`. Kod `src/features/checkout`; sipariş listesi ve detayı `src/features/account`. İkisinin ortak parçaları (durum rozeti, sipariş özeti) `src/shared/order`.

- **Sepet:** "Ödemeye geç" etkinleşir → `/odeme/adres`. Misafirin düğmesi girişten sonra yine sepete döner. "Ödeme yakında" notu kalkar.
- **Adım göstergesi:** Adres · Özet · Ödeme. Sepet boşsa ilk iki adım `/sepet`'e yönlendirir.
- **Adres:** kayıtlı adresler radyo kartları, varsayılan seçili. "Fatura adresim aynı" işaretli gelir; kaldırılınca ikinci seçim açılır. Adres yoksa ya da yenisi istenirse var olan adres formu açılır, kayıttan sonra geri dönülür. E-posta doğrulanmamışsa açıklama ve "Doğrulama e-postası gönder", "Devam" kapalı. Seçim adres çubuğunda taşınır (`?teslimat=…&fatura=…`), sayfa yenilense de kalır.
- **Özet:** adresler (değiştir linki), satırlar, ara toplam, kargo, toplam (KDV dahil), sipariş notu, iki onay kutusu. Metinler tarayıcıda siparişin bilgileriyle doldurulan bir pencerede açılır. `CHECKOUT_TOTAL_CHANGED` ve `CART_ITEM_OUT_OF_STOCK`'ta sepet yeniden çekilir, uyarı gösterilir, onaylar sıfırlanır. Anahtar, deneme başına üretilir; ağ hatasında aynı anahtarla, sunucunun hata yanıtından sonra yeni anahtarla denenir.
- **Kart:** kalan süre, kart formu, sipariş özeti, "Vazgeç" (onaylı, siparişi iptal eder). Numara dörtlü gruplanır (Amex 4-6-5), marka ilk hanelerden tanınır (Visa, Mastercard, Troy, Amex), Luhn. `autocomplete="cc-number"` vb. Kart alanları yalnızca formun belleğindedir: store'a, TanStack Query önbelleğine, adres çubuğuna ve loglara girmez; gönderimden sonra temizlenir. Süre dolunca form kapanır, "Sepete dön" çıkar. Sayfa, `lastFailure` varsa nedenini gösterir.
- **3DS:** `threeDsHtml` geçerli sayfanın yerine yeni belge olarak yazılır (tam sayfa, iframe değil: bankaların çerçeve yasağı ve dönüş yönlendirmesi sorun çıkarırdı). HTML React ağacına hiçbir zaman girmez. Geri tuşu kart sayfasını yeniden açar; yeni deneme eskisini geçersiz kılar.
- **Sonuç:** sipariş çekilir. `PAID`: teşekkür, sipariş no, özet, "Siparişlerim"; sepet önbelleği yenilenir. `PROCESSING`: "Ödemen kontrol ediliyor", 3 saniyede bir yenilenir, 1 dakika sonra durur ve e-posta ile haber verileceğini söyler. `AWAITING`: ret nedeni ve "Tekrar dene". `CLOSED`: süre doldu, **para çekilmediği** açıkça yazar.
- **Siparişlerim** (Figma `5:78`): sipariş, tarih, durum, toplam; mobilde kart. Bekleyen siparişte "Ödemeyi tamamla". Detay: satırlar, adresler, toplamlar, durum.
- Yasal sayfalar: ön bilgilendirme ve mesafeli satış metinlerinin taslağı yazılır, `/mesafeli-satis` yer tutucusunun yerine geçer. Taslak oldukları metinde belirtilir.
- **Tasarımdan sapmalar** (4.5a; tasarım ile spec çeliştiğinde ya da verisi olmadığında spec geçerli): kart kaydetme, kargo firması ve tahmini teslimat, takip numarası, destek telefonu yok. Sipariş notu en çok 500 karakter. Yeni adres her zaman hesaba kaydedilir. Onay kutuları işaretsiz gelir. Kabul edilen kartlara American Express eklendi. Başarısız ödemede kartın son haneleri gösterilmez.
- **Faz 6.3'e ertelenen (4.8):** 3DS HTML'i mağazanın kendi kökeninde çalışır; iyzico ya da banka ele geçirilirse oturumu kullanabilir. CSP ile birlikte ele alınacak (ör. yalnızca formu ayıklayıp göndermek).
- Faz 6.3'teki CSP, `form-action`'da iyzico ve banka sayfalarına izin vermelidir.

## 10. Kabul kriterleri

1. **Mutlu yol.** *Given* doğrulanmış müşteri, sepette 2 satır, *when* adres, özet, başarılı kart ve doğru SMS kodu, *then* sipariş `PAID`, stok sipariş adedi kadar azalmış, sepet boş, sonuç sayfası ve Siparişlerim'de görünür, onay e-postası gider.
2. **Ret ve yeniden deneme.** *When* yetersiz bakiye kartı, *then* sipariş `PENDING_PAYMENT` kalır, sayfa nedeni söyler, aynı sipariş başka kartla ödenir.
3. **Süre aşımı.** *Given* ödenmemiş sipariş, *when* 15 dakika geçer ve iş çalışır, *then* `EXPIRED`, stok geri gelir. İş ikinci kez çalışınca stok yeniden artmaz.
4. **Son ürün.** *Given* stok 1, *when* 10 farklı kullanıcı aynı anda checkout yapar, *then* tam 1'i `201`, diğerleri `409`; stok 0, negatif değil.
5. **Çapraz sıra.** A ve B ürünlerini ters sırayla alan eşzamanlı checkout'lar deadlock'a düşmez.
6. **Toplam değişti.** *Given* özet açıkken fiyat değişti, *when* onay, *then* `409 CHECKOUT_TOTAL_CHANGED`, sipariş ve stok değişikliği yok.
7. **Tükenen satır.** *Given* biri tükenmiş iki satır, *then* sipariş yalnızca diğerini içerir; ödemeden sonra tükenen satır sepette durur.
8. **Checkout tekrarı.** Aynı anahtar ve gövde: tek sipariş, stok bir kez düşer, aynı numara döner; eşzamanlı iki istekte de. Farklı gövde `422`.
9. **Tek bekleyen sipariş.** *Given* stok 1 ve o ürün müşterinin bekleyen siparişinde, *when* aynı sepetle yeni checkout, *then* eskisi `CANCELLED`, yenisi oluşur, stok 0.
10. **Kendi rezervasyonu.** *Given* stok 5, sepette 3 ve bekleyen sipariş 3, *when* `GET /cart`, *then* adet 3 kalır, bildirim yoktur. Başka kullanıcının sepetinde gerçek stok (2) geçerlidir.
11. **Geç callback.** *Given* süresi dolmuş sipariş (iş çalışmış ya da çalışmamış), *when* başarılı 3DS callback'i, *then* `auth` hiç çağrılmaz, sipariş `PAID` olmaz.
12. **İkinci callback.** Aynı callback iki kez, eşzamanlı da olsa: `auth` bir kez çağrılır.
13. **Sahte callback.** İmzası ya da `paymentId`'si yanlış callback hiçbir şeyi değiştirmez.
14. **Belirsiz sonuç.** *Given* `auth` zaman aşımına uğradı, *then* sipariş `EXPIRED` olmaz ve iptal edilemez; mutabakat başarılı bulursa `PAID`, başarısız bulursa yeniden ödenebilir olur.
15. **Eski deneme.** *Given* iki sekmede iki deneme, *when* ilkinin callback'i gelir, *then* `auth` çağrılmaz; ikincisi ödenebilir.
16. **Vazgeçme.** Bekleyen sipariş iptal edilir, stok döner; ödenmiş siparişte `409 ORDER_INVALID_TRANSITION`.
17. **Yetki.** Uçlar token olmadan `401` (callback hariç); başkasının siparişi görüntüleme, iptal ve ödemede `404`. Doğrulanmamış e-posta `409`. Başkasının adresi `400`.
18. **Kopya.** Sipariş sonrası ürün adı, fiyatı ve adres değişse de sipariş aynı kalır.
19. **Para hesabı.** `grandTotal = subtotal + shippingFee`; KDV ayrıştırması %1, %10, %20 ve kuruş yuvarlaması; iyzico kalem toplamı `price`'a eşit, eşiğin altında kargo kalemiyle.
20. **Kart verisi sızmaz.** Başarı, ret, validasyon hatası, bozuk JSON ve iyzico hatası akışlarında, tüm seviyelerdeki loglarda ve veritabanının hiçbir tablosunda kart numarası, CVC ve son kullanma tarihi yoktur.
21. **CORS.** Yabancı `Origin`'li callback işlenir; aynı `Origin` ile `POST /checkout` reddedilir.
22. **Hesap silme.** Bekleyen sipariş iptal, stok döner, geçmiş siparişler kalır; ödeme kesinleşirken silme `409`.
23. **E-posta kaybolmaz.** SMTP kapalıyken ödenen siparişin e-postası, SMTP açılınca gider.
24. **Onaylar.** Onaylardan biri `false` ise `400`; siparişle iki belge, sürüm ve IP kaydedilir.
25. **Hız sınırı.** 15 dakikada 11'inci ödeme başlatma `429`.
26. **Frontend.** Kart formu doğrulamaları ve temizlenmesi, süre dolunca form kapanır, sonuç sayfasının dört durumu, çift tıklamada tek istek.

**Faz 4 bitiş kriterleri (PLAN §15):** sandbox'ta 3DS ile sipariş (1, 4.7'de elle) · ret kartında `PENDING_PAYMENT` ve yeniden deneme (2) · 15 dakika sonra `EXPIRED` ve stok iadesi (3) · eşzamanlılık testi (4).

## 11. Test listesi

**Backend**
- Birim: durum makinesinin tüm geçişleri; KDV ve toplam; Luhn ve son kullanma; net stok hesabı; iyzico imzaları ve tutar normalleştirmesi (dokümandaki örneklerle); hata kodu eşlemesi.
- Entegrasyon: kriter 1–3, 6–11, 13–19, 21–25 (mock gateway, `MutableClock`).
- Eşzamanlılık: 4, 5, 8, 12; süre aşımı ile callback'in yarışı; iptal ile ödeme başlatmanın yarışı.
- iyzico adapter'ı: istek biçimi, imza, başarı, ret, imza hatası, `5xx`, zaman aşımı.
- Kart verisi: 20 (log yakalama ve tüm tabloların taranması).
- Ayarlar: `prod`, `mock` ile ya da iyzico anahtarları olmadan açılmaz.

**Frontend:** 26; adres ve özet adımlarının hata durumları; Siparişlerim (dolu, boş, bekleyen); kart verisinin store'lara ve `localStorage`/`sessionStorage`'a girmediği.

**Elle (4.7):** iyzico sandbox, başarı ve ret kartları.

## 12. Açık noktalar

| Konu | Ne zaman |
|---|---|
| iyzico'nun aynı ödeme için ikinci `auth`'a yanıtı (dokümanda yok; biz çağırmıyoruz) | Denenmedi; bilgi için |
| Ürünlerin ve kargonun gerçek KDV oranı | Gerçek satıştan önce, mali müşavir |
| Yasal metinler, sözleşmenin müşteriye kalıcı kopyası | Gerçek satıştan önce, hukukçu |
| Kimlik numarası politikası | Gerçek satıştan önce |
