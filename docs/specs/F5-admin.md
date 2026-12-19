# F5: Admin paneli

- **Faz:** 5 (`docs/PLAN.md` §6.5, §6.6, §8.2, §9.4, §10.5, §15)
- **Durum:** Onaylandı (5.0, 2026-12-17)
- **İlgili kararlar:** ADR-0001 (modüler monolit), ADR-0003 (access token ömrü), ADR-0004 (iyzico, yalnızca sandbox), ADR-0005 (stok), ADR-0006 (para), ADR-0010 (modül arayüzü)
- **Dayanak:** PLAN ve önceki spec'ler. Bu spec onlarla çelişirse spec geçerlidir (bkz. §3, "Plan'dan sapmalar").
- **Tasarım:** Figma'da yeni ekran çizilmez. Ekranlar Hesabım'ın ve var olan ürün yönetiminin tasarım diliyle yapılır (kullanıcı kararı).

## 1. Amaç

Admin siparişleri görür ve ilerletir, parası alınmış bir siparişi iptal ya da iade eder, üyeleri yönetir, satışın özetini görür, kargo ayarlarını değiştirir. Panelde yapılan her değişikliğin kim tarafından, ne zaman yapıldığı kayıtlıdır. Hiçbir sipariş, parası geri verilmeden "iade edildi" görünmez ve hiçbir para iki kez geri verilmez.

## 2. Kapsam dışı

| Konu | Ne zaman |
|---|---|
| Kısmi iade (ürün ya da tutar bazında) | Yok (kullanıcı kararı) |
| Müşterinin kendi iade talebini açması | Yok. Müşteri iletişim sayfasından yazar, iadeyi admin yapar |
| Kargo firmasıyla entegrasyon, otomatik "teslim edildi" | Yok. Durumu admin ilerletir |
| Toplu işlem, dışa aktarma (Excel, CSV), kargo etiketi, fatura | Yok |
| Yeni roller (`SUPPORT` vb.) ve rol düzenleme ekranı | Faz 8. Altyapı izin bazlıdır |
| Admin'in üye bilgisini, şifresini ya da e-postasını değiştirmesi, üye silmesi | Yok |
| Düşük stok e-postası (`StockLow`) | Yok. Özet sayfasında listelenir |
| Kayıt öncesi yapılmış admin işlemlerinin kaydı | Yok. Kayıt 5.4a ile başlar |

## 3. Alınan kararlar

| Konu | Karar |
|---|---|
| İade tutarı | Her zaman siparişin tamamı, kargo dahil (kullanıcı kararı) |
| İptal | `PAID` ve `PREPARING` siparişte. Para geri döner, stok kendiliğinden geri gelir |
| İade | Yalnızca `DELIVERED` siparişte. Stok ancak admin "Ürünleri stoğa geri ekle" kutusunu işaretlerse döner; kutu işaretsiz gelir (kullanıcı kararı) |
| Durum ne zaman değişir | `CANCELLED` ve `REFUNDED`, para iadesi **kesinleşince** yazılır. İade sürerken sipariş ilerletilemez |
| Belirsiz iade | Sistem kendiliğinden yeniden denemez ve tahmin etmez. Admin yeniden dener ya da iyzico panelinde gördüğünü işaretler |
| Ödenmemiş sipariş | Admin dokunmaz; süresi 15 dakikada dolar |
| Kargo bilgisi | Firma ve takip numarası, ikisi de isteğe bağlı serbest metin (kullanıcı kararı) |
| E-posta | Kargoya verildi, teslim edildi, iptal edildi, iade edildi (kullanıcı kararı) |
| Geri alma | Durum geri alınamaz. Yanlış tıklamaya karşı her geçiş onay ister |
| Engelleme | Neden zorunlu, yalnızca panelde görünür. Üyeye e-posta gitmez. Ödenmemiş siparişi iptal olur, ödenmiş siparişleri sürer |
| Rol | Yalnızca `ADMIN` verilir ya da alınır |
| Kendi hesabı | Admin kendini engelleyemez, kendi rolünü alamaz |
| İşlem kaydı | Yalnızca admin işlemleri (kullanıcı kararı). Müşterinin sipariş ve ödemesi `order_status_history` ve `payments`'ta durur. Görüntüleme kaydedilmez |
| Ciro | Ödenme gününe göre siparişlerin genel toplamı. İptal ve iade edilen siparişler sayılmaz; iade, siparişin ödendiği günün cirosunu düşürür |
| Gün | Her yerde `Europe/Istanbul` |
| Menü | Solda dikey, mobilde çekmece (kullanıcı kararı) |
| Grafik | Kendi SVG bileşenimiz, yeni bağımlılık yok (kullanıcı kararı) |

### Plan'dan sapmalar

- **İptali `payment` başlatır.** PLAN §5.3'te `ordering` bir `OrderCancelled` event'i yayınlıyor, `payment` onu dinleyip iade yapıyordu. Bu, sipariş iptal görünürken paranın iade edilememesine yol açabilirdi. Uçlar `payment` modülündedir, `OrderingApi`'yi çağırır; bağımlılık yönü (`payment → ordering`) değişmez.
- **`OrderPlaced` ve `OrderCancelled` event'leri yok;** işlem kaydı müşteri olaylarını tutmadığı için dinleyeni olmazdı.
- **Takip numarası Faz 8'den buraya alındı.**
- **Dashboard başka modülün tablosunu okumaz.** PLAN §5.2 `admin` modülünde okuma sorguları öngörüyordu; sorgular verinin sahibi olan modüldedir, `admin` onları birleştirir.
- **"En çok satan 5 ürün" yerine varyant** (ürün ve boyut): stok ve fiyat varyanttadır, sipariş satırı da onu taşır.
- **Kargo ayarının ucu `cart` modülündedir,** F3 §6'daki gibi `admin`'de değil: tablo ve kural zaten orada, ek arayüz gerekmez.
- **İşlem kaydı sayfası `/admin/islem-kayitlari`,** `/admin/audit` değil: URL'ler Türkçe.
- **Paketler paralel değil sırayla** yapılır (§12); audit altyapısı başa alındı.

## 4. Veri modeli

