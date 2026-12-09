# F1 (auth/kimlik) test eşleme tablosu

Kaynak: `docs/specs/F1-auth.md` §10 (kabul kriterleri) ve §11 (test listesi). Faz 1.8'de çıkarıldı.
Yollar: backend `backend/src/test/java/com/kovan/shop/`, frontend `frontend/src/`. Durum: VAR (1.2–1.7'de yazılmıştı), YENİ (1.8'de eklendi), KISMİ, EKSİK.
Backend sınıfları aksi belirtilmedikçe `identity/` altındadır.

## 1. Kabul kriterleri (§10)

| # | Test | Durum |
|---|---|---|
| 1 | RegistrationTest#newEmailCreatesPendingCustomerWithConsents, EmailVerificationTest#registrationSendsTheVerificationMail | VAR |
| 2 | RegistrationTest#existingEmailGetsTheSameResponseAndCreatesNothing, #noticeToAVerifiedAccountUsesItsName | VAR |
| 3 | RegistrationTest#requiredConsentsMustBeTrue | VAR |
| 4 | RegistrationTest#passwordPolicyIsEnforced | VAR |
| 5 | EmailVerificationTest#validLinkActivatesTheAccountOnce, #verificationKeepsTheSessions | VAR |
| 5a | EmailVerificationTest#wrongPasswordIsAnInvalidLinkAndKeepsItUsable | VAR |
| 5b | EmailVerificationTest#someoneElsesRegistrationIsTakenOverThroughPasswordReset, #ownerVerifiesWithAResentLinkAfterAReset | VAR |
| 6 | EmailVerificationTest#expiredLinkIsRejected, #linkJustBeforeExpiryStillWorks | VAR |
| 7 | EmailVerificationTest#resendingInvalidatesTheOldLink | VAR |
| 8 | LoginTest#successReturnsAccessTokenAndRefreshCookie | VAR |
| 9 | LoginTest#wrongPasswordAndUnknownEmailAreIndistinguishable | VAR |
| 10 | LockoutTest#fiveFailuresLockTheAccountForFifteenMinutesAndMailTheOwner (saat `MutableClock` ile ilerler) | VAR |
| 10a | LockoutTest#unknownEmailIsLockedWithIdenticalResponses | VAR |
| 11 | LoginTest#bannedAccountIsDisabledOnlyWithTheRightPassword | VAR |
| 12 | RefreshAndLogoutTest#refreshRotatesTheTokenWithinTheSession | VAR |
| 13 | RefreshAndLogoutTest#reusingARotatedTokenEndsTheSession; eşzamanlı: RefreshConcurrencyTest#sameTokenSentTwiceAtOnceRotatesOnceAndThenEndsTheSession | VAR + YENİ |
| 14 | RefreshAndLogoutTest#refreshWithoutXRequestedWithIsRejected, #logoutWithoutXRequestedWithIsRejected, #logoutAllWithoutXRequestedWithIsRejected; LoginTest#withoutXRequestedWithIsRejected; Registration/Verification/PasswordReset `...NeedsXRequestedWith`; AuthorizationTest#encodedAuthPathStillNeedsXRequestedWith | VAR |
| 15 | RefreshAndLogoutTest#logoutEndsOnlyThisSession, #logoutWithoutCookieStillSucceeds | VAR |
| 16 | RefreshAndLogoutTest#logoutAllEndsEverySession, #logoutAllNeedsAnAccessToken | VAR |
| 17 | app/auth-flow.test.tsx "waits for the start-up refresh before deciding, then opens the protected page"; shared/auth/session.test.ts "restores the session and tells the other tabs" | VAR |
| 18 | shared/auth/session.test.ts "refresh across tabs" (Web Lock, kilit beklerken diğer sekme yeniledi); shared/api/http-client.test.ts "shares one refresh between concurrent requests" | VAR |
| 19 | PasswordResetTest#everyAddressGetsTheSameAnswerButOnlyLiveAccountsAMail | VAR |
| 20 | PasswordResetTest#resetChangesThePasswordAndEndsEverySession, #resetOfAPendingAccountKeepsItPending, #resetOfAVerifiedAccountKeepsItActiveAndUsesTheName | VAR |
| 21 | ChangePasswordTest#changeKeepsThisSessionAndEndsTheOthers | VAR |
| 22 | ChangePasswordTest#wrongCurrentPasswordIsRejectedAndNotCountedAsAFailedLogin | VAR |
| 23 | ProfileTest#profileShowsTheAccountWithoutSecrets, #adminProfileListsThePermissions | VAR |
| 24 | AddressTest#anotherUsersAddressIsNotFound (liste, PUT, DELETE, bilinmeyen id; B'nin satırı JSON olarak birebir aynı kalır). Tekil GET ucu yok (spec'te yok) | VAR |
| 25 | AddressTest#eleventhAddressIsRefused, #concurrentAdditionsDoNotPassTheLimit | VAR |
| 26 | AddressTest#thereIsAlwaysExactlyOneDefault; eşzamanlı: AddressConcurrencyTest#concurrentMovesAndDeletionOfTheDefaultLeaveExactlyOne | VAR + YENİ |
| 27 | AccountDeletionTest#deletionAnonymisesTheAccountAndRemovesItsData (anonimleşme, adres/token silinmesi, onaylar, `UserDeleted`, yeniden kayıt, `deleted:{id}` ile kayıt/giriş/forgot yok) | VAR |
| 28 | AccountDeletionTest#lastActiveAdminCannotDeleteItself, #concurrentDeletionOfTheLastTwoAdminsLeavesOne | VAR |
| 29 | AuthorizationTest#customerIsDenied, #adminIsAllowed, #withoutTokenIsUnauthenticated, #customerIsDeniedOnAnAdminPathWithoutPreAuthorize, #adminPassesTheUrlRule | VAR |
| 30 | identity/application/BootstrapAdminTest#createsAnActiveVerifiedAdminOnceOnly | VAR |
| 31 | RateLimitTest (15 yöntem, her politika), api/AuthRateLimitsTest, common/api/ratelimit/RateLimiterTest | VAR |
| 32 | AuthLoggingTest#secretsDoNotReachTheLogs, BootstrapAdminTest#secretsDoNotReachTheLogs, MailDispatchTest#smtpFailureIsLoggedMaskedAndTheRequestStillSucceeds | VAR |
| 33 | IdentitySchemaTest#all81ProvincesHaveDistricts, LocationTest#citiesArePublicCachedAndInTurkishOrder | VAR |

