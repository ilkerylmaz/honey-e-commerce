# ADR-0004: iyzico 3DS direct API, `PaymentGateway` portunun arkasında

- **Durum:** Kabul edildi (Faz 4 spec'inde gözden geçirilecek)
- **Tarih:** 2026-12-07

## Bağlam
iyzico iki yol sunuyor:

| Seçenek | Artı | Eksi |
|---|---|---|
| Checkout Form (iyzico barındırır) | Kart verisi sunucumuza uğramaz, PCI yükü en az | Ödeme ekranı tasarımı iyzico'da |
| Direct API + 3DS (kendi formumuz) | Ödeme ekranı tamamen bizim, portföyde daha güçlü | Kart verisi backend'den geçer, production'da PCI-DSS kapsamı genişler |

## Karar
**Direct API + 3DS.** Tüm ödeme çağrıları `PaymentGateway` portunun arkasındadır: `IyzicoPaymentGateway` (`dev`, `prod`) ve `MockPaymentGateway` (`local`, `test`, `e2e`).

- Kart verisi **asla saklanmaz ve loglanmaz**, sadece iyzico'ya iletilir. Log maskeleme ve bunu doğrulayan test zorunlu.
- Callback değerlerine doğrudan güvenilmez: imza, `conversationId`, tutar ve para birimi doğrulanır; işlem idempotenttir.

## Sonuçlar
Bu bilinçli bir takastır: portföy ve sandbox için kabul edilebilir PCI yükü karşılığında tam kontrol. **Gerçek satışa geçmeden önce** Checkout Form adapter'ına geçiş yeniden değerlendirilmelidir; port bunu mümkün kılar.
