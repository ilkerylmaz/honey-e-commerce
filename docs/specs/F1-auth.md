# F1: Kimlik ve yetki

- **Faz:** 1 (`docs/PLAN.md` §7, §15)
- **Durum:** Taslak, onay bekliyor
- **İlgili kararlar:** ADR-0002, ADR-0003, ADR-0010
- **Dayanak:** PLAN §6.1, §7, §10.3, §10.4, §12. Bu spec onlarla çelişirse spec geçerlidir.

## 1. Amaç

Ziyaretçi kayıt olabilir, e-postasını doğrulayabilir, giriş ve çıkış yapabilir, şifresini sıfırlayabilir. Giriş yapan kullanıcı profilini, şifresini ve adreslerini yönetir, tüm cihazlardan çıkış yapabilir ve hesabını silebilir. İzin tabanlı yetkilendirme altyapısı ve ilk admin hesabı hazır olur.

## 2. Kapsam dışı

| Konu | Ne zaman |
|---|---|
| E-posta adresini değiştirme | Sonra. Şimdilik destek üzerinden |
| Aktif oturumları listeleme ve tek tek kapatma | Sonra. Yalnızca "tüm cihazlardan çıkış" var |
| İki adımlı doğrulama, sosyal giriş | Sonra |
| Admin kullanıcı yönetimi (listeleme, ban) | Faz 5. `BANNED` durumu ve etkisi bu fazda hazırlanır. **Faz 5 notu:** Silinen veya banlanan bir adminin access token'ı izinleriyle (`perms`) birlikte en fazla 15 dakika daha geçerlidir (ADR-0003). Bu yüzden admin uçları, yıkıcı işlemlerden önce (silme, ban, rol değişikliği, iade vb.) hesabın hâlâ canlı olduğunu kontrol eder (ör. `IdentityApi.isLive(userId)`). Bu fazda yalnızca `/me` uçları bu kontrolü yapar |
| Audit log yazımı | Faz 5 (audit modülü). Güvenlik olayları bu fazda yalnızca loglanır |
| İYS (İleti Yönetim Sistemi) bildirimi | Gerçek satıştan önce |
| JWT anahtar rotasyonu (`kid`) | Faz 6 |
| Yasal metinlerin içeriği | Gerçek satıştan önce. Bu fazda linkler sabit sayfalara gider |

## 3. Alınan kararlar

| Konu | Karar |
|---|---|
| Kayıt alanları | E-posta, şifre, ad, soyad. Telefon kayıtta sorulmaz; profilde isteğe bağlı, adreste zorunlu |
| Onaylar | Üyelik sözleşmesi ve KVKK aydınlatma metni zorunlu. Ticari elektronik ileti izni isteğe bağlı, profilden değiştirilebilir. Her onay belge sürümü, zaman ve IP ile saklanır |
| Doğrulama ve sıfırlama | E-postada tek kullanımlık link. Doğrulama 24 saat, sıfırlama 1 saat geçerli. Yeni istek eskilerini geçersiz kılar |
| Şifre değişince | Sıfırlamada tüm oturumlar kapanır. Değiştirmede mevcut oturum kalır, diğerleri kapanır |
| İl ve ilçe | 81 il ve ilçeleri DB'de sabit veri. Adres yalnızca ilçe kimliğini tutar |
| Hesap silme | Kullanıcı şifresini girerek siler. Kişisel veriler anonimleştirilir |
| Tüm cihazlardan çıkış | Var |
| Kayıtta kullanıcı keşfi | Kayıt yanıtı e-postanın kayıtlı olup olmadığını belli etmez (bkz. §6.1). Kayıttan sonra otomatik giriş yapılmaz |
| Kilitli hesap | Bir e-postayla 5 hatalı denemeden sonra, hesap var olsun olmasın, 15 dakika boyunca "çok fazla deneme" yanıtı döner. Böylece kullanıcı nedenini anlar, saldırgan hesabın varlığını öğrenemez. Gerçek hesap kilitlenince sahibine e-posta gider |
| Oturum kimliği | Refresh token ailesi (`family_id`) bir oturumdur. Access token'da `sid` claim'i olarak taşınır |

## 4. Veri modeli

PLAN §6.1'e göre değişiklikler:

| Tablo | Değişiklik |
|---|---|
| `users` | `status`'e `DELETED` eklenir. `phone` isteğe bağlı. `deleted_at` eklenir. 1.4'te `last_failed_login_at` (V6) ve `lock_notified_at` (V7) eklenir |
| `user_consents` | **Yeni.** id, user_id, type (`MEMBERSHIP_AGREEMENT` / `PRIVACY_NOTICE` / `COMMERCIAL_MESSAGE`), document_version, granted_at, revoked_at, ip |
| `cities` | **Yeni.** id (plaka kodu, smallint), name |
| `districts` | **Yeni.** id, city_id, name. (city_id, name) unique |
| `addresses` | `city` ve `district` metin kolonları yerine `district_id` (FK). `postal_code` isteğe bağlı. `updated_at` eklenir |
| `refresh_tokens` | `family_id` üzerinde index. Ek olarak `last_used_at` |

- Tüm tablolarda RLS açık, policy yok. Her FK için index.
- `cities` ve `districts` verisi Flyway migration'ı ile gelir. Kaynak İçişleri Bakanlığı'nın güncel listesidir. Test, 81 il olduğunu ve her ilin en az bir ilçesi olduğunu doğrular.
- Rol ve izin seed'i: `ADMIN` rolü 6 iznin hepsine sahip. `CUSTOMER` rolünün izni yok.

## 5. Token ve oturum

ADR-0003 geçerli. Ek ayrıntılar:

- Access token claim'leri: `sub`, `sid`, `roles`, `perms`, `iat`, `exp`, `iss`.
- İmza anahtarları `JWT_PRIVATE_KEY` ve `JWT_PUBLIC_KEY` (PEM) ortam değişkenlerinden okunur.
  - `local` ve test profilleri: Değişkenler yoksa uygulama açılırken geçici bir anahtar çifti üretilir. Yeniden başlatınca oturumlar düşer.
  - `dev` ve `prod`: Değişkenler yoksa uygulama açılmaz.
