# API konvansiyonları

## Yollar
- Temel yol `/api/v1`. Kaynak adları İngilizce ve çoğul: `/products`, `/orders`.
- Admin uçları `/api/v1/admin/...` altındadır.
- Yetki izin bazlıdır: `@PreAuthorize("hasAuthority('catalog:write')")`.
- Başka kullanıcının kaynağı istendiğinde `403` değil **`404`** döner.

## İstek ve yanıt
- DTO'lar Java `record`. Entity'ler API'den dönmez.
- Tarihler ISO-8601, UTC. Gösterim `Europe/Istanbul`.
- Para JSON'da string: `"349.90"`.
- Sayfalama: `?page=0&size=20&sort=price,asc`

```json
{ "content": [], "page": { "number": 0, "size": 20, "totalElements": 0, "totalPages": 0 } }
```

## Önbellek
Varsayılan `no-store`'dur (Spring Security). İstisnalar (F6 spec §5.2):
- Ürün listesi ve ürün: `no-cache` ve `ETag`. Tarayıcı her seferinde sorar, yanıt aynıysa gövdesiz `304` alır.
- Kategoriler ve filtre değerleri: 60 saniye ve `ETag`. İller ve ilçeler: 1 gün. `/media/**`: 1 yıl.

Hata yanıtları hiçbir uçta saklanmaz. Kullanıcıya özel bir yanıta `Cache-Control` yazma.

## İstek kimliği
Her yanıt `X-Request-Id` taşır (hata yanıtları dahil). Aynı kimlik, isteğin ve başlattığı e-postaların log satırlarında `requestId` olarak bulunur. Kimliği sunucu üretir; istemcinin gönderdiği `X-Request-Id` yok sayılır. İstek başına bir satır yazılır (yöntem, yol, durum, süre); bu satıra sorgu dizesi, başlık, gövde, IP ya da kullanıcı bilgisi ekleme. Yol loglandığı için kişisel veri ya da token'ı yola koyma.

## Idempotency
`POST /checkout` ve `POST /orders/{number}/payments` için `Idempotency-Key` başlığı (uuid) zorunlu (F4 spec §5).
- Checkout, aynı anahtar + aynı gövde: yeni sipariş oluşmaz, aynı siparişin güncel hâli döner. Farklı gövde: `422`.
- Ödeme, aynı anahtar: `409`; ikinci bir deneme açılmaz. 3DS sayfası saklanmadığı için önceki yanıt dönmez, istemci yeni anahtarla yeniden başlar.
- Hatayla biten checkout saklanmaz; aynı anahtarla yeniden denenebilir.

