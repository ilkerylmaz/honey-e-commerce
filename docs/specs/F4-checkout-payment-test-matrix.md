# F4 (checkout, sipariş ve ödeme) test eşleme tablosu

Kaynak: `docs/specs/F4-checkout-payment.md` §10 (kabul kriterleri), §11 (test listesi) ve `docs/PLAN.md` §15 Faz 4 "Bitti sayılması için". Faz 4.6'da çıkarıldı.
Yollar: backend `backend/src/test/java/com/kovan/shop/`, frontend `frontend/src/`.
Durum: VAR (4.1–4.5'te yazılmıştı), YENİ (4.6'da eklendi), ELLE (4.7).

## 1. Kabul kriterleri (§10)

| # | Test | Durum |
|---|---|---|
| 1 | payment/PaymentCallbackTest#aPaidOrder; payment/OrderConfirmationMailTest#paidOrderIsConfirmedOnce; ordering/OrdersTest#listsNewestFirstWithoutThoseClosedUnpaid; sonuç sayfası: features/checkout/pages/ResultPage.test.tsx "thanks for a paid order ..." | VAR |
| 2 | PaymentCallbackTest#aDeclinedOrderCanBePaidWithAnotherCard, #theCustomerLearnsWhyTheBankRefused; CardPage.test.tsx "says why the last try failed" | VAR |
| 3 | ordering/ReservationExpiryTest#givesTheStockBackOnceWhenTheTimeIsOver (iş iki kez çalışır) | VAR |
| 4 | ordering/CheckoutConcurrencyTest#theLastPieceIsSoldOnce | VAR |
| 5 | CheckoutConcurrencyTest#cartsInOppositeOrderDoNotDeadlock | VAR |
| 6 | ordering/CheckoutTest#refusesATotalTheCustomerHasNotSeen; SummaryPage.test.tsx "shows the new total and asks again ..." | VAR |
| 7 | CheckoutTest#leavesOutWhatIsSoldOut; PaymentCallbackTest#whatWasNotOrderedStaysInTheCart | VAR |
| 8 | CheckoutTest#theSameRequestTwiceIsOneOrder, #theSameKeyWithAnotherRequestIsRefused; CheckoutConcurrencyTest#theSameRequestAtTheSameTimeIsOneOrder | VAR |
| 9 | CheckoutTest#aNewCheckoutReplacesTheUnpaidOrder (stok 1), #theReplacedOrderGivesBackWhatTheNewOneDoesNotTake | VAR |
| 10 | ordering/OwnReservationTest | VAR |
| 11 | PaymentCallbackTest#aLateCallbackChargesNothing (iş çalışmış ve çalışmamış) | VAR |
| 12 | PaymentCallbackTest#aRepeatedCallbackChargesOnce; payment/PaymentConcurrencyTest#theSameCallbackManyTimesChargesOnce | VAR |
| 13 | PaymentCallbackTest#aForgedCallbackChangesNothing, #aMissingSignatureChangesNothing, #theProviderPaymentHasToBeTheOneThatWasStarted | VAR |
| 14 | PaymentCallbackTest#anUnclearAnswerIsLeftOpen; payment/PaymentReconciliationTest#aChargedPaymentIsPaidEvenAfterTheTimeToPay, #aDeclinedPaymentMakesTheOrderPayableAgain | VAR |
| 15 | PaymentCallbackTest#aReplacedAttemptIsNotCharged | VAR |
| 16 | OrdersTest#cancellingGivesTheStockBackOnce, #onlyAnUnpaidOrderCanBeCancelled | VAR |
| 17 | OrdersTest#ordersBelongToTheirCustomer; CheckoutTest#needsAVerifiedAccount, #takesOnlyTheCustomersOwnAddresses; payment/PaymentStartTest#onlyTheCustomerCanPay | VAR |
| 18 | CheckoutTest#laterChangesDoNotReachTheOrder | VAR |
| 19 | ordering/domain/VatTest, OrderTotalsTest; payment/infrastructure/IyzicoPaymentGatewayTest#initializeSendsTheWholeOrder, #freeShippingIsNoBasketItemAndAMissingNameComesFromTheAddress | VAR |
| 20 | payment/CardDataTest (tüm loglar TRACE, `shop` şemasının tüm tabloları); payment/infrastructure/IyzicoClientTest#theCardIsSentButNeverLogged | VAR |
| 21 | PaymentCallbackTest#anyBankMayPostTheCallbackButNotTheApi; CheckoutTest#refusesForeignOrigins | VAR |
| 22 | ordering/OrderAccountDeletionTest | VAR |
| 23 | OrderConfirmationMailTest#mailIsSentWhenTheMailServerIsBack | VAR |
| 24 | CheckoutTest#bothTextsHaveToBeAccepted, #storesWhichTextsWereAcceptedAndFromWhere | VAR |
| 25 | PaymentStartTest#attemptsAreLimitedPerCustomer | VAR |
| 26 | CardPage.test.tsx (doğrulama, temizleme, süre dolunca kapanma, tek istek); ResultPage.test.tsx (dört durum); SummaryPage.test.tsx "places the order shown ..." (çift tıklamada tek istek) | VAR |

