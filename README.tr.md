# Kovan: arı ürünleri için bir e-ticaret sitesi

[English](README.md)

Bal, polen ve propolis satan eksiksiz bir mağaza: katalog, sepet, 3D Secure'lu kart ödemesi, siparişler, iadeler ve yönetim paneli. Gerçek bir mağazanın gerektirdiği özenle yazılmış bir portföy projesi.

> **Gerçek para yok.** Ödemeler taklit bir bankayla ya da iyzico'nun *test ortamıyla* (sandbox) çalışır. Backend başka bir ödeme adresiyle açılmaz. Mağaza, ürünleri ve müşterileri uydurmadır.

<p align="center">
  <img src="docs/images/home.jpg" width="72%" alt="Mağazanın ana sayfası">
  <img src="docs/images/home-phone.jpg" width="25%" alt="Telefonda ana sayfa">
</p>

Arayüz ve `docs/` altındaki dokümanlar Türkçe, kod ve commit mesajları İngilizcedir.

## Neler var

- **Mağaza:** kategoriler, filtreler, yazım hatasını tolere eden arama, ürün seçenekleri, favoriler, girişte hesaba geçen misafir sepeti
- **Hesap:** e-posta doğrulamalı kayıt, şifre sıfırlama, adresler, sipariş geçmişi
- **Ödeme:** stok ayırma, 3D Secure'lu kart ödemesi, reddedilen karttan sonra yeniden deneme, sipariş e-postaları
- **Yönetim:** ürün ve stok, görseller, sipariş hazırlama ve kargolama, iptal ve iade, üyeler, satış özeti, işlem kayıtları

## Ekranlar

| | |
|---|---|
| ![Bal kategorisi ve filtreleri](docs/images/category.jpg)<br>Kategori ve filtreler | ![Kestane balının ürün sayfası](docs/images/product.jpg)<br>Ürün |
| ![Ücretsiz kargoya kalan tutarı gösteren sepet](docs/images/cart.jpg)<br>Sepet | ![Müşteri hesabında kargoya verilmiş bir sipariş](docs/images/order.jpg)<br>Sipariş geçmişi |
| ![Satış rakamları ve grafikle yönetim özeti](docs/images/admin-dashboard.jpg)<br>Yönetim: özet | ![Yönetim panelinde bir sipariş](docs/images/admin-order.jpg)<br>Yönetim: sipariş |

Görüntüler yerel örnek veriden alındı; `cd e2e && npm run screenshots` ile yenilenir. Ürün görselleri bilgisayarda üretilmiştir.

## Öne çıkanlar

- **Stok ödemede değil, sipariş verilirken ayrılır.** Son kavanoz için yarışan on müşteriden yalnızca biri sipariş verebilir. Ödenmeyen sipariş stoğunu 15 dakika sonra geri verir. ([ADR-0005](docs/adr/0005-stok-rezervasyonu.md))
- **Belirsiz ödeme sonucu tahmin edilmez.** Sağlayıcı yanıt vermezse kart yeniden çekilmez; bir arka plan işi sonucu sorar. İki kez çekime karşı son savunma kısmi bir unique indekstir. ([ADR-0004](docs/adr/0004-iyzico-3ds-direct-api.md))
- **Bankanın HTML'i mağazada çalışmaz.** İçinden yalnızca form alanları okunur ve sıkı bir Content Security Policy altında mağazanın kendi formuyla gönderilir. ([F6 §6](docs/specs/F6-hardening.md))
- **Sipariş ancak parası kesin olarak geri dönüyorsa iptal olur.** İade, zaman aşımına ve yarım kalan sonuca dayanıklıdır. ([F5 §5.3](docs/specs/F5-admin.md))
- **Modül sınırları birer testtir.** Backend modüler bir monolittir; bir modül başka birinin içine uzanırsa Spring Modulith ve ArchUnit derlemeyi düşürür. ([ADR-0001](docs/adr/0001-moduler-monolit.md))
- **API sözleşmesi kayamaz.** Frontend'in istemcisi backend'in OpenAPI dokümanından üretilir; repodaki kopya eskiyse CI düşer. ([ADR-0008](docs/adr/0008-openapi-client-uretimi.md))

