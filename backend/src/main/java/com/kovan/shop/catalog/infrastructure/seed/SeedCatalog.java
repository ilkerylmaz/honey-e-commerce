package com.kovan.shop.catalog.infrastructure.seed;

import com.kovan.shop.catalog.Packaging;
import com.kovan.shop.catalog.ProductType;
import java.math.BigDecimal;
import java.util.List;

/**
 * The sample catalog of the local seed (spec F2 §12): three categories whose slugs match the frontend's category
 * pictures, thirteen products with one to four variants each. Chosen so that every storefront state and filter has
 * values: in stock, low ({@code 0 < stock <= threshold}), a variant and a whole product sold out, discounts, an inactive
 * product, a propolis drop sold by volume, every packaging, several regions and harvest years, featured products, and
 * names for the typo and accent searches ("kestne", "cicek"). All SKUs start with {@link #SKU_PREFIX}.
 */
final class SeedCatalog {

    /** Marks seeded variants; the SKU format allows upper-case letters, digits and hyphens. */
    static final String SKU_PREFIX = "SEED-";

    static final String LOCALE = "tr";

    /** The suggestion for bee products (spec F2 §3 "KDV"); to be confirmed by an accountant before real sales. */
    static final int TAX_RATE = 1;

    private static final int LOW_STOCK_THRESHOLD = 5;

    record SeedCategory(String slug, String name, String description, int sortOrder) {}

    record SeedVariant(
            String sku,
            Integer weightGrams,
            Integer volumeMl,
            Packaging packaging,
            BigDecimal price,
            BigDecimal compareAtPrice,
            int stock,
            int lowStockThreshold) {}

    record SeedProduct(
            String categorySlug,
            String slug,
            String name,
            ProductType type,
            String originRegion,
            Integer harvestYear,
            boolean featured,
            boolean active,
            String shortDescription,
            String description,
            String storageInfo,
            String usageWarnings,
            List<String> imageAltTexts,
            List<SeedVariant> variants) {}

    private static final String HONEY_STORAGE =
            "Oda sıcaklığında, kapağı kapalı ve doğrudan güneş almayan bir yerde saklayın. Buzdolabına koymayın;"
                    + " kristalleşme doğaldır, kavanozu ılık suda bekleterek yeniden akışkan hale getirebilirsiniz.";

    private static final String HONEY_WARNING = "1 yaşından küçük bebeklere bal verilmemelidir.";

    private static final String BEE_PRODUCT_WARNING =
            "Arı ürünlerine karşı alerjisi olanlar tüketmeden önce hekime danışmalıdır. Hamilelik ve emzirme"
                    + " döneminde hekim önerisiyle kullanılmalıdır.";

    static final List<SeedCategory> CATEGORIES = List.of(
            new SeedCategory(
                    "bal",
                    "Bal",
                    "Karadeniz yaylalarından Ege'nin çam ormanlarına, yöresinden süzülmüş çiğ ballar.",
                    0),
            new SeedCategory("polen", "Polen", "Kovan girişinde toplanan, taze ya da kurutulmuş çiçek poleni.", 1),
            new SeedCategory(
                    "propolis",
                    "Propolis",
                    "Arıların kovanı korumak için ürettiği reçinemsi madde; ham, damla ve sprey olarak.",
                    2));

