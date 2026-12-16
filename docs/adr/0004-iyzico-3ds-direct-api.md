# ADR-0004: iyzico 3DS direct API, `PaymentGateway` portunun arkasında

- **Durum:** Kabul edildi (4.0'da gözden geçirildi, 2026-12-15)
- **Tarih:** 2026-12-07

## Bağlam
iyzico iki yol sunuyor:

| Seçenek | Artı | Eksi |
|---|---|---|
| Checkout Form (iyzico barındırır) | Kart verisi sunucumuza uğramaz, PCI yükü en az | Ödeme ekranı tasarımı iyzico'da |
| Direct API + 3DS (kendi formumuz) | Ödeme ekranı tamamen bizim, portföyde daha güçlü | Kart verisi backend'den geçer, production'da PCI-DSS kapsamı genişler |

## Karar
**Direct API + 3DS.** Tüm ödeme çağrıları `PaymentGateway` portunun arkasındadır: `IyzicoPaymentGateway` (`dev`, `prod`) ve `MockPaymentGateway` (`local`, `test`, `e2e`). Seçim `app.payment.provider` ayarıyladır; `prod` yalnızca iyzico ile açılır.

- Kart verisi **asla saklanmaz ve loglanmaz**, sadece iyzico'ya iletilir. Log maskeleme ve bunu doğrulayan test zorunlu.
- Callback değerlerine doğrudan güvenilmez: imza, `conversationId`, tutar ve para birimi doğrulanır; işlem idempotenttir.
- **Para yalnızca bizim `auth` çağrımızla çekilir.** 3DS doğrulaması tek başına para çekmez. `auth`'tan önce ödeme `AUTHORIZING` olarak kaydedilir.
- **Sonucu belirsiz `auth` tahminle kapatılmaz ve tekrarlanmaz.** Mutabakat işi `/payment/detail` ile sonucu sorar. iyzico idempotency anahtarı sunmadığı için tekrar koruması bizdedir: sipariş başına tek `AUTHORIZING`/`SUCCEEDED` ödeme (kısmi unique indeks).
- **SDK kullanılmaz.** Üç uç için `RestClient` ile kendi adapter'ımız yazılır; kart verisinin dolaştığı kod tamamen görünür olur.
- Alıcının kimlik numarası müşteriden istenmez, sandbox için ayardan sabit değer gönderilir.
- **Ödeme her zaman sandbox'ta kalır, proje bittiğinde ve `prod` profilinde de** (kullanıcı kararı, 2026-12-16). Kural koddadır: `IYZICO_BASE_URL` iyzico'nun sandbox adresinden farklıysa uygulama açılmaz. Canlıya geçmek bir ayar değişikliği değil, bu kararı değiştiren yeni bir ADR ve kod değişikliğidir.

## Sonuçlar
Bu bilinçli bir takastır: portföy ve sandbox için kabul edilebilir PCI yükü karşılığında tam kontrol. **Gerçek satışa geçmeden önce** Checkout Form adapter'ına geçiş yeniden değerlendirilmelidir; port bunu mümkün kılar. Kimlik numarası politikası da o zaman belirlenir.
