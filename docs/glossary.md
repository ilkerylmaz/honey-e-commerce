# Domain sözlüğü

Kodda **İngilizce** sütundaki ad kullanılır (bkz. [ADR-0009](adr/0009-dil-konvansiyonu.md)). Yeni bir domain terimi çıktığında önce buraya eklenir.

## Ürün ve katalog
| Türkçe | Kodda | Açıklama |
|---|---|---|
| Ürün | `Product` | Satılan şeyin tanımı (ör. kestane balı) |
| Varyant | `ProductVariant` | Satın alınabilir birim: ağırlık + ambalaj. Fiyat ve stok buradadır |
| Stok kodu | `sku` | Varyantın benzersiz kodu |
| Kategori | `Category` | |
| Bal / Polen / Propolis | `HONEY` / `POLLEN` / `PROPOLIS` | `ProductType` değerleri |
| Arı sütü / Balmumu | `ROYAL_JELLY` / `BEESWAX` | |
| Petek bal | comb honey | |
| Menşe bölgesi | `originRegion` | |
| Hasat yılı | `harvestYear` | |
| Analiz raporu | `analysisReport` | İsteğe bağlı PDF |
| Kullanım uyarıları | `usageWarnings` | ör. 1 yaş altına bal verilmez |
| Saklama koşulları | `storageInfo` | |
| Ambalaj | `packaging` | Cam, teneke |
| Düşük stok eşiği | `lowStockThreshold` | |

## Sepet ve sipariş
| Türkçe | Kodda | Açıklama |
|---|---|---|
| Sepet | `Cart` | |
| Sepet kalemi | `CartItem` | |
| Misafir sepeti | guest cart | Yalnızca tarayıcıda |
| Favori | `Favorite` | |
| Ödeme adımı (satın alma) | `checkout` | |
| Sipariş | `Order` | |
| Sipariş numarası | `orderNumber` | `KV-2026-000123` |
| Stok rezervasyonu | stock reservation | `reservedUntil` |
| Bekleyen sipariş | pending order | `PENDING_PAYMENT`; kullanıcı başına en çok bir tane |
| Teslimat / fatura adresi | `shippingAddress` / `billingAddress` | Siparişte kopyası durur |
| Sipariş notu | `customerNote` | |
| Kargo ücreti | `shippingFee` | Siparişe eklenen tutar; ayardaki sabit ücret `flatFee` |
| Kargo firması / Takip numarası | `carrier` / `trackingNumber` (`shipment`) | Admin girer, isteğe bağlı |
| Ücretsiz kargo eşiği | `freeShippingThreshold` | Ayarda `freeThreshold` |
| Ara toplam / Genel toplam | `subtotal` / `grandTotal` | |
| KDV | `tax` (`taxRate`, `taxTotal`) | Fiyata dahildir |

## Sipariş durumları
| Türkçe | `OrderStatus` |
|---|---|
| Ödeme bekliyor | `PENDING_PAYMENT` |
| Ödendi | `PAID` |
| Hazırlanıyor | `PREPARING` |
| Kargoya verildi | `SHIPPED` |
| Teslim edildi | `DELIVERED` |
| Süresi doldu | `EXPIRED` |
| İptal edildi | `CANCELLED` |
| İade edildi | `REFUNDED` |

## Ödeme
| Türkçe | Kodda | Açıklama |
|---|---|---|
| Ödeme | `Payment` | Siparişe ait tek bir deneme |
| İptal | `cancel` | iyzico'da ödeme günü içinde, tutarın tamamı |
| İade | `refund` | iyzico'da sonraki günler, kalem bazında |
| İade kaydı | `Refund` | Siparişin iptali (`CANCELLATION`) ya da teslim sonrası iadesi (`RETURN`) için paranın geri verilmesi |
| Açık iade | open refund | Sonucu belirsiz ya da yarıda kalmış iade (`PENDING`); admin sonuçlandırır |
| Stoğa geri ekleme | `restock` | İadede adminin seçimi |
| 3D Secure doğrulaması | `threeDs` | |
| Para çekme | `authorize` (iyzico `auth`), `AUTHORIZING` | Paranın çekildiği tek adım |
| Mutabakat | reconciliation | Sonucu belirsiz ödemenin sağlayıcıya sorulması |
| Ödeme kalemi | `PaymentTransaction` | iyzico'nun kalem numarası, iade için |

## Kimlik ve hukuk
| Türkçe | Kodda | Açıklama |
|---|---|---|
| Üye / Müşteri | `User` / rol `CUSTOMER` | |
| Rol / İzin | `Role` / `Permission` | İzin kodu: `catalog:write` |
| Adres | `Address` | |
| İl / İlçe | `City` / `District` | İl kimliği plaka kodudur |
| Oturum | session (`sid`) | Bir refresh token ailesi (`family_id`) |
| Üyelik sözleşmesi | `MEMBERSHIP_AGREEMENT` | Kayıtta zorunlu onay |
| Ticari elektronik ileti izni | `COMMERCIAL_MESSAGE` / `commercialMessageConsent` | Kampanya e-postası izni, isteğe bağlı |
| Onay kaydı | `UserConsent` | Belge sürümü, zaman ve IP ile |
| Ön bilgilendirme formu | `PRE_INFO_FORM` | |
| Mesafeli satış sözleşmesi | `DISTANCE_SALES` | |
| KVKK aydınlatma metni | privacy notice | |
| Cayma hakkı | right of withdrawal | |
| Engelleme / Engeli kaldırma | `ban` / `unban` (`BANNED`) | Admin yapar, nedeni zorunlu |
| İşlem kaydı (denetim kaydı) | `AuditLog`, `AdminAction` | Yalnızca admin işlemleri |