    static final List<SeedProduct> PRODUCTS = List.of(
            new SeedProduct(
                    "bal",
                    "kestane-bali",
                    "Kestane Balı",
                    ProductType.HONEY,
                    "Zonguldak",
                    2025,
                    true,
                    true,
                    "Batı Karadeniz'in kestane ormanlarından, koyu renkli ve hafif buruk tatlı bal.",
                    """
                    ## Yöresi

                    Zonguldak ve Bartın arasındaki kestane ormanlarında, haziran sonunda çiçeklenen kestane
                    ağaçlarından toplanır.

                    ## Tadı

                    - Koyu kehribar renk
                    - Belirgin, hafif **buruk** bir tat
                    - Geç kristalleşir

                    Kahvaltıda peynirle ya da sade yoğurtla çok iyi gider.
                    """,
                    HONEY_STORAGE,
                    HONEY_WARNING,
                    List.of("Kestane balı, cam kavanoz", "Kestane balı, kaşıkta", "Kestane balı, kahvaltı sofrası"),
                    List.of(
                            weight("SEED-KESTANE-250G-GLASS", 250, Packaging.GLASS, "289.90", null, 40),
                            weight("SEED-KESTANE-450G-GLASS", 450, Packaging.GLASS, "459.90", "519.90", 3),
                            weight("SEED-KESTANE-850G-TIN", 850, Packaging.TIN, "799.90", null, 25))),
            new SeedProduct(
                    "bal",
                    "cicek-bali",
                    "Çiçek Balı",
                    ProductType.HONEY,
                    "Ardahan",
                    2025,
                    true,
                    true,
                    "Ardahan yaylalarının yüzlerce çiçeğinden, açık renkli ve yumuşak içimli bal.",
                    """
                    ## Yöresi

                    Ardahan'ın 2000 metreyi aşan yaylalarında, temmuz ve ağustosta açan kekik, geven ve yonca
                    çiçeklerinden.

                    ## Tadı

                    Açık sarı renkli, *çiçeksi* kokulu ve yumuşak içimli. Serin havada kristalleşmesi doğaldır.
                    """,
                    HONEY_STORAGE,
                    HONEY_WARNING,
                    List.of("Çiçek balı, cam kavanoz", "Çiçek balı, yayla manzarası"),
                    List.of(
                            weight("SEED-CICEK-250G-GLASS", 250, Packaging.GLASS, "189.90", null, 60),
                            weight("SEED-CICEK-460G-GLASS", 460, Packaging.GLASS, "319.90", null, 35),
                            weight("SEED-CICEK-1000G-TIN", 1000, Packaging.TIN, "599.90", null, 0))),
            new SeedProduct(
                    "bal",
                    "cam-bali",
                    "Çam Balı",
                    ProductType.HONEY,
                    "Muğla",
                    2024,
                    false,
                    true,
                    "Muğla'nın kızılçam ormanlarından, az tatlı ve odunsu aromalı salgı balı.",
                    """
                    ## Yöresi

                    Muğla ve Marmaris çevresindeki kızılçam ormanlarında, çam pamuklu koşnilinin salgısından üretilir.

                    ## Tadı

                    Az tatlı, odunsu ve reçineli. Uzun süre **kristalleşmez**.
                    """,
                    HONEY_STORAGE,
                    HONEY_WARNING,
                    List.of("Çam balı, cam kavanoz"),
                    List.of(
                            weight("SEED-CAM-450G-GLASS", 450, Packaging.GLASS, "279.90", null, 80),
                            weight("SEED-CAM-850G-GLASS", 850, Packaging.GLASS, "489.90", "549.90", 12))),
            new SeedProduct(
                    "bal",
                    "anzer-bali",
                    "Anzer Balı",
                    ProductType.HONEY,
                    "Rize",
                    2025,
                    true,
                    true,
                    "Rize İkizdere'nin Anzer yaylasından, sınırlı miktarda üretilen çiçek balı.",
                    """
                    ## Yöresi

                    Rize İkizdere'deki Anzer yaylasında, yalnızca kısa yaz döneminde açan endemik çiçeklerden
                    toplanır. Üretim her yıl birkaç tonla sınırlıdır.

                    ## Tadı

                    Yoğun aromalı, hafif acımsı ve uzun bitişli.
                    """,
                    HONEY_STORAGE,
                    HONEY_WARNING,
                    List.of("Anzer balı, cam kavanoz", "Anzer yaylası"),
                    List.of(
                            weight("SEED-ANZER-250G-GLASS", 250, Packaging.GLASS, "2499.90", null, 2, 3),
                            weight("SEED-ANZER-500G-GLASS", 500, Packaging.GLASS, "4699.90", null, 0))),
            new SeedProduct(
                    "bal",
                    "karakovan-petek-bal",
                    "Karakovan Petek Bal",
                    ProductType.HONEY,
                    "Bingöl",
                    2025,
                    false,
                    true,
                    "Ağaç kovanlarda, temel petek kullanılmadan örülmüş doğal petekle birlikte.",
                    """
                    ## Karakovan nedir?

                    Oyulmuş ağaç gövdelerinden yapılan geleneksel kovanlardır. Arılar peteği **temel petek
                    olmadan** kendileri örer.

                    ## Kullanım

                    Peteği dilimleyerek kahvaltıda doğrudan tüketebilirsiniz; mum kısmı çiğnenebilir.
                    """,
                    HONEY_STORAGE,
                    HONEY_WARNING,
                    List.of("Karakovan petek bal, kesilmiş petek", "Karakovan petek bal, kutu", "Ağaç kovan"),
                    List.of(
                            weight("SEED-KARAKOVAN-500G-COMB", 500, Packaging.COMB, "749.90", null, 15),
                            weight("SEED-KARAKOVAN-1000G-COMB", 1000, Packaging.COMB, "1399.90", null, 4))),
            new SeedProduct(
                    "bal",
                    "yayla-bali",
                    "Yayla Balı",
                    ProductType.HONEY,
                    "Kars",
                    2024,
                    false,
                    true,
                    "Kars yaylalarından; bu sezonun ürünü tükendi, yeni hasat bekleniyor.",
                    """
                    ## Yöresi

                    Kars'ın yüksek yaylalarında, kısa yaz boyunca açan çayır çiçeklerinden.

                    Bu sezonun ürünü **tükendi**. Yeni hasat eylül ayında gelir.
                    """,
                    HONEY_STORAGE,
                    HONEY_WARNING,
                    List.of("Yayla balı, cam kavanoz"),
                    List.of(
                            weight("SEED-YAYLA-450G-GLASS", 450, Packaging.GLASS, "339.90", null, 0),
                            weight("SEED-YAYLA-850G-GLASS", 850, Packaging.GLASS, "599.90", null, 0))),
            new SeedProduct(
                    "bal",
                    "narenciye-bali",
                    "Narenciye Balı",
                    ProductType.HONEY,
                    "Hatay",
                    2025,
                    false,
                    false,
                    "Hatay'ın portakal ve limon bahçelerinden, açık renkli ve ferah kokulu bal.",
                    """
                    ## Yöresi

                    Hatay ve Adana'nın narenciye bahçelerinde, nisan ayında açan portakal çiçeklerinden.

                    Bu ürün henüz satışta değildir.
                    """,
                    HONEY_STORAGE,
                    HONEY_WARNING,
                    List.of("Narenciye balı, cam kavanoz"),
                    List.of(
                            weight("SEED-NARENCIYE-250G-GLASS", 250, Packaging.GLASS, "199.90", null, 30),
                            weight("SEED-NARENCIYE-450G-GLASS", 450, Packaging.GLASS, "339.90", null, 30))),
            // The only product with one variant: its card adds to the cart directly (spec F3 §3).
            new SeedProduct(
                    "bal",
                    "ihlamur-bali",
                    "Ihlamur Balı",
                    ProductType.HONEY,
                    "Bartın",
                    2025,
                    false,
                    true,
                    "Bartın'ın ıhlamur ormanlarından, ferah kokulu ve açık renkli bal.",
                    """
                    ## Yöresi

                    Bartın'ın kıyıya yakın ormanlarında, haziran sonunda açan ıhlamur çiçeklerinden.

                    ## Tadı

                    Hafif naneli ve ferah. Bitki çaylarına yakışır.
                    """,
                    HONEY_STORAGE,
                    HONEY_WARNING,
                    List.of("Ihlamur balı, cam kavanoz"),
                    List.of(weight("SEED-IHLAMUR-450G-GLASS", 450, Packaging.GLASS, "369.90", null, 25))),
            new SeedProduct(
                    "polen",
                    "taze-polen",
                    "Taze Arı Poleni",
                    ProductType.POLLEN,
                    "Bursa",
                    2025,
                    true,
                    true,
                    "Hasattan hemen sonra dondurulan, kurutulmamış çiçek poleni.",
                    """
                    ## Nasıl toplanır?

                    Uludağ eteklerindeki kovanların girişine takılan polen tuzaklarıyla toplanır ve kurutulmadan
                    **dondurulur**.

                    ## Tüketim

                    Bir tatlı kaşığını yoğurt, bal ya da meyve suyuyla karıştırabilirsiniz.
                    """,
                    "Derin dondurucuda (-18 °C) saklayın. Çözdürdükten sonra buzdolabında bir hafta içinde tüketin.",
                    BEE_PRODUCT_WARNING,
                    List.of("Taze arı poleni, cam kavanoz", "Taze polen taneleri"),
                    List.of(
                            weight("SEED-TAZEPOLEN-100G-GLASS", 100, Packaging.GLASS, "249.90", null, 20),
                            weight("SEED-TAZEPOLEN-250G-GLASS", 250, Packaging.GLASS, "549.90", "599.90", 18))),
            new SeedProduct(
                    "polen",
                    "kurutulmus-polen",
                    "Kurutulmuş Polen",
                    ProductType.POLLEN,
                    "Erzurum",
                    2024,
                    false,
                    true,
                    "Düşük ısıda kurutulmuş, uzun süre saklanabilen çiçek poleni.",
                    """
                    ## Nasıl hazırlanır?

                    Erzurum yaylalarında toplanan polen, 40 °C'yi aşmayan ısıda kurutulur ve elenir.

                    ## Tüketim

                    Kahvaltıda müsli, yoğurt ya da balla birlikte tüketebilirsiniz.
                    """,
                    "Serin ve kuru bir yerde, kapağı sıkıca kapalı saklayın. Açtıktan sonra üç ay içinde tüketin.",
                    BEE_PRODUCT_WARNING,
                    List.of("Kurutulmuş polen, cam kavanoz", "Kurutulmuş polen, plastik kutu"),
                    List.of(
                            weight("SEED-KURUPOLEN-100G-GLASS", 100, Packaging.GLASS, "149.90", null, 50),
                            weight("SEED-KURUPOLEN-250G-PLASTIC", 250, Packaging.PLASTIC, "319.90", null, 5),
                            weight("SEED-KURUPOLEN-500G-PLASTIC", 500, Packaging.PLASTIC, "589.90", null, 22),
                            weight("SEED-KURUPOLEN-1000G-PLASTIC", 1000, Packaging.PLASTIC, "1099.90", "1199.90", 7))),
            new SeedProduct(
                    "propolis",
                    "propolis-damla",
                    "Propolis Damla",
                    ProductType.PROPOLIS,
                    "Ardahan",
                    2025,
                    true,
                    true,
                    "Suda çözünen, alkolsüz propolis damlası; damlalıklı cam şişede.",
                    """
                    ## İçerik

                    Ardahan kovanlarından toplanan ham propolisin su bazlı ekstraktı. **Alkol içermez.**

                    ## Kullanım

                    Birkaç damlayı bir bardak suya ya da bir kaşık bala damlatarak tüketebilirsiniz.
                    """,
                    "Oda sıcaklığında, ışık almayan bir yerde saklayın. Açtıktan sonra altı ay içinde tüketin.",
                    BEE_PRODUCT_WARNING,
                    List.of("Propolis damla, damlalıklı şişe", "Propolis damla, kutu"),
                    List.of(
                            volume("SEED-PROPDAMLA-20ML-GLASS", 20, Packaging.GLASS, "229.90", null, 45, 5),
                            volume("SEED-PROPDAMLA-50ML-GLASS", 50, Packaging.GLASS, "479.90", "529.90", 9, 10))),
            new SeedProduct(
                    "propolis",
                    "ham-propolis",
                    "Ham Propolis",
                    ProductType.PROPOLIS,
                    "Artvin",
                    2024,
                    false,
                    true,
                    "Kovan çerçevelerinden kazınarak toplanan, işlenmemiş propolis parçaları.",
                    """
                    ## Nedir?

                    Arıların ağaç tomurcuklarından topladığı reçinelerle ürettiği, kovanı korumak için kullandığı
                    maddedir. Artvin'in ormanlık vadilerindeki kovanlardan **elle** kazınır.

                    ## Kullanım

                    Küçük bir parçayı çiğneyebilir ya da kendi ekstraktınızı hazırlayabilirsiniz.
                    """,
                    "Serin ve kuru bir yerde, hava almayan bir kapta saklayın.",
                    BEE_PRODUCT_WARNING,
                    List.of("Ham propolis parçaları", "Ham propolis, kese"),
                    List.of(
                            weight("SEED-HAMPROP-25G-OTHER", 25, Packaging.OTHER, "189.90", null, 30),
                            weight("SEED-HAMPROP-50G-OTHER", 50, Packaging.OTHER, "349.90", null, 0))),
            new SeedProduct(
                    "propolis",
                    "propolis-sprey",
                    "Propolis Sprey",
                    ProductType.PROPOLIS,
                    null,
                    null,
                    false,
                    true,
                    "Ağız içi kullanım için propolis ekstraktı ve bal içeren sprey.",
                    """
                    ## İçerik

                    Propolis ekstraktı, bal ve su. Farklı yörelerin propolisi harmanlanır.

                    ## Kullanım

                    Kullanmadan önce çalkalayın; günde birkaç kez ağız içine sıkın.
                    """,
                    "Oda sıcaklığında saklayın. Açtıktan sonra üç ay içinde tüketin.",
                    BEE_PRODUCT_WARNING,
                    List.of("Propolis sprey şişesi"),
                    List.of(
                            volume("SEED-PROPSPREY-20ML-PLASTIC", 20, Packaging.PLASTIC, "159.90", null, 28, 5),
                            volume("SEED-PROPSPREY-50ML-PLASTIC", 50, Packaging.PLASTIC, "289.90", null, 0, 5))));

    private SeedCatalog() {}

    private static SeedVariant weight(
            String sku, int grams, Packaging packaging, String price, String compareAtPrice, int stock) {
        return weight(sku, grams, packaging, price, compareAtPrice, stock, LOW_STOCK_THRESHOLD);
    }

    private static SeedVariant weight(
            String sku,
            int grams,
            Packaging packaging,
            String price,
            String compareAtPrice,
            int stock,
            int lowStockThreshold) {
        return new SeedVariant(
                sku, grams, null, packaging, money(price), money(compareAtPrice), stock, lowStockThreshold);
    }

    private static SeedVariant volume(
            String sku,
            int milliliters,
            Packaging packaging,
            String price,
            String compareAtPrice,
            int stock,
            int lowStockThreshold) {
        return new SeedVariant(
                sku, null, milliliters, packaging, money(price), money(compareAtPrice), stock, lowStockThreshold);
    }

    private static BigDecimal money(String value) {
        return value == null ? null : new BigDecimal(value);
    }
}
