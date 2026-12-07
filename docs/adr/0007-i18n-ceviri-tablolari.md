# ADR-0007: Çeviri tabloları baştan kurulur, MVP'de yalnızca `tr`

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-07

## Bağlam
İngilizce desteği sonraki fazda gelecek. İçeriği sonradan çok dilli yapmak pahalı bir veri göçüdür.

## Karar
- Ürün ve kategori metinleri `*_translations` tablolarında `locale` ile tutulur; slug dile özeldir.
- Frontend metinleri react-i18next anahtarlarıyla yazılır; MVP'de yalnızca `tr.json`.
- Backend kullanıcıya gösterilecek cümle döndürmez, hata **kodu** döndürür. (E-posta şablonları backend'dedir.)

## Sonuçlar
- Artı: İngilizce eklemek veri ve çeviri işi olur, şema değişmez.
- Eksi: MVP'de katalog sorgularında fazladan join ve admin formunda fazladan yapı.