Tüm tablolar `shop` şemasında, RLS açık, policy yok. Para `numeric(12,2)`, zaman `timestamptz`. Her FK'nin indeksi vardır (`ForeignKeyIndexTest`). `V` numaraları §12'deki sıraya göredir; sıra değişirse numara da değişir.

### 4.1 `V13__audit_log.sql`

`audit_logs`: `id` uuid PK · `actor_user_id` FK → `users` · `action` varchar(60) · `entity_type` varchar(40) · `entity_id` uuid · `entity_label` varchar(200) NULL · `before`, `after` jsonb (boşsa `{}`) · `ip` inet NULL · `created_at`.

- İndeksler: `(created_at DESC, id)`, `(entity_type, entity_id)`, `(actor_user_id)`.
- `UPDATE`, `DELETE` ve `TRUNCATE`'i bir trigger reddeder. Kayıtlar süresiz saklanır.
- `action` ve `entity_type`'ta CHECK yoktur: yeni bir işlem migration istemesin.

### 4.2 `V14__order_fulfilment.sql`

`orders`'a: `shipping_carrier` varchar(60) NULL · `tracking_number` varchar(60) NULL · `shipped_at`, `delivered_at` NULL. CHECK: kargo bilgisi yalnızca `shipped_at` doluyken; `shipped_at` ⇔ durum `SHIPPED`, `DELIVERED` ya da `REFUNDED`; `delivered_at` ⇔ `DELIVERED` ya da `REFUNDED`. İndeksler: `orders(placed_at DESC, id)` (admin listesi), `orders(paid_at) WHERE paid_at IS NOT NULL` (özet).

Bugün `PAID` sonrasına geçmiş sipariş olamaz (uç yok), bu yüzden kısıtlar var olan satırları bozmaz. Elle değiştirilmiş bir veritabanında migration hata verir.

### 4.3 `V15__refunds.sql`

`orders`'a: `refund_started_at` NULL (iade sürerken dolu; yalnızca `PAID`, `PREPARING`, `DELIVERED`'da) · `refunded_at` NULL (⇔ `REFUNDED`, ya da `CANCELLED` ve `paid_at` dolu).

| Tablo | Kolonlar ve kısıtlar |
|---|---|
| `refunds` | `id` PK · `payment_id` FK · `refund_no` (sipariş içinde 1, 2, …; **unique** `(payment_id, refund_no)`) · `purpose` (`CANCELLATION` / `RETURN`) · `method` (`CANCEL` / `REFUND`) · `amount` · `status` (`PENDING` / `SUCCEEDED` / `FAILED`) · `restock` boolean · `reason` varchar(500) · `failure_code` varchar(40) NULL · `provider_error_code` varchar(20) NULL · `provider_ref` varchar(64) NULL · `created_by` FK → `users` · `resolved_by` NULL FK → `users` (sonucu elle işaretleyen) · `created_at` · `last_request_at` · `completed_at` NULL · `version` |
| `refund_items` | `id` PK · `refund_id` FK · `payment_transaction_id` FK · `amount` · `status` (`PENDING` / `UNCLEAR` / `SUCCEEDED` / `FAILED`) · `provider_ref` NULL · `provider_error_code` NULL. **Unique** `(refund_id, payment_transaction_id)` |

- Kısmi unique indeks: `refunds(payment_id) WHERE status IN ('PENDING', 'SUCCEEDED')`. Aynı ödemenin iki kez iade edilmesini veritabanı da engeller.
- `refund_items` yalnızca `method = REFUND` için vardır. `paid_price` 0 olan kalem yazılmaz.

### 4.4 `V16__user_bans.sql`

`users`'a: `banned_at`, `ban_reason` varchar(500), `banned_by` FK → `users`; üçü de NULL olabilir. CHECK: durum `BANNED` değilse üçü de boş.

## 5. Uç noktalar ve kurallar

Hepsi `/api/v1` altında. Para alanları string. İzin `@PreAuthorize` ile denetlenir; izin yoksa `403 AUTH_ACCESS_DENIED`, token yoksa `401`. Admin ekranları ayrıca `dashboard:read` ister (var olan guard).

| Uç nokta | İzin | Modül |
|---|---|---|
| `GET /admin/orders` · `GET /admin/orders/{number}` | `order:manage` | ordering |
| `POST /admin/orders/{number}/preparation` · `/shipment` · `/delivery` | `order:manage` | ordering |
| `PUT /admin/orders/{number}/shipment` | `order:manage` | ordering |
| `GET /admin/orders/{number}/payments` | `order:manage` | payment |
| `POST /admin/orders/{number}/cancellation` · `/refund` | `order:manage` | payment |
| `POST /admin/orders/{number}/refund/retry` · `/refund/resolution` | `order:manage` | payment |
| `GET /admin/users` · `GET /admin/users/{id}` | `user:manage` | identity |
| `POST /admin/users/{id}/ban` · `DELETE /admin/users/{id}/ban` | `user:manage` | identity |
| `PUT /admin/users/{id}/admin-role` · `DELETE /admin/users/{id}/admin-role` | `user:manage` | identity |
| `GET /admin/dashboard` | `dashboard:read` | admin |
| `GET /admin/audit-logs` | `audit:read` | audit |
| `GET /admin/settings/shipping` · `PUT /admin/settings/shipping` | `settings:write` | cart |
| `GET /shipping` | public | cart |

**Canlı yetki denetimi.** Engellenen ya da rolü alınan adminin access token'ı 15 dakikaya kadar eski izinleri taşır (ADR-0003, F1 §2). Bu tablodaki **her yazma ucu**, işlemden önce hesabın engellenmemiş olduğunu ve izni hâlâ taşıdığını veritabanından okur: silinmiş hesap `401`, engelli `403 AUTH_ACCOUNT_DISABLED`, izni kalmamış `403 AUTH_ACCESS_DENIED`. Görsel ve kategori silme uçları (F2 §6) da aynı denetimi yapar: silinen dosya geri gelmez (6.5'te eklendi). Okuma uçları ve diğer katalog uçları token'a güvenir: ilki 15 dakikalık okumadır, ikincisi geri alınabilir.

Listeler sayfalıdır: varsayılan 20, en çok 100.

### 5.1 Sipariş listesi ve detayı