## 2. Test listesi (§11)

| Madde | Test | Durum |
|---|---|---|
| Durum makinesi, KDV ve toplam | ordering/domain/OrderStatusTest, OrderTest, VatTest, OrderTotalsTest | VAR |
| Luhn ve son kullanma | payment/domain/CardRulesTest; features/checkout/lib/card.test.ts | VAR |
| Net stok hesabı | entegrasyon olarak: CheckoutTest#theReplacedOrderGivesBackWhatTheNewOneDoesNotTake | VAR |
| İmzalar, tutar biçimi, hata kodu eşlemesi | payment/infrastructure/CallbackSignatureTest, IyzicoPaymentGatewayTest, IyzicoErrorsTest | VAR |
| Eşzamanlılık: süre aşımı ile callback | PaymentConcurrencyTest#aCallbackAgainstTheExpiryJob | VAR |
| Eşzamanlılık: iptal ile ödeme başlatma | PaymentConcurrencyTest#aCancellationAgainstAStartedPayment | YENİ |
| iyzico adapter'ı | IyzicoClientTest, IyzicoPaymentGatewayTest | VAR |
| `prod`, `mock` ile ya da anahtarsız açılmaz | ProdSettingsRequiredTest#prodRefusesSimulatedPayments, #iyzicoKeysAreRequired; payment/infrastructure/PaymentConfigTest | VAR |
| Frontend: adres ve özet hata durumları | AddressPage.test.tsx, SummaryPage.test.tsx | VAR |
| Frontend: Siparişlerim | features/account/pages/OrdersPage.test.tsx, OrderDetailPage.test.tsx | VAR |
| Frontend: kart verisi store ve storage'a girmez | CardPage.test.tsx "leaves the card in no cache, store, address or browser storage" | VAR |
| Yasal sayfa `/mesafeli-satis` (§9) | features/checkout/pages/DistanceSalesPage.test.tsx | YENİ |
| Elle: iyzico sandbox, başarı ve ret kartları | — | ELLE |

## 4.8 güvenlik incelemesinden sonra

| Konu | Test |
|---|---|
| Ödenmemiş sipariş sınırı (§5.1) | CheckoutTest#aCustomerWithTooManyUnpaidOrdersHasToWait, #paidOrdersDoNotCountAsUnpaid; CheckoutConcurrencyTest#differentRequestsOfOneCustomerLeaveOneUnpaidOrder |
| Sahte callback seli gerçek dönüşü engellemez (§5.8) | PaymentCallbackTest#aFloodOfForgedCallbacksDoesNotStopARealOne |
| Adresteki sipariş numarası istek yolunu değiştiremez | frontend/src/shared/order/paths.test.ts |

## 3. PLAN §15 Faz 4 "Bitti sayılması için"

| Madde | Test | Durum |
|---|---|---|
| Sandbox'ta 3DS ile başarılı sipariş | kriter 1'in mock testleri; sandbox denemesi 4.7'de | ELLE |
| Ret kartında `PENDING_PAYMENT` ve yeniden deneme | kriter 2 | VAR |
| 15 dakika sonra `EXPIRED` ve stok iadesi | kriter 3 | VAR |
| Eşzamanlılık testi geçer | kriter 4, 5, 8, 12 | VAR |

Gerçek tarayıcıda kalıcı uçtan uca test (Playwright, PLAN §13) henüz yok.