- Refresh cookie adı `refresh_token`. `httpOnly; Secure; SameSite=Strict; Path=/api/v1/auth; Max-Age=30 gün`.
- `/api/v1/auth/**` altındaki tüm `POST` istekleri `X-Requested-With: XMLHttpRequest` başlığı ister. Yoksa `403 AUTH_CSRF_CHECK_FAILED`.
- Refresh token rotasyonu: Geçerli token gelirse yenisi üretilir, eskisi `revoked_at` ve `replaced_by_id` ile kapatılır. İptal edilmiş bir token gelirse aynı ailedeki tüm token'lar iptal edilir.
- Oturum üst sınırı: Bir oturum (aile), kaç kez yenilenirse yenilensin girişten en fazla 90 gün yaşar (`app.identity.session-max-age`). Yeni token'ın ve cookie'nin ömrü `min(şimdi + 30 gün, giriş + 90 gün)`. Süre dolunca refresh `401 AUTH_REFRESH_INVALID` döner, aile iptal edilir, cookie silinir.
- **Birden fazla sekme:** Frontend refresh'i Web Locks API (`navigator.locks`) ile sekmeler arasında sıraya koyar. Aynı anda iki sekmenin aynı token'la refresh yapıp yeniden kullanım tespitini tetiklemesi böylece önlenir.
- **Deploy notu:** `SameSite=Strict` cookie'nin çalışması için frontend ve API aynı site altında olmalı (örneğin `shop.com` ve `api.shop.com`). Deploy kararında dikkate alınır.

## 6. Uç noktalar

Hepsi `/api/v1` altında. "Oturum" sütunu: `—` herkese açık, `Bearer` access token gerekir, `Cookie` refresh cookie'si gerekir.

| Yöntem ve yol | Oturum | İstek | Başarılı yanıt |
|---|---|---|---|
| `POST /auth/register` | — | email, password, firstName, lastName, acceptMembershipAgreement, acceptPrivacyNotice, commercialMessageConsent | `202` |
| `POST /auth/verify-email` | — | token, password | `204` |
| `POST /auth/resend-verification` | Bearer | — | `202` |
| `POST /auth/login` | — | email, password | `200` {accessToken, expiresIn} + cookie |
| `POST /auth/refresh` | Cookie | — | `200` {accessToken, expiresIn} + yeni cookie |
| `POST /auth/logout` | Cookie (yoksa da olur) | — | `204`, cookie silinir |
| `POST /auth/logout-all` | Bearer | — | `204`, cookie silinir |
| `POST /auth/forgot-password` | — | email | `202` |
| `POST /auth/reset-password` | — | token, newPassword | `204` |
| `GET /me` | Bearer | — | `200` profil |
| `PATCH /me` | Bearer | firstName?, lastName?, phone?, commercialMessageConsent? | `200` profil |
| `POST /me/change-password` | Bearer | currentPassword, newPassword | `204` |
| `POST /me/deletion` | Bearer | password | `204`, cookie silinir |
| `GET /me/addresses` | Bearer | — | `200` liste |
| `POST /me/addresses` | Bearer | adres | `201` adres + `Location` |
| `PUT /me/addresses/{id}` | Bearer | adres | `200` adres |
| `DELETE /me/addresses/{id}` | Bearer | — | `204` |
| `GET /locations/cities` | — | — | `200` [{id, name}] |
| `GET /locations/cities/{id}/districts` | — | — | `200` [{id, name}] |

**Profil yanıtı:** id, email, firstName, lastName, phone, emailVerified, commercialMessageConsent, roles, permissions, createdAt.

**Adres:** title, fullName, phone, districtId, addressLine, postalCode?, isDefault. Yanıtta ek olarak id, cityId, cityName, districtName.

`POST /me/deletion` yolu: `DELETE` gövdesi bazı istemcilerde desteklenmediği için şifre `POST` ile gönderilir.

### 6.1 Davranış ayrıntıları

**Kayıt**
- E-posta yeni ise: Kullanıcı `PENDING_VERIFICATION` durumunda, `CUSTOMER` rolüyle oluşur. Onaylar kaydedilir, doğrulama e-postası gider.
- E-posta kayıtlıysa: Hiçbir şey oluşmaz. Hesap sahibine "bu adresle zaten hesabınız var, şifrenizi mi unuttunuz?" e-postası gider. Yanıt yine `202`.
- Zorunlu onaylardan biri `true` değilse `400 VALIDATION_FAILED`.