- **Liste:** en yeni önce. Alanlar: `number`, `placedAt`, `status`, `recipientName` (teslimat adresindeki ad), `itemCount`, `grandTotal`, `refundOpen`.
- **Filtreler:** `status` (birden çok), `from` ve `to` (sipariş günü, ikisi de dahil), `userId`, `refundOpen=true`, `q`.
- `q` 2–100 karakterdir; sipariş numarasında ya da alıcı adında geçen metni arar, büyük/küçük harf ve Türkçe karakter ayırmaz (ışık = IŞIK = isik). `%` ve `_` düz karakterdir. E-postayla arama üye sayfasındadır.
- `status` verilmezse hiç ödenmeden kapanan siparişler (`EXPIRED`, ödenmemiş `CANCELLED`) gelmez; istenirse gelir.
- **Detay:** müşterinin gördüğü `Order` alanları ve ek olarak `id` (işlem kayıtları bununla bulunur), satırlarda `id` (iade kalemleri bununla eşlenir) ve `sku`, `customer` (`id`, ad, e-posta; hesap silindiyse `null`), `history[]` (durumlar, zaman, neden, değiştiren: müşteri / admin / sistem), `legalAcceptances[]` (belge, sürüm, zaman), `refundOpen`.
- `GET …/payments`: ödeme denemeleri (no, durum, tutar, kartın son dört hanesi, hata kodu, iyzico ödeme numarası, zaman) ve iadeler (§5.3 alanları, kalemleriyle, açan adminin e-postasıyla). iyzico numaraları, adminin kaydı iyzico panelinde bulabilmesi içindir.

### 5.2 Durumun ilerletilmesi

- `preparation`: `PAID → PREPARING`. `shipment`: `PREPARING → SHIPPED`, gövde `{carrier?, trackingNumber?}`. `delivery`: `SHIPPED → DELIVERED`. Yanıt: güncel detay.
- Sipariş numarasıyla kilitlenir (kullanıcı ve sepet kilitlenmez). Uygun olmayan durumda `409 ORDER_INVALID_TRANSITION`: iki admin aynı düğmeye basarsa ikincisi bunu alır, e-posta bir kez gider. İade sürüyorsa `409 REFUND_IN_PROGRESS`.
- `PUT shipment`, `SHIPPED` siparişin kargo bilgisini düzeltir; yeni e-posta göndermez.
- `carrier` ve `trackingNumber` en çok 60 karakter, tek satır, kontrol ve görünmez biçim karakteri yok (`SHIPMENT_INVALID_CHARACTERS`); boş metin `null` sayılır. Takip numarası bağlantıya çevrilmez, düz metin gösterilir.
- Kargodan dönen paket için ayrı bir durum yoktur: sipariş önce "teslim edildi" yapılır, sonra iade edilir.

### 5.3 İptal ve iade

Gövde: `cancellation` → `{reason}`, `refund` → `{reason, restock}`. `reason` 3–500 karakter, tek satırdır (`REASON_INVALID_CHARACTERS`), yalnızca panelde görünür. `restock` zorunludur.

**Başlatma** (tek transaction):
1. Canlı yetki denetimi (§5), sonra sipariş kilitlenir. İptal `PAID` ya da `PREPARING`, iade `DELIVERED` ister; değilse `409 ORDER_INVALID_TRANSITION`. `refund_started_at` doluysa `409 REFUND_IN_PROGRESS`.
2. Siparişin `SUCCEEDED` ödemesi kilitlenir. Ödemenin sağlayıcısı uygulamada seçili olan değilse (ör. mock ile ödenmiş sipariş, iyzico seçili) `409 REFUND_PROVIDER_MISMATCH`.
3. Yöntem seçilir: ödeme bugün alındıysa (`paid_at`, İstanbul günü) `CANCEL`, değilse `REFUND`.
4. `refunds` `PENDING` açılır, `REFUND` ise kalemleriyle; `refund_started_at` dolar. İlk çağrı da burada kaydedilir (`last_request_at`, kalemde `UNCLEAR`). Commit.

**Çağrı** (transaction dışında): `CANCEL` tek çağrıdır. `REFUND`, kalemleri sırayla gönderir; her çağrıdan önce kalem kilit altında yeniden okunur, `SUCCEEDED` ise atlanır. Çağrıdan **önce** `last_request_at` ve kalemde `UNCLEAR` yazılıp commit edilir, sonuç gelince yerine geçer. Böylece uygulama çağrı sırasında kapanırsa kalem "hiç gönderilmemiş" sanılmaz; yapılmış iadeler de kayıtlı kalır. `CANCEL`'da her yeniden deneme, öncekinin belirsiz kaldığını varsayar. Arada başka bir admin yeniden denediyse eski çağrının geç gelen yanıtı yalnızca başarıysa işlenir.

**Sonuç:**

