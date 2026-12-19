# F3: Sepet ve favoriler

- **Faz:** 3 (`docs/PLAN.md` §6.3, §8.1, §15)
- **Durum:** Onaylandı (3.0, 2026-12-14); Faz 3 uygulaması #31–#34 ile tamamlandı, 3.3'te incelendi (`F3-cart-test-matrix.md`)
- **İlgili kararlar:** ADR-0006 (para), ADR-0010 (modül arayüzü)
- **Dayanak:** PLAN §1.2, §6.3, §8.1, §10. Bu spec onlarla çelişirse spec geçerlidir (bkz. §3, "Plan'dan sapmalar").
- **Tasarım:** Figma `D9FQKaR02T5Rt722jYAnj8`, "Sepetim" frame'i `5:60` (içerik `5:62`; tablet ve mobil sürümleri "Sepetim — Tablet 834", "Sepetim — Mobile 390"). Yan çekmece ve favoriler için tasarım yok: vitrin ve Hesabım tasarım dili kullanılır.

## 1. Amaç

Ziyaretçi giriş yapmadan sepete ürün ekler; sepeti tarayıcısında tutulur. Giriş yapınca bu sepet hesaptaki sepetle kurallara göre birleşir. Sepet her açıldığında güncel fiyat ve stokla yeniden hesaplanır; tükenen ya da satıştan kalkan ürünler açıkça belirtilir. Müşteri ürünleri favorilerine ekler ve Hesabım'da listeler.

## 2. Kapsam dışı

| Konu | Ne zaman |
|---|---|
| Checkout, stok rezervasyonu, sipariş | Faz 4. Bu fazda "Ödemeye geç" görünür ama devre dışıdır |
| Kargo ücreti ve eşiğinin admin panelinden değiştirilmesi | Faz 5.5 (admin ekranı). Değerler bu fazdan itibaren veritabanındaki `store_settings` tablosundadır (§4) |
| Fiyat değişikliği uyarısı (`PRICE_CHANGED`) | Yok (bilinçli karar, bkz. §3) |
| Misafir favorileri | Yok. Favoriler yalnızca hesapta tutulur |
| Kupon, kampanya | PLAN K4: sonraki faz |
| "Stoğa gelince haber ver" | PLAN: sonraki faz |
| Sepetin e-postayla hatırlatılması (terk edilmiş sepet) | Sonra |

## 3. Alınan kararlar

