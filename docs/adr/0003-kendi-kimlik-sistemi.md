# ADR-0003: Kendi kimlik sistemimiz (JWT access + rotasyonlu refresh token)

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-07

## Bağlam
İzin tabanlı roller, hesap kilitleme ve audit gereksinimleri var. Supabase Auth kullanılmayacak (bkz. ADR-0002).

## Karar
Spring Security ile kendi kimlik sistemimiz.

| Token | Biçim | Ömür | Saklama |
|---|---|---|---|
| Access | JWT, RS256 | 15 dakika | Frontend belleğinde (localStorage'da değil) |
| Refresh | Opak, 256 bit rastgele; DB'de SHA-256 hash'i | 30 gün | `httpOnly; Secure; SameSite=Strict; Path=/api/v1/auth` cookie |

- Her `/auth/refresh` çağrısında token yenilenir, eskisi iptal edilir.
- Kullanılmış bir refresh token tekrar gelirse aynı `family_id`'deki tüm token'lar iptal edilir.
- Auth uçları ek olarak `X-Requested-With` başlığını kontrol eder.
- İmza anahtarları ortam değişkeninden okunur, repo'da bulunmaz.

## Sonuçlar
- Artı: Token modeli ve yetkiler tamamen kontrolümüzde.
- Eksi: Güvenlik sorumluluğu bizde. Faz 1 sonunda güvenlik incelemesi zorunlu kapıdır.
- Eksi: Access token anında iptal edilemez; ban en geç 15 dakika içinde etkili olur.
