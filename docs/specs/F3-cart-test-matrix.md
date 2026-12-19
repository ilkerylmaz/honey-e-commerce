# F3 (sepet ve favoriler) test eşleme tablosu

Kaynak: `docs/specs/F3-cart.md` §10 (kabul kriterleri), §11 (test listesi) ve `docs/PLAN.md` §15 Faz 3 "Bitti sayılması için". Faz 3.3'te çıkarıldı.
Yollar: backend `backend/src/test/java/com/kovan/shop/`, frontend `frontend/src/`. Backend sınıfları aksi belirtilmedikçe `cart/` altındadır.
Durum: VAR (3.1 ve 3.2'de yazılmıştı), YENİ (3.3'te eklendi), KISMİ, EKSİK.

## 1. Kabul kriterleri (§10)

| # | Test | Durum |
|---|---|---|
| 1 | features/catalog/components/PurchaseControls.test.tsx "adds the chosen quantity and opens the drawer"; shared/cart/guest-cart-store.test.ts (localStorage içeriği); rozet: app/cart-flow.test.tsx "merges what a guest added ..." | VAR |
| 2 | CartTest#previewShowsCurrentFactsAndTotals; features/cart/pages/CartPage.test.tsx "shows a guest the calculated cart and the way to sign in" (localStorage'da fiyat ve ad yok) | VAR |
| 3 | CartTest#changedPriceShowsWithoutNotice; app/cart-flow.test.tsx "shows the current price and stock when the cart is opened again" | VAR + YENİ |
| 4 | CartTest#additionsStopAtTheLimitPerLine; domain/CartCalculatorTest#quantityIsCutToTheLimitAndTheStock; misafir: shared/cart/cart-actions.test.tsx "adds up to ten pieces and reports the cut" | VAR |
| 5 | CartTest#previewCutsToTheStockOnce; domain/CartCalculatorTest#calculatingTheResultAgainReportsOnlyWhatLasts; CartPage "reports corrections and keeps them in the browser" | VAR |
| 6 | CartTest#lineOutOfStockWaitsForStock (stok 4 olunca geri gelir); CartPage "keeps a sold-out line that can only be removed"; arayüzde stok gelince: cart-flow "shows the current price and stock ..." | VAR + YENİ |
| 7 | CartTest#lineNotOnSaleIsRemovedAndReportedOnce (varyant, ürün, kategori); cart-flow "holds a correction until the customer has seen it, and shows it once" | VAR |
| 8 | CartTest#cartTakesThirtyDifferentVariants; misafir: cart-actions "refuses a 31st product but still grows the others" | VAR |
| 9 | CartMergeApiTest#guestCartIsAddedToTheAccountsCart; baştan sona arayüz: cart-flow "merges what a guest added with the account’s cart after signing in" | VAR |
| 10 | CartMergeApiTest#repeatedMergeChangesNothing; CartConcurrencyTest#sameMergeFromTwoTabsCountsOnce; cart-flow "keeps the guest cart when merging fails and tries again on the next load" (aynı `mergeId`) | VAR |
| 11 | CartMergeApiTest#guestLinesBeyondTheLimitAreDropped, dolu sepette ortak ürün: #fullCartTakesMoreOfItsOwnVariantsOnly; domain/CartMergeTest#guestLinesThatDoNotFitAreDropped | VAR + YENİ |
| 12 | CartConcurrencyTest#concurrentAdditionsAddUp | VAR |
| 13 | CartTest#shippingIsFreeFromTheThresholdAndForAnEmptyCart, #shippingFollowsTheStoreSettings; domain/ShippingRuleTest | VAR |
| 14 | CartTest#refusedAdditionsChangeNothing, #invalidQuantitiesAreRejected, #invalidListsOfItemsAreRejected; misafir: cart-actions "refuses with %s like the account’s cart, and changes nothing" | VAR |
| 15 | CartTest#storedCartNeedsALogin, #cartsOfDifferentUsersAreSeparate, #previewIsPublicAndLimitedPerAddress; FavoriteTest#favoritesArePrivateAndNeedALogin | VAR |
| 16 | CartTest#previewShowsCurrentFactsAndTotals (satırın anahtar kümesi birebir; bütün sepet uçları aynı `CartResponse`'u döner) | VAR |
| 17 | FavoriteTest#favoritesAreListedNewestFirst; CartConcurrencyTest#sameFavoriteTwiceAtOnceIsOneRow; shared/favorites/FavoriteButton.test.tsx "adds the product and takes it away again"; listenin başında: app/favorites-flow.test.tsx | VAR + YENİ |
| 18 | Parçalar: FavoriteButton "sends a guest to sign in, with the way back and the product", features/auth/pages/LoginPage.test.tsx "adds the product before going back". Tek akış: app/favorites-flow.test.tsx | VAR + YENİ |
| 19 | FavoriteTest#favoriteNotOnSaleIsHiddenButKept | VAR |
| 20 | CartAccountDeletionTest#deletingTheAccountRemovesCartAndFavorites, #deletionThatIsRolledBackKeepsThem, #anOldTokenBringsNeitherBack | VAR |
| 21 | CartQueryCountTest#cartAndPreviewCostTheSameForAnyNumberOfLines, #favoritesCostTheSameForAnyNumber | VAR |
| 22 | CartPage.test.tsx (adet, tükenen, boş, misafir ve hesap düğmesi); cart-flow "closes the drawer with Escape and on navigation" (odak dahil); PurchaseControls.test.tsx | VAR |
| 23 | shared/product/ProductCard.test.tsx; `singleVariantId`: catalog/StorefrontTest, catalog/CatalogModuleApiTest#productCardHasTheFactsOfTheStorefrontList | VAR |

