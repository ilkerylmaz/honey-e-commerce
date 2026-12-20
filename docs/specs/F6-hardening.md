# F6: Sağlamlaştırma

- **Faz:** 6 (`docs/PLAN.md` §10.3, §12, §13, §14.2, §15)
- **Durum:** Onaylandı (6.0, 2026-12-19)
- **İlgili kararlar:** ADR-0003 (oturum), ADR-0004 (iyzico, yalnızca sandbox), ADR-0008 (API client)
- **Dayanak:** PLAN ve önceki spec'ler. Bu spec onlarla çelişirse spec geçerlidir (bkz. §3, "Plan'dan sapmalar").

## 1. Amaç

Var olan özelliklerin birlikte çalıştığı gerçek bir tarayıcıda, her PR'da kendiliğinden denenir. Sayfalar gereksiz veri indirmez, veritabanı sorguları satır sayısıyla çoğalmaz. Banka sayfasının HTML'i mağazanın kökeninde çalışmaz. Bir hata olduğunda ilgili log satırları tek bir kimlikle bulunur. Projeyi ilk kez gören biri README'den ne olduğunu anlar ve çalıştırabilir.

## 2. Kapsam dışı

| Konu | Ne zaman |
|---|---|
| Yayın platformu ve ona özel başlık dosyaları, HSTS, `frame-ancestors` | Faz 7 (kullanıcı kararı) |
| Güvenilir proxy ve gerçek istemci IP'si, prod CORS, backend CVE taraması, görsellerde EXIF temizliği | Faz 7 |
| JWT anahtar rotasyonu (`kid`) | Faz 7. F1 spec'i Faz 6 diyordu; tek anahtarla yayın yapılmadan karşılığı yok |
| Metrik toplama, dağıtık izleme (tracing), uyarı sistemi | Faz 7, platform belli olunca |
| SSR ya da prerender | Yok (PLAN §17) |
| iyzico canlı ortamı | Yok (ADR-0004) |
| Yük testi | Yok. Sorgu planları büyük veriyle kontrol edilir (§5.1) |
| F1 güvenlik kapısında düzeltilmemesine karar verilen bulgular | Yeniden açılmaz (kullanıcı kararı) |

## 3. Alınan kararlar

| Konu | Karar |
|---|---|
| Eksik vitrin sayfaları | Hakkımızda, SSS, İletişim, İade koşulları ve KVKK yapılır (kullanıcı kararı) |
| İletişim | Form yok. Uydurma bir adres (`destek@kovan.example`) ve projenin portföy çalışması olduğu bilgisi |
| CSP | Üretim derlemesinde `index.html`'e `<meta>` olarak yazılır; hangi platform seçilirse seçilsin çalışır |
| 3DS | Bankanın HTML'i sayfaya yazılmaz. İçindeki form okunur, aynı alanlarla mağazanın kendi formu gönderilir |
| Katalog önbelleği | Ürünler her seferinde sunucuya sorulur, değişmediyse gövde inmez (`ETag`, `304`). Kategoriler ve filtre değerleri 60 saniye bekletilir |
| Yeni indeks | Yalnızca büyük veride sorgu planı gerektirdiğini gösterirse eklenir |
| İstek kimliği | Her zaman sunucu üretir; istemcinin gönderdiği değer loglara girmez |
| E2E | Üretim derlemesine karşı çalışır, geliştirme sunucusuna değil: CSP ve paket bölme de denenmiş olur |
| Genel inceleme (6.5) | Tek güvenlik incelemesi, yalnızca daha önce incelenmemiş ve modüller arası yerler (kullanıcı kararı) |
| README | İngilizce `README.md` ve Türkçe `README.tr.md`. Diğer dokümanlar Türkçe kalır (kullanıcı kararı) |

### Plan'dan sapmalar

- **E2E her PR'da da çalışır.** PLAN §14.2 yalnızca `main` ve gece diyordu; o durumda hata ancak merge'den sonra görülürdü. Repo herkese açık olduğu için Actions süresi ücretsiz. Gece çalıştırması eklenmez: kod değişmeden sonucu değiştirecek dış bağımlılık yok (ödeme taklit).
- **6.5 üç paralel inceleyiciyle yapılmaz.** Performans 6.2'de, test kapsamı 6.1'de ele alınır.
- **Paketler sırayla** yapılır.
- **6.3 üçe bölünür** ve eksik vitrin sayfalarını da kapsar.