## 2. Backend entegrasyon listesi (§11)

| Madde | Test | Durum |
|---|---|---|
| Kayıt: yeni, kayıtlı, eksik onay, şifre kuralları | RegistrationTest (newEmail..., existingEmail..., requiredConsentsMustBeTrue, passwordPolicyIsEnforced, passwordOfExactly72BytesIsAccepted, namesAreTrimmed) | VAR |
| Doğrulama: başarılı, tekrar, süre, resend sonrası eski, yanlış şifre, devralma | EmailVerificationTest; eşzamanlılık: EmailTokenConcurrencyTest | VAR |
| Giriş: başarılı, aynı yanıt, kilit ve bitişi, kayıtsız 429, banlı | LoginTest, LockoutTest | VAR |
| Refresh: rotasyon, reuse + aile iptali, süre dolması, X-Requested-With | RefreshAndLogoutTest (ayrıca 90 gün üst sınırı, banlı/silinmiş, bozuk cookie); SessionConcurrencyTest; RefreshConcurrencyTest | VAR + YENİ |
| Çıkış, tüm cihazlardan çıkış | RefreshAndLogoutTest#logout*, SessionConcurrencyTest | VAR |
| Şifre sıfırlama/değiştirme ve oturumlara etkisi | PasswordResetTest, ChangePasswordTest (iki cihaz, e-posta, eski 401 / yeni 200, sayaç, kara liste, e-posta ile aynı) | VAR |
| `/me` (GET, PATCH, `null`/eksik, `""`, Phone, NAME_INVALID_CHARACTERS, rıza satırları, eski sürüm, NUL/U+202E, banlı 403, silinmiş 401) | ProfileTest | VAR |
| Adres CRUD, IDOR, sınır, varsayılan kuralları, validasyon, NUL/satır sonu/U+202E | AddressTest; AddressConcurrencyTest | VAR + YENİ |
| Hesap silme (tüm alt maddeler, admin kuralları, eşzamanlı, rol kilidiyle yeniden çalışma) | AccountDeletionTest | VAR |
| İl/ilçe: 81, Türkçe sıra, token istemez, Cache-Control, ilçe-il, 404, bozuk token | LocationTest | VAR |
| İzinler: CUSTOMER 403, token yok 401 | AuthorizationTest (+ TestProbeController, archfixtures) | VAR |
| Kilit: tüm alt maddeler (24 saat bildirim, pencere, paralel, verify-email, banlı, 1024 karakter) | LockoutTest; domain/FailedLoginsTest | VAR |
| Bootstrap admin | application/BootstrapAdminTest, BootstrapAdminStartupTest (tek değişken, geçersiz e-posta/şifre, kayıtlı e-posta, log) | VAR |
| Rate limit: her politika, e-posta sınırı farklı IP, kullanıcı/IP başına, IPv6 /64 | RateLimitTest, common/api/ratelimit/ClientAddressKeyTest | VAR |
| Log testi (debug açık, geçersiz gövdeler dahil) | AuthLoggingTest (`org.springframework.web` DEBUG, telefon, reddedilen değerler, token, şifre, e-posta) | VAR |
| Migration: il/ilçe verisi, RLS her tabloda | IdentitySchemaTest#all81ProvincesHaveDistricts, #locationNamesUseTurkishSpelling; DatabaseBaselineTest#everyTableHasRowLevelSecurityAndNoPolicy | VAR |
| §4 "Her FK için index" (§11'de değil, §4'te) | ForeignKeyIndexTest | YENİ |

