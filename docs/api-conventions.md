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

## Idempotency
`POST /checkout` ve `POST /orders/{id}/payments` için `Idempotency-Key` başlığı zorunlu.
- Aynı anahtar + aynı gövde: önceki yanıt aynen döner.
- Aynı anahtar + farklı gövde: `422`.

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

`errors` yalnızca validasyon hatalarında bulunur. `errors[].code` çoğunlukla kısıtın adıdır (`Email`, `Size`, `NotBlank`); bazı kurallar kendi kodunu verir (ör. şifre için `PASSWORD_TOO_SHORT`, `PASSWORD_TOO_LONG`, `PASSWORD_TOO_COMMON`; ad ve soyad için `NAME_INVALID_CHARACTERS`; telefon için `Phone`; adreste bilinmeyen ilçe için `DISTRICT_NOT_FOUND`; adres başlığı, alıcı adı veya adres satırında kontrol ya da biçim karakteri için `ADDRESS_INVALID_CHARACTERS`).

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
| `ACCOUNT_LAST_ADMIN` | 409 | Son `ACTIVE` admin hesabı silinemez |
| `ADDRESS_LIMIT_REACHED` | 409 | Adres sınırına (10) ulaşıldı |
| `CART_ITEM_OUT_OF_STOCK` | 409 | Stok yetersiz |
| `ORDER_INVALID_TRANSITION` | 409 | Geçersiz durum geçişi |

Sepet önizleme **uyarı** kodları (hata değildir): `PRICE_CHANGED`, `OUT_OF_STOCK`, `QUANTITY_REDUCED`, `UNAVAILABLE`.
