# ADR-0006: Para tipi `numeric(12,2)` / `BigDecimal`, tek para birimi

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-07

## Bağlam
Kayan noktalı sayılar para hesabında yuvarlama hatası üretir. Satış yalnızca TRY ile yapılacak.

## Karar
- DB'de `numeric(12,2)`, Java'da `BigDecimal`. `double`/`float` kullanılmaz.
- JSON'da para **string** olarak taşınır (`"349.90"`).
- Yuvarlama `RoundingMode.HALF_UP`, 2 basamak. KDV satır bazında hesaplanıp toplanır.
- Fiyatlar KDV dahildir; oran ürün bazında tutulur ve sipariş satırına kopyalanır.
- Tek para birimi olmasına rağmen sipariş ve ödeme kayıtlarında `currency` kolonu tutulur.

## Sonuçlar
- Artı: Hassasiyet kaybı yok, kayıtlar kendi kendini açıklar.
- Eksi: Frontend para değerlerini string'den biçimlendirmek zorunda; istemcide para aritmetiği yapılmaz.