**Giriş**
- E-posta kilitliyse şifre kontrol edilmeden `429 AUTH_TOO_MANY_ATTEMPTS` ve `Retry-After` döner.
- Hesap yoksa veya şifre yanlışsa `401 AUTH_INVALID_CREDENTIALS`. Hesap yoksa da bcrypt karşılaştırması yapılır (süre farkı ile keşfi önlemek için).
- Hatalı denemeler **e-posta başına** sayılır, hesap var olsun olmasın:
  - Hesap varsa sayaç DB'dedir (`failed_login_count`, `last_failed_login_at`, `locked_until`). 5'e ulaşınca `locked_until = şimdi + 15 dk`, sayaç sıfırlanır, hesap sahibine kilit e-postası gider ("siz değilseniz şifrenizi değiştirin" ve `/sifremi-unuttum` linki). Kilit e-postası hesap başına 24 saatte en fazla bir kez gider (`lock_notified_at`, `app.identity.lockout.notify-interval`); hesabı sürekli kilitli tutan biri gelen kutusunu dolduramaz.
  - Hesap yoksa aynı kural bellekte, süreli bir sayaçla uygulanır (normalize e-posta anahtarı, sınırlı boyut). Yanıtlar iki durumda birebir aynıdır (durum, gövde, `Retry-After`).
  - **Pencere:** Hatalı deneme, bir öncekinin üzerinden 15 dakikadan az geçmişse sayılır; 15 dakika geçmişse sayaç baştan başlar. Kural kayıtlı ve kayıtsız e-postada aynıdır; böylece denemeler arasında beklemek hesabın varlığını ele vermez.
  - 5. hatalı deneme de `401` alır ve kilidi başlatır; `429` 6. denemeden itibaren döner. `Retry-After` kilidin bitmesine kalan saniyedir (yukarı yuvarlanır).
  - Eşzamanlı hatalı denemeler kullanıcı satırı kilitlenerek sırayla sayılır: tek kilit, tek e-posta.
  - `BANNED` hesapta yanlış şifre de sayılır ve kilitler, ama kilit e-postası gitmez (forgot-password'daki kuralla tutarlı).
  - `verify-email`'deki yanlış şifre bu sayaca eklenmez; o uç IP başına rate limit ile sınırlanır (§6.3).
  - Kilitli hesapta durum ne olursa olsun (banlı dahil) yanıt `429`'dur; `403 AUTH_ACCOUNT_DISABLED` yalnızca kilitli olmayan banlı hesaba doğru şifreyle döner.
  - Şifre alanı en fazla 1024 karakter (yalnızca isteği sınırlar); aşılırsa hesaba bakılmadan `400 VALIDATION_FAILED`.

**Giriş: bilinen sınırlar (kabul edildi)**
- **Hedefli kilit (DoS):** E-postayı bilen biri, 15 dakikada 5 hatalı denemeyle bir hesabı sürekli kilitli tutabilir. IP rate limit'i (20 / dk) bunu engellemez, çünkü hesap başına çok az deneme yeter; farklı IP'lerden de yapılabilir. Hesap sahibi "şifremi unuttum" ile şifresini sıfırlayınca kilit kalkar; kilit e-postası 24 saatte bir gider. Cihaz güveni (tanınan cihazdan girişe kilit uygulamamak) veya CAPTCHA gibi önlemler sonraki işlerdir.
- **Süre farkı:** Hatalı denemede kayıtlı hesap için DB'ye küçük bir yazma yapılır (ayrı transaction, satır kilidi), kayıtsız e-posta için yalnızca bellekteki sayaç artar. Bcrypt süresi baskın olduğundan fark küçüktür ve rate limit ile sınırlıdır.
- **Bellek ve yeniden başlatma:** Kayıtsız e-postaların sayaçları sınırlı bir bellek önbelleğinde durur (100.000 kayıt). Dolarsa en değersiz kayıtlar erken düşer ve o e-postaların kilidi kalkar (WARN loglanır, e-posta loglanmaz). Uygulama yeniden başlarsa bellekteki sayaçlar sıfırlanır, DB'deki kilitler kalır; kısa bir pencerede fark edilebilir.
- Şifre doğru ama durum `BANNED` ise `403 AUTH_ACCOUNT_DISABLED`. Bu bilgi yalnızca doğru şifreyi bilen kişiye gösterildiği için keşfe yol açmaz.
- Başarılı girişte sayaç sıfırlanır (kullanıcı satırı kilitlendikten sonra kilit yeniden kontrol edilir). E-posta doğrulanmamış olsa da giriş yapılır.

**Doğrulama ve sıfırlama token'ları**
- 256 bit rastgele, URL'de base64url. DB'de yalnızca SHA-256 hash'i.
- Geçersiz, süresi dolmuş veya kullanılmış token: `400 AUTH_TOKEN_INVALID`. Üçü ayırt edilmez.
- Yeni token üretilince aynı türdeki kullanılmamış eski token'lar geçersizleşir.
- Link biçimi: `{APP_FRONTEND_URL}/eposta-dogrula?token=...` ve `{APP_FRONTEND_URL}/sifre-sifirla?token=...`.
- E-postası zaten doğrulanmış kullanıcı `resend-verification` çağırırsa `409 AUTH_EMAIL_ALREADY_VERIFIED`.
- `verify-email` token'la birlikte hesabın şifresini ister. Şifre yalnızca hesaptakiyle karşılaştırılır, politika uygulanmaz (`@NotBlank`, en fazla 128 karakter). Yanlış şifre geçersiz token'la aynı `400 AUTH_TOKEN_INVALID` yanıtını alır, hangisinin yanlış olduğu belli olmaz. Yanlış şifre token'ı tüketmez, sahibi yeniden deneyebilir. Hesap yalnızca geçerli token ve doğru şifreyle `ACTIVE` olur.
- Neden: Biri başkasının adresiyle kendi seçtiği şifreyle kayıt olabilir (pre-account hijack). Şifre istenmeseydi adres sahibi linke tıklayınca hesap, şifresini saldırganın bildiği haliyle aktifleşirdi. Şifre istendiği için doğrulayan kişi hem gelen kutusuna erişir hem şifreyi bilir; bu yüzden doğrulama oturumları kapatmaz. Adres sahibi kaydı kendisi yapmadıysa önce "şifremi unuttum" ile şifreyi değiştirir (tüm oturumlar kapanır), sonra yeni şifresiyle doğrular.
- Süre: Geçersiz token, banlı veya silinmiş hesap ve yanlış şifre yollarının hepsinde bir bcrypt karşılaştırması yapılır. Geçerli token yolunda ek olarak kullanıcı satırı ve token kilitlenir; kalan küçük veritabanı süresi farkı kabul edildi (link 256 bit rastgele olduğu için token tahmini zaten mümkün değil).
- E-postalarda ad yalnızca adres doğrulandıktan sonra kullanılır; doğrulama e-postası adsız hitap eder.

**Şifre sıfırlama**
- `forgot-password` her durumda `202`. Hesap yoksa, silinmişse veya banlıysa e-posta gitmez.
- **Bilinen sınır (kabul edildi):** Yanıt SMTP'yi beklemez, ama dallar arasında küçük bir veritabanı süresi farkı kalır. `forgot-password`'da uygun hesap için kilit, eski token'ları geçersizleştirme ve yeni token yazma yapılır; diğer durumda yalnızca okuma. Kayıtta yeni e-posta kullanıcı, onay ve token yazar; kayıtlı e-posta yalnızca okur (bcrypt iki dalda da var ve süreye baskın). Bu farkla toplu keşif 1.4'teki rate limit'lerle (§6.3) sınırlanır.
- Başarılı sıfırlamada: Şifre değişir, tüm refresh token'lar iptal olur, kilit kalkar ve hatalı deneme sayacı sıfırlanır. Hesap sahibine "şifreniz değişti" e-postası gider. Durum ve doğrulama değişmez: `PENDING_VERIFICATION` hesap öyle kalır, `email_verified_at` boş kalır. Böylece kaydı yapan kişinin yazdığı ad "şifreniz değişti" e-postasında kullanılmaz. Sahibi sonra `resend-verification` ve `verify-email` ile yeni şifresini kullanarak doğrular.

**Profil (`/me`)**
- `PATCH /me`'de alan gönderilmezse veya `null` ise değişmez. `phone: ""` telefonu temizler (kullanıcı kararı). Ad ve soyad kırpılır; boş kalırsa `Size` hatası verir.
- Ticari ileti izni ayrı bir onay kaydıdır: `true` gelirse ve aktif onay yoksa yeni satır yazılır (belge sürümü, IP, zaman); `false` gelirse aktif satırın `revoked_at`'i dolar. Değer zaten aynıysa hiçbir şey yazılmaz. İstisna: `true` gelir ve aktif onay eski bir belge sürümüne aitse, eski satır geri alınır ve güncel sürümle yeni satır yazılır.
- `PATCH /me` kullanıcı başına rate limit'lidir (30 / 15 dk, §6.3): her izin değişikliği bir onay satırı yazar.
- Access token, hesap silindikten veya banlandıktan sonra da en fazla 15 dakika geçerlidir (ADR-0003). Bu yüzden `/me` uçları hesabın durumuna bakar: silinmiş hesap `401 AUTH_UNAUTHENTICATED`, banlı hesap `403 AUTH_ACCOUNT_DISABLED` alır (`resend-verification` ile aynı kural).

**Şifre değiştirme**
- Mevcut şifre yanlışsa `400 AUTH_CURRENT_PASSWORD_INCORRECT`. Yanlış mevcut şifre giriş kilidi sayacına **eklenmez** (kullanıcı kararı); tahmin yalnızca kullanıcı başına rate limit ile sınırlanır (5 / 15 dk, §6.3). Hesap silmede de aynı kural geçerlidir.
- Yeni şifre politikaya uymalıdır; "e-postanın kendisi olmamalı" kuralı serviste kontrol edilir, hata yine `newPassword` alanında döner.
- Başarılıysa `sid` dışındaki tüm aileler iptal olur ve "şifreniz değişti" e-postası gider. Kilit sırası: önce kullanıcı satırı, sonra token'lar.
- Diğer cihazların access token'ları en fazla 15 dakika daha geçerli kalır (ADR-0003'teki kabul).