Modül haritası, ödeme akışı ve veri modeli için [mimari dokümandan](docs/architecture.md) başla.

## Yığın

| | |
|---|---|
| Frontend | React 19, TypeScript, Vite, TanStack Query, Tailwind CSS |
| Backend | Java 25, Spring Boot 4.1, Spring Modulith, Spring Security, JPA, Flyway |
| Veri | PostgreSQL 17 (yerelde Docker, yayında Supabase) |
| Ödeme | 3D Secure ile iyzico sandbox ya da yerleşik taklit |
| Testler | JUnit, Testcontainers, ArchUnit, WireMock, Vitest, Testing Library, Playwright, axe |

## Çalıştır

Java 25, Node.js (22.22.2+, 24.15+ ya da 26+) ve Docker gerekir. Hesap ya da anahtar gerekmez: ödeme taklittir, e-postalar yerelde yakalanır.

```bash
docker compose up -d                                   # Postgres ve Mailpit
cd backend && APP_SEED_ORDERS=true ./mvnw spring-boot:run
```

İkinci bir terminalde:

```bash
cd frontend && npm ci && npm run dev
```

PowerShell'de backend'i `$env:APP_SEED_ORDERS='true'; .\mvnw spring-boot:run` ile başlat.

| | |
|---|---|
| Mağaza | http://localhost:5173 |
| Yönetim paneli | http://localhost:5173/admin |
| Mağazanın gönderdiği e-postalar | http://localhost:8025 |
| API dokümanı | http://localhost:8080/swagger-ui.html |

### Örnek hesaplar

`APP_SEED_ORDERS=true` bu hesapları, birkaç müşteri daha ve bir aylık siparişi bir kez ekler. Yalnızca `local` profilinde çalışır; verilmezse ürünler gelir ama hesap olmaz.

| | E-posta | Şifre |
|---|---|---|
| Müşteri | `deniz@kovan.example` | `kovan-ornek-musteri` |
| Yönetici | `yonetici@kovan.example` | `kovan-ornek-yonetici` |

### Deneme kartları

Ad ve CVC herhangi bir şey, son kullanma ileri bir tarih olabilir. Taklit bankanın sayfasındaki kod `283126`.

| Kart | Sonuç |
|---|---|
| `5528 7900 0000 0008` | Ödenir |
| `4111 1111 1111 1129` | Reddedilir: bakiye yetersiz |

iyzico sandbox'ıyla denemek için `.env.example` dosyasını `.env` olarak kopyala, kendi sandbox anahtarlarını yaz ve `APP_PAYMENT_PROVIDER=iyzico` yap.

## Testler

```bash
(cd backend && ./mvnw verify)                          # Docker gerekir
(cd frontend && npm run lint && npm run typecheck && npm test)
```

Uçtan uca testler gerçek bir tarayıcıda, üretim derlemesine karşı çalışır. Kendi veritabanlarını ve portlarını (8090, 5190) kullanır, `.env` dosyasını okumaz.

```bash
(cd backend && ./mvnw package -DskipTests)
(cd frontend && npm ci)
cd e2e && npm ci && npm run browser:install
npm test
```

Hepsi her PR'da çalışır.

## Klasörler

```
backend/    Spring Boot API
frontend/   React tek sayfa uygulaması
e2e/        Playwright testleri
docs/       Mimari, kararlar (adr/), özellik spec'leri (specs/), plan
```

[Claude Code](https://claude.com/claude-code) ile, her özellik için önce spec yazılarak geliştirildi; bu repodaki kuralları [CLAUDE.md](CLAUDE.md) içinde.
