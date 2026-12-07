# ADR-0005: Stok rezervasyonu sipariş oluşturulurken yapılır, 15 dakika geçerlidir

- **Durum:** Kabul edildi (Faz 4 spec'inde gözden geçirilecek)
- **Tarih:** 2026-12-07

## Bağlam
3DS ödeme dakikalar sürebilir. Stok ödemeden sonra düşülürse parası alınmış ama stokta olmayan sipariş oluşabilir.

## Karar
- `POST /checkout` tek transaction içinde stoğu düşer ve siparişi `PENDING_PAYMENT`, `reserved_until = now() + 15 dk` ile oluşturur.
- Stok koşullu `UPDATE ... WHERE stock_quantity >= :qty` ile düşülür; satırlar deadlock'u önlemek için `variant_id` sırasıyla işlenir. DB'de `CHECK (stock_quantity >= 0)` vardır.
- Zamanlanmış iş süresi dolan siparişleri `EXPIRED` yapar ve stoğu iade eder (`FOR UPDATE SKIP LOCKED`).
- Başarısız ödeme denemesi sipariş durumunu değiştirmez; süre dolana kadar yeniden denenebilir.
- Sepet ödeme başarılı olunca temizlenir.

## Sonuçlar
- Artı: Fazla satış olmaz.
- Eksi: Ödenmeyen siparişler stoğu 15 dakika tutar. Kötüye kullanım için ödeme uçlarında rate limit gerekir.
- Faz 4'te netleşmeli: süre dolduktan sonra gelen başarılı 3DS callback'inin nasıl ele alınacağı.