## 3. Birim (§11)

| Madde | Test | Durum |
|---|---|---|
| Şifre politikası, 72 bayt, Türkçe karakter | identity/application/PasswordPolicyTest#atMost72Utf8Bytes, #lengthIsCountedInCharactersNotBytes | VAR |
| Telefon normalizasyonu | Dönüşüm (`05xx` -> `+90`) frontend'dedir: shared/lib/phone.test.ts (VAR). Backend `PhoneValidator`: identity/api/validation/PhoneValidatorTest | VAR + YENİ |
| E-posta maskeleme | common/domain/EmailMaskTest | VAR |

## 4. Frontend (§11)

| Madde | Test | Durum |
|---|---|---|
| Auth store, 401 -> refresh -> tekrar, eşzamanlı tek refresh | shared/api/http-client.test.ts ("refreshes an expired token once and repeats the request", "shares one refresh between concurrent requests"), shared/auth/session.test.ts | VAR |
| Refresh başarısızsa çıkış ve `/giris` yönlendirmesi | http-client.test.ts "signs out when the refresh token is rejected" (store düzeyi). Sayfa düzeyi yönlendirme: app/auth-flow.test.tsx "session that ends while the page is open" | KISMİ -> YENİ |
| Guard'lar: `/giris`'e ve geri | app/auth-flow.test.tsx, features/auth/next-path.test.ts, app/router.test.tsx (RequirePermission: admin sayfası yetkisiz/yetkili) | VAR |
| Form validasyonları, `code` -> i18n | features/*/pages/*.test.tsx, i18n/error-codes.test.ts, i18n/validation-codes.test.ts | VAR |

## 5. Özet

- §10: 36 kriter (1-33 + 5a, 5b, 10a): hepsi VAR; 13 ve 26 eşzamanlılıkla güçlendirildi.
- §11: hepsi VAR; 1 madde KISMİ idi (refresh başarısızlığında sayfa yönlendirmesi), kapatıldı. Spec'te olmayan ama §4'te yazan FK index kuralı için test eklendi.
- Yeni testler: PhoneValidatorTest (19 durum), RefreshConcurrencyTest, AddressConcurrencyTest, ForeignKeyIndexTest, auth-flow'a 1 test.
- Hâlâ EKSİK: yok. Otomatikleştirilemeyen: kayıtsız e-postada bcrypt süre eşitliği (zamanlama ölçümü kararsız olur; spec "kabul edildi" sınırı), 100.000 kayıtlık önbellek taşması (yalnızca birim düzeyinde olurdu; kritik değil).