**Hesap silme**
- Şifre yanlışsa `400 AUTH_CURRENT_PASSWORD_INCORRECT`.
- Kullanıcı adminse ve kendisi dışında en az bir `ACTIVE` admin yoksa `409 ACCOUNT_LAST_ADMIN`. Banlı admin sayılmaz (kullanıcı kararı).
- Kilit sırası `ADMIN` rol satırı → kullanıcı satırı (ilk admin oluşturmayla aynı). Rol satırı yalnızca kullanıcı adminse kilitlenir. Böylece iki admin birbirini aynı anda silip sistemi adminsiz bırakamaz: ikincisi, birincinin silinmesini görür ve `409` alır.
- Adminlik kilitlerden önce okunur. Kullanıcı arada admin olduysa (rol kilitlenmemişken), transaction geri alınır ve işlem bir kez, rol satırı önce kilitlenerek baştan çalışır. Rol kilidi hiçbir zaman kullanıcı kilidinden sonra alınmaz.
- **Kural (sonraki işler için):** Bir adminin durumunu (ban, silme) veya rollerini değiştiren her akış (ör. Faz 5 kullanıcı yönetimi) önce `ADMIN` rol satırını, sonra kullanıcı satırını kilitler. Aksi halde "son aktif admin" kuralı eşzamanlı işlemlerde delinebilir ve kilit sırası ters dönüp deadlock'a yol açabilir.
- Başarılıysa tek transaction'da: durum `DELETED`, `deleted_at` dolar. E-posta kolonu `deleted:{id}` olur: içinde `@` olmadığı için hiçbir kayıt, giriş veya sıfırlama isteği bu değerle eşleşemez ve ona e-posta gönderilemez; gerçek adres yeniden kayıt için boşalır. Ad, soyad ve telefon temizlenir, şifre hash'i kullanılamaz hale gelir (kimsenin bilmediği rastgele bir değerin hash'i; kolon `NOT NULL`). Roller ve kilit alanları temizlenir. Adresler, e-posta token'ları ve refresh token'lar açıkça silinir (soft delete olduğu için `CASCADE` çalışmaz). Aktif ticari ileti izni geri alınır (`revoked_at` dolar); onay kayıtları yasal kanıt olarak kalır. Silinmiş hesaba hiçbir akış e-posta göndermez (kod ayrıca engeller).
- `UserDeleted` event'i yayınlanır (ileride sepet ve favoriler dinler). Sipariş kayıtları Faz 4'te kendi adres kopyasını tuttuğu için etkilenmez.
- Yanıt `204` ve refresh cookie'sini silen `Set-Cookie`. Ancak `/me` uçları CORS'ta credentials'sız; farklı origin'de tarayıcı bu başlığı uygulamaz. Bu bir açık değildir, çünkü refresh token'lar sunucuda zaten silinmiştir. 1.6/1.7 için not: Frontend silmeden sonra `POST /auth/logout` çağırıp cookie'yi temizler.

**Adresler**
- En fazla 10 adres. Fazlasında `409 ADDRESS_LIMIT_REACHED`. Her yazma işlemi önce kullanıcı satırını kilitler; sınır ve varsayılan kuralı eşzamanlı isteklerde de korunur.
- **Varsayılan adres her zaman var:** Kullanıcının adresi varsa tam olarak biri varsayılandır. İlk adres otomatik varsayılan olur. `isDefault: true` gönderilirse eski varsayılan varsayılan olmaktan çıkar. Varsayılan adrese `PUT` ile `isDefault: false` gönderilirse yok sayılır; varsayılanı değiştirmek için başka bir adrese `true` gönderilir. `isDefault` gönderilmezse `false` sayılır. Varsayılan adres silinirse kalanlardan en son oluşturulan varsayılan olur.
- Sıralama: önce varsayılan, sonra en yeni.
- Başka kullanıcının adresi istenirse `404 RESOURCE_NOT_FOUND`. Sorgular her zaman adres id'si ve kullanıcı id'si ile yapılır.
- Var olmayan `districtId`: `400 VALIDATION_FAILED`, alan `districtId`, kod `DISTRICT_NOT_FOUND`.
- Metin alanları kırpılır; boş posta kodu (`""`) gönderilmemiş sayılır.

**İl ve ilçe**
- İller ve ilçeler Türkçe alfabeye göre sıralanır (`Collator` tr; ör. Iğdır İstanbul'dan önce).
- Bilinmeyen il için `GET /locations/cities/{id}/districts` `404 RESOURCE_NOT_FOUND` döner.
- Yanıtlar `Cache-Control: max-age=86400, public` taşır (veri sabit). Veri ilk kullanımda bir kez okunup bellekte değişmez listeler olarak tutulur; değişiklik yeniden başlatmayla geçerli olur.
- `Authorization` başlığı bu uçlarda yok sayılır: süresi dolmuş veya bozuk bir token herkese açık veriyi `401`e çevirmez.

**İlk admin**
- `BOOTSTRAP_ADMIN_EMAIL` ve `BOOTSTRAP_ADMIN_PASSWORD` tanımlıysa ve sistemde hiç `ADMIN` yoksa uygulama açılışında bir kez `ACTIVE`, e-postası doğrulanmış, yalnızca `ADMIN` rolüne sahip bir admin oluşur.
- İkisi de boşsa hiçbir şey olmaz. Yalnızca biri tanımlıysa uygulama açılmaz.
- E-posta biçimi geçersizse veya şifre politikaya uymuyorsa uygulama açılmaz. Hata mesajında şifre değil, yalnızca kural kodu yer alır.
- Silinmemiş bir admin zaten varsa hiçbir şey olmaz; değişkenler hâlâ tanımlıysa "değişkenleri kaldırın" uyarısı loglanır. Banlı admin de mevcut admin sayılır (kullanıcı kararı).
- Admin adsız oluşur (ad ve soyad boş; kullanıcı kararı).
- E-posta başka bir hesapta kayıtlıysa uygulama açılmaz. O hesabı admin yapmak tehlikeli olurdu: şifresi başkası tarafından seçilmiş olabilir (pre-account hijack).
- Çok instance'lı açılışta iki admin oluşmaması için `ADMIN` rol satırı transaction boyunca kilitlenir. Log'da e-posta maskelenir.

### 6.2 Validasyon

| Alan | Kural | `errors[].code` |
|---|---|---|
| email | Geçerli biçim, en fazla 254 karakter. Kırpılır, küçük harfe çevrilir | `Email`, `Size` |
| password, newPassword | En az 10 karakter. UTF-8'de en fazla 72 bayt (bcrypt sınırı). Kara listede olmamalı, e-postanın kendisi olmamalı | `PASSWORD_TOO_SHORT`, `PASSWORD_TOO_LONG`, `PASSWORD_TOO_COMMON` |
| firstName, lastName | Kırpılır, 1–50 karakter. Yalnızca harf (her alfabe, birleşik işaretler dahil), boşluk ve `. ' -` | `NotBlank`, `Size`, `NAME_INVALID_CHARACTERS` |
| phone | Türkiye numarası, `+90` ve 10 hane olarak saklanır. Frontend `05xx...` girişini dönüştürür. Profilde `""` telefonu temizler; adreste zorunlu (`NotBlank`) | `Phone`, `NotBlank` |
| districtId | Zorunlu, var olan bir ilçe | `NotNull`, `DISTRICT_NOT_FOUND` |
| title | Kırpılır, 1–30 karakter. Kontrol (`\p{Cc}`: NUL, satır sonu…) ve biçim karakterleri (`\p{Cf}`: ör. U+202E, sıfır genişlikli boşluk) içeremez | `NotBlank`, `Size`, `ADDRESS_INVALID_CHARACTERS` |
| fullName | Kırpılır, 1–100 karakter. Aynı karakter kuralı | `NotBlank`, `Size`, `ADDRESS_INVALID_CHARACTERS` |
| addressLine | Kırpılır, 10–250 karakter. Aynı karakter kuralı | `NotBlank`, `Size`, `ADDRESS_INVALID_CHARACTERS` |
| postalCode | İsteğe bağlı, 5 rakam | `Pattern` |

Kara liste: Sık kullanılan şifrelerden oluşan, Türkçe örnekleri de içeren bir dosya (yaklaşık 1000 kayıt). Karşılaştırma büyük/küçük harf duyarsız.

### 6.3 Rate limit

Bucket4j, bellekte (tek instance varsayımı). Aşılınca `429 RATE_LIMITED` ve `Retry-After` başlığı.

| Uç | Sınır |
|---|---|
| `login` | IP başına 20 / dk |
| `register` | IP başına 5 / saat |
| `forgot-password` | IP başına 10 / saat, e-posta başına 3 / saat |
| `resend-verification` | Kullanıcı başına 3 / saat |
| `refresh` | IP başına 60 / dk |
| `verify-email` | IP başına 20 / saat |
| `reset-password` | IP başına 20 / saat |
| `change-password`, `deletion` | Kullanıcı başına 5 / 15 dk |
| `PATCH /me` | Kullanıcı başına 30 / 15 dk |
| `logout` | IP başına 30 / dk |
| `logout-all` | IP başına 30 / dk |

Sınırlar `app.identity.rate-limits.*` ile ayarlanır. Bucket kademeli dolar: sınıra ulaşınca her `süre / kapasite` kadar sürede bir istek daha açılır; `Retry-After` bir sonraki isteğe kalan saniyedir. Kontrol iş mantığından önce, controller'da yapılır (gövde validasyonundan sonra). forgot-password'ın e-posta sınırı isteğin hangi IP'den geldiğine bakmaz.

IP, güvenilir proxy arkasında `X-Forwarded-For`'dan okunur. Hangi proxy'ye güvenileceği deploy kararıyla belirlenir; o zamana kadar doğrudan bağlantı IP'si kullanılır. IPv6 adresleri /64 ön ekine indirgenerek sayılır (bir istemci genellikle bütün /64 ağını kontrol eder); IPv4 ve IPv4-mapped adresler olduğu gibi kalır. Her politikanın bucket önbelleği ayrıdır; bir politikadaki saldırgan anahtarları diğerininkileri düşüremez.

**Deploy engeli (Faz 7):** Uygulama bir reverse proxy veya load balancer arkasına alınmadan önce güvenilir proxy'ler ayarlanmalıdır (`server.forward-headers-strategy` ve `server.tomcat.remoteip.internal-proxies`). Ayarlanmazsa bütün istemciler proxy'nin tek IP'sini paylaşır ve aynı bucket'a düşer: rate limit herkesi birden kilitler. Ayrıca onay kayıtlarındaki IP (`user_consents.ip`, yasal kanıt) ve refresh token'lardaki IP de proxy'nin adresi olarak yazılır, yani yanlış olur. Forward header'lar o zamana kadar bilerek kapalıdır.

## 7. Hata kodları

`ErrorCodes`, `docs/api-conventions.md` ve `tr.json`'a eklenir.

| Kod | HTTP | Anlam |
|---|---|---|
| `AUTH_INVALID_CREDENTIALS` | 401 | E-posta veya şifre hatalı |
| `AUTH_TOO_MANY_ATTEMPTS` | 429 | Bu e-postayla çok fazla hatalı giriş denemesi; `Retry-After` kadar beklenmeli |
| `AUTH_UNAUTHENTICATED` | 401 | Access token yok, geçersiz veya süresi dolmuş |
| `AUTH_REFRESH_INVALID` | 401 | Refresh token yok, geçersiz, süresi dolmuş veya iptal edilmiş |
| `AUTH_ACCESS_DENIED` | 403 | Yetki yok |
| `AUTH_ACCOUNT_DISABLED` | 403 | Hesap engellenmiş |
| `AUTH_CSRF_CHECK_FAILED` | 403 | `X-Requested-With` başlığı eksik |
| `AUTH_TOKEN_INVALID` | 400 | Doğrulama veya sıfırlama linki geçersiz |
| `AUTH_EMAIL_ALREADY_VERIFIED` | 409 | E-posta zaten doğrulanmış |
| `AUTH_CURRENT_PASSWORD_INCORRECT` | 400 | Mevcut şifre yanlış |
| `ACCOUNT_LAST_ADMIN` | 409 | Son admin hesabı silinemez |
| `ADDRESS_LIMIT_REACHED` | 409 | Adres sınırına ulaşıldı |
| `RATE_LIMITED` | 429 | Çok fazla istek |

## 8. Modüller ve event'ler

- Tüm kimlik kodu `identity` modülündedir. `common` yalnızca genel güvenlik altyapısını taşır: JWT doğrulama filtresi zinciri, `AUTH_*` hata yanıtları, CSRF başlık kontrolü.
- **Açık arayüz (ADR-0010):** `identity` kök paketinde `IdentityApi` (örneğin `isEmailVerified(userId)`, `findContact(userId)`) ve event record'ları bulunur.
- **E-posta:** `notification` modülü SMTP ile gönderir (lokalde Mailpit). Şablonlar backend'de (`templates/mail/`, HTML ve düz metin), metinler `messages/mail_tr.properties`'te.
- **E-postalar event ile değil, doğrudan çağrıyla tetiklenir** (1.3'te onaylanan sapma):
  - `notification` kök paketinde `NotificationApi` vardır (ADR-0010). `identity` alıcının adresini, adını ve linki kendisi verir; bağımlılık tek yönlüdür: `identity → notification`.
  - Çağrı transaction commit edildikten sonra yapılır, gönderim asenkrondur (Boot'un `applicationTaskExecutor`'ü). Yanıt SMTP'yi beklemez; bir akışın iki dalı (ör. yeni / kayıtlı e-posta) aynı şekilde gönderir.
  - Gönderim başarısız olursa maskeli alıcıyla loglanır, istek yine başarılıdır; kullanıcı yeniden isteyebilir. Uygulama commit ile gönderim arasında durursa e-posta kaybolur; kabul edildi.
  - Event publication registry bu fazda kurulmaz. Kaybolmaması gereken bildirimler (sipariş e-postaları) Faz 4'te registry ile gelir.
  - Ham token yalnızca e-postadaki linkte bulunur; DB'de yalnızca SHA-256 hash'i, event'lerde ve loglarda hiç yoktur.

| Tetikleyen | `NotificationApi` | E-posta |
|---|---|---|
| Kayıt (yeni e-posta), yeniden gönderme | `sendEmailVerification` | Doğrulama linki |
| Kayıtlı e-postayla kayıt (silinmiş hesap hariç) | `sendExistingAccountNotice` | "Zaten hesabınız var" |
| forgot-password (`ACTIVE` / `PENDING_VERIFICATION`) | `sendPasswordReset` | Sıfırlama linki |
| Sıfırlama, değiştirme (1.5) | `sendPasswordChanged` | "Şifreniz değişti" |
| 5. hatalı deneme (banlı hesap hariç, hesap başına 24 saatte en fazla bir) | `sendAccountLocked` | "Hesabınız 15 dakika kilitlendi", `/sifremi-unuttum` linki |

| Event | Ne zaman | Dinleyen |
|---|---|---|
| `UserRegistered` | Kayıt | Henüz yok |
| `UserDeleted` | Hesap silme | Sepet, favoriler (ileride) |

- Loglarda token, şifre ve tam e-posta adresi bulunmaz (e-posta maskelenir: `a***@ornek.com`).

## 9. Frontend

| Sayfa | İçerik |
|---|---|
| `/kayit` | Form, onay kutuları (sözleşme ve aydınlatma metni linkli), gönderince "e-postanızı kontrol edin" ekranı |
| `/eposta-dogrula` | Şifre formu; URL'deki token'ı şifreyle birlikte gönderir. Başarı veya hata ekranı; hata ekranı "şifremi unuttum" linki ve yeniden deneme sunar |
| `/giris` | Form, "şifremi unuttum" linki. Başarılı girişte geldiği sayfaya döner |
| `/sifremi-unuttum` | E-posta formu, gönderince her zaman aynı bilgi ekranı |
| `/sifre-sifirla` | Yeni şifre formu, başarıda girişe yönlendirir |
| `/hesabim` | Profil formu, ticari ileti izni, şifre değiştirme, tüm cihazlardan çıkış, hesabı silme (şifre soran onay penceresi) |
| `/hesabim/adresler` | Liste, ekle/düzenle formu (il seçilince ilçeler yüklenir), varsayılan yap, sil |

- Doğrulanmamış kullanıcıya üst kısımda "e-postanızı doğrulayın, tekrar gönder" bandı gösterilir.
- Auth store, 401 → refresh (single-flight + Web Locks), `RequireAuth` ve `RequirePermission` guard'ları PLAN §10.4'e göre.
- Uygulama açılırken refresh denenir; sonuç gelene kadar korumalı sayfalar yükleniyor durumunda bekler.
- Şifre alanlarında göster/gizle düğmesi var. Şifre kuralı formun altında yazılır.
- Görsel tasarım 1.6'dan itibaren Figma tasarımıdır (dosya "kovan", token'lar "Tasarım temeli" çerçevesinde). Renk, tipografi ve köşe ölçüleri `frontend/src/index.css` içindeki tema değişkenlerine aktarılır; shadcn anahtarları bu değişkenlere eşlenir.
- Kayıt sonrası "Bağlantıyı yeniden gönder" ve şifremi unuttum sonrası "Yeni bağlantı iste" birincil düğme değil, sade ve göze batmayan bir metin düğmesidir. Şimdilik istek göndermez (kullanıcı kararı, 2026-12-09). Yeniden gönderme, oturum açmış doğrulanmamış kullanıcı için üst banttan çalışır.

## 10. Kabul kriterleri

**Kayıt ve doğrulama**
1. **Given** kayıtlı olmayan bir e-posta, **when** geçerli formla kayıt olunur, **then** `202` döner, kullanıcı `PENDING_VERIFICATION` olur, onaylar kaydedilir ve Mailpit'te doğrulama e-postası görünür.
2. **Given** kayıtlı bir e-posta, **when** kayıt olunur, **then** yanıt 1. kriterle aynıdır, yeni kullanıcı oluşmaz ve hesap sahibine "zaten hesabınız var" e-postası gider.
3. **Given** zorunlu onaylardan biri işaretlenmemiş, **when** kayıt olunur, **then** `400 VALIDATION_FAILED` döner.
4. **Given** kara listedeki bir şifre, **when** kayıt olunur, **then** `400` ve `errors[].code = PASSWORD_TOO_COMMON`.
5. **Given** geçerli doğrulama linki, **when** hesabın şifresiyle açılır, **then** kullanıcı `ACTIVE` olur ve oturumları açık kalır. Aynı link ikinci kez açılınca `400 AUTH_TOKEN_INVALID`.
5a. **Given** geçerli doğrulama linki, **when** yanlış şifreyle açılır, **then** geçersiz linkle aynı `400 AUTH_TOKEN_INVALID` döner, hesap `PENDING_VERIFICATION` kalır ve link doğru şifreyle hâlâ çalışır.
5b. **Given** başkasının, adres sahibinin e-postasıyla kendi şifresini seçerek yaptığı kayıt, **when** adres sahibi linki kendi şifresiyle açar, **then** `400 AUTH_TOKEN_INVALID` döner. Sahibi "şifremi unuttum" ile şifreyi değiştirince kaydı yapanın oturumları ve şifresi çalışmaz; sahibi yeni şifresiyle doğrular.
6. **Given** süresi dolmuş doğrulama linki, **when** açılır, **then** `400 AUTH_TOKEN_INVALID`.
7. **Given** doğrulama e-postası yeniden istenmiş, **when** eski link açılır, **then** `400 AUTH_TOKEN_INVALID`.

**Giriş, refresh, çıkış**
8. **Given** doğru bilgiler, **when** giriş yapılır, **then** `200`, access token ve belirtilen özelliklerde refresh cookie'si döner.
9. **Given** kayıtlı olmayan e-posta veya yanlış şifre, **when** giriş yapılır, **then** ikisinde de aynı `401 AUTH_INVALID_CREDENTIALS` yanıtı döner.
10. **Given** kayıtlı bir e-postayla 5 ardışık hatalı deneme, **when** 15 dakika içinde doğru şifreyle giriş yapılır, **then** `429 AUTH_TOO_MANY_ATTEMPTS` ve `Retry-After` döner, hesap sahibine kilit e-postası gitmiştir. 15 dakika sonra giriş başarılı olur.
10a. **Given** kayıtlı olmayan bir e-postayla 5 hatalı deneme, **when** 6. deneme yapılır, **then** yanıt 10. kriterdekiyle aynıdır (`429 AUTH_TOO_MANY_ATTEMPTS`) ve e-posta gönderilmez.
11. **Given** `BANNED` kullanıcı, **when** doğru şifreyle giriş yapılır, **then** `403 AUTH_ACCOUNT_DISABLED`.
12. **Given** geçerli refresh cookie'si, **when** refresh yapılır, **then** yeni access token ve yeni cookie döner, eski token iptal edilir.
13. **Given** daha önce kullanılmış bir refresh token, **when** tekrar gönderilir, **then** `401 AUTH_REFRESH_INVALID` döner ve aynı ailedeki en yeni token da artık çalışmaz.
14. **Given** `X-Requested-With` başlığı olmayan bir `/auth/*` isteği, **then** `403 AUTH_CSRF_CHECK_FAILED`.
15. **Given** giriş yapmış kullanıcı, **when** çıkış yapılır, **then** cookie silinir ve o refresh token bir daha kullanılamaz. Diğer cihazların oturumu açık kalır.
16. **Given** iki cihazda oturumu olan kullanıcı, **when** birinden "tüm cihazlardan çıkış" yapılır, **then** iki cihazın refresh token'ı da çalışmaz.
17. **Given** sayfa yenilenmiş, **when** uygulama açılır, **then** refresh ile oturum devam eder ve kullanıcı giriş sayfasına düşmez.
18. **Given** iki sekme açık ve access token süresi dolmuş, **when** ikisi aynı anda istek yapar, **then** iki sekme de oturumda kalır.

**Şifre**
19. **Given** kayıtlı veya kayıtsız herhangi bir e-posta, **when** şifre sıfırlama istenir, **then** yanıt aynıdır (`202`). Yalnızca kayıtlı ve aktif hesaba e-posta gider.
20. **Given** geçerli sıfırlama linki, **when** yeni şifre belirlenir, **then** eski şifre ve tüm refresh token'lar çalışmaz, yeni şifreyle giriş yapılır, "şifreniz değişti" e-postası gider. Hesap `PENDING_VERIFICATION` ise öyle kalır ve e-posta adsız hitap eder.
21. **Given** iki cihazda oturum, **when** birinden şifre değiştirilir, **then** o cihazın oturumu devam eder, diğerininki kapanır.
22. **Given** yanlış mevcut şifre, **when** şifre değiştirilir, **then** `400 AUTH_CURRENT_PASSWORD_INCORRECT`.

**Profil, adres, hesap silme**
23. **Given** giriş yapmış kullanıcı, **when** `GET /me`, **then** profil, roller ve izinler döner. Şifre hash'i veya token bilgisi dönmez.
24. **Given** kullanıcı A ve B, **when** A, B'nin adresini okumaya, güncellemeye veya silmeye çalışır, **then** `404 RESOURCE_NOT_FOUND` döner ve B'nin adresi değişmez.
25. **Given** 10 adresi olan kullanıcı, **when** yeni adres ekler, **then** `409 ADDRESS_LIMIT_REACHED`.
26. **Given** adresi olmayan kullanıcı, **when** ilk adresini ekler, **then** adres varsayılan olur. İkinci adres `isDefault: true` ile eklenirse ilki varsayılan olmaktan çıkar.
27. **Given** giriş yapmış kullanıcı, **when** doğru şifreyle hesabını siler, **then** giriş yapamaz, kişisel verileri anonimleşir, adresleri silinir ve aynı e-postayla yeniden kayıt olunabilir.
28. **Given** sistemdeki tek admin, **when** hesabını silmeye çalışır, **then** `409 ACCOUNT_LAST_ADMIN`.

**Yetki ve altyapı**
29. **Given** `CUSTOMER` kullanıcı, **when** `/api/v1/admin/**` altındaki bir uca istek yapar, **then** `403 AUTH_ACCESS_DENIED`. Token yoksa `401 AUTH_UNAUTHENTICATED`.
30. **Given** bootstrap değişkenleri tanımlı ve admin yok, **when** uygulama açılır, **then** admin oluşur. İkinci açılışta yeni admin oluşmaz.
31. **Given** rate limit'i aşan istekler, **then** `429 RATE_LIMITED` ve `Retry-After` döner.
32. **Given** herhangi bir auth akışı, **then** loglarda şifre, token veya maskelenmemiş e-posta bulunmaz.
33. `GET /locations/cities` 81 il döner. Her ilin en az bir ilçesi vardır.

## 11. Test listesi

**Backend (Testcontainers ile entegrasyon)**
- Kayıt: yeni e-posta, kayıtlı e-posta (aynı yanıt, farklı e-posta), eksik onay, şifre kuralları.
- Doğrulama: başarılı, tekrar kullanım, süre dolması, yeniden gönderme sonrası eski token, yanlış şifre (token kullanılabilir kalır), başkasının kaydının sıfırlamayla devralınması.
- Giriş: başarılı, yanlış şifre ile kayıtsız e-postanın aynı yanıtı, kilitlenme ve kilidin bitmesi (saat `Clock` ile ilerletilir), kayıtsız e-postada da aynı 429 yanıtı, banlı hesap.
- Refresh: rotasyon, yeniden kullanım tespiti ve aile iptali, süresi dolmuş token, `X-Requested-With` eksikliği.
- Çıkış ve tüm cihazlardan çıkış.
- Şifre sıfırlama ve değiştirme, oturumlara etkisi. Değiştirmede: iki cihazdan birinde değiştirilir, o cihazın refresh'i çalışır, diğerininki `401`; "şifreniz değişti" e-postası; eski şifreyle giriş `401`, yeniyle `200`. Yanlış mevcut şifre `400 AUTH_CURRENT_PASSWORD_INCORRECT` ve giriş sayacına eklenmez; kara listedeki veya e-postayla aynı yeni şifre `400`.
- `/me`: profil, roller ve izinler döner, hash veya token dönmez; `PATCH` ad, soyad ve telefonu günceller, `null` ve eksik alan değişmez, `phone: ""` temizler; geçersiz telefon `Phone`, geçersiz ad `NAME_INVALID_CHARACTERS`; ticari ileti izni verilip geri alınır ve onay satırları doğru yazılır, eski belge sürümüne ait onay yeniden verilince güncel sürümle yenilenir; ad ve telefonda NUL ve U+202E `400`; banlı hesap `403`, silinmiş hesap geçerli token'la da `401`.
- Adres CRUD, IDOR (okuma, güncelleme, silme; B'nin adresi değişmez), adres sınırı (eşzamanlı eklemelerde de 10 aşılmaz), varsayılan adres kuralları (ilk adres, `true` ile taşıma, varsayılana `false` yok sayılır, varsayılan silinince en yeni), validasyon (bilinmeyen ilçe, telefon, posta kodu; metin alanlarında NUL, satır sonu, U+202E gibi karakterler `400 ADDRESS_INVALID_CHARACTERS`, hiçbir zaman `500` değil).
- Hesap silme: anonimleşme, adresler ve token'lar silinir, onaylar kalır ve aktif ticari ileti izni geri alınır, e-posta kolonu `deleted:{id}` olur ve bu değerle kayıt veya giriş yapılamaz, `UserDeleted` yayınlanır, cookie silinir, giriş `401`, yeniden kayıt; yanlış şifre `400`; son `ACTIVE` admin `409` (diğer admin yalnızca banlıysa da `409`), iki `ACTIVE` adminden biri silinebilir, eşzamanlı karşılıklı silmede yalnızca biri başarılı olur; silme sürerken admin yapılan hesap, rol kilidiyle baştan çalışan işlemde admin olarak denetlenir.
- İl ve ilçe: 81 il, Türkçe sıralı, token istemez, `Cache-Control`; ilçeler doğru ile ait; bilinmeyen il `404`; süresi dolmuş veya bozuk token ile de `200`.
- İzinler: `CUSTOMER` → admin ucu 403, token yok → 401. Bunun için testte basit bir admin ucu kullanılır.
- Kilit: 5 hatalı denemede kilit ve kilit e-postası, kilitliyken doğru şifreye `429` ve `Retry-After`, süre sonunda giriş; kayıtsız e-postada birebir aynı yanıtlar ve e-posta yok; 15 dakikalık pencere (kayıtlı ve kayıtsız aynı); başarılı giriş ve şifre sıfırlama sayacı sıfırlar; 10 paralel hatalı denemede tek kilit ve tek e-posta; verify-email'de yanlış şifre sayılmaz; banlı hesap kilitlenir ama e-posta gitmez, kilitli banlı hesap doğru şifreyle `429` alır; 24 saat içindeki ikinci kilitte e-posta gitmez, 24 saat sonra gider; 1024 karakterden uzun şifre hesaptan bağımsız `400`.
- Bootstrap admin: oluşma (`ACTIVE`, doğrulanmış, yalnızca `ADMIN`) ve tekrar oluşmama; tek değişken, geçersiz e-posta, politikaya uymayan şifre ve kayıtlı e-posta açılışı durdurur; şifre loglarda ve hata mesajında geçmez.
- Rate limit: her politika için sınır aşımında `429 RATE_LIMITED` ve `Retry-After`; forgot-password'ın e-posta sınırı farklı IP'lerden de işler; resend, change-password, deletion ve `PATCH /me` kullanıcı başına sayılır; logout ve logout-all IP başına; IPv6 adresleri /64 ön ekiyle sayılır.
- Log testi: auth ve hesap akışlarından (profil, adres, şifre değiştirme, silme; geçersiz gövdeler dahil, `org.springframework.web` DEBUG açıkken) sonra loglarda şifre, token, telefon, reddedilen alan değerleri ve maskesiz e-posta geçmez. Spring MVC çözülen hataları yalnızca sınıf adıyla loglar.
- Migration: il ve ilçe verisi, RLS her tabloda açık.

**Birim**
- Şifre politikası (72 bayt sınırı Türkçe karakterlerle), telefon normalizasyonu, e-posta maskeleme.

**Frontend (Vitest + MSW)**
- Auth store ve 401 → refresh → isteği tekrarlama; eşzamanlı isteklerde tek refresh.
- Refresh başarısızsa çıkış ve giriş sayfasına yönlendirme.
- Guard'lar: giriş yapmamış kullanıcı korumalı sayfadan `/giris`'e, sonra geri döner.
- Form validasyonları ve `code` → i18n mesaj eşlemesi.

## 12. Ortam değişkenleri

`.env.example`'a eklenir:

| Değişken | Not |
|---|---|
| `JWT_PRIVATE_KEY`, `JWT_PUBLIC_KEY` | PEM. `local`'de isteğe bağlı |
| `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD` | İsteğe bağlı; ikisi birlikte. Admin oluştuktan sonra şifre ortamdan kaldırılabilir |
| `APP_FRONTEND_URL` | E-posta linkleri için. Varsayılan `http://localhost:5173` |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_FROM` | `local`'de Mailpit (`localhost:1025`) |