## 4. E2E testleri (6.1)

`e2e/` kendi `package.json`'ı olan ayrı bir Playwright projesidir. Yalnızca Chromium ile çalışır; mobil görünüm için bir senaryo telefon ekran boyutunda tekrarlanır.

**Ortam.** `playwright.config.ts` iki sunucuyu başlatır: backend jar'ı (`local` profili) ve frontend'in `--mode e2e` derlemesi (`vite preview`). Postgres ve Mailpit `docker compose`'dan gelir. Veritabanı geliştiricininkinden ayrıdır (`kovan_e2e`) ve her çalıştırmada sıfırdan kurulur. Ödeme, görsel deposu ve e-posta parametreyle `mock`, `local` ve Mailpit'e sabitlenir. Jar, repo kökündeki `.env` dosyasını okuyamayacağı bir klasörden başlatılır. Hız sınırları yalnızca bu çalıştırmada yükseltilir.

**Portlar** geliştiricinin çalışan sunucularıyla çakışmaz (backend 8090, frontend 5190); Postgres ve Mailpit ortaktır.

**Senaryolar:**

1. Misafir ürün bulur (arama ve filtre), sepete ekler; kayıt olur, e-postadaki bağlantıyla doğrular, giriş yapar; sepeti hesabına geçer.
2. Adres ekler, siparişi verir, 3DS'i geçer; sonuç sayfası ve Siparişlerim siparişi gösterir, onay e-postası gelir. Masaüstü ve telefon boyutunda.
3. Reddedilen kart: sipariş ödeme bekler, nedeni görünür, başka kartla ödenir.
4. Yanlış 3DS kodu: ödeme alınmaz, yeniden denenebilir.
5. Admin ürün ve varyant ekler, görsel yükler, yayına alır; ürün vitrinde görünür.
6. Admin siparişi kargoya verir; müşteri durumu ve takip numarasını görür.
7. Admin ödenmiş siparişi iptal eder; müşteri iptali görür, stok geri gelir, işlem kaydı oluşur.
8. Şifremi unuttum: bağlantıyla yeni şifre belirlenir, eskisiyle girilemez.
9. Yetki: müşteri `/admin`'i açamaz, misafir `/hesabim`'da girişe gider ve girişten sonra istediği sayfaya döner.

**Kurallar.** Her test kendi kullanıcısını oluşturur; testler birbirinin verisine dayanmaz. Öğeler rol ve adla bulunur (`getByRole`), CSS sınıfıyla değil. Sabit bekleme (`waitForTimeout`) yasaktır. Her test sonunda tarayıcı konsolunda hata ya da CSP ihlali varsa test düşer; beklenen 4xx yanıtları testin kendisi belirtir.

**CI.** Yeni `e2e` job'u. Düşen testte iz dosyası (trace), ekran görüntüsü ve backend logu artifact olarak saklanır. Yeniden deneme CI'da 1; ikinci denemede geçen test raporda "flaky" görünür.

## 5. Performans (6.2)

### 5.1 Veritabanı

- **N+1:** liste uçlarının (ürün listesi, kategoriler, sepet, favoriler, siparişlerim, admin ürün, sipariş, üye ve işlem kaydı listeleri, özet) çalıştırdığı SQL sayısı satır sayısından bağımsız olmalıdır. Test aynı isteği 2 ve 10 kayıtla yapar ve sayıları karşılaştırır.
- **İndeks:** geçici bir veritabanına yaklaşık 5.000 ürün, 20.000 üye, 100.000 sipariş yazılır, yukarıdaki uçların sorgu planlarına (`EXPLAIN ANALYZE`) bakılır. Büyük tabloda gereksiz tam tarama çıkarsa `V17` ile indeks eklenir. Sonuçlar PR açıklamasına yazılır; veri üretme betiği repoya girmez.
- **Sonuç (6.2a, 2026-12-19):** `V17` yazılmadı. Üye listesine `(created_at DESC, id)` indeksi denendi: ilk sayfanın sorgusu 4,8 ms'den 0,2 ms'ye indi, ama rol filtresinin sorgusu 2,6 ms'den 33 ms'ye çıktı. Kalan tam taramalar toplam sayıyı bulmak ve metnin ortasında aramak içindir; en yavaş uç (sipariş no ile admin araması) 100.000 siparişte yaklaşık 160 ms sürer.