| iyzico'nun yanıtı | İptal (`CANCEL`) ya da kalem |
|---|---|
| Başarılı; tutar, para birimi, ödeme numarası ve (iadede) imza doğru | `SUCCEEDED` |
| Daha önce belirsiz kalmış bir çağrısı yokken açık ret: bankanın ret kodu (`10xxx`; F4 §5.5'teki belirsiz kodlar ve `10245` hariç) ya da `5086` | `FAILED` |
| Zaman aşımı, bağlantı hatası, `5xx`, okunamayan yanıt, belirsiz banka kodları, `10245` ve tanınmayan her kod (`1`, `2`, `8514`, `5088`, `5093` dahil) | `UNCLEAR` |
| Başarılı ama tutar ya da imza tutmuyor | `UNCLEAR`, ERROR loglanır |
| Sonucu belirsiz kalmış bir çağrının yeniden denemesinde herhangi bir hata | `UNCLEAR`: hata, ilk çağrının başarılı olmasından gelebilir |

Bir kalem `SUCCEEDED` değilse sonraki kalemler gönderilmez. Sonra:

- **Hepsi başarılı:** iade `SUCCEEDED`. Aynı transaction'da sipariş `CANCELLED` ya da `REFUNDED` olur, `refunded_at` dolar, `refund_started_at` boşalır; stok iptalde her zaman, iadede `restock` ise geri gelir; geçmiş, işlem kaydı ve e-posta event'i yazılır.
- **Hiç para dönmedi ve ret açık:** iade `FAILED`, `refund_started_at` boşalır, sipariş olduğu gibi kalır. Admin nedeni görür ve baştan başlayabilir. Aynı gün reddedilen iptal, ertesi gün iade olarak yeniden denenir.
- **Diğer her durum** (belirsiz ya da bir kısmı iade edilmiş): iade `PENDING` kalır, sipariş kilitli kalır.

Yanıt her üç durumda da `200` ve güncel iadedir; sonuç `status`'tan okunur. Belirsizlik bir istek hatası değildir.

**Sonuçlanmamış iade** (`PENDING`, son çağrıdan, çağrı yapılmadıysa açılışından en az 1 dakika sonra; daha erkense `409 REFUND_IN_PROGRESS`):
- `retry`: yalnızca `SUCCEEDED` olmayan kalemleri yeniden gönderir. `REFUND`'da her kalem tam tutarıyla istendiği için iyzico ikinci iadeyi tutar sınırıyla reddeder. `CANCEL` aynı yöntemle yeniden gönderilir; ertesi güne kalmışsa da `REFUND`'a çevrilmez.
- `resolution`: `{outcome: REFUNDED | NOT_REFUNDED}`. Admin iyzico panelinde gördüğünü işaretler. `REFUNDED` siparişi yukarıdaki gibi kapatır. `NOT_REFUNDED` iadeyi `FAILED` yapar; bir kalem iade edilmişse kabul edilmez (`409 REFUND_PARTLY_DONE`).
- Açık iade yoksa ikisi de `409 REFUND_NOT_OPEN`.
- Zamanlanmış bir iş yoktur: iyzico, iadenin sonucunu soracak bir uç belgelemiyor (§13). Açık iade, sonuçlanana kadar özet sayfasında uyarı olarak kalır.

**İade başarısızlık kodları** (`refunds.failure_code`): `TRY_TOMORROW` (`10223`, gün sonu bekleniyor), `NOT_REFUNDABLE` (`10237`), `REFUSED` (diğer açık retler), `MARKED_NOT_REFUNDED` (admin işaretledi). Sağlayıcının kodu ayrıca gösterilir, metni ne loglanır ne gösterilir.

Siparişin sahibi silinmiş ya da engellenmiş olsa da iptal ve iade çalışır.

**Kilit sırası** (F4 §5.7'ye ek): … sipariş → ödeme → iade → varyant.

### 5.4 Üyeler

- **Liste:** en yeni önce. Alanlar: `id`, ad, e-posta, `status`, `roles`, `createdAt`. Filtreler: `status`, `role`, `q` (2–100 karakter; ad, soyad ya da e-postada geçen). Silinmiş hesaplar yalnızca `status=DELETED` ile gelir.
- **Detay:** ayrıca telefon, e-posta doğrulama zamanı, giriş kilidi, ticari ileti izni, engel bilgisi (zaman, neden, engelleyen). Adresler gösterilmez; siparişin adresi siparişte durur. Siparişler `GET /admin/orders?userId=` ile ayrı gelir ve `order:manage` ister: `identity`, `ordering`'e bağımlı olmaz.
- **Engelleme** `{reason}` (3–500 karakter): durum `BANNED`, tüm oturumlar kapanır, `UserBanned` yayınlanır; `ordering` aynı transaction'da ödenmemiş siparişi iptal eder (`ACCOUNT_BANNED`), stok döner. Ödemenin sonucu o anda kesinleşiyorsa engelleme yine olur, sipariş kendi yolunda sürer. Zaten engelliyse `409 USER_STATUS_CONFLICT`.
- **Engeli kaldırma:** e-postası doğrulanmışsa `ACTIVE`, değilse `PENDING_VERIFICATION`. Engel alanları temizlenir; geçmişi işlem kaydındadır. Üye yeniden giriş yapar. Engel rolleri değiştirmez: engeli kalkan admin yine admindir; istenirse rolü engelliyken de alınır. Engelli değilse `409 USER_STATUS_CONFLICT`.
- **Admin rolü:** yalnızca `ACTIVE` hesaba verilir (`409 USER_STATUS_CONFLICT`), üye izinleri bir sonraki token yenilemesinde alır. Rol alınınca oturumlar kapanır; başka rolü yoksa `CUSTOMER` eklenir. Rol zaten istenen durumdaysa bir şey olmaz, `204`.
- Kendi hesabında engelleme ve rol alma `409 USER_SELF_CHANGE`. Son `ACTIVE` admin engellenemez, rolü alınamaz: `409 ACCOUNT_LAST_ADMIN`.
- **Kilit sırası** (F1 §6.1): `ADMIN` rol satırı → hedef kullanıcı → bekleyen sipariş → varyant. Rol satırı bu dört uçta her zaman kilitlenir ve canlı yetki denetimi kilitten **sonra** yapılır. Böylece birbirini aynı anda engelleyen iki adminden yalnızca biri başarılı olur.
- Silinmiş hesapta her yazma ucu `404`.

### 5.5 İşlem kaydı

- **Kaydedilenler:** katalogdaki 14 işlem (`CatalogAdminAction.Action`) · `ORDER_PREPARING`, `ORDER_SHIPPED`, `ORDER_SHIPMENT_CORRECTED`, `ORDER_DELIVERED` · `REFUND_STARTED`, `REFUND_FAILED`, `REFUND_RETRIED`, `REFUND_RESOLVED`, `ORDER_CANCELLED`, `ORDER_REFUNDED` · `USER_BANNED`, `USER_UNBANNED`, `ADMIN_ROLE_GRANTED`, `ADMIN_ROLE_REVOKED` · `SHIPPING_SETTINGS_CHANGED`.
- Kayıt, işlemle aynı transaction'da yazılır: kayıt yazılamazsa işlem de olmaz. Reddedilen istek ve hiçbir şeyi değiştirmeyen istek kayıt bırakmaz.
- `before` ve `after` yalnızca değişen alanları tutar; ürünün uzun metinleri de değiştiyse kaydedilir. **Kişisel veri yazılmaz:** ad, e-posta, telefon, adres, sipariş notu, engelleme ve iade nedeni. `entity_label` ürün, kategori ya da sipariş için okunur ad ya da numaradır (varyantta SKU ve ürün adı); üyede boştur, üye id'siyle bulunur.
- `ip`, istekten gelir (`ClientAddress`); istek dışında yazılan kayıtta boştur.
- **Liste:** en yeni önce; filtreler `entityType`, `entityId`, `action`, `actorUserId`, `from`, `to`. Adminin e-postası okuma anında `identity`'den gelir, hesap silindiyse `null`. `audit` işlem ve tür adlarını tanımadığı için bilinmeyen ad hata değildir, boş liste verir; biçimi bozuk ad `400`.

### 5.6 Özet

`GET /admin/dashboard` tek yanıttır, önbellek yoktur:

| Alan | İçerik |
|---|---|
| `periods` | Bugün, son 7 gün, son 30 gün (bugün dahil): ciro, ödenmiş sipariş sayısı, ortalama sepet (ciro / sayı; sipariş yoksa `null`). İptal ve iade edilenler sayılmaz |
| `dailyRevenue` | Son 30 gün, gün başına ciro ve sayı; satışsız günler `0.00` ile yer alır |
| `statusCounts` | Son 30 günde verilen siparişlerin durumlara dağılımı; ödenmeden kapananlar dahil |
| `attention` | Tüm zamanlar: hazırlanmayı bekleyen (`PAID`), kargolanmayı bekleyen (`PREPARING`), açık iade sayısı |
| `topVariants` | Son 30 günde ödenen, iptal ve iade edilmemiş siparişlerde en çok adet satan 5 varyant: ad, boyut, adet, tutar. Ad siparişteki en son kopyadır |
| `lowStock` | Satıştaki varyantlardan stoğu eşiğinde ya da altında olanlar: toplam sayı ve en az stoklu 10'u (ürünün id'siyle, ürün sayfasına bağlantı için) |
| `recentOrders` | Son 10 sipariş: numara, zaman, durum, toplam. Filtresiz sipariş listesi gibi (§5.1) hiç ödenmeden kapananlar gelmez. Müşteri adı yoktur: bu sayfa `order:manage` istemez |

### 5.7 Kargo ayarları

- `PUT` gövdesi `{flatFee, freeThreshold}`; ikisi de 0,00–99.999,99, en çok 2 ondalık. Eşik ya da ücret 0 ise kargo her zaman ücretsizdir ve sepet "ücretsiz kargoya … kaldı" demez (`freeShippingRemaining` 0). İki değer tek transaction'da yazılır, `updated_by` ve `updated_at` dolar; ikisi de aynıysa hiçbir şey yazılmaz.
- Son yazan kazanır; önceki değer işlem kaydındadır. Ayarlar tek olduğu ve id'leri olmadığı için kayıtta `entity_type` `SHIPPING_SETTINGS`, `entity_id` hep aynı sabittir (`ShippingSettingsAction`).
- Değişiklik hemen geçerlidir. Verilmiş siparişler değişmez. Özet adımında bekleyen müşteri `409 CHECKOUT_TOTAL_CHANGED` ile yeni toplamı görür (F4 §5.1).
- `GET /shipping` yalnızca `flatFee` ve `freeThreshold` döner; vitrindeki ücretsiz kargo yazıları bunu kullanır.

## 6. Durum makinesi

Geçişler F4 §6'da tanımlıdır ve `OrderStatus`'ta yazılıdır; bu fazda değişmez. `order_status_history.reason` için yeni değerler: `ADMIN` (iptal ve iade), `ACCOUNT_BANNED`. İleri geçişlerde neden boştur, `changed_by` admindir.

## 7. Hata kodları

| Kod | HTTP | Ne zaman |
|---|---|---|
| `REFUND_IN_PROGRESS` | 409 | Siparişin iadesi sürüyor: yeni iade, durum ilerletme, erken yeniden deneme |
| `REFUND_PROVIDER_MISMATCH` | 409 | Ödeme, uygulamada seçili olmayan sağlayıcıyla alınmış |
| `REFUND_NOT_OPEN` | 409 | Yeniden denenecek ya da işaretlenecek açık iade yok |
| `REFUND_PARTLY_DONE` | 409 | Bir kısmı iade edilmiş iade "iade edilmedi" işaretlenemez |
| `USER_SELF_CHANGE` | 409 | Admin kendi hesabını engelleyemez, kendi rolünü alamaz |
| `USER_STATUS_CONFLICT` | 409 | Hesabın durumu bu işleme uygun değil |

Var olan kodlar: `ORDER_INVALID_TRANSITION`, `ACCOUNT_LAST_ADMIN` (anlamı engelleme ve rol almayı da kapsar), `AUTH_ACCOUNT_DISABLED`, `AUTH_ACCESS_DENIED`. Alan kodları: `SHIPMENT_INVALID_CHARACTERS`, `REASON_INVALID_CHARACTERS`. Kodlar `docs/api-conventions.md` ve `tr.json`'a girdikleri PR'da eklenir.

## 8. Modüller

Yeni bağımlılıklar: `payment → identity`, `audit → identity`, `admin → ordering, catalog`. Döngü yoktur (`ModularityTest`).

| Kök arayüz | Ek |
|---|---|
| `common.domain.AdminAction` (yeni, arayüz) | Yapan, işlem, varlık türü, id, etiket, `before`, `after`. `CatalogAdminAction` bunu uygular; `ordering`, `payment`, `identity` ve `cart` kendi kayıtlarıyla uygular. `audit` yalnızca bu arayüzü dinler, hiçbir modülün kaydını tanımaz |
| `identity.IdentityApi` | Canlı yetki denetimi (kullanıcı, izin) · birden çok hesabı id ile okuma |
| `identity.UserBanned` (yeni event) | Engellenen ve engelleyen id |
| `ordering.OrderingApi` | Numaradan sipariş id'si, yalnızca siparişi kilitle, iade başlat (amaç), iade kesinleşti (yapan, stok dönsün mü), iade olmadı. Hepsi çağıranın transaction'ını ister; üye ve sepet kilitlenmez |
| `ordering.SalesApi` (yeni) | §5.6'daki satış verileri. `OrderStatus` bu yüzden `domain`'den kök pakete taşındı |
| `ordering.OrderStatusChanged` (yeni event) | Sipariş id'si ve yeni durum |
| `catalog.CatalogApi` | Düşük stoklu varyantlar ve sayısı |

- **E-postalar:** `OrderStatusChanged`, `SHIPPED`, `DELIVERED`, `REFUNDED` ve ödenmiş siparişin `CANCELLED`'ında yayınlanır. `OrderConfirmationMail` ile aynı kalıptadır: event kayıt defteri, transaction dışında gönderim, başarısız olursa yeniden deneme (F4 §8). Metin event'teki duruma göredir, sipariş sonradan ilerlese de. İptal ve iade e-postası tutarı ve kartın son dört hanesini söyler, hesaba yansımasının bankaya göre birkaç gün sürebileceğini belirtir. Hesap silindiyse e-posta gitmez.

### 8.1 `PaymentGateway`

Eklenen iki metot: `cancel` (ödemenin tamamı) ve `refund` (tek ödeme kalemi). İkisi de istisna atmaz; başarılı, reddedildi, belirsiz ya da güvenilmez döner.

**iyzico ayrıntıları** (resmi doküman, 2026-12-17: `docs.iyzico.com/en/advanced/refund-and-cancel`, `…/response-signature-validation`, `…/add-ons/error-codes`, `…/add-ons/test-cards`):

| Konu | Değer |
|---|---|
| İptal | `POST /payment/cancel`, `paymentId`. Tutar almaz, her zaman tamamı. Bankaların çoğunda ödeme günü içinde, gün sonundan önce |
| İade | `POST /payment/refund`, `paymentTransactionId`, `price`, `currency`. 365 gün içinde, 7/24. `price` kalemin kalan tutarını aşamaz |
| V2 iade | `POST /v2/payment/refund`, `paymentId` ile. **Kullanılmaz:** iyzico çok ürünlü sepette önermiyor |
| İmza | İade: `paymentId, price, currency, conversationId` (HMAC-SHA256, F4'teki normalleştirme). **İptal yanıtında imza yok** (dokümandaki yanıt şeması, 2026-12-18); ödeme numarası, tutar, para birimi ve `conversationId` karşılaştırılır |
| `conversationId` | `{orderNumber}-R{refundNo}` |
| Hata kodları | `10223` gün sonu yapılmalı (aynı gün iadede gelebilir) · `10237` banka kartına iade yapılamaz · `10245` iade toplamı kalem tutarını aşıyor · `5086` ödeme bulunamadı |
| Tekrar | Servislerin çoğu idempotent değil; "zaten iptal edildi" için belgelenmiş kod yok. Sandbox'ta (2026-12-18) iptal ya da iade edilmiş ödemeye yeni istek `8514`, `5088` ya da `5093` döndü. Para iyzico panelinden iade edilmiş olabileceği için bunlar ret sayılmaz; admin sonucu elle işaretler |
| Test kartı | `5406670000000009`: ödeme başarılı, iptal ve iade başarısız |

Kodlar 2026-12-18'de hata kodu listesinden doğrulandı. İade referansı iptalde `cancelHostReference`, iadede `refundHostReference` alanındadır.

**Mock:** aynı sonuçları üretir. `5406670000000009` ödemeyi kabul eder, iptal ve iadeyi reddeder. Uygulama yeniden başlayınca ödemeleri unuttuğu için tanımadığı ödemenin iadesini başarılı sayar.

### 8.2 Güvenlik

- iyzico'nun hata metni loglanmaz, yalnızca kodu. Admin yanıtlarını taşıyan sınıfların `toString`'i kişisel veri göstermez.
- Loglarda üye id'siyle, sipariş numarasıyla geçer; arama metni (`q`) loglanmaz.
- Serbest metinler (neden, kargo bilgisi) React'te ve e-postada düz metin olarak, kaçışlanarak gösterilir.

## 9. Frontend

Rotalar (`RequirePermission` ile, istendikçe yüklenir): `/admin` · `/admin/siparisler` · `/admin/siparisler/:no` · `/admin/uyeler` · `/admin/uyeler/:id` · `/admin/islem-kayitlari` · `/admin/ayarlar`. Kod: `features/admin-dashboard`, `admin-orders`, `admin-users`, `admin-audit`, `admin-settings`. `AdminPage` ve `Panel`, `features/admin-catalog`'dan `shared/admin`'e taşınır.

- **Menü:** masaüstünde solda sabit; mobilde düğmeyle açılan çekmece (`shared/ui/sheet`). Yalnızca izni olan öğeler görünür. Siparişler'in yanında bekleyen sayı gösterilmez, özet sayfasındadır.
- **Listeler:** filtre ve sayfa adres çubuğundadır, yenilemede ve geri tuşunda kalır. Mobilde satırlar karta dönüşür.
- **Sipariş detayı:** satırlar, adresler, not, müşteri (üye sayfasına bağlantı), ödeme ve iade, durum geçmişi. Yalnızca o durumda mümkün olan işlem düğmeleri görünür; her biri onay penceresi açar. Kargo penceresinde iki isteğe bağlı alan vardır. İptal ve iade penceresi tutarı, kartın son dört hanesini ve işlemin geri alınamayacağını yazar.
- **Açık iade:** sayfanın üstünde uyarı: ne olduğu, iyzico ödeme numarası, "Yeniden dene", "İade edildi olarak işaretle", "İade edilmedi olarak işaretle". `TRY_TOMORROW` "Banka bugün iadeye izin vermedi, yarın yeniden dene" der.
- **`409`'da** (başka admin önce davranmış) sayfa güncel hâliyle yeniden çekilir ve uyarı gösterilir.
- **Üye detayı:** bilgiler, son siparişler (`order:manage` varsa), engelle / engeli kaldır, admin yap / rolü al. Kendi hesabında bu düğmeler yoktur.
- **Özet:** bekleyen işler, sayılar, 30 günlük çubuk grafik, listeler, dağılım. Grafik SVG'dir; günün değeri fareyle ve klavyeyle (tek durak, ok tuşlarıyla günden güne) görünür, aynı veri "Tablo olarak göster" altında tablodur. Anlam yalnızca renkle verilmez. Siparişlere ve ürünlere bağlantılar yalnızca o sayfaların izni varsa gösterilir.
- **İşlem kayıtları:** tablo; satır açılınca önceki ve sonraki değerler. İşlem ve alan adları i18n'dendir, bilinmeyen kod olduğu gibi gösterilir. Sipariş, ürün ve üye, sayfasının izni varsa ona bağlanır; varyant ve görselin kaydında ürünün id'si her zaman bulunmadığı için onlarda bağlantı yoktur. Yapana tıklamak ve "Bu kaydın geçmişi" listeyi daraltır. Sipariş, ürün ve üye sayfalarının başlığında, `audit:read` varsa, o kaydın geçmişini açan "İşlem geçmişi" bağlantısı vardır.
- **Ayarlar:** kargo ücreti ve ücretsiz kargo eşiği, tek form. Başka bir adminin kaydettiği değer forma gelir, o an değiştirilen alana dokunmaz. `audit:read` varsa "İşlem geçmişi" bağlantısı vardır.
- **Müşteri tarafı:** sipariş detayında kargo firması, takip numarası, teslim zamanı; iptal ve iadede "₺… kartına iade edildi". `Order` yanıtına `shipment` (`carrier`, `trackingNumber`, `shippedAt`), `deliveredAt`, `refundedAt` eklenir. Süren iade müşteriye gösterilmez.
- **Vitrin:** üst şerit, ana sayfa ve ürün detayındaki sabit "₺750" metinleri `GET /shipping`'ten gelir. Değer yüklenirken ve yüklenemezse yazı gösterilmez; eşik ya da ücret 0 ise "Tüm siparişlerde ücretsiz kargo".

## 10. Kabul kriterleri

**Sipariş**
1. **İlerletme.** *Given* ödenmiş sipariş, *when* admin sırayla hazırlanıyor, kargoda (firma ve takip no ile), teslim edildi yapar, *then* her adım geçmişte admin işlemi olarak görünür; müşteri Hesabım'da durumu ve takip numarasını görür; kargo ve teslim e-postaları birer kez gider.
2. **Geçersiz geçiş.** `PAID` sipariş kargoya verilemez, `SHIPPED` iptal edilemez, `PENDING_PAYMENT`'a admin işlemi yapılamaz: `409`, hiçbir şey değişmez.
3. **İki admin.** Aynı siparişi aynı anda kargoya veren iki istekten biri başarılı olur; geçmişte tek satır, tek e-posta.
4. **Kargo bilgisi.** Boş bırakılabilir; sonradan düzeltilir ve yeni e-posta gitmez. Kontrol karakteri ve 61 karakter `400`.
5. **Liste.** Durum, tarih, üye, açık iade ve metin filtreleri birlikte çalışır; `%` her şeyi getirmez; ödenmeden kapananlar yalnızca istenince gelir; gün sınırı İstanbul'a göredir. Sorgu sayısı sayfa boyutuyla artmaz.

**İptal ve iade**
6. **Aynı gün iptal.** *Given* bugün ödenmiş sipariş, *when* iptal, *then* sağlayıcıda `cancel` bir kez çağrılır, sipariş `CANCELLED`, stok geri gelir, `refunds` `SUCCEEDED`, e-posta gider.
7. **Sonraki gün iptal.** *Given* dün ödenmiş `PREPARING` sipariş, *then* her kalem (kargo dahil) bir kez `refund` edilir, toplam `grandTotal`'a eşittir.
8. **Teslim sonrası iade.** `REFUNDED` olur; stok yalnızca `restock` işaretliyse artar.
9. **Ret.** *When* sağlayıcı açıkça reddeder, *then* iade `FAILED`, sipariş ve stok eski hâlinde, sipariş yeniden ilerletilebilir ve yeniden iptal edilebilir.
10. **Belirsiz sonuç.** *Given* zaman aşımı, *then* sipariş `CANCELLED` olmaz, ilerletilemez, ikinci iptal `409 REFUND_IN_PROGRESS`; hiçbir iş sağlayıcıyı kendiliğinden yeniden çağırmaz.
11. **Yarıda kalma.** *Given* 3 kalemin ikincisi belirsiz, *when* yeniden deneme, *then* birinci kalem yeniden gönderilmez; kalanlar başarılı olunca sipariş kapanır. "İade edilmedi" işareti `409 REFUND_PARTLY_DONE`.
12. **Yeniden denemede hata.** *Given* uygulama çağrı sırasında kapandı, *then* kalem belirsiz sayılır, gönderilmemiş değil. *Given* belirsiz kalem, *when* yeniden deneme hata döner, *then* iade açık kalır, `FAILED` olmaz.
13. **Elle işaretleme.** "İade edildi" siparişi, stoğu ve e-postayı 6'daki gibi tamamlar; "iade edilmedi" siparişi serbest bırakır. Son çağrıdan 1 dakika geçmeden ikisi de `409`.
14. **Çift tıklama.** Eşzamanlı iki iptal isteğinde sağlayıcı bir kez çağrılır, stok bir kez döner.
15. **Yarış.** İptal ile "kargoda" aynı anda gelirse yalnızca biri başarılı olur. İptal ile "hazırlanıyor" aynı anda gelirse sipariş her durumda iptal olur (hazırlanan sipariş de iptal edilebilir). İptal edilmiş sipariş ilerletilmez.
16. **Silinmiş üye.** Hesabı silinmiş müşterinin siparişi iade edilir; e-posta gitmez, hata da oluşmaz.
17. **Sağlayıcı farkı.** Mock ile ödenmiş sipariş, iyzico seçiliyken `409 REFUND_PROVIDER_MISMATCH`.
18. **Sahte yanıt.** Tutarı ya da iade imzası yanlış başarı yanıtı siparişi kapatmaz.

**Üyeler**
19. **Engelleme.** Oturumlar kapanır, giriş `403`, ödenmemiş sipariş iptal olur ve stok döner, ödenmiş sipariş sürer. Engel kalkınca üye yeniden giriş yapar; doğrulanmamış hesap `PENDING_VERIFICATION`'a döner.
20. **Rol.** Admin yapılan üye, token yenilenince paneli görür. Rolü alınanın oturumu kapanır ve müşteri olarak giriş yapabilir.
21. **Koruma.** Admin kendini engelleyemez, kendi rolünü alamaz. Birbirini aynı anda engelleyen iki adminden biri kalır.
22. **Eski token.** *Given* engellenmiş ya da rolü alınmış admin ve hâlâ geçerli access token, *when* §5 tablosundaki herhangi bir yazma ucu, *then* `403`, hiçbir şey değişmez.

**Özet, kayıt, ayar**
23. **Özet.** Ciro, sayı ve ortalama sipariş verisiyle uyuşur; 23:59 ve 00:01'de (İstanbul) ödenen siparişler ayrı günlere düşer; iade edilen sipariş cirodan çıkar; satışsız gün 0'dır; sipariş yokken sayfa hata vermez.
24. **Her işlem kayıtta.** `/api/v1/admin/**` altındaki her yazma ucu başarılı olunca en az bir kayıt bırakır; kayıtta yapan, varlık, önceki ve sonraki değer vardır. Yeni bir yazma ucu kayıtsız eklenirse test kırılır.
25. **Kayıt ve işlem birlikte.** Kayıt yazılamazsa işlem geri alınır; işlem geri alınırsa kayıt da yoktur. `audit_logs`'ta `UPDATE` ve `DELETE` hata verir.
26. **Kişisel veri.** Üye, sipariş ve iade işlemlerinden sonra `audit_logs`'ta ad, e-posta, telefon, adres ve nedenler geçmez.
27. **Ayar.** Eşik değişince sepet, özet adımı ve vitrindeki yazı yeni değeri gösterir; verilmiş sipariş değişmez; açık özet sayfası `409 CHECKOUT_TOTAL_CHANGED` alır. Negatif ya da 3 ondalıklı değer `400`.
28. **Yetki.** Her uç token'sız `401`, `CUSTOMER` ile `403`, başka bir admin izniyle `403`. `GET /shipping` herkese açıktır.
29. **Frontend.** Menü yalnızca izinli sayfaları gösterir ve mobilde çekmecedir; işlem düğmeleri duruma göre görünür ve onay ister; açık iade uyarısı ve üç düğmesi çalışır; `409`'da sayfa yenilenir; grafik klavyeyle okunur; filtreler adres çubuğunda kalır.

**Faz 5 bitiş kriterleri (PLAN §15):** müşteri `SHIPPED`'ı görür (1) · iptal edilen siparişin iadesi sandbox'ta görünür (6, 5.6'da elle) · her admin işlemi kayıtta (24).

## 11. Test listesi

**Backend**
- Birim: iade sonucunun kalemlerden çıkarılması (hepsi, hiçbiri, bir kısmı, belirsiz); yöntem seçimi (gün sınırı, İstanbul); iyzico iade imzası ve hata kodu eşlemesi; engel kaldırınca durum.
- Entegrasyon: kriter 1, 2, 4–13, 16–20, 22, 23, 25–28 (mock gateway, `MutableClock`).
- Eşzamanlılık: 3, 14, 15, 21; engelleme ile checkout'un yarışı.
- iyzico adapter'ı: iptal ve iadenin istek biçimi, başarı, ret, imza ve tutar hatası, `5xx`, zaman aşımı.
- Mimari: 24 (tüm admin yazma uçlarını tarar), `ModularityTest`, `ArchitectureRules` (`@PreAuthorize`).
- E-posta: dört metnin içeriği; SMTP kapalıyken kaybolmaması.

**Frontend:** 29; müşteri sipariş detayında takip ve iade; vitrinde eşik yazısının yüklenme, hata ve 0 durumları.

**Elle (5.6):** iyzico sandbox'ta aynı gün iptal, ertesi gün iade, `5406670000000009` ile ret; sonuçların iyzico panelinde görünmesi.

## 12. İş paketleri

Sırayla; her biri ayrı PR.

| ID | İçerik |
|---|---|
| 5.4a | `V13`, `AdminAction` arayüzü, dinleyici; katalog işlemleri kaydedilir |
| 5.1a | `V14`; sipariş listesi ve detayı, durum ilerletme, kargo bilgisi, kargo ve teslim e-postaları, canlı yetki denetimi. `refundOpen` (alan ve filtre) ile `REFUND_IN_PROGRESS` `V15`'teki kolona dayanır, 5.1b'de eklenir |
| 5.1b | `V15`; iptal ve iade (mock ve iyzico), iptal ve iade e-postaları. Başında §13'teki iyzico soruları sandbox'ta denenir |
| 5.1c | Frontend: sol menü, sipariş sayfaları, müşteri sipariş detayı |
| 5.2 | `V16`; üye yönetimi, backend ve frontend |
| 5.3 | Özet sayfası, backend ve frontend |
| 5.4b | İşlem kaydı ucu ve sayfası; kriter 24'ün testi |
| 5.5 | Kargo ayarları, `GET /shipping`, vitrindeki eşik yazıları |
| 5.6 | Kalan testler, kapsam matrisi, spec ve güvenlik incelemesi, sandbox'ta elle deneme |

## 13. Açık noktalar

| Konu | Ne zaman |
|---|---|
| iyzico iptalinin saat sınırı; gece yarısına yakın ödeme | 5.6, elle. Ret gelirse sipariş değişmez, ertesi gün iade denenir. Sandbox aynı gün iadeye de izin verdi (`10223` gelmedi); 6.3a'da (2026-12-19) yeniden denendi, sonuç aynı |
| `8514`, `5088`, `5093` yeniden denemede başarı sayılsın mı | Şimdilik hayır: belgelenmemiş kodlar, sonucu admin işaretler |
| İptal yanıtında imza gerçekten yok mu | Dokümana göre yok. 5.1b denemesinde yanıtın kendisine bakılmadı |
| İade edilmiş ödemenin `/payment/detail`'de nasıl göründüğü | Denenmedi. Sonuç oradan okunabiliyorsa açık iadeler için "sonucu sor" eklenmesi ayrıca kararlaştırılır |
| İşlem kayıtlarının ve IP'nin saklama süresi (KVKK) | Gerçek müşteriyle canlıya çıkarken |
