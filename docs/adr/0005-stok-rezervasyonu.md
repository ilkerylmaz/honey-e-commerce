# ADR-0005: Stok rezervasyonu sipariş oluşturulurken yapılır, 15 dakika geçerlidir

- **Durum:** Kabul edildi (4.0'da gözden geçirildi, 2026-12-15)
- **Tarih:** 2026-12-07

## Bağlam
3DS ödeme dakikalar sürebilir. Stok ödemeden sonra düşülürse parası alınmış ama stokta olmayan sipariş oluşabilir.

## Karar
- `POST /checkout` tek transaction içinde stoğu düşer ve siparişi `PENDING_PAYMENT`, `reserved_until = now() + 15 dk` ile oluşturur.
- Stok koşullu `UPDATE ... WHERE stock_quantity >= :qty` ile düşülür; satırlar deadlock'u önlemek için `variant_id` sırasıyla işlenir. DB'de `CHECK (stock_quantity >= 0)` vardır.
- Zamanlanmış iş süresi dolan siparişleri `EXPIRED` yapar ve stoğu iade eder (`FOR UPDATE SKIP LOCKED`).
- Başarısız ödeme denemesi sipariş durumunu değiştirmez; süre dolana kadar yeniden denenebilir.
- Kullanıcı başına tek bekleyen sipariş vardır. Yeni checkout eskisini iptal eder ve stoğunu aynı transaction'da geri verir.
- Ödeme başarılı olunca yalnızca sipariş edilen adetler sepetten düşer.
- Sepet hesabı, kullanıcının kendi rezervasyonunu stoğa ekler; yoksa müşteri ayırdığı ürünü sepetinde tükenmiş görürdü.
- **Süre dolduktan sonra gelen 3DS callback'i:** sipariş kilitlenip süresi denetlenir; dolmuşsa `auth` çağrılmaz. Para çekilmediği için iade de gerekmez.
- **`auth` sürerken** (`capture_started_at` dolu) sipariş süre aşımına uğramaz ve iptal edilemez; sonuç kesinleşince ya ödenir ya da yeniden ödenebilir olur.

## Sonuçlar
- Artı: Fazla satış olmaz.
- Eksi: Ödenmeyen siparişler stoğu 15 dakika tutar. Kötüye kullanım için ödeme uçlarında rate limit gerekir.
- Eksi: iyzico uzun süre yanıt vermezse sipariş ve stoğu 15 dakikadan uzun bekleyebilir; 1 saati geçen ödemeler ERROR loglanır.