### 5.2 HTTP önbelleği

| Uç | `Cache-Control` | `ETag` |
|---|---|---|
| `GET /products`, `GET /products/{slug}` | `no-cache` | Var |
| `GET /categories`, `GET /products/filters` | `public, max-age=60` | Var |
| `GET /locations/**` | Var olan (1 gün) | Değişmez |
| `/media/**` (yerel depo) | `public, max-age=31536000, immutable`; dosya adları yükleme başına benzersizdir | Yok |
| Diğer bütün uçlar | `no-store` (Spring Security'nin varsayılanı) | Yok |

- Stok ve fiyat bekletilmez: adminin değişikliği müşterinin bir sonraki isteğinde görünür. Yeni kategori en geç 60 saniyede görünür.
- Hata yanıtları önbelleğe alınmaz.
- `GET /shipping` listede yoktur: eşik yazısı sepetteki hesapla aynı anda değişmelidir.

### 5.3 Frontend paketi

Ölçüm (2026-12-19): ana paket 710 kB, **gzip 215 kB**. İçinde her ziyaretçinin ihtiyaç duymadığı zod ile admin metinleri de var.

- zod ana paketten çıkar; misafir sepeti ve favori kontrolü onsuz yapılır ya da sonradan yüklenir.
- Admin metinleri `tr.json`'dan ayrılır ve yalnızca admin sayfalarında yüklenir. Anahtarların tip denetimi korunur.
- Hedef: ana paket **en çok 180 kB gzip**. CI'da bir betik sınırı denetler. Hedefe bu iki adımla ulaşılamazsa PR'da ölçümle yazılır, sınır birlikte kararlaştırılır.
- **Sonuç (6.2b, 2026-12-19):** ana paket 214 kB'den 178 kB'ye indi (Vite'ın raporu; denetim betiği aynı dosyayı 176 kB ölçer). zod ve admin metinleri 183 kB'de bıraktı. Kalanı, `cn`'in (sınıf birleştirme) kurallarını tarayıcı yerine derlemede üretmek sağladı: `cn-tables.ts`, `index.css`'ten üretilir ve repoda durur. Denetim, giriş dosyasıyla birlikte onun baştan istediği bütün dosyaları toplar (`npm run size`).
- Vitrindeki görseller `width`, `height` ve ekran dışındakiler için `loading="lazy"` taşır; ürün sayfasının ana görseli önceliklidir.

## 6. Güvenlik, sayfalar ve erişilebilirlik (6.3)

### 6.1 3D Secure (6.3a)

Bugün bankanın HTML'i `document.write` ile mağazanın kökeninde çalışır; içindeki betik oturumu kullanabilir (F4 §9).

- HTML `DOMParser` ile ayrıştırılır. Bu, betikleri çalıştırmaz ve kaynak yüklemez.
- İçinde tam olarak bir form aranır. Yalnızca `action`, `method` ve gizli alanların ad ve değerleri alınır; bunlarla yeni bir form oluşturulup gönderilir. Betik, stil ve diğer öğeler atılır.
- `action`, CSP'nin `form-action` listesindeki bir kökene gitmelidir. Form yoksa, birden fazlaysa ya da hedef listede değilse gönderilmez; kart sayfası "Ödeme başlatılamadı, tekrar dene" der. Sipariş `PENDING_PAYMENT` kalır.
- Tam sayfa geçiş ve geri tuşu davranışı (F4 §9) değişmez.

### 6.2 CSP (6.3a)

Üretim ve `e2e` derlemesinde `index.html`'e yazılır. Geliştirme sunucusunda yoktur (Vite satır içi betik kullanır).

```
default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; font-src 'self';
img-src 'self' data: <API kökeni> <görsel kökeni>; connect-src 'self' <API kökeni>;
form-action 'self' <API kökeni> https://sandbox-api.iyzipay.com; base-uri 'none'; object-src 'none'
```

- `style-src 'unsafe-inline'`: açılır pencerelerin kaydırma kilidi çalışma anında `<style>` ekler. Betikler için satır içi izin yoktur.
- `form-action`'daki API kökeni, taklit banka sayfası içindir ve yalnızca `e2e` derlemesinde bulunur.
- Görsel kökeni yeni `VITE_MEDIA_ORIGIN` değişkeninden gelir (prod'da Supabase), boşsa API kökenidir.
- `zod` denetimlerini `new Function` ile derlemez (`jitless`); bu yüzden yalnızca `src/shared/forms/zod.ts`'ten import edilir, ESLint denetler.
- Meta etiketi `frame-ancestors`'ı desteklemez; çerçeve yasağı Faz 7'de başlıkla gelir.
- **API yanıtları:** Spring Security'nin varsayılanları (`nosniff`, `X-Frame-Options: DENY`) korunur; JSON yanıtlarına `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'` ve `Referrer-Policy: no-referrer` eklenir. Taklit banka sayfası ve Swagger kendi betiklerini çalıştırabilmelidir; onlara bu CSP verilmez.

Bu paketin sonunda akış **iyzico sandbox'ında elle** denenir. Aynı oturumda Faz 5'ten kalan denemeler de yapılır: aynı gün iptal, ertesi gün iade, `5406670000000009` ile ret (F5 §11, §13).

**Sonuç (6.3a, 2026-12-19; `e2e` derlemesi, CSP'nin iyzico kısmı üretimle aynı):**

- iyzico'nun HTML'inde tek form var; `POST` ile `https://sandbox-api.iyzipay.com/payment/mock/init3ds` adresine gidiyor, alanlarının hepsi gizli. Banka sayfası da aynı kökende, başka kökene yönlendirme yok. Hiç CSP ihlali olmadı.
- Başarılı ödeme, yetersiz bakiye, yanlış SMS kodu ve ardından yeniden ödeme tamamlandı.
- Aynı gün iptal (`CANCEL`) kabul edildi. `5406670000000009` ile ödeme geçti, iptal ve iade `10220` ile reddedildi, sipariş `PAID` kaldı.
- Ertesi gün iade: ödemenin tarihi veritabanında bir gün geri alınarak denendi, kalem kalem iade (`REFUND`) kabul edildi. Gerçekten ertesi güne kalmış bir ödeme de 2026-12-20'de iade edildi: yine `REFUND`, sipariş `CANCELLED`, stok geri geldi, müşteriye e-posta gitti.

### 6.3 Sayfalar (6.3b)

- **Hata sayfaları.** 404 mağaza görünümünde kalır; arama kutusu ve ana sayfa bağlantısı sunar. Beklenmeyen hata sayfası "Sayfayı yenile" ve "Ana sayfa" düğmeleri alır. Yeni sürüm yayınlandığı için bulunamayan bir paket dosyasında sayfa **bir kez** kendiliğinden yenilenir; yine olmazsa hata sayfası görünür. Hatanın ayrıntısı kullanıcıya gösterilmez.
- **Bilgi sayfaları** (`src/features/info`): `/hakkimizda`, `/sss`, `/iletisim`, `/iade-kosullari`, `/kvkk`. Sade metin, "sen" diliyle, i18n anahtarlarıyla. Altbilgide bağlanır.
- İade koşulları sistemin yaptığıyla aynı olmalıdır: iade siparişin tamamı içindir, müşteri İletişim sayfasındaki adrese yazar, para karta döner. Cayma hakkı metni `/mesafeli-satis` ile çelişmez.
- KVKK ve iade metinleri taslak olduklarını sayfada söyler, `/mesafeli-satis` gibi. KVKK metninin sürümü (`privacy-notice-version`) `1.0` kalır; içerik ilk kez yazılıyor.
- Sipariş detayında "İade ya da sorun için bize yaz" bağlantısı `/iletisim`'e gider.
- **Sonuç (6.3b, 2026-12-19):** metinler `tr-info.json`'da durur ve yalnızca bu sayfalarda yüklenir; başlıkları altbilgi kullandığı için `tr.json`'dadır. Yenileme sekme ve sürüm başına bir kezdir (`sessionStorage`), bağlantı yokken yapılmaz. Ana paket 178 kB (sınır 180 kB): hata sayfası, paket dosyaları bulunamadığında da açılabilmek için onun içindedir.

### 6.4 Erişilebilirlik (6.3c)

- E2E'ye `axe` taraması eklenir: WCAG 2.1 A ve AA, `serious` ve `critical` bulgu sıfır. Taranan sayfalar: ana sayfa, kategori, ürün, sepet (sayfa ve çekmece), giriş, kayıt, ödemenin üç adımı, sonuç, Hesabım sayfaları, bilgi sayfaları, 404, adminin liste ve form sayfaları.
- Taramanın göremediği üç şey elle denenir: klavyeyle baştan sona sipariş, çekmece ve pencerelerde odağın içeride kalıp kapanınca geri dönmesi, sayfa değişince odağın ve başlığın değişmesi.
- Giriş yapılmışken 1280 px genişlikte iki satıra bölünen üst menü tek satıra sığar.
- **Sonuç (6.3c, 2026-12-19):**
  - Tarama iki kontrast hatası buldu. "Tükendi" yazısı saydamlıkla soluklaştırılıyordu. `text-control` sınıfı da 15 px yazı boyutu yerine aynı adlı çerçeve rengini veriyordu; renk artık yalnızca çerçevelerde kullanılabilir (`--border-color-control`), düğmeler ve küçük metinler tasarımdaki 15 px'e indi.
  - Elle denenecek üç şey de E2E'ye yazıldı (`keyboard.spec.ts`). Sayfa değişince odak yeni sayfanın başlığına gider (`PageContent`). Pencere ve çekmeceler odağı kendilerini açan düğmeye geri verir; düğme kaybolduysa ya da başka sayfaya geçildiyse başlığa (`useModalFocus`). Gerçek bir ekran okuyucuyla denenmedi.
  - Üst menü, eklenen dördüncü kategori yüzünden bölünüyordu. Arama kutusu artık menüden kalan yere sığar. 1024 px'in altında menü düğmesi görünür (önceden 768 px).

## 7. Gözlemlenebilirlik (6.4)

- **İstek kimliği:** en dıştaki filtre her isteğe bir UUID verir, log bağlamına (`requestId`) koyar ve `X-Request-Id` yanıt başlığıyla döner (CORS'ta okunabilir). Güvenlik filtrelerinin ürettiği `401`, `403` ve `429` yanıtlarında da vardır. `@Async` işlere (e-postalar) taşınır; istek bitince iş parçacığından silinir.
- **İstek logu:** istek başına bir satır: yöntem, yol, durum, süre. Sorgu dizesi, gövde, başlık, IP ve kullanıcı bilgisi **yazılmaz**. Sağlık istekleri loglanmaz.
- **Biçim:** prod'daki yapılandırılmış log (ECS) sürer, `requestId` ayrı alan olur. Yerelde satırın başında görünür.
- **Sağlık:** `/actuator/health/liveness` (uygulama ayakta) ve `/actuator/health/readiness` (veritabanı dahil, istek alabilir) açılır. Ayrıntı göstermezler. iyzico, SMTP ve Supabase Storage sağlığa katılmaz: onların kesintisi vitrini kapatmamalıdır.
- **Sonuç (6.4, 2026-12-19):**
  - Kimlik yerelde satırın başındaki sütunlarda, mesajdan önce durur; istek dışındaki satırlarda yerine `-` yazılır.
  - Bir filtreden kaçan hatayı da istek filtresi loglar ve `500` döner; sunucuya bırakılsaydı satırı kimliksiz kalırdı.
  - Tomcat'in uygulamaya hiç iletmediği bozuk adresli istekler (ör. `/%00`) kimlik ve log satırı almaz.
  - Zamanlanmış işlerin satırlarında kimlik yoktur; ilk denemede gidemeyip sonradan yeniden gönderilen sipariş e-postası da bunlardandır.

## 8. Genel inceleme (6.5)

`security-reviewer` tek oturumda şunlara bakar: PLAN §12 kontrol listesinin tamamı (her madde kanıtıyla işaretlenir), Faz 6'nın değişiklikleri, modüller arası akışlar (oturum ve sepet birleşmesi, engelleme ve açık sipariş, ödeme geri dönüşü ve iade), CI ve bağımlılıklar. F1 için alınan "düzeltilmeyecek" kararları incelemeciye verilir. Bulgular kullanıcıya listelenir; hangilerinin düzeltileceğine kullanıcı karar verir.

**Sonuç (6.5, 2026-12-19).** Kritik, yüksek ya da orta bulgu yok. Kullanıcı aşağıdakilerin hepsinin düzeltilmesini istedi. Testler ve kontrol listesinin kanıtları: [F6-hardening-test-matrix.md](F6-hardening-test-matrix.md).

| Önem | Bulgu | Düzeltme |
|---|---|---|
| Düşük | Silinmiş hesabın eski token'ı 15 dakikaya kadar yeni sepet ve favori oluşturabiliyordu | Satır oluşturan uçlar önce hesabı kilitler (F3 §8) |
| Düşük | Engellenen ya da rolü alınan adminin eski token'ı görsel ve kategori silebiliyordu | İki silme ucu izni veritabanından okur (F5 §5) |
| Düşük | Claude Code'un `.env` okuma yasağı yalnızca çalışılan klasörün dosyalarını adıyla sayıyordu; worktree'lerdeki kopyalar dışarıda kalıyordu | Yasak diskteki bütün `.env` dosyalarını kapsar |
| Zamanlama | Ödeme süresi dolarken gelen yanıt müşteriyi bankaya götürebiliyordu; `CardPage` testi CI'da bu yüzden ara sıra düşüyordu | İstek, form ekrandan kalkarken iptal edilir (`useLayoutEffect`) |

## 9. Sunum (6.6)

- `README.md` (İngilizce) ve `README.tr.md`: projenin ne olduğu, ekran görüntüleri, öne çıkan kararlar (3DS ve stok rezervasyonu, iade, modül sınırları, testler), yığın, tek sayfada yerel kurulum, deneme kartları ve örnek hesap. Ödemenin yalnızca sandbox'ta çalıştığı en üstte yazar.
- `docs/architecture.md` (Türkçe): modül haritası, sipariş ve ödeme akışı, veri modeli; Mermaid diyagramlarıyla. Kararları tekrar etmez, ADR'lere bağlanır.
- Ekran görüntüleri Playwright betiğiyle, yerel örnek veriden alınır; yeniden üretilebilir.
- Örnek veri: var olan yerel katalog. Yerelde isteğe bağlı olarak örnek müşteri ve farklı durumlarda siparişler eklenir ki admin özeti boş görünmesin. `local` profili dışında bu kod çalışmaz.

**Sonuç (6.6, 2026-12-19).**

- Örnek siparişler `APP_SEED_ORDERS=true` ile açılır. Her modül yalnızca kendi verisini yazar: `identity` hesapları, `ordering` siparişleri, `payment` ödeme ve iadeleri; aralarında event gider, hepsi tek transaction'dır. Siparişler gerçek durum geçişlerinden geçer, yalnızca zamanları geçmiştedir. Stok düşmez, e-posta gitmez, işlem kaydı yazılmaz.
- Örnek yöneticinin şifresi README'de açıktır; bileşenler `local` dışında hiç oluşmaz (test: `SampleDataConditionTest`).
- Ekran görüntüleri `cd e2e && npm run screenshots` ile `docs/images/` altına yazılır. Görüntüler ve README'deki yerleri, eksik altı ürün fotoğrafından sonra ayrı bir PR'da eklenir.
- Ürün fotoğrafları yapay zekâyla üretilir (kullanıcı kararı, 2026-12-19) ve `backend/src/main/resources/seed/products/<slug>.webp` olarak durur. Fotoğrafı olan ürünün tek görseli odur; olmayan yer tutucuyla gelir.

## 10. Kabul kriterleri

1. **E2E.** *When* bir PR açılır, *then* §4'teki senaryolar üretim derlemesine karşı çalışır; biri düşerse job kırmızıdır ve iz dosyası indirilebilir.
2. **Yalıtım.** *Given* geliştiricinin `.env` dosyası ve dolu `kovan` veritabanı, *when* E2E yerelde çalışır, *then* ikisine de dokunmaz, gerçek ödeme sağlayıcısına istek gitmez.
3. **N+1.** *When* §5.1'deki bir liste 2 ve 10 kayıtla istenir, *then* SQL sayısı aynıdır.
4. **Değişmemiş ürün.** *Given* daha önce alınmış `ETag`, *when* aynı ürün yeniden istenir, *then* `304` ve boş gövde döner.
5. **Değişen ürün.** *When* admin fiyatı değiştirir, *then* eski `ETag` ile yapılan ilk istek `200` ve yeni fiyatı alır.
6. **Özel yanıtlar.** Sepet, sipariş, hesap ve admin yanıtları `no-store` taşır.
7. **Paket.** Ana paket 180 kB gzip'i aşarsa CI düşer.
8. **Banka formu.** *Given* içinde betik ve tek form olan bir HTML, *when* ödeme başlar, *then* yalnızca form alanları gönderilir, betik çalışmaz.
9. **Beklenmeyen banka HTML'i.** *Given* formsuz, iki formlu ya da tanınmayan adrese giden HTML, *then* hiçbir yere gönderilmez, hata görünür, sipariş yeniden ödenebilir.
10. **CSP.** Üretim derlemesinin `index.html`'inde §6.2'deki kural vardır; E2E senaryolarının hiçbirinde ihlal oluşmaz.
11. **Sandbox.** 3DS ödemesi, ret, aynı gün iptal ve ertesi gün iade iyzico sandbox'ında elle tamamlanır.
12. **Eski paket.** *Given* açık kalmış eski bir sekme, *when* artık var olmayan bir sayfa dosyası istenir, *then* sayfa bir kez yenilenir, sonsuz döngüye girmez.
13. **Bilgi sayfaları.** Beş sayfa altbilgiden açılır, başlıkları ve `<title>`'ları vardır.
14. **Erişilebilirlik.** Listelenen sayfalarda `serious` ya da `critical` axe bulgusu yoktur.
15. **İstek kimliği.** *When* herhangi bir istek yapılır (`401` dahil), *then* yanıttaki `X-Request-Id`, o isteğin ve başlattığı e-postanın log satırlarında bulunur. İstemcinin gönderdiği `X-Request-Id` yok sayılır.
16. **Log gizliliği.** İstek logunda arama metni, e-posta, kart verisi ve token bulunmaz.
17. **Sağlık.** *When* veritabanı erişilemezdir, *then* `readiness` `503`, `liveness` `200` döner.
18. **Kontrol listesi.** PLAN §12'nin her maddesi işaretlidir ya da Faz 7'ye bırakıldığı yazılıdır.
19. **Kurulum.** README'deki adımlar temiz bir klasörde çalışan bir mağazaya götürür.

## 11. Test listesi

- **E2E:** §4 senaryoları, axe taraması, konsol ve CSP ihlali denetimi.
- **Backend entegrasyon:** liste uçlarında SQL sayısı; `ETag`, `304`, önbellek başlıkları ve özel uçlarda `no-store`; güvenlik başlıkları; istek kimliği (başarı, `401`, `404`, `500`, async); istek logunun içeriği; sağlık uçları (veritabanı kapalıyken dahil).
- **Frontend birim:** banka formunun ayrıştırılması (iyzico ve taklit banka örnekleri, kötü girdiler); CSP metninin üretilmesi; eski paket yenilemesi; hata ve bilgi sayfaları; misafir sepetinin bozuk veriyi yok sayması (var olan testler geçerli kalır).
- **Elle:** iyzico sandbox'ı, klavyeyle sipariş.

## 12. İş paketleri

Sırayla; her biri ayrı PR.

| ID | İçerik | Boyut |
|---|---|---|
| 6.0 | Bu spec | S |
| 6.1 | Playwright projesi, 9 senaryo, CI job'u | M |
| 6.2a | Backend: N+1 testleri, sorgu planları (gerekirse `V17`), HTTP önbelleği | M |
| 6.2b | Frontend: paket küçültme ve sınırı, görsel öznitelikleri | S |
| 6.3a | 3DS formu, CSP, API güvenlik başlıkları; sandbox'ta elle deneme | M |
| 6.3b | Hata ve bilgi sayfaları | S |
| 6.3c | axe taraması ve bulguların düzeltilmesi, üst menü | M |
| 6.4 | İstek kimliği, istek logu, sağlık uçları | S |
| 6.5 | Genel güvenlik incelemesi, kapsam matrisi | S |
| 6.6 | README'ler, mimari doküman, örnek siparişler, ekran görüntüleri | M |

## 13. Açık noktalar

| Konu | Ne zaman |
|---|---|
| Veritabanı kapalıyken `readiness` yanıtı, bağlantı havuzunun bekleme süresi (30 saniye) kadar gecikebilir. Platformun yoklama süresiyle birlikte ayarlanmalı | Faz 7 |
| Ürün fotoğrafları: yerel katalog yer tutucu görsellerle geliyor, ekran görüntülerinde zayıf durur | 7'si üretildi. Kalan 6'sı (`ihlamur-bali`, `taze-polen`, `kurutulmus-polen`, `propolis-damla`, `ham-propolis`, `propolis-sprey`) eklenince ekran görüntüleri alınır |
