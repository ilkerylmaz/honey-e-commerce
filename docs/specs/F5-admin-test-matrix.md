# F5 (admin paneli) test eşleme tablosu

Kaynak: `docs/specs/F5-admin.md` §10 (kabul kriterleri), §11 (test listesi) ve `docs/PLAN.md` §15 Faz 5 "Bitti sayılması için". Faz 5.6'da çıkarıldı.
Yollar: backend `backend/src/test/java/com/kovan/shop/`, frontend `frontend/src/`.
Durum: VAR (5.1–5.5'te yazılmıştı), YENİ (tamamı ya da bir kısmı 5.6'da eklendi; yeni olanlar **kalın**), ELLE (sandbox'ta).

## 1. Kabul kriterleri (§10)

| # | Test | Durum |
|---|---|---|
| 1 | ordering/AdminOrderTest#aPaidOrderIsPreparedShippedAndDelivered; ordering/OrderStatusMailTest#theCustomerHearsOfShippingAndDeliveryOnce; features/account/pages/OrderDetailPage.test.tsx "shows the carrier, the tracking number ..." | VAR |
| 2 | AdminOrderTest#noStepIsSkippedOrRepeated, #anUnpaidOrderIsNoneOfTheAdminsBusiness; payment/RefundFlowTest#onlyInTheRightState | VAR |
| 3 | ordering/AdminOrderConcurrencyTest#onlyOneAdminShipsTheOrder | VAR |
| 4 | AdminOrderTest#carrierAndTrackingNumberAreOptionalAndCanBeCorrected, #shipmentTextsAreOneShortLine | VAR |
| 5 | ordering/AdminOrderListTest | VAR |
| 6 | RefundFlowTest#anOrderPaidTodayIsCancelled | VAR |
| 7 | RefundFlowTest#anOrderPaidYesterdayIsRefundedItemByItem, **#anOrderOfASingleItemIsRefunded** | YENİ |
| 8 | RefundFlowTest#aDeliveredOrderIsRefunded | VAR |
| 9 | RefundFlowTest#aRefusalLeavesTheOrderAsItWas | VAR |
| 10 | RefundFlowTest#anUnclearAnswerKeepsTheOrderWhereItIs, #anExceptionIsUnclear, **#noJobAsksForTheMoney** | YENİ |
| 11 | RefundFlowTest#whatWentBackIsNotAskedForAgain; payment/domain/RefundTest#aLateAnswerOnlyCountsIfItIsGood (**iade edilmiş kalem sonraki retle belirsize dönmez**) | YENİ |
| 12 | RefundFlowTest#aRefusalAfterAnUnclearAnswerLeavesTheRefundOpen, **#aRequestInterruptedByACrashCountsAsSent** | YENİ |
| 13 | RefundFlowTest#anAdminSaysHowItEnded, #anAdminSaysThatNoMoneyWentBack | VAR |
| 14 | payment/RefundConcurrencyTest#theMoneyGoesBackOnce | VAR |
| 15 | RefundConcurrencyTest#cancelledOrMovedOn (kargoda), **#cancelledWhileItIsPrepared** (hazırlanıyor) | YENİ |
| 16 | RefundFlowTest#theOrderOfADeletedAccountIsRefunded (**e-posta event'i hatasız kapanır**), **#theOrderOfABannedAccountIsRefunded** | YENİ |
| 17 | RefundFlowTest#onlyTheProviderThatTookTheMoneyGivesItBack, **#anotherProviderIsNotAskedAgain** (yeniden deneme) | YENİ |
| 18 | RefundFlowTest#anAnswerThatIsNotTrustedClosesNothing; payment/infrastructure/IyzicoPaymentGatewayTest#aSignedRefundOfAnotherAmountIsNotTrusted | VAR |
| 19 | identity/AdminUserTest#aBannedAccountIsLockedOutUntilTheBanIsLifted, #anUnverifiedAccountStillHasToVerifyAfterABan; ordering/OrderAccountBanTest; **payment/PaymentReconciliationTest#aChargedPaymentOfABannedAccountIsPaid** | YENİ |
| 20 | AdminUserTest#aNewAdminSeesThePanelAfterTheNextRefresh, #aFormerAdminLogsInAsACustomer | VAR |
| 21 | AdminUserTest#nobodyBansOrDemotesThemselves, #theLastActiveAdminStays, #ofTwoAdminsWhoBanEachOtherOneStays, #ofTwoAdminsWhoDemoteEachOtherOneStays | VAR |
| 22 | #anOldTokenChangesNothing: AdminOrderTest, AdminUserTest, ordering/ShippingSettingsTest; RefundFlowTest#onlyAdminsWhoStillAreOnes | VAR |
| 23 | admin/DashboardTest | VAR |
| 24 | payment/AdminWritesAreLoggedTest#everyWriteEndpointHasAScenario, #aChangeIsLogged | VAR |
| 25 | audit/AuditTrailTest#anUndoneChangeLeavesNoLog, #aChangeThatCannotBeLoggedIsUndone, #theLogIsAppendOnly | VAR |
| 26 | AdminUserTest#neitherLogNamesTheUser; AdminOrderTest#neitherLogNamesTheCustomer; RefundFlowTest#everyActionIsLoggedWithoutItsReason | VAR |
| 27 | ShippingSettingsTest#aChangeShowsEverywhereAtOnceButNotInPlacedOrders, #refusesWhatIsNoAmount; app/free-shipping-texts.test.tsx | VAR |
| 28 | AdminOrderTest#onlyOrderManagersGetIn; RefundFlowTest#onlyAdminsWhoStillAreOnes; AdminUserTest#onlyUserManagersGetIn; DashboardTest#needsThePermission; audit/AuditLogListTest#onlyForThoseWhoMayReadTheLog; ShippingSettingsTest#onlyForAdminsWithThePermission, #theStorefrontReadsItWithoutALogin | VAR |
| 29 menü ve çekmece | app/layouts/AdminLayout.test.tsx | VAR |
| 29 düğmeler, onay, `409` | features/admin-orders/pages/OrderPage.test.tsx (**kargoda ve iptalde `409`, stoğa ekleme, "geri alınamaz"**); features/admin-users/pages/UserPage.test.tsx | YENİ |
| 29 açık iade | OrderPage.test.tsx "with an open refund", **"says that a refund is open even if the payments can not be loaded"** | YENİ |
| 29 grafik | features/admin-dashboard/pages/DashboardPage.test.tsx "reads the chart with the keyboard", "has the figures of the chart in a table too" | VAR |
| 29 filtreler | OrderListPage.test.tsx (**geri tuşu**), UserListPage.test.tsx, features/admin-audit/pages/AuditLogPage.test.tsx | YENİ |

## 2. Test listesi (§11)

| Madde | Test | Durum |
|---|---|---|
| İade sonucunun kalemlerden çıkarılması | payment/domain/RefundTest | VAR |
| Yöntem seçimi (gün sınırı, İstanbul) | RefundTest#thePaymentIsOnlyCancelledOnItsDay | VAR |
| iyzico iade imzası ve hata kodu eşlemesi | IyzicoPaymentGatewayTest, payment/infrastructure/IyzicoErrorsTest | VAR |
| Engel kaldırınca durum | kriter 19 | VAR |
| Eşzamanlılık | kriter 3, 14, 15, 21; RefundConcurrencyTest#anOpenRefundIsTriedAgainOnce, #aLateSuccessCounts | VAR |
| Engelleme ile checkout'un yarışı | OrderAccountBanTest#aCheckoutAtTheSameMomentLeavesNoOrder | VAR |
| iyzico adapter'ı | IyzicoPaymentGatewayTest#whatIsSentToGiveMoneyBack, #moneyThatWentBack, #refusedRefunds, #moneyThatWentBackBeforeIsNoRefusal, #noUsableAnswerToARefundIsUnclear | VAR |
| Mimari | kriter 24; ModularityTest, ArchitectureRules | VAR |
| Dört e-postanın içeriği | notification/infrastructure/MailComposerTest | VAR |
| SMTP kapalıyken kaybolmaması | OrderStatusMailTest#lateMailsAreNotLostNorMixedUp; **RefundFlowTest#theMailIsNotLost** | YENİ |
| Müşteri sipariş detayında iade | OrderDetailPage.test.tsx "says what went back to which card" | VAR |
| Vitrinde eşik yazısı (yükleme, hata, 0) | app/free-shipping-texts.test.tsx | VAR |
| Elle: iyzico sandbox'ta iptal, ertesi gün iade, ret kartı | — | ELLE |

## 3. İncelemelerin bulduğu hatalar (5.6)

| Hata | Test |
|---|---|
| Tek kalemli siparişin (ücretsiz kargo) ertesi gün iadesi tamamlanıyor, ama yanıt `500` oluyordu | RefundFlowTest#anOrderOfASingleItemIsRefunded |
| Parası dönmüş kalem, geç gelen bir yanıttan sonra yeniden "belirsiz" olabiliyor, sipariş "iade edilmedi" diye serbest bırakılabiliyordu | RefundTest#aLateAnswerOnlyCountsIfItIsGood |
| Kendi ödenmiş siparişini iptal eden admin, geçmişte "Müşteri" görünüyordu | ordering/domain/OrderTest#anAdminMayBeTheCustomer |
| Ödeme bilgileri yüklenemeyince sayfa açık iadeden söz etmiyordu | OrderPage.test.tsx "says that a refund is open ..." |

## 4. PLAN §15 Faz 5 "Bitti sayılması için"

| Madde | Test | Durum |
|---|---|---|
| Müşteri `SHIPPED` durumunu Hesabım'da görür | kriter 1 | VAR |
| İptal edilen siparişin iadesi sandbox'ta görünür | kriter 6'nın mock testi; sandbox denemesi | ELLE |
| Her admin işlemi audit log'da | kriter 24 | VAR |