## Hatalar
RFC 9457 `ProblemDetail` (`application/problem+json`) ve makine tarafından okunabilir `code`. Backend kullanıcıya gösterilecek Türkçe cümle döndürmez; frontend mesajı `code` üzerinden kendi i18n dosyasından üretir.

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "instance": "/api/v1/auth/register",
  "code": "VALIDATION_FAILED",
  "errors": [{ "field": "email", "code": "Email" }]
}
```

`errors` yalnızca validasyon hatalarında bulunur. `errors[].code` çoğunlukla kısıtın adıdır (`Email`, `Size`, `NotBlank`); bazı kurallar kendi kodunu verir (ör. şifre için `PASSWORD_TOO_SHORT`, `PASSWORD_TOO_LONG`, `PASSWORD_TOO_COMMON`; ad ve soyad için `NAME_INVALID_CHARACTERS`; telefon için `Phone`; adreste bilinmeyen ilçe için `DISTRICT_NOT_FOUND`; adres başlığı, alıcı adı veya adres satırında kontrol ya da biçim karakteri için `ADDRESS_INVALID_CHARACTERS`; katalogda `translations` anahtarları tam olarak `tr` değilse `LOCALE_UNSUPPORTED`, eski fiyat fiyattan büyük değilse `compareAtPrice` alanında `COMPARE_AT_PRICE_NOT_GREATER`, varyantta ne ağırlık ne hacim varsa `weightGrams` alanında `VARIANT_SIZE_REQUIRED`, KDV oranı 0, 1, 10 veya 20 değilse `TAX_RATE_INVALID`, üründe bilinmeyen kategori için `categoryId` alanında `CATEGORY_NOT_FOUND`, görsel sırası ürünün görsellerini tam olarak bir kez içermiyorsa `imageIds` alanında `IMAGE_ORDER_MISMATCH`; sepet isteğinde aynı varyant iki kez varsa `items[1].variantId` gibi bir alanda `CART_DUPLICATE_VARIANT`; siparişte kullanıcının olmayan adres için `shippingAddressId` ya da `billingAddressId` alanında `ADDRESS_NOT_FOUND`, sipariş notunda kontrol ya da biçim karakteri için `NOTE_INVALID_CHARACTERS`; ödemede geçersiz kart numarası için `CARD_NUMBER_INVALID`, geçmiş ya da var olmayan son kullanma tarihi için `expireMonth` ya da `expireYear` alanında `CARD_EXPIRED`, hatalı güvenlik kodu için `CARD_CVC_INVALID`, kart sahibi adında kontrol ya da biçim karakteri için `CARD_HOLDER_INVALID`; kargo firması ya da takip numarasında kontrol ya da biçim karakteri için `SHIPMENT_INVALID_CHARACTERS`; iptal, iade ya da engelleme nedeninde aynı karakterler için `REASON_INVALID_CHARACTERS`; boş görsel dosyası için `file` alanında `NotEmpty`). İç içe alanlar yol olarak yazılır: `translations[tr].slug`, `variants[0].price`. Sorgu parametresinde bilinmeyen enum değeri (ör. `type=NECTAR`) `400 VALIDATION_FAILED` döner; arama metni (`q`) olmadan `sort=relevance` istenirse `sort` alanında `SORT_REQUIRES_QUERY` gelir.

Para alanları (ADR-0006) yanıtta her zaman 2 ondalıklı string'dir (`"349.90"`); istekte string (`"349.9"`) ya da JSON sayısı kabul edilir. OpenAPI'de `type: string, format: decimal`.

`/api/**` dışında izin verilmeyen bir yol, var olmayan bir yol gibi `404 RESOURCE_NOT_FOUND` döner.

## Hata kodları
Biçim: `ALAN_DURUM`. Yeni bir kod eklendiğinde bu tabloya ve `tr.json`'a yazılır.

| Kod | HTTP | Anlam |
|---|---|---|
| `VALIDATION_FAILED` | 400 | Girdi doğrulanamadı |
| `RESOURCE_NOT_FOUND` | 404 | Kaynak yok veya erişilemez |
| `INTERNAL_ERROR` | 500 | Beklenmeyen hata (ayrıntı sızdırılmaz) |
| `REQUEST_NOT_SUPPORTED` | 4xx | İstek biçimi desteklenmiyor (yöntem 405, içerik tipi 415, kabul edilmeyen yanıt tipi 406 vb.) |
| `RATE_LIMITED` | 429 | Çok fazla istek; `Retry-After` başlığındaki saniye kadar beklenmeli |
| `AUTH_INVALID_CREDENTIALS` | 401 | E-posta veya şifre hatalı |
| `AUTH_TOO_MANY_ATTEMPTS` | 429 | Bu e-postayla çok fazla hatalı giriş denemesi; `Retry-After` başlığındaki saniye kadar beklenmeli |
| `AUTH_UNAUTHENTICATED` | 401 | Access token yok, geçersiz veya süresi dolmuş |
| `AUTH_REFRESH_INVALID` | 401 | Refresh token yok, geçersiz, süresi dolmuş veya iptal edilmiş (cookie silinir) |
| `AUTH_ACCESS_DENIED` | 403 | Yetki yok |
| `AUTH_ACCOUNT_DISABLED` | 403 | Hesap engellenmiş |
| `AUTH_CSRF_CHECK_FAILED` | 403 | `/api/v1/auth/**` altındaki `POST` isteğinde `X-Requested-With: XMLHttpRequest` başlığı eksik |
| `AUTH_TOKEN_INVALID` | 400 | Doğrulama veya sıfırlama linki geçersiz, kullanılmış veya süresi dolmuş (üçü ayırt edilmez) |
| `AUTH_EMAIL_ALREADY_VERIFIED` | 409 | E-posta zaten doğrulanmış |
| `AUTH_CURRENT_PASSWORD_INCORRECT` | 400 | Mevcut şifre yanlış (şifre değiştirme, hesap silme) |
| `ACCOUNT_LAST_ADMIN` | 409 | Son `ACTIVE` admin hesabı silinemez, engellenemez, rolü alınamaz |
| `USER_SELF_CHANGE` | 409 | Admin kendi hesabını engelleyemez, kendi rolünü alamaz |
| `USER_STATUS_CONFLICT` | 409 | Hesabın durumu bu işleme uygun değil (zaten engelli, engelli değil, rol için `ACTIVE` değil) |
| `ADDRESS_LIMIT_REACHED` | 409 | Adres sınırına (10) ulaşıldı |
| `PRODUCT_SLUG_TAKEN` | 409 | Ürün adresi (slug) kullanımda |
| `CATEGORY_SLUG_TAKEN` | 409 | Kategori adresi (slug) kullanımda |
| `SKU_TAKEN` | 409 | SKU kullanımda |
| `VARIANT_DUPLICATE` | 409 | Üründe aynı boyut ve ambalajda bir varyant zaten var |
| `CATEGORY_NOT_EMPTY` | 409 | Kategoride ürün var, silinemez |
| `PRODUCT_NO_ACTIVE_VARIANT` | 409 | Aktif varyantı olmayan ürün aktifleştirilemez |
| `IMAGE_LIMIT_REACHED` | 409 | Ürün başına görsel sınırına (8) ulaşıldı |
| `IMAGE_UNSUPPORTED_TYPE` | 415 | Görsel türü desteklenmiyor (JPEG, PNG, WebP; dosya içeriğine bakılır) |
| `IMAGE_TOO_LARGE` | 413 | Görsel 5 MB'tan büyük |
| `CONCURRENT_MODIFICATION` | 409 | Kayıt okunduktan sonra değişti (`version` uyuşmadı) |
| `CART_ITEM_UNAVAILABLE` | 409 | Sepete eklenmek istenen varyant satışta değil |
| `CART_ITEM_OUT_OF_STOCK` | 409 | Stok yetersiz |
| `CART_LINE_LIMIT_REACHED` | 409 | Sepetteki farklı ürün sınırına (30) ulaşıldı |
| `FAVORITE_LIMIT_REACHED` | 409 | Favori sınırına (200) ulaşıldı |
| `CHECKOUT_EMAIL_NOT_VERIFIED` | 409 | E-postası doğrulanmamış hesap sipariş veremez |
| `CHECKOUT_CART_EMPTY` | 409 | Sepette alınabilir ürün yok |
| `CHECKOUT_TOO_MANY_UNPAID_ORDERS` | 429 | Son 1 saatte 3 siparişi ödenmeden kalan müşteri yenisini veremez (`Retry-After`) |
| `CHECKOUT_TOTAL_CHANGED` | 409 | Sepetin güncel toplamı müşterinin onayladığı toplamdan (`expectedTotal`) farklı |
| `IDEMPOTENCY_KEY_REUSED` | 422 | Aynı `Idempotency-Key` başka bir istekle kullanılmış |
| `ORDER_INVALID_TRANSITION` | 409 | Geçersiz durum geçişi |
| `ORDER_NOT_PAYABLE` | 409 | Sipariş ödeme beklemiyor ya da ödeme süresi doldu |
| `PAYMENT_IN_PROGRESS` | 409 | Siparişin ödeme sonucu henüz kesinleşmedi (yeni ödeme, iptal, yeni sipariş, hesap silme) |
| `PAYMENT_ALREADY_STARTED` | 409 | Bu `Idempotency-Key` ile ödeme zaten başlatıldı ya da başka bir deneme bunun yerini aldı; yeni anahtarla yeniden başlanır |
| `PAYMENT_CARD_REJECTED` | 422 | Kart, 3D Secure'a geçmeden reddedildi; nedeni siparişin `payment.lastFailure` alanında |
| `PAYMENT_PROVIDER_UNAVAILABLE` | 502 | Ödeme kuruluşuna ulaşılamadı, para çekilmedi |
| `REFUND_IN_PROGRESS` | 409 | Siparişin iadesi sürüyor: yeni iade, durum ilerletme ya da son istekten 1 dakika geçmeden yeniden deneme ve işaretleme |
| `REFUND_PROVIDER_MISMATCH` | 409 | Ödeme, uygulamada seçili olmayan sağlayıcıyla alınmış |
| `REFUND_NOT_OPEN` | 409 | Yeniden denenecek ya da işaretlenecek açık iade yok |
| `REFUND_PARTLY_DONE` | 409 | Bir kısmı iade edilmiş iade "iade edilmedi" işaretlenemez |

İptal ve iade uçları, sağlayıcı reddetse ya da yanıtı belirsiz kalsa da `200` döner; sonuç iadenin `status` alanındadır (`SUCCEEDED`, `FAILED`, `PENDING`). `FAILED`'ın nedeni `failureCode`'dadır: `TRY_TOMORROW`, `NOT_REFUNDABLE`, `REFUSED`, `MARKED_NOT_REFUNDED`.

Siparişin `payment.lastFailure` alanı son ödeme denemesinin neden başarısız olduğunu söyler: `THREEDS_FAILED`, `INSUFFICIENT_FUNDS`, `CARD_EXPIRED`, `CVC_INVALID`, `CARD_NOT_PERMITTED`, `CARD_DECLINED` (`tr.json`: `paymentFailure`).

Sepet **bildirim** kodları (hata değildir, sepet yanıtının `notices` alanında döner): `QUANTITY_REDUCED`, `OUT_OF_STOCK`, `UNAVAILABLE`, `LINE_LIMIT`.
