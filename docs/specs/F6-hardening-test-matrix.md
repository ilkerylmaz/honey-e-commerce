# F6 (sağlamlaştırma) test eşleme tablosu

Kaynak: `docs/specs/F6-hardening.md` §10 (kabul kriterleri) ve `docs/PLAN.md` §12 (güvenlik kontrol listesi). Paket 6.5'te çıkarıldı (2026-12-19).
Yollar: backend `backend/src/test/java/com/kovan/shop/`, frontend `frontend/src/`, E2E `e2e/tests/`.
Durum: VAR, ELLE (testi yok, elle doğrulandı), AÇIK (henüz bitmedi).

## 1. Kabul kriterleri (§10)

| # | Test | Durum |
|---|---|---|
| 1 E2E | `ci.yml` `e2e` job'u; §4'teki 9 senaryo: guest-to-member, checkout, admin-catalog, admin-orders, account `.spec.ts` | VAR |
| 2 Yalıtım | `e2e/scripts/start-backend.ts`: ayrı veritabanı (`kovan_e2e`), `.env`'in okunamayacağı çalışma klasörü, komut satırıyla sabitlenen mock ödeme, yerel depo ve Mailpit. Kodla sağlanır, ayrı testi yok | ELLE |
| 3 N+1 | catalog/CatalogQueryCountTest; cart/CartQueryCountTest; ordering/OrdersTest#costsTheSameForAnyNumberOfOrdersAndLines; ordering/AdminOrderListTest#costsTheSameForAnyNumberOfOrders; identity/AdminUserListTest#costsTheSameForAnyNumberOfAccounts; audit/AuditLogListTest#costsTheSameForAnyNumberOfLogsAndAdmins; admin/DashboardTest#costsTheSameForAnyNumberOfOrders | VAR |
| 4 Değişmemiş ürün | catalog/HttpCachingTest#productsAreCheckedEachTime | VAR |
| 5 Değişen ürün | HttpCachingTest#newPriceIsSeenByTheNextRequest, #soldOutProductIsSeenByTheNextRequest | VAR |
| 6 Özel yanıtlar | HttpCachingTest#everythingElseIsNotKept, #errorsAreNotKept | VAR |
| 7 Paket | `ci.yml` `frontend` job'u, `npm run size` | VAR |
| 8 Banka formu | features/checkout/lib/open-bank-page.test.ts "sends the fields of iyzico’s form, and nothing else of its page" | VAR |
| 9 Beklenmeyen banka HTML'i | open-bank-page.test.ts "sends nothing for ..." (11 durum); features/checkout/pages/CardPage.test.tsx "says so when the bank’s page cannot be opened ..."; security.spec.ts "the card page sends no form of an unexpected bank page" | VAR |
| 10 CSP | shared/lib/content-security-policy.test.ts; security.spec.ts "the built shop has a Content Security Policy"; ihlalde her E2E testi düşer (`e2e/support/browser-problems.ts`) | VAR |
| 11 Sandbox | Ödeme, ret ve aynı gün iptal denendi (F6 §6.2). Gerçekten ertesi güne kalmış ödemenin iadesi bekliyor (F6 §13) | AÇIK |
| 12 Eski paket | stale-tab.spec.ts (2 test); app/pages/RouteErrorPage.test.tsx "reloads by itself when the file of a page is gone, but only once" | VAR |
| 13 Bilgi sayfaları | features/info/InfoPage.test.tsx "shows ... with its title and every section"; stale-tab.spec.ts (altbilgiden açılış) | VAR |
| 14 Erişilebilirlik | accessibility.spec.ts, keyboard.spec.ts, header.spec.ts; shared/ui/page-content.test.tsx | VAR |
| 15 İstek kimliği | identity/RequestIdTest#everyRequestHasOneLineWithItsId, #refusedRequestsHaveAnIdToo, #theIdLeadsToTheUnexpectedError, #theMailOfARequestLogsWithItsId, #theClientDoesNotChooseTheId; common/api/RequestLogFilterTest | VAR |
| 16 Log gizliliği | RequestIdTest#theLineLeavesOutWhatTheClientSent; payment/CardDataTest#cardDataIsNeitherLoggedNorStored. Hiçbir ucun yolunda e-posta ya da token yoktur | VAR |
| 17 Sağlık | DatabaseOutageTest#withoutItsDatabaseTheShopIsAliveButNotReady | VAR |
| 18 Kontrol listesi | PLAN §12 ve aşağıdaki §2 | VAR |
| 19 Kurulum | README adımları temiz bir kopyada elle izlendi (2026-12-19). Örnek veri: SampleDataTest, common/infrastructure/seed/SampleDataConditionTest | VAR |

## 2. PLAN §12 kontrol listesi