| Konu | Karar |
|---|---|
| Misafir sepeti | Tarayıcıda (Zustand `persist`, localStorage) `{variantId, quantity}` listesi. Fiyat, ad, görsel saklanmaz; ekranda gösterilen her şey `POST /cart/preview` yanıtından gelir |
| Giriş yapmış kullanıcının sepeti | Yalnızca sunucuda. Her değişiklik bir API çağrısıdır; tarayıcıda ayrı bir kopya tutulmaz (TanStack Query önbelleği hariç) |
| Girişte birleştirme | Giriş başarılı olunca, misafir sepeti boş değilse frontend `POST /cart/merge` çağırır, başarılı yanıttan sonra misafir sepetini temizler. Kural §5.2 |
| Fiyat değişikliği | **Uyarı yok.** Sepet her zaman güncel fiyatı gösterir; sepette fiyat saklanmaz |
| Adet sınırı | Satır başına en çok **10** adet, sepette en çok **30** farklı varyant. İkisi de uygulama ayarı (`app.cart.max-quantity-per-line`, `app.cart.max-lines`) |
| Stok üstü adet | Adet, stoktan fazla olamaz. Ekleme ve güncelleme stoğa kısılır ve bildirilir (`QUANTITY_REDUCED`) |
| Tükenen ürün | Sepette **kalır**, "Tükendi" uyarısıyla gösterilir, toplama katılmaz. Kullanıcı kendisi çıkarır. Stok gelirse kendiliğinden geri katılır |
| Satıştan kalkan ürün | Varyant, ürün ya da kategorisi pasifse satır sepetten **otomatik çıkarılır** ve bir kez bildirilir (`UNAVAILABLE`) |
| Bildirimlerin tekrarı | Düzeltme gerektiren durumlar (`QUANTITY_REDUCED`, `UNAVAILABLE`, `LINE_LIMIT`) sunucuda sepete **uygulanır** (misafirde frontend yanıttaki sepeti saklar). Böylece aynı bildirim bir kez görünür. `OUT_OF_STOCK` bir durumdur, devam ettiği sürece görünür |
| Kargo | Sepet özetinde ara toplam, kargo ve toplam gösterilir (Figma). Ara toplam eşik ve üstündeyse kargo `0`, değilse sabit ücret. Eşik ve ücret veritabanındaki `store_settings` tablosundan okunur (`shipping.free_threshold`, `shipping.flat_fee`); başlangıç değerleri migration ile **₺750,00** ve **₺49,00**. Bu fazda yalnızca SQL ile değişir, admin ekranı Faz 5.5'te gelir (kullanıcı kararı). Sepet boşsa kargo `0`. Hesap sunucuda yapılır; Faz 4 checkout aynı hesabı kullanır (§8) |
| Ücretsiz kargo ilerlemesi | Eşiğe kalan tutar yanıtta döner (`freeShippingRemaining`); sepet sayfasında ve çekmecede "Ücretsiz kargoya ₺X kaldı" metni ve ilerleme çubuğu gösterilir. Eşik aşılınca "Kargo ücretsiz" |
| Sepete ekleme arayüzü | Ürün detayında −/+ adet seçici (1–10) ve "Sepete ekle". Ekleme başarılı olunca sağdan **yan çekmece** açılır. Header'daki sepet simgesi de çekmeceyi açar; simgede toplam adet rozeti vardır |
| Ödemeye geç | Misafir: "Giriş yap ve devam et" → `/giris?next=/sepet` (Figma). Giriş yapmış: "Ödemeye geç" görünür ama devre dışı, altında "Ödeme yakında" notu (Faz 4'e kadar) |
| Kartta "Sepete ekle →" | Figma'daki kart düğmesi. Ürünün satılabilir **tek** varyantı varsa düğme doğrudan 1 adet ekler ve çekmeceyi açar; birden çok varyantı varsa düğme "Seçenekleri gör" olur ve ürün detayına gider; tükenen üründe devre dışı "Tükendi". Bunun için katalog ürün özetine `singleVariantId` (tek satılabilir varyant yoksa `null`) eklenir |
| Favoriler | Ürün düzeyinde (varyant değil). Ürün kartında ve detayda kalp düğmesi. Misafir tıklarsa `/giris?next=<sayfa>`'ya gider; giriş sonrası ürün favorilere eklenir ve aynı sayfaya dönülür. Liste `/hesabim/favoriler`'de, en yeni eklenen önce. En çok 200 favori |
| Favorideki pasif ürün | Listede gösterilmez ama silinmez; ürün yeniden aktif olunca geri gelir. Tükenen ürün "Tükendi" rozetiyle gösterilir |
| Hesap silme | Sepet ve favoriler silinir (`UserDeleted` event'i, §8) |
| Çıkış | Sunucu sepeti korunur. Çıkıştan sonra tarayıcıdaki misafir sepeti boştur |

### Plan'dan sapmalar

- **`PRICE_CHANGED` kaldırıldı.** PLAN §8.1 ve Faz 3 bitiş kriteri ("Fiyat değiştiğinde sepette uyarı görünüyor") fiyat değişikliği uyarısı istiyordu. Kullanıcı kararıyla (3.0 görüşmesi) uyarı yok; sepette fiyat saklanmaz, her zaman güncel fiyat gösterilir. Bitiş kriteri §10'da buna göre güncellenmiştir.
- **Sepet limiti eklendi:** en çok 30 farklı varyant (PLAN'da yalnızca satır başına 10 vardı).
- **Kargo bu fazda sepet özetinde gösterilir** (Figma). PLAN kargoyu yalnızca checkout'ta (§8.3) tanımlıyordu.
- **`store_settings` tablosu ve kargo hesabı `cart` modülündedir** (PLAN §6.4 onu `ordering`'e koyuyordu). Neden: Faz 4'te `ordering` sepeti okumak için zaten `cart`'a bağımlı olacak; `cart` da kargo için `ordering`'e bağlanırsa modüller arasında döngü oluşur (Spring Modulith buna izin vermez). Checkout kargoyu `cart`'ın kök paketindeki arayüzden alır.
- `cart_items.quantity` CHECK'i `1–99`'dur; iş kuralı sınırı (10) ayardan gelir, böylece sınır değişince migration gerekmez.
- `carts.last_merge_id` eklendi: aynı birleştirme isteği iki kez gelirse (iki sekme, yeniden deneme) adetler iki kez toplanmaz (§5.2).

## 4. Veri modeli

Yeni migration `V9__cart_schema.sql`, `shop` şemasında, RLS açık (diğer tablolarla aynı).

| Tablo | Kolonlar ve kısıtlar |
|---|---|
| `carts` | `id` uuid PK, `user_id` uuid **unique** FK → `users(id)` ON DELETE CASCADE, `last_merge_id` uuid NULL, `created_at`, `updated_at` |
| `cart_items` | `cart_id` FK → `carts(id)` ON DELETE CASCADE, `variant_id` FK → `product_variants(id)`, `quantity` int CHECK 1–99, `added_at`, `updated_at`. PK `(cart_id, variant_id)` |
| `favorites` | `user_id` FK → `users(id)` ON DELETE CASCADE, `product_id` FK → `products(id)`, `created_at`. PK `(user_id, product_id)` |
| `store_settings` | `key` text PK, `value` jsonb NOT NULL, `updated_by` uuid NULL FK → `users(id)`, `updated_at`. PLAN §6.4'teki tablo. Seed: `shipping.flat_fee` = `"49.00"`, `shipping.free_threshold` = `"750.00"` (para string, ADR-0006) |

İndeksler: `cart_items(variant_id)`, `favorites(user_id, created_at DESC)`, `favorites(product_id)`, `store_settings(updated_by)` (FK indeksi testi bunu ister).

Satır sırası: `cart_items.added_at` artan (ilk eklenen üstte). Aynı varyant yeniden eklenince satırın yeri değişmez, adet artar.

## 5. Uç noktalar

Hepsi `/api/v1` altında. Para alanları string (ADR-0006). Giriş gerektirenler bearer token ister; yetki rolü `CUSTOMER` veya `ADMIN` (kendi sepeti).

| Uç nokta | Erişim | Açıklama |
|---|---|---|
| `POST /cart/preview` | public | Gövde `{items: [{variantId, quantity}]}` (en çok 30 satır, tekrarlanan `variantId` yok). Misafir sepetini hesaplar, **düzeltilmiş** satırları ve bildirimleri döner. Hiçbir şey yazmaz |
| `GET /cart` | giriş | Kullanıcının sepeti (yoksa boş sepet). Gerekli düzeltmeleri kaydeder, bildirimleri döner |
| `POST /cart/items` | giriş | Gövde `{variantId, quantity}` (1–10). Varyant sepette varsa adet **eklenir**, yoksa yeni satır. Sonuç §3 kurallarına göre kısılır. Yanıt: güncel `Cart` |
| `PUT /cart/items/{variantId}` | giriş | Gövde `{quantity}` (1–10). Adedi **atar**. Satır yoksa `404 RESOURCE_NOT_FOUND`. Yanıt: `Cart` |
| `DELETE /cart/items/{variantId}` | giriş | Satırı siler (yoksa da `200`, idempotent). Yanıt: `Cart` |
| `POST /cart/merge` | giriş | Gövde `{mergeId, items: [{variantId, quantity}]}` (en çok 30 satır). §5.2. Yanıt: `Cart` |
| `GET /me/favorites` | giriş | Favori ürünler, `ProductSummary` biçiminde (katalogdaki kart verisi), en yeni önce, sayfalı (`size` varsayılan 24, en çok 48) |
| `GET /me/favorites/ids` | giriş | Favori ürün id'leri (kalp düğmelerinin durumu için, sayfasız, en çok 200) |
| `PUT /me/favorites/{productId}` | giriş | Ekler; zaten varsa da `204`. Satılabilir olmayan ürün `404 RESOURCE_NOT_FOUND`. 200'üncüden sonra `409 FAVORITE_LIMIT_REACHED` |
| `DELETE /me/favorites/{productId}` | giriş | Çıkarır; yoksa da `204` |

**`Cart` yanıtı:**

- `lines[]`: `variantId`, `productId`, `productSlug`, `productName`, `coverImage` (`url`, `altText`; yoksa `null`), `weightGrams`, `volumeMl`, `packaging`, `originRegion`, `unitPrice`, `quantity`, `lineTotal`, `stockStatus` (`IN_STOCK` / `LOW_STOCK` / `OUT_OF_STOCK`). Tükenen satırda `lineTotal` `"0.00"`'dır.
- `notices[]`: `{code, variantId, productName?, quantity?}`. `code`: `QUANTITY_REDUCED` (yeni adet `quantity`'de), `OUT_OF_STOCK`, `UNAVAILABLE` (satır çıkarıldı; ad bilgisi için `productName`), `LINE_LIMIT` (birleştirmede sığmayan satır çıkarıldı).
- `summary`: `itemCount` (tükenmeyen satırların adet toplamı), `subtotal`, `shippingFee`, `total`, `freeShippingThreshold`, `freeShippingRemaining` (eşik aşıldıysa `"0.00"`).
- Kesin stok adedi yanıtta **yoktur** (F2 kuralı). `QUANTITY_REDUCED` yeni adedi verir; bu, stok hakkında "en az bu kadar var" bilgisinden fazlasını açmaz.

### 5.1 Hesaplama kuralları

1. **Satılabilir varyant:** varyant aktif, ürünü aktif, kategorisi aktif (F2 §5.1 ile aynı tanım). Değilse satır `UNAVAILABLE` ile çıkarılır. Bilinmeyen `variantId` de `UNAVAILABLE`'dır (önizleme ve birleştirmede hata değil).
2. **Adet:** `qty = min(istenen, maxQuantityPerLine)`; stok `> 0` ise ayrıca `qty = min(qty, stok)`. Kısıldıysa `QUANTITY_REDUCED`.
3. **Tükenen:** stok `0` ise satır kalır, adedi değişmez, `OUT_OF_STOCK` bildirimi ve `stockStatus = OUT_OF_STOCK`, toplama katılmaz.
4. **Toplamlar:** `lineTotal = unitPrice × qty` (tükenmeyen satırlar), `subtotal = Σ lineTotal`, `shippingFee = subtotal == 0 ? 0 : (subtotal ≥ eşik ? 0 : sabit ücret)`, `total = subtotal + shippingFee`. Hepsi `BigDecimal`, 2 ondalık, `HALF_UP`.
5. **Ekleme:** `POST /cart/items` ile istenen varyant satılabilir değilse `409 CART_ITEM_UNAVAILABLE`; stoğu `0` ise `409 CART_ITEM_OUT_OF_STOCK`; sepette 30 satır varsa ve varyant yeni satırsa `409 CART_LINE_LIMIT_REACHED`. Bu durumlarda sepet değişmez.

### 5.2 Birleştirme

- Misafir satırları sunucu sepetine şu kuralla eklenir: aynı varyant varsa `qty = misafirQty + sunucuQty`, sonra §5.1 kuralları (10'a ve stoğa kısma). PLAN §8.1'deki `min(misafir + sunucu, stok, 10)` ile aynı sonucu verir.
- Satılabilir olmayan misafir satırları atılır (`UNAVAILABLE`). Tükenen misafir satırı **eklenir** ve `OUT_OF_STOCK` ile döner.
- 30 satır sınırı: önce sunucudaki satırlar korunur, misafir satırları misafir sırasıyla eklenir; sığmayanlar atılır ve her biri için `LINE_LIMIT` bildirilir.
- **Tekrar koruması:** `mergeId` (frontend'in misafir sepetiyle birlikte ürettiği uuid). Sepetin `last_merge_id`'si bu değere eşitse birleştirme yapılmaz, güncel sepet döner. Böylece iki sekme ya da yeniden deneme adetleri iki kez toplamaz.
- Birleştirme tek transaction'dadır ve sepet satırına kilit (`SELECT … FOR UPDATE`) alır; aynı anda gelen ekleme isteğiyle yarışmaz.
- Kullanıcının sunucu sepeti yoksa oluşturulur.

### 5.3 Validasyon

| Alan | Kural | Kod |
|---|---|---|
| `items` | en çok 30 eleman, boş olabilir (önizleme) | `Size` |
| `items[].variantId` | dolu, istekte tekrar etmez | `NotNull`, `CART_DUPLICATE_VARIANT` |
| `items[].quantity` | 1–10 (ayar) | `Min`, `Max` |
| `quantity` (ekleme ve güncelleme) | 1–10 (ayar) | `Min`, `Max` |
| `mergeId` | dolu uuid | `NotNull` |

`quantity` üst sınırı ayardan gelir; ayar değişirse validasyon da değişir (sabit `@Max` değil). `items` için 30 da ayardır.

### 5.4 Hız sınırı

`POST /cart/preview` public olduğu için IP başına dakikada 120 istekle sınırlıdır; aşılırsa `429 RATE_LIMITED` (F2 arama sınırıyla aynı altyapı). Giriş gerektiren uçlarda ek sınır yok.

## 6. Admin

Bu fazda admin ekranı yok. Kargo ayarlarının admin ekranı Faz 5.5'te gelir ve `store_settings`'e yazar (yazma `cart` modülünün kök paketindeki arayüzle; `admin` modülü tabloya doğrudan erişmez).

## 7. Hata kodları

| Kod | HTTP | Ne zaman |
|---|---|---|
| `CART_ITEM_UNAVAILABLE` | 409 | Eklenmek istenen varyant satılabilir değil |
| `CART_ITEM_OUT_OF_STOCK` | 409 | Eklenmek istenen varyantın stoğu yok (PLAN'daki kod; Faz 4 checkout'ta da kullanılır) |
| `CART_LINE_LIMIT_REACHED` | 409 | Sepette 30 farklı ürün varken yeni ürün eklenmek istendi |
| `FAVORITE_LIMIT_REACHED` | 409 | 200 favori varken yenisi eklenmek istendi |
| `CART_DUPLICATE_VARIANT` | 400 (alan kodu) | `items` içinde aynı `variantId` iki kez |
| `RESOURCE_NOT_FOUND` | 404 | Güncellenmek istenen satır yok; favoriye eklenmek istenen ürün yok ya da satılabilir değil |

Bildirim kodları (`QUANTITY_REDUCED`, `OUT_OF_STOCK`, `UNAVAILABLE`, `LINE_LIMIT`) hata değildir; `Cart.notices` içinde döner. Hepsi `docs/api-conventions.md` ve `tr.json`'a eklenir.

## 8. Modül ve event'ler

- Kod `com.kovan.shop.cart.{api,application,domain,infrastructure}` altındadır.
- **`CatalogApi`** (catalog kök paketi, ADR-0010) bu fazda eklenir. Cart, catalog'un repository veya entity'lerine erişmez; yalnızca bu arayüzü kullanır:
  - `List<VariantSnapshot> variants(Collection<UUID> variantIds)`: `variantId`, `productId`, `productSlug`, `productName`, `coverImage`, `weightGrams`, `volumeMl`, `packaging`, `originRegion`, `price`, `stockQuantity`, `stockStatus`, `sellable`. Bilinmeyen id'ler listede yoktur, pasif varyantlar `sellable = false` ile döner. Tek sorguda (N+1 yok).
  - `List<ProductCard> productCards(Collection<UUID> productIds)`: favori listesi için, vitrindeki ürün kartının verisi (yalnızca satılabilir ürünler). Tek sorguda.
  - `boolean isSellableProduct(UUID productId)`.
  - `Packaging`, `ProductType` ve `StockStatus` enum'ları bu yüzden catalog'un kök paketindedir.
- **Katalog public API değişikliği:** `ProductSummary`'ye `singleVariantId` (uuid, nullable) eklenir: ürünün satılabilir tek varyantı varsa onun id'si, yoksa `null`. Liste sorgusuna ek sorgu getirmez (F2 sorgu sayısı testi korunur). Eklemeli bir değişiklik olduğu için mevcut istemcileri bozmaz; `api:generate` gerekir.
  - `stockQuantity` yalnızca modül içinde kullanılır, cart'ın public yanıtına girmez. Faz 4 ordering de aynı arayüzü kullanır.
- Cart, identity'nin kök paketindeki **`UserDeleted`** event'ini dinler ve kullanıcının sepetini ve favorilerini siler. Dinleyici hesap silmeyle **aynı transaction'da** çalışır (PLAN §5.3): ikisi birlikte olur ya da hiçbiri olmaz. Projede event kayıt defteri olmadığı için commit sonrası bir dinleyici, uygulama kapanırsa silmeyi kaybederdi. DB'deki `ON DELETE CASCADE` yalnızca fiziksel silme için yedektir; identity kullanıcıyı anonimleştirir, satırı silmez. Silinen hesabın access token'ı 15 dakikaya kadar geçerli kalır (ADR-0003); satır oluşturan uçlar (`POST /cart/items`, `POST /cart/merge`, `PUT /me/favorites/{productId}`) bu yüzden önce hesabı kilitler (`IdentityApi.lockCustomer`): silinmiş hesap `401`, engelli hesap `403` (6.5'te eklendi).
- **`ShippingApi`** (cart kök paketi): `ShippingQuote quote(BigDecimal subtotal)` → `fee`, `freeThreshold`, `remaining`. Sepet özeti ve Faz 4 checkout aynı hesabı kullanır. Ayarlar her istekte okunur (iki satırlık sorgu); önbellek gerekirse Faz 6.2.
- Bu fazda cart event yayınlamaz.

## 9. Frontend

Rotalar: `/sepet`, `/hesabim/favoriler`.

Klasörler (feature'lar birbirini import etmez):
- `src/shared/cart`: misafir sepeti store'u (Zustand `persist`, anahtar `kovan.cart.v1`, `{mergeId, items}`), sepet hook'ları (`useCart`, `useAddToCart`, `useUpdateCartItem`, `useRemoveCartItem`): girişe göre misafir (preview) ya da sunucu uçlarını kullanır. Çekmecenin açık/kapalı durumu. Catalog feature'ı "Sepete ekle" için buradan import eder.
- `src/shared/favorites`: `useFavoriteIds`, `useToggleFavorite`, `FavoriteButton`. Catalog (kart ve detay) ve account (liste) buradan import eder.
- `src/features/cart`: yan çekmece (`CartDrawer`, layout'a eklenir), sepet sayfası.
- `src/features/account`: `/hesabim/favoriler` sayfası ve Hesabım menüsünde "Favorilerim".

Davranış:
- **Sepet sayfası** (Figma `5:62`): sayfa yolu, "Sepetim" başlığı, "Sepetindeki ürünler (N)", satırlar (küçük görsel, ad → detay linki, yöre · boyut, "Kaldır", −/+ adet, satır tutarı), "← Alışverişe devam et", sağda "Sipariş özeti" (ara toplam, kargo, toplam, ücretsiz kargo metni ve ilerleme çubuğu, ana düğme). Tükenen satır soluk, "Tükendi" etiketli, adet seçicisi devre dışı, "Kaldır" açık. Boş sepet: açıklama ve "Alışverişe başla" düğmesi. Yüklenme iskeleti. Mobilde özet altta.
- **Yan çekmece:** aynı satırların sade hâli (görsel, ad, boyut, adet seçici, tutar, kaldır), ücretsiz kargo metni ve çubuğu, ara toplam, "Sepete git" düğmesi. Mobilde tam genişlik. `Esc` ve dış tıklama ile kapanır, odak çekmecede tutulur.
- **Bildirimler:** `notices` sepet sayfasında ve çekmecede satırın üstünde bir kez gösterilir (ör. "Kestane Balı'nın adedi stok nedeniyle 3'e düşürüldü", "Çam Balı artık satışta değil, sepetinden çıkarıldı"). Birleştirme sonrası bildirimler giriş sonrası ilk sayfada toast olarak gösterilir. Sunucu bir düzeltmeyi bir kez bildirdiği ve header rozeti sepeti her sayfada çektiği için frontend bildirimi müşteri sepete bakana kadar bellekte tutar. Tükenen satırın notu (`OUT_OF_STOCK`) satırın kendisinde durur.
- **Ürün detayı:** "Sepete ekle"nin yanında −/+ adet seçici (1 – 10). Tükenen varyantta ikisi de devre dışı. Başarılı eklemede çekmece açılır. F2'deki "Sepet yakında" notu kaldırılır.
- **Ürün kartı:** "Sepete ekle →" düğmesi §3'teki kurala göre (`singleVariantId` doluysa ekler, değilse "Seçenekleri gör" ile detaya gider, tükenmişse devre dışı).
- **Header:** sepet simgesinde toplam adet rozeti (`summary.itemCount`); tıklayınca çekmece.
- **Girişte birleştirme:** oturum her açıldığında (giriş sayfası ve oturum açan diğer akışlar), misafir sepeti boş değilse `merge` çağrılır; başarıdan sonra misafir sepeti temizlenir. Hata olursa misafir sepeti korunur, bir sonraki sayfa yüklemesinde tekrar denenir (aynı `mergeId`). Çift çağrıyı önlemek için tek uçuş (single-flight), oturum kodundaki kalıpla.
- **Misafir sepeti çok sekme:** localStorage `storage` olayıyla eşitlenir.
- **Misafirin eklemesi** `POST /cart/preview` ile doğrulanır: satılamayan veya tükenen ürün hesaptakiyle aynı hatayla reddedilir, düzeltilmiş liste tarayıcıya yazılır. Boş misafir sepeti istek atmaz.
- **Çıkışta** misafir sepeti de temizlenir. Çıkıştan sonra gelen bir sepet yanıtından hiçbir şey gösterilmez.
- **Önbellek:** sepet yanıtı 30 saniye taze sayılır (uygulamanın genel ayarı). Bu sürede yeniden açılan sepet eski fiyatı gösterebilir. Ödeme tutarını Faz 4'te sunucu yeniden hesaplar.
- **Favori kalbi:** kartta ve detayda. Giriş yapmışsa iyimser (optimistic) günceller, hata olursa geri alır. Misafirse `/giris?next=<şimdiki adres>&favorite=<productId>`; giriş sonrası ürün favoriye eklenir ve `next`'e dönülür. Ekleme başarısız olursa toast gösterilir, dönüş yine olur. Bilinen sınır: misafir giriş yerine yeni hesap açarsa favori isteği taşınmaz, çünkü kayıt oturum açmaz.
- **Favoriler sayfası:** ürün kartları ızgarası, kartta kalp (çıkarınca listeden düşer), "Daha fazla yükle", boş durum.
- Tüm metinler i18n anahtarıyla; bildirim ve hata kodlarının `tr.json` karşılıkları eklenir. Fiyatlar `₺349,90` biçiminde.

## 10. Kabul kriterleri

1. **Misafir ekleme.** *Given* giriş yapmamış ziyaretçi, *when* detayda 2 adet seçip "Sepete ekle", *then* localStorage'da satır `{variantId, quantity: 2}` olur, çekmece açılır, header rozeti 2 gösterir.
2. **Önizleme.** *Given* misafir sepetinde 2 satır, *when* `/sepet` açılır, *then* `POST /cart/preview` güncel fiyat, satır tutarı, ara toplam, kargo ve toplamı döner; localStorage'da fiyat yoktur.
3. **Güncel fiyat.** *Given* sepetteki varyantın fiyatı admin'den değişti, *when* sepet açılır, *then* yeni fiyat gösterilir, bildirim yoktur.
4. **Satır başı sınır.** *Given* sepette 8 adet, *when* 5 adet daha eklenir, *then* adet 10 olur ve `QUANTITY_REDUCED` döner.
5. **Stoğa kısma.** *Given* stok 3, sepette 5 adet (misafir), *when* önizleme, *then* adet 3, `QUANTITY_REDUCED`; ikinci önizlemede bildirim yoktur.
6. **Tükenen.** *Given* sepetteki varyantın stoğu 0 oldu, *then* satır kalır, `OUT_OF_STOCK`, `lineTotal` 0, toplama katılmaz; stok 4 olunca satır yeniden toplama katılır.
7. **Satıştan kalkan.** *Given* sepetteki ürün pasife alındı (ya da varyantı, ya da kategorisi), *when* `GET /cart`, *then* satır silinir, `UNAVAILABLE` bir kez döner; sonraki `GET /cart`'ta bildirim yoktur.
8. **Satır sınırı.** *Given* sepette 30 farklı varyant, *when* 31'inci eklenir, *then* `409 CART_LINE_LIMIT_REACHED`, sepet değişmez; var olan varyantın adedi artırılabilir.
9. **Birleştirme.** *Given* sunucu sepetinde A×3, B×1; misafir sepetinde A×9, C×2, D (pasif)×1; A stoğu 50, *when* giriş, *then* sepet A×10 (`QUANTITY_REDUCED`), B×1, C×2; D atılır (`UNAVAILABLE`); misafir sepeti temizlenir.
10. **Birleştirme tekrarı.** *Given* birleştirme bir kez yapıldı, *when* aynı `mergeId` ile tekrar çağrılır, *then* adetler değişmez.
11. **Birleştirmede satır sınırı.** *Given* sunucuda 29 satır, misafirde 3 yeni varyant, *then* ilk misafir satırı eklenir, diğer ikisi `LINE_LIMIT` ile atılır.
12. **Eşzamanlı ekleme.** *Given* aynı kullanıcı, *when* aynı varyant iki istekte aynı anda 6'şar eklenir, *then* sonuç 10'dur, satır tektir.
13. **Kargo.** *Given* ara toplam ₺749,99, *then* kargo ₺49,00, `freeShippingRemaining` ₺0,01; ₺750,00'de kargo 0, kalan 0; boş sepette kargo 0.
14. **Ekleme hataları.** Tükenen varyant `409 CART_ITEM_OUT_OF_STOCK`, pasif varyant `409 CART_ITEM_UNAVAILABLE`, tekrarlanan `variantId` `400`, adet 0 veya 11 `400`.
15. **Yetki.** `GET /cart`, `POST /cart/items`, `POST /cart/merge` ve favori uçları token olmadan `401`. Kullanıcı yalnızca kendi sepetini görür. `POST /cart/preview` token olmadan çalışır ve 121'inci istekte `429` döner.
16. **Stok gizliliği.** Hiçbir sepet yanıtında `stockQuantity` yoktur.
17. **Favori.** *Given* giriş yapmış müşteri, *when* kalbe tıklar, *then* ürün `/hesabim/favoriler`'de en üstte görünür; tekrar tıklayınca çıkar. Aynı ürünü iki kez eklemek tek satırdır.
18. **Misafir favori.** *Given* misafir, *when* karttaki kalbe tıklar ve giriş yapar, *then* ürün favorilere eklenmiş olarak aynı sayfaya döner.
19. **Pasif favori.** *Given* favorideki ürün pasife alındı, *then* listede görünmez; yeniden aktif olunca görünür.
20. **Hesap silme.** *Given* sepeti ve favorileri olan kullanıcı, *when* hesabını siler, *then* sepet ve favori satırları silinir.
21. **N+1 yok.** `GET /cart` ve `POST /cart/preview` 1 ve 30 satırda aynı sayıda SQL çalıştırır (F2'deki sorgu sayma testi kalıbı).
22. **Çekmece ve sayfa (frontend).** Ekleme çekmeceyi açar; adet değişince toplamlar güncellenir; tükenen satırda adet seçici devre dışı; boş sepet durumu; misafirde ana düğme "Giriş yap ve devam et", girişte "Ödemeye geç" devre dışı.

23. **Kart düğmesi.** *Given* tek satılabilir varyantı olan ürün, *when* karttaki "Sepete ekle →", *then* 1 adet eklenir ve çekmece açılır; iki varyantlı üründe düğme "Seçenekleri gör" yazar ve detaya gider; liste yanıtında `singleVariantId` buna göre dolu ya da `null`dur.

**Faz 3 bitiş kriteri (PLAN §15, güncellenmiş):** Misafir olarak 2 ürün eklenip giriş yapıldığında, hesapta zaten bulunan sepetle §5.2 kurallarına göre birleşiyor (kriter 9). Fiyat değiştiğinde sepette yeni fiyat görünüyor (kriter 3; uyarı yok, bkz. §3).

## 11. Test listesi

**Backend**
- Birim: hesaplama kuralları (§5.1) ve birleştirme (§5.2) için domain testleri: sınır, stok, tükenen, satılamaz, satır sınırı, tekrar koruması, kargo eşiği sınırları (≈%90 kapsam, PLAN §13).
- Entegrasyon: kriter 2–16, 17, 19, 20; `CatalogApi` sorgularının tek sorgu olduğu; `UserDeleted` dinleyicisi; eşzamanlı ekleme ve birleştirme (iki thread).
- Sorgu sayısı: kriter 21.
- Mimari: cart, catalog'a yalnızca `CatalogApi` üzerinden erişir (Modulith testi zaten zorlar); V9 FK indeksleri (`ForeignKeyIndexTest`).

**Frontend**
- Store: ekleme, adet sınırı, `mergeId` üretimi, çok sekme eşitleme.
- Hook'lar: girişe göre doğru uca gitme; birleştirme tek uçuş ve hata sonrası tekrar.
- Bileşen: çekmece (açılma, `Esc`, odak), sepet sayfası durumları (dolu, boş, tükenen, bildirim, yüklenme), ana düğmenin girişe göre değişmesi, detayda adet seçici, kalp düğmesi (iyimser güncelleme ve geri alma, misafir yönlendirmesi), favoriler sayfası.

## 12. Açık noktalar (uygulama planında kapatılır)

- Kapatıldı (3.1): favori listesi ayrı bir DTO döner (`FavoriteProductResponse`), çünkü cart, catalog'un REST DTO'sunu kullanamaz (ADR-0010). Alanları `ProductSummaryResponse` ile aynıdır; bir test aynı ürünün iki uçtaki JSON'unun eşit olduğunu doğrular.

## 13. 3.0 görüşmesinde teyit edilenler

- Kargo: başlangıç değerleri ₺49,00 ve ₺750,00; değerler veritabanında, admin ekranı plandaki gibi Faz 5.5'te.
- Karttaki "Sepete ekle →": tek varyantta doğrudan ekler, çok varyantta detaya götürür.
- Favori üst sınırı 200; önizleme için IP başına dakikada 120 istek.