## 2. Test listesi (§11)

| Madde | Test | Durum |
|---|---|---|
| Hesaplama kuralları (§5.1) | domain/CartCalculatorTest, domain/ShippingRuleTest | VAR |
| Birleştirme (§5.2): sınır, stok, tükenen, satılamaz | domain/CartMergeTest (yeni: #sharedLinesAreAddedUpWhateverTheirState, #guestLineOutOfStockIsTaken); CartMergeApiTest (yeni: #sumIsCutToTheStock, #variantOutOfStockInBothCartsStaysWithoutCounting, #variantNotOnSaleInBothCartsIsReportedOnce, #fullCartTakesMoreOfItsOwnVariantsOnly) | VAR + YENİ |
| Eşzamanlı ekleme ve birleştirme | CartConcurrencyTest#concurrentAdditionsAddUp; birleştirme ile ekleme aynı anda: #mergeAndAdditionAtOnceBothCount | VAR + YENİ |
| `CatalogApi` tek sorgu | catalog/CatalogModuleApiTest#anyNumberOfIdsCostsOneStatementAndNoneCostsNothing | VAR |
| `UserDeleted` dinleyicisi | CartAccountDeletionTest | VAR |
| Mimari ve FK indeksleri | ModularityTest#moduleBoundariesHold; identity/ForeignKeyIndexTest | VAR |
| Frontend store | shared/cart/guest-cart-store.test.ts (`mergeId`, bozuk veri, sekme eşitleme); cart-actions (10 ve 30 sınırı) | VAR |
| Frontend hook'ları: doğru uç, tek uçuş, hata sonrası tekrar | cart-actions "changes the account’s cart when signed in ...", "waits at start-up to learn whose cart it is"; cart-flow "keeps the guest cart when merging fails ..."; tek uçuş ve başka sekmeden gelen oturum: cart-flow "merges once, also when another tab brings the session" | VAR + YENİ |
| Frontend bileşenleri | CartPage, PurchaseControls, ProductCard, FavoriteButton, features/account/pages/FavoritesPage testleri; cart-flow (çekmece) | VAR |
| Bildirim metinleri | shared/cart/cart-notice-text.test.ts (her `CartNoticeCode` için metin) | VAR |

## 3. PLAN §15 Faz 3 "Bitti sayılması için"

| Madde | Test | Durum |
|---|---|---|
| Misafir 2 ürün ekler, giriş yapar, hesaptaki sepetle kurallara göre birleşir | CartMergeApiTest#guestCartIsAddedToTheAccountsCart; cart-flow "merges what a guest added ..." | VAR |
| Fiyat değişince sepette yeni fiyat görünür (uyarı yok, spec §3) | CartTest#changedPriceShowsWithoutNotice; cart-flow "shows the current price and stock ..." | VAR + YENİ |

Gerçek tarayıcıda kalıcı uçtan uca test (Playwright, PLAN §13) henüz yok; 3.2'de elle denendi.

## 4. İncelemede bulunan

- **Çıkıştan sonra gelen yanıt (düzeltildi).** Sepet isteği yoldayken çıkış yapılırsa düzeltme bildirimi ve birleştirme toast'u yine de gösteriliyordu; aynı tarayıcıdaki sonraki kişi önceki müşterinin ürün adını görebilirdi. Testler: cart-actions "reports nothing of an answer that arrives after signing out", use-cart.test.tsx, cart-flow "tells nobody about a merge that ends after signing out".
- **Önbellek (belgelendi).** Sepet yanıtı frontend'de 30 saniye taze sayılır (spec §9).