| Madde | Kanıt | Durum |
|---|---|---|
| Gizli bilgiler | `.gitignore`, `.env.example` (yalnızca yer tutucu); JwtKeysRequiredTest#prodDoesNotStartWithoutKeys. Git geçmişinin tamamı tarandı: anahtar biçimindeki tek değer iyzico dokümanındaki herkese açık örnek | VAR |
| Anahtarlar yalnızca backend'de | ProdSettingsRequiredTest#startupFailureDoesNotPrintTheServiceKey; payment/infrastructure/PaymentConfigTest#theKeysCannotBePrinted | VAR |
| Supabase şeması | DatabaseBaselineTest#everyTableHasRowLevelSecurityAndNoPolicy, #nothingIsCreatedInThePublicSchema. `REVOKE` ve Data API ayarı Faz 7 | VAR |
| Şifre ve token hash'i | `IdentityConfig` (bcrypt), `OpaqueToken` (SHA-256) | VAR |
| Rate limit | identity/RateLimitTest#loginIsLimitedPerIp, #registerIsLimitedPerIp, #forgotPasswordIsLimitedPerIp, #forgotPasswordIsLimitedPerEmailAcrossIps; payment/PaymentStartTest#attemptsAreLimitedPerCustomer; ordering/CheckoutTest#isLimitedPerCustomer; payment/PaymentCallbackTest#callbacksAreLimitedPerAddress. Proxy arkasında gerçek istemci IP'si Faz 7 | VAR |
| Kilit, kullanıcı keşfi | identity/LockoutTest#fiveFailuresLockTheAccountForFifteenMinutesAndMailTheOwner, #unknownEmailIsLockedWithIdenticalResponses; LoginTest#wrongPasswordAndUnknownEmailAreIndistinguishable; RegistrationTest#existingEmailGetsTheSameResponseAndCreatesNothing; PasswordResetTest#everyAddressGetsTheSameAnswerButOnlyLiveAccountsAMail | VAR |
| CORS, cookie | LoginTest#successReturnsAccessTokenAndRefreshCookie; AuthorizationTest#unknownOriginsGetNoCors; ProdProfileTest#noCrossOriginAccessUnlessConfigured. Prod adresleri Faz 7 | VAR |
| Doğrulama, parametreli SQL | catalog/CatalogAccessTest#unknownEnumValuesAreValidationErrors, #textFiltersAndPagesAreBounded. SQL yalnızca sabit parçalardan birleştirilir | VAR |
| Markdown, 3DS | features/catalog/pages/ProductPage.test.tsx "never renders raw HTML from the description"; kriter 8, 9 | VAR |
| Görsel yükleme | catalog/image/ProductImageApiTest#spoofedFilesAreRefused, #fileOverFiveMegabytesIsTooLarge, #uploadStoresTheFileUnderAGeneratedKey. EXIF temizliği Faz 7 | VAR |
| Kart verisi | payment/CardDataTest#cardDataIsNeitherLoggedNorStored | VAR |
| Admin izni, audit log | payment/AdminWritesAreLoggedTest#everyWriteEndpointHasAScenario, #aChangeIsLogged; audit/AuditTrailTest#aChangeThatCannotBeLoggedIsUndone; `ArchitectureRules` (`ADMIN_ENDPOINTS_CHECK_PERMISSIONS`) | VAR |
| IDOR | ordering/OrdersTest#ordersBelongToTheirCustomer; identity/AddressTest#anotherUsersAddressIsNotFound; CheckoutTest#takesOnlyTheCustomersOwnAddresses, #keysBelongToTheirCustomer; PaymentStartTest#onlyTheCustomerCanPay; cart/CartTest#cartsOfDifferentUsersAreSeparate; cart/FavoriteTest#favoritesArePrivateAndNeedALogin | VAR |
| Güvenlik başlıkları | API: common/api/security/SecurityHeadersTest#dataIsNoPage. Frontend: kriter 10. HSTS, `frame-ancestors` ve frontend host'unda `X-Content-Type-Options` Faz 7 | VAR |
| Bağımlılıklar | `dependabot.yml`; `ci.yml`'de `npm audit` (iki proje, 2026-12-19'da 0 bulgu); GitHub Dependabot uyarıları açık, bekleyen uyarı yok. CI'da backend CVE taraması Faz 7 | VAR |
| Actuator | ShopApplicationTest#onlyHealthIsExposed, #healthIsUpAndHidesDetails | VAR |

## 3. Genel incelemenin bulduğu hatalar (6.5)

| Hata | Test |
|---|---|
| Silinmiş hesabın eski token'ı yeni sepet ve favori oluşturuyordu | cart/CartAccountDeletionTest#anOldTokenBringsNeitherBack |
| Engellenen ya da rolü alınan adminin eski token'ı görsel ve kategori silebiliyordu | catalog/image/ProductImageApiTest#anOldTokenDeletesNothing; catalog/AdminCategoryTest#anOldTokenDeletesNothing |
| Ödeme süresi dolarken gelen yanıt müşteriyi bankaya götürebiliyordu | CardPage.test.tsx "closes the form when the time is up, also with a request on its way" (var olan test; yük altında ara sıra düşüyordu) |
