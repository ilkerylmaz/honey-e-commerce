# F2: Katalog

- **Faz:** 2 (`docs/PLAN.md` §6.2, §15)
- **Durum:** Onaylandı (PR #18); Faz 2 uygulaması #19–#26 ile tamamlandı, 2.8 incelemesinde güncellendi
- **İlgili kararlar:** ADR-0006 (para), ADR-0007 (çeviri tabloları), ADR-0010 (modül arayüzü)
- **Dayanak:** PLAN §1.2, §6.2, §6.7, §7. Bu spec onlarla çelişirse spec geçerlidir (bkz. §3, "Plan'dan sapmalar").

## 1. Amaç

Ziyaretçi ürünleri kategoriye göre gezer, filtreler, arar ve ürün detayında varyant (ağırlık, ambalaj) seçerek fiyat ve stok durumunu görür. `catalog:write` iznine sahip admin kategori, ürün, varyant, görsel ve stok yönetir; yaptığı değişiklik vitrinde hemen görünür.

## 2. Kapsam dışı

| Konu | Ne zaman |
|---|---|
| Fiyata göre filtre ve sıralama, isme göre sıralama | Sonra (bilinçli karar: yalnızca "öne çıkanlar" ve "en yeni") |
| Otomatik tamamlama / canlı öneri kutusu | Sonra. Yalnızca sonuç sayfası var |
| İki seviyeli kategori | Sonra. Şemada `parent_id` kalır, MVP'de hep `NULL` |
| Analiz raporu (PDF) yükleme ve indirme | Sonra. `products.analysis_report_key` kolonu şemada kalır, kullanılmaz |
| Stok hareket geçmişi, delta ile stok artırma | Sonra. Yalnızca mutlak değer atama |
| Eski slug'lardan 301 yönlendirme | Sonra. Slug değişince eski link 404 olur |
| İngilizce içerik | Faz 8. Şema hazır, yalnızca `tr` satırı yazılır (ADR-0007) |
| Stok düşümü ve rezervasyonu | Faz 4. Bu fazda stok yalnızca admin tarafından değişir |
| Sepet için `CatalogApi` (varyant anlık görüntüsü: fiyat, stok, aktiflik) | F3 spec'i (3.0) tanımlar |
| Audit log yazımı | Faz 5. Bu fazda yalnızca event yayınlanır (bkz. §8) |
| HTTP cache başlıkları | Faz 6.2 |
| Ana sayfadaki tanıtım içeriği (video, 3D görsel) | Sonra. Bu fazda yalnızca statik, i18n anahtarlı bloklar |
| Fiyat geçmişi, toplu içe aktarma (CSV) | Sonra |

## 3. Alınan kararlar

| Konu | Karar |
|---|---|
| Liste filtreleri | Ürün tipi, ağırlık, ambalaj, menşe bölgesi, hasat yılı. Kategori URL'den gelir. Birden çok değer aynı filtre içinde **VEYA**, farklı filtreler arasında **VE** |
| Sıralama | `featured` (varsayılan: öne çıkanlar önce, sonra yeni) ve `newest`. Aramada ek olarak `relevance` (arama varsayılanı) |
| Sayfalama | `size` varsayılan 12, en çok 48. UI "Daha fazla yükle" düğmesi kullanır; API sayfa numaralıdır. Filtre ve sıralama URL'de tutulur, sayfa numarası tutulmaz |
| Kategori | Tek seviye. Her ürün tam olarak bir kategoriye bağlıdır |
| Arama | `/arama?q=` sonuç sayfası. Türkçe tam metin aramasına ek olarak yazım hatası toleransı (trigram) ve aksan duyarsızlığı (`cicek` → `çiçek`). Otomatik tamamlama yok |
| Stok gösterimi | Kesin adet **dışarı çıkmaz**. Varyant için `IN_STOCK` / `LOW_STOCK` / `OUT_OF_STOCK`, ürün için `IN_STOCK` / `OUT_OF_STOCK` |
| Tükenen ürün | Tüm varyantları stoksuzsa listede kalır, "Tükendi" rozeti taşır, sepete eklenemez |
| Pasif ürün | `is_active = false` ürün hiçbir public yanıtta görünmez, detay URL'si 404 döner |
| Silme | Fiziksel silme yok. Ürün ve varyant yalnızca pasife alınır. Kategori, içinde ürün yoksa silinebilir; varsa pasife alınır |
| Ürüne özgü alanlar | Menşe bölgesi, hasat yılı, saklama koşulları, kullanım uyarıları tipten bağımsız **isteğe bağlıdır**. Admin formu tipe göre ipucu gösterir. Detay sayfasında yalnızca dolu olanlar çıkar |
| Fiyat | KDV dahil. `compare_at_price` doluysa ve `price`'tan büyükse üstü çizili eski fiyat ve indirim yüzdesi rozeti gösterilir. Sepet ve sipariş yalnızca `price` kullanır |
| KDV | Ürün başına `tax_rate`: `0`, `1`, `10`, `20`. Admin formunda tipe göre ön dolu öneri gelir (bal, polen, propolis için `1`). **Öneri muhasebeciyle doğrulanmalıdır, gerçek satıştan önce kontrol edilir** |
| Slug | İlk girişte addan üretilir (Türkçe karakter dönüşümü formda), admin elle düzenleyebilir, ad değişince **otomatik değişmez**. Biçim `^[a-z0-9]+(-[a-z0-9]+)*$`, 1–120 karakter, `(locale, slug)` tekil. Ürün için ayrılmış slug `filters` kullanılamaz (`/products/filters` yoluyla çakışır) |
| Görsel | Ürün başına en çok 8, dosya başına en çok 5 MB, JPEG / PNG / WebP. İlk görsel kapaktır, sıra sürükle-bırak ile değişir |
| Stok güncelleme | Mutlak değer atanır (`stock = N`), varyant satırında hızlı düzenlenir, her değişiklik önce/sonra değeriyle event'e yazılır |
| Ana sayfa | Figma tasarımı: hero, kategori kartları (`/categories`), öne çıkan ürünler (8) ve kategori başına sekmeler ("Tümü" + her kategori), statik tanıtım blokları (alışveriş bilgileri, marka hikâyesi). Ayrı "yeni gelenler" bölümü yok |
| Eşzamanlı düzenleme | Ürün ve varyant `version` kolonuyla optimistic locking yapar. Admin isteği `version` taşır, eşleşmezse `409 CONCURRENT_MODIFICATION` |

### Plan'dan sapmalar

- `product_variants.label_key` **kaldırılır**. Etiket (`250 g · Cam`) frontend'de `weightGrams` / `volumeMl` ve `packaging` değerlerinden i18n ile üretilir.
- `product_variants.volume_ml` (nullable) **eklenir**: propolis damla gibi hacimle satılan ürünler için (PLAN §1.2 "hacim veya ağırlık"). Her varyantta `weight_grams` ve `volume_ml` alanlarından **en az biri** dolu olmalıdır.
- `product_variants.packaging` enum: `GLASS`, `TIN`, `PLASTIC`, `COMB` (petek), `OTHER`; isteğe bağlı (nullable).
- `product_images.alt_text` MVP'de tek dil (tr) metin olarak kalır; çok dillilik Faz 8.
- Arama için `unaccent` ve `pg_trgm` eklentileri gerekir (citext'teki gibi, eklenti hangi şemadaysa orada kullanılır; Supabase'de `extensions`). `unaccent` `IMMUTABLE` olmadığı için üretilmiş kolonda sarmalayıcı fonksiyonla kullanılır; ayrıntı 2.1 planında.

## 4. Veri modeli

PLAN §6.2 tabloları, §3'teki sapmalarla. Ek kısıtlar:

| Tablo | Kısıt |
|---|---|
| `products` | `product_type` CHECK (`HONEY`, `POLLEN`, `PROPOLIS`, `ROYAL_JELLY`, `BEESWAX`, `OTHER`); `tax_rate` CHECK IN (0, 1, 10, 20); `harvest_year` CHECK 1900–2100; `category_id` NOT NULL FK |
| `product_variants` | `sku` unique; `price` > 0; `compare_at_price` NULL ya da > `price`; `stock_quantity` ≥ 0; `low_stock_threshold` ≥ 0; `weight_grams` > 0 ya da NULL; `volume_ml` > 0 ya da NULL; `(weight_grams IS NOT NULL OR volume_ml IS NOT NULL)` |
| `product_images` | `(product_id, sort_order)` sırası uygulama tarafından 0'dan sıkı tutulur; `storage_key` rastgele UUID tabanlı, kullanıcı dosya adı **asla** anahtara girmez |
| `category_translations` | PK `(category_id, locale)`, unique `(locale, slug)` |
| `product_translations` | PK `(product_id, locale)`, unique `(locale, slug)`; `search_vector` üretilmiş kolon (`turkish` konfigürasyonu, ağırlıklar: ad A, kısa açıklama B, açıklama C) |

İndeksler: PLAN §6.7'ye ek olarak `products(category_id, is_active)`, `products(is_featured) WHERE is_active`, `products(product_type)`, ad üzerinde `gin (… gin_trgm_ops)`, `product_variants(product_id)`.

Her ürünün en az bir `tr` çevirisi olmak zorundadır (DB'de değil, servis katmanında zorlanır).

## 5. Public uç noktalar

Kimlik gerekmez. Yalnızca aktif içerik döner. Tüm metinler `tr` çevirisinden gelir (ileride `Accept-Language` / `locale`).

| Yöntem ve yol | Açıklama |
|---|---|
| `GET /api/v1/categories` | Aktif kategoriler, `sortOrder`'a göre. Her biri için `id`, `slug`, `name`, `description`, `productCount` (aktif ve satılabilir ürün sayısı) |
| `GET /api/v1/products` | Liste. Parametreler: `category` (slug), `type` (çoklu), `weight` (çoklu, gram), `packaging` (çoklu), `origin` (çoklu), `harvestYear` (çoklu), `featured` (bool), `q`, `sort` (`featured` \| `newest` \| `relevance`), `page`, `size` |
| `GET /api/v1/products/filters` | Seçili `category`/`type` bağlamında mevcut filtre değerleri: `types`, `weights`, `packagings`, `origins`, `harvestYears`. Yalnızca satılabilir ürünlerde gerçekten bulunan değerler döner |
| `GET /api/v1/products/{slug}` | Detay: ürün alanları, kategori (breadcrumb), görseller (sıralı), aktif varyantlar |

**Liste öğesi (`ProductSummary`):** `id`, `slug`, `name`, `shortDescription`, `productType`, `category {slug, name}`, `coverImage {url, altText}`, `priceFrom` (en ucuz **aktif** varyant), `compareAtPriceFrom` (aynı varyantın, varsa), `hasMultipleVariants`, `singleVariantId` (F3 ile eklendi), `stockStatus`, `isFeatured`. Para alanları string.

**Detay (`ProductDetail`):** özet alanlarına ek olarak `description` (markdown), `originRegion`, `harvestYear`, `storageInfo`, `usageWarnings`, `images[]`, `variants[]`. **Varyant (`VariantView`):** `id`, `sku`, `weightGrams`, `volumeMl`, `packaging`, `price`, `compareAtPrice`, `stockStatus`. `stockQuantity`, `taxRate`, `lowStockThreshold` public yanıtta **yoktur**.

### 5.1 Davranış ayrıntıları

- **Satılabilir ürün:** `is_active` ve kategorisi aktif ve en az bir aktif varyantı var. Satılabilir olmayan ürün listede, aramada ve detayda yoktur (detay: `404 RESOURCE_NOT_FOUND`).
- **Stok durumu:** Varyant `stock = 0` → `OUT_OF_STOCK`; `0 < stock ≤ low_stock_threshold` → `LOW_STOCK`; aksi halde `IN_STOCK`. Ürün: aktif varyantlardan biri stokluysa `IN_STOCK`, hiçbiri değilse `OUT_OF_STOCK`.
- **`featured` sıralaması:** `is_featured` önce, sonra `created_at` azalan, sonra `id` (kararlı sıra).
- **Arama (`q`):**
  1. Kırpılır; 2'den kısa veya 100'den uzunsa `400 VALIDATION_FAILED`.
  2. Aksan ve büyük/küçük harf duyarsızdır. Önce `turkish` tam metin eşleşmesi (ad, kısa açıklama, açıklama; ağırlıklı sıralama).
  3. Tam metin sonucu boşsa ya da az ise ad üzerinde trigram **kelime** benzerliği ile tamamlanır: `similarity` değil `word_similarity` (operatör `<%`), çünkü kısa sorgu uzun adın içindeki tek kelimeyle karşılaştırılmalıdır; `similarity` adın tamamını ölçtüğü için ad uzadıkça (ör. "Anzer Yaylası Çiçek Balı") doğru yazılmış bir kelime bile eşiğin altında kalır. Karşılaştırma `shop.immutable_unaccent(lower(name))` üzerindedir (V8'deki trigram indeksi). Eşik başlangıçta `0.3`'tür (`pg_trgm.word_similarity_threshold`), testle ayarlanır. `kestne` → Kestane balı bulunur.
  4. `q` varken varsayılan sıra `relevance`; `relevance` `q` olmadan istenirse `400` (`sort` alanında `SORT_REQUIRES_QUERY`).
  5. Filtreler aramayla birlikte çalışır. Sonuç yoksa boş sayfa döner (hata değil).
- **Filtreler:** Bilinmeyen `type` / `packaging` değeri `400 VALIDATION_FAILED`. Eşleşmeyen sayısal değer (ör. `weight=999`) hata değil, boş sonuçtur. `weight` ve `packaging` **varyant** düzeyindedir: ürün, verilen varyant filtrelerinin **hepsini aynı anda** sağlayan en az bir aktif varyantı varsa listelenir ("1 kg" ve "cam" seçiliyse 1 kg camlı varyant aranır).
- **`size` > 48** → 48'e kısılmaz, `400` döner. `page` negatifse veya 1000'den büyükse `400`.
- **`category` bilinmiyorsa veya pasifse** `404 RESOURCE_NOT_FOUND` (boş liste değil).
- **Çok değerli filtreler** (`type`, `weight`, `packaging`, `origin`, `harvestYear`) en çok 10 değer alır; fazlası `400` (`Size`). `origin` değeri en çok 100, `category` slug'ı en çok 120 karakterdir (admin'in kabul ettiği slug uzunluğu).
- **Arama hız sınırı:** `q` içeren istekler IP başına dakikada 60 ile sınırlıdır; aşılırsa `429 RATE_LIMITED` ve `Retry-After`. `q` olmadan gezinme sınırlanmaz. IP, auth sınırlarındaki gibi doğrudan bağlantı adresidir (IPv6 için /64).
- **Yalnızca GET:** Public katalog yolları yalnızca `GET` için açıktır; aynı yola başka bir metot (ör. `HEAD`) kimlik doğrulama ister ve `401` döner.
- **Sorgu sayısı:** Liste isteği, sayfa boyutundan bağımsız sabit sayıda SQL çalıştırır (N+1 yok, bkz. §9).

## 6. Admin uç noktalar

Hepsi `@PreAuthorize("hasAuthority('catalog:write')")`. Pasif içerik de görünür. Yol öneki `/api/v1/admin`.

| Yöntem ve yol | Açıklama |
|---|---|
| `GET /categories` | Pasifler dahil tüm kategoriler, çevirileriyle |
| `POST /categories` | Oluştur: `sortOrder`, `isActive`, `translations: { tr: {slug, name, description} }` |
| `PUT /categories/{id}` | Güncelle (aynı gövde) |
| `DELETE /categories/{id}` | Yalnızca içinde ürün yoksa. Ürün varsa `409 CATEGORY_NOT_EMPTY` |
| `GET /products` | Pasifler dahil, parametreler: `q` (ad/SKU), `category`, `status` (`all` \| `active` \| `inactive` \| `out_of_stock`), `page`, `size` |
| `GET /products/{id}` | Tam admin görünümü: çeviriler, varyantlar (stok adedi dahil), görseller, `version` |
| `POST /products` | Oluştur. Varsayılan `isActive = false`. En az bir varyantla birlikte gönderilebilir |
| `PUT /products/{id}` | Ürün alanları ve çeviriler. `version` zorunlu |
| `PATCH /products/{id}/active` | `{ isActive, version }`. Aktif varyantı olmayan ürün aktifleştirilemez: `409 PRODUCT_NO_ACTIVE_VARIANT` |
| `POST /products/{id}/variants` | Varyant ekle |
| `PUT /variants/{id}` | Varyant güncelle (fiyat, etiket alanları, `isActive`, `version`) |
| `PUT /variants/{id}/stock` | `{ quantity, version }`, mutlak değer, ≥ 0 |
| `POST /products/{id}/images` | `multipart/form-data` (`file`, `altText`). Sınırlar §3'te |
| `PUT /products/{id}/images/order` | `{ imageIds: [...] }`, ürünün tüm görsellerini içermeli |
| `PATCH /images/{id}` | `{ altText }` |
| `DELETE /images/{id}` | Satırı ve dosyayı siler. Dosya silinemezse satır yine silinir, yanıt 204'tür; anahtar WARN seviyesinde loglanır (yetim dosya elle temizlenir). |

### 6.1 Davranış ayrıntıları

- **Çeviri:** Gövdedeki `translations` anahtar kümesi tam olarak `{tr}` olmalıdır; `tr` zorunludur. Başka ya da ek bir locale, boş nesne de dahil, `400 VALIDATION_FAILED` ve `translations` alanında `LOCALE_UNSUPPORTED` kodu döner; `translations` hiç yoksa kod `NotNull`'dur.
- **Aktif kategori:** Ürünün kategorisi pasifleşince ürün de vitrinden kaybolur (ürünün `is_active` değeri değişmez).
- **Son aktif varyantı pasife alma:** İzin verilir; ürün vitrinden kaybolur. Admin arayüzü uyarı gösterir.
- **Slug / SKU çakışması:** `409 PRODUCT_SLUG_TAKEN`, `CATEGORY_SLUG_TAKEN`, `SKU_TAKEN`. Yarış durumunda DB unique kısıtı son kaleyi tutar ve aynı kod döner. Ayrılmış ürün slug'ı (`filters`) da kullanımda sayılır ve `409 PRODUCT_SLUG_TAKEN` döner; kontrol servis katmanındadır (`CatalogConstraints.RESERVED_PRODUCT_SLUGS`).
- **Aynı varyant:** Bir üründe aynı ağırlık, hacim ve ambalaj bileşimine sahip ikinci varyant `409 VARIANT_DUPLICATE` döner (`product_variants_size_uk`; boş değerler eşit sayılır).
- **Görsel yükleme:** Dosya türü uzantıya veya `Content-Type`'a değil **dosyanın ilk baytlarına** (magic bytes) bakılarak belirlenir. Geçersiz tür `415 IMAGE_UNSUPPORTED_TYPE`, 5 MB üstü `413 IMAGE_TOO_LARGE`, 8'inci görselden sonra `409 IMAGE_LIMIT_REACHED`. SVG kabul edilmez. Depolama anahtarı `products/{productId}/{uuid}.{ext}` biçimindedir. İlk yüklenen görsel `sort_order = 0` olur.
- **Görsel depolama:** `FileStorage` portu üzerinden (2.4). Yanıttaki `url`, adapter'dan bağımsız tarayıcıda doğrudan kullanılabilir mutlak ya da kökten başlayan bir yoldur.
- **Admin ürün listesi:** `category` parametresi slug değil kategori **id**'sidir (UUID). `size` 1–100 (varsayılan 20), `page` 0–1000.
- **Markdown:** `description` düz metin olarak saklanır (en çok 10 000 karakter). Güvenlik sorumluluğu render tarafındadır: frontend markdown'ı **ham HTML devre dışı** olarak işler.

### 6.2 Validasyon

| Alan | Kural | Kod |
|---|---|---|
| `name` | 1–200 karakter | `NotBlank`, `Size` |
| `shortDescription` | en çok 300 | `Size` |
| `slug` | biçim yukarıda, en çok 120 | `NotBlank`, `Size`, `Pattern` |
| `sku` | `^[A-Z0-9][A-Z0-9-]*$` (büyük harf, rakam, tire; tireyle başlamaz), en çok 64, tekil | `NotBlank`, `Size`, `Pattern` (çakışma `409 SKU_TAKEN`) |
| `price` | > 0, en çok 2 ondalık, ≤ 9 999 999,99 | `DecimalMin`, `Digits` |
| `compareAtPrice` | boş ya da `price`'tan büyük | `COMPARE_AT_PRICE_NOT_GREATER` |
| varyant boyutu | `weightGrams` veya `volumeMl` en az biri | `VARIANT_SIZE_REQUIRED` |
| `stock quantity` | 0–1 000 000 tamsayı | `Min`, `Max` |
| `taxRate` | 0, 1, 10, 20 | `TAX_RATE_INVALID` |
| `altText` | en çok 200 | `Size` |
| `imageIds` | ürünün görsellerinin tamamı, her biri bir kez | `NotEmpty`, `IMAGE_ORDER_MISMATCH` |
| görsel `file` | boş olamaz | `NotEmpty` |
| `translations` | anahtar kümesi tam olarak `{tr}` | `NotNull`, `LOCALE_UNSUPPORTED` |
| `categoryId` | var olan kategori | `NotNull`, `CATEGORY_NOT_FOUND` (`400 VALIDATION_FAILED`) |

## 7. Hata kodları

Yeni kodlar `docs/api-conventions.md` tablosuna ve `tr.json`'a eklenir.

| Kod | HTTP | Anlam |
|---|---|---|
| `PRODUCT_SLUG_TAKEN` | 409 | Ürün adresi (slug) kullanımda |
| `CATEGORY_SLUG_TAKEN` | 409 | Kategori adresi kullanımda |
| `SKU_TAKEN` | 409 | SKU kullanımda |
| `VARIANT_DUPLICATE` | 409 | Üründe aynı boyut ve ambalajda bir varyant zaten var |
| `CATEGORY_NOT_EMPTY` | 409 | Kategoride ürün var, silinemez |
| `PRODUCT_NO_ACTIVE_VARIANT` | 409 | Aktif varyantı olmayan ürün aktifleştirilemez |
| `IMAGE_LIMIT_REACHED` | 409 | Ürün başına görsel sınırı (8) |
| `IMAGE_UNSUPPORTED_TYPE` | 415 | Görsel türü desteklenmiyor |
| `IMAGE_TOO_LARGE` | 413 | Görsel 5 MB'tan büyük |
| `CONCURRENT_MODIFICATION` | 409 | Kayıt siz okuduktan sonra değişti (`version` uyuşmadı) |

Validasyon alan kodları §6.2'dedir. Var olmayan kaynak, pasif ürün ve bilinmeyen kategori `404 RESOURCE_NOT_FOUND`.

## 8. Modül ve event'ler

- Kod `com.kovan.shop.catalog.{api,application,domain,infrastructure}` altındadır; `storage` ayrı bir modüldür. Catalog, storage'ın **kök paketindeki** `FileStorage` arayüzünü kullanır (ADR-0010).
- Catalog başka modülün repository veya entity'sine erişmez. Bu fazda catalog'u çağıran modül yoktur; `CatalogApi` F3'te eklenir.
- Admin yazma işlemleri sonrası catalog kök paketinde `CatalogAdminAction` event'i yayınlar: `actorUserId`, `action` (`PRODUCT_CREATED`, `PRODUCT_UPDATED`, `PRODUCT_ACTIVATED`, `VARIANT_STOCK_CHANGED` …), `entityType`, `entityId`, `before`, `after`. Dinleyicisi Faz 5'te (audit) yazılır; bu fazda dinleyici yoktur, event'in yayınlandığı testle doğrulanır. Kart verisi gibi hassas alan zaten yoktur.
- `StockLow` event'i, onu dinleyen bir modül olduğunda eklenir (admin bildirimi, PLAN §5.3). Faz 4'ün stok düşümü onu yayınlamaz: kök pakete yalnızca kullanılan tipler girer (ADR-0010).

## 9. Frontend

Rotalar (PLAN §10.5): `/` · `/kategori/:slug` · `/urun/:slug` · `/arama?q=` · `/admin/urunler` · `/admin/urunler/yeni` · `/admin/urunler/:id` · `/admin/kategoriler`. Klasör: `src/features/catalog` (vitrin) ve `src/features/admin-catalog` (admin); birbirini import etmez.

- **Ana sayfa:** Figma'daki tasarım: hero, alışveriş bilgileri şeridi, "Kovanı keşfet" kategori kartları (`/categories`; kartın görseli bilinen slug'lar için marka fotoğrafı, diğerlerinde genel görsel), "Kovan seçkisi" öne çıkan ürünler (`featured=true&size=8`) ve "Tümü" + her kategori için bir sekme (sekme `category` ile süzer), "Her kavanozun bir yöresi var" hikâye bloğu. Ayrı "yeni gelenler" bölümü yok. Metinler i18n anahtarlı.
- **Liste:** Kategori başlığı, filtre paneli (mobilde çekmece), sıralama seçici, ürün kartları, "Daha fazla yükle". Filtre ve sıralama URL query'sinde; sayfa yenilenince korunur. Filtre seçenekleri `/products/filters`'tan gelir. Boş sonuç ve yüklenme (iskelet) durumları vardır.
- **Kart:** Kapak görseli, ad, birden çok varyantta "En düşük ₺X" fiyat ("X ₺'den başlayan" değil: Türkçe ek, sayının okunuşuna göre değişir ve şablonla doğru üretilemez), varsa üstü çizili fiyat ve %indirim rozeti, "Tükendi" rozeti. Ürün düzeyindeki stok durumu yalnızca `IN_STOCK` / `OUT_OF_STOCK` olduğu için (§5.1) "Son birkaç adet" kartta görünmez; yalnızca detayda seçilen varyant için gösterilir.
- **Detay:** Görsel galerisi, ad, breadcrumb, varyant seçici (tek seçim grubu; her seçenek ağırlık veya hacim ile ambalajı birlikte gösterir, ör. "450 g · Cam"), seçilen varyanta göre fiyat ve stok durumu, açıklama (markdown), menşe, hasat yılı, saklama koşulları, **kullanım uyarıları** (dolu ise belirgin). Stoksuz varyant seçilebilir ama "Sepete ekle" devre dışıdır. "Sepete ekle" düğmesinin davranışı F3'tür; bu fazda düğme görünür ama devre dışıdır, altında "Sepet yakında" notu vardır (§13).
- **Arama:** Üst çubuktaki arama kutusu `/arama?q=` sayfasına gider. Sonuç sayısı ve "bulunamadı" durumu gösterilir.
- **Admin ürün listesi:** Arama, kategori ve durum filtresi, satırda ad, tip, aktiflik anahtarı, stok özeti.
- **Admin ürün formu:** Sekmeler: Genel (ad, slug, kategori, tip, KDV, öne çıkan, kısa/uzun açıklama), Ürün bilgisi (menşe, hasat yılı, saklama, uyarılar; tipe göre ipucu), Varyantlar (satır içi fiyat, stok, aktiflik), Görseller (yükle, sürükle-bırak sıralama, alt metin, sil). Kaydederken `version` çakışması kullanıcıya "sayfayı yenile" olarak gösterilir.
- **Admin kategori:** Liste, ekle/düzenle, aktiflik, sıra, silme (ürün varsa devre dışı ve açıklamalı).
- Tüm metinler i18n anahtarıyla (`tr.json`); hata kodları için `tr.json`'a karşılıklar eklenir.
- Admin rotaları `catalog:write` izni için `RequirePermission` ile korunur ve lazy-load edilir.

## 10. Kabul kriterleri

1. **Liste.** *Given* 30 aktif ürün, *when* `GET /products`, *then* 12 ürün ve doğru `totalElements` döner; sıralama önce öne çıkanlar sonra yeniler.
2. **Pasif ürün.** *Given* pasif bir ürün, *when* listelenir, aranır veya slug'ıyla istenir, *then* hiçbirinde görünmez, detay `404` döner.
3. **Aktif varyantı olmayan ürün.** *Given* tüm varyantları pasif bir ürün, *then* vitrinde yoktur.
4. **Pasif kategori.** *Given* pasif kategorideki aktif ürün, *then* vitrinde yoktur; `GET /products?category=<pasif>` `404` döner.
5. **Filtre VE/VEYA.** *Given* `type=HONEY&type=POLLEN&packaging=GLASS`, *then* (bal veya polen) **ve** camlı varyantı olan ürünler döner.
6. **Varyant düzeyi filtre.** *Given* 250 g camlı ve 1 kg tenekeli varyantı olan ürün, *when* `weight=1000&packaging=GLASS`, *then* ürün **listelenmez** (iki koşulu aynı anda sağlayan varyant yok); `weight=1000` tek başına veya `weight=250&packaging=GLASS` ile listelenir.
7. **Filtre seçenekleri.** *Given* katalogda hiç `PROPOLIS` ürünü yoksa, *then* `/products/filters` tip listesinde `PROPOLIS` yoktur.
8. **Arama, yazım hatası.** *Given* "Kestane Balı" ürünü, *when* `q=kestne`, *then* ürün sonuçtadır.
9. **Arama, aksan.** *Given* "Çiçek Balı", *when* `q=cicek`, *then* ürün sonuçtadır.
10. **Arama, alakasız.** *When* `q=xqzv`, *then* `200` ve boş sayfa döner.
11. **Arama, doğrulama.** *When* `q=a` veya `sort=relevance` (q yok), *then* `400 VALIDATION_FAILED`.
12. **Stok etiketi.** *Given* stoğu eşiğin altında bir varyant, *then* `LOW_STOCK`; stok 0 ise `OUT_OF_STOCK`. Public yanıtta `stockQuantity` alanı yoktur.
13. **Tükendi.** *Given* tüm varyantları stoksuz ürün, *then* listede `stockStatus = OUT_OF_STOCK` ile bulunur.
14. **İndirim.** *Given* `compareAtPrice > price`, *then* yanıtta ikisi de vardır; `compareAtPrice ≤ price` kaydedilemez (`400`).
15. **Para biçimi.** Tüm fiyatlar JSON'da string, 2 ondalıklı (`"349.90"`).
16. **Yetki.** *Given* `catalog:write` izni olmayan kullanıcı veya anonim, *when* admin uçları çağrılır, *then* sırasıyla `403` / `401`.
17. **Ürün ekleme.** *Given* admin, *when* ürünü 3 varyant ve 1 görselle oluşturup aktifleştirir, *then* ürün public listede ve detayda görünür.
18. **Aktif varyantsız aktifleştirme.** *Then* `409 PRODUCT_NO_ACTIVE_VARIANT`.
19. **Slug/SKU.** *Given* kullanımda olan slug veya SKU, *then* `409` ilgili kodla; eşzamanlı iki istekte biri başarılı, diğeri `409` olur.
20. **Eşzamanlı düzenleme.** *Given* iki admin aynı `version` ile günceller, *then* ikincisi `409 CONCURRENT_MODIFICATION` alır.
21. **Stok atama.** *When* `PUT /variants/{id}/stock {quantity: 40}`, *then* admin yanıtı 40 gösterir, public `stockStatus` yeni değere göre değişir, `CatalogAdminAction` event'i `before`/`after` ile yayınlanır; `-1` `400` döner.
22. **Görsel doğrulama.** *Given* uzantısı `.jpg` ama içeriği PDF/HTML olan dosya, *then* `415 IMAGE_UNSUPPORTED_TYPE`; 5 MB üstü `413`; 9'uncu görsel `409`.
23. **Görsel sırası.** *When* sıra güncellenir, *then* ilk görsel kapak olur ve liste/detay yanıtlarına yansır. Eksik id içeren sıra isteği `400`.
24. **Kategori silme.** *Given* ürünü olan kategori, *then* `409 CATEGORY_NOT_EMPTY`; boş kategori silinir.
25. **Çeviri.** *Given* `tr` olmayan ya da `tr`'siz çeviri gövdesi, *then* `400`.
26. **N+1.** *When* 12 ve 48 öğelik sayfa istenir, *then* çalışan SQL sayısı aynıdır ve sabit bir üst sınırın (ör. ≤ 5) altındadır.
27. **Vitrin.** Ana sayfa öne çıkan ürünleri (kategori sekmeleriyle) ve kategori kartlarını gösterir; listede filtre değişince URL güncellenir, sayfa yenilenince filtre korunur; "Daha fazla yükle" sonraki sayfayı ekler, son sayfada düğme kaybolur.
28. **Admin arayüzü.** Admin formdan ürün ekler, görsel yükler, 3 varyant girer, aktifleştirir ve ürünü vitrinde görür.

## 11. Test listesi

**Backend (Testcontainers, PostgreSQL):**
- Liste: sayfalama, sıralama kararlılığı, her filtre ve kombinasyonu (kriter 5–7), `size`/`page` sınırları, bilinmeyen enum değeri.
- Görünürlük: pasif ürün, pasif kategori, aktif varyantsız ürün, tükenmiş ürün (kriter 2–4, 13).
- Arama: tam metin, yazım hatası, aksan, boş sonuç, kısa sorgu, `relevance` kuralı, filtreyle birlikte (kriter 8–11). Trigram eşiği için en az 5 örnek yazım hatası.
- Stok durumu hesabı (sınır değerler: `stock = 0`, `stock = threshold`, `threshold + 1`).
- Public yanıtta `stockQuantity` / `taxRate` sızmadığı (JSON anahtar kontrolü).
- Admin CRUD, `version` çakışması, slug/SKU yarışı (iki thread), `PRODUCT_NO_ACTIVE_VARIANT`, kategori silme.
- Validasyon tablosundaki (§6.2) her kural için en az bir negatif test; ArchUnit/Modulith: catalog başka modülün iç paketine erişmez.
- Görsel: magic bytes sahteciliği, boyut sınırı, adet sınırı, sıra, silme, depolama anahtarında kullanıcı dosya adı bulunmaması.
- Event: `CatalogAdminAction` yayınlanır (stok, aktiflik, ürün güncelleme).
- Yetki: her admin ucu için anonim `401`, izinsiz kullanıcı `403` (parametrik).
- **Sorgu sayısı:** JDBC seviyesinde sorgu sayacı (DataSource proxy'si) ile liste ve detay uçları (kriter 26).
- Migration: kısıtların (CHECK, unique, FK) DB düzeyinde çalıştığını doğrulayan testler (negatif fiyat, `compare_at_price ≤ price` vb.).

**Frontend (Vitest + Testing Library + MSW):**
- Filtre durumunun URL ile eşlenmesi, "Daha fazla yükle", boş/yüklenme/hata durumları.
- Varyant seçici: seçime göre fiyat ve stok durumu, stoksuz varyantta düğme devre dışı, indirim rozeti.
- Arama kutusu ve sonuç sayfası.
- Admin form: validasyon hata kodlarının `tr.json` mesajına eşlenmesi, `409` çakışma mesajları, görsel sırası, izinsiz kullanıcının yönlendirilmesi.
- Kullanım uyarısı alanı doluyken gösterilir, boşken gösterilmez. Markdown içindeki ham HTML işlenmez (XSS testi).

## 12. Seed (2.7)

`local` profilinde gerçekçi bir katalog: 3 kategori (Bal, Polen, Propolis), yaklaşık 12 ürün, her birinde 1–4 varyant (en az biri tek varyantlı, karttan sepete ekleme için), çeşitli stok durumları (stokta, az, tükendi), en az bir indirimli varyant, bir pasif ürün, yer tutucu görseller. Seed yalnızca `local` profilinde çalışır, prod'a girmez.

## 13. Açık noktalar (uygulama planında kapatılır)

- ~~"Sepete ekle" düğmesi F3 gelene kadar nasıl görünür~~ **Karar (2.3 planı):** Düğme görünür ama devre dışıdır, altında "Sepet yakında" notu vardır.
- ~~Görsel URL'sinin Local adapter'da nasıl servis edildiği~~ **Karar (2.3 planı):** Local adapter dosyaları backend'in `/media/**` yolundan servis eder ve mutlak URL döner (`http://localhost:8080/media/products/…`; taban `app.storage.local.public-base-url`). Prod'da Supabase Storage public URL'si döner.
- ~~Bilinmeyen `categoryId` ile ürün yazma isteği~~ **Karar:** `400 VALIDATION_FAILED`, `categoryId` alanında `CATEGORY_NOT_FOUND` (§6.2 tablosunda).
- Trigram eşiği (`0.3`) gerçek veriyle test edilerek kesinleşir.
- KDV öneri oranları (bal, polen, propolis için `1`) gerçek satıştan önce muhasebeciyle doğrulanır.
