package com.kovan.shop.catalog.application;

import com.kovan.shop.catalog.CatalogAdminAction;
import com.kovan.shop.catalog.domain.Category;
import com.kovan.shop.catalog.domain.CategoryTranslation;
import com.kovan.shop.catalog.domain.Product;
import com.kovan.shop.catalog.domain.ProductTranslation;
import com.kovan.shop.catalog.domain.ProductVariant;
import com.kovan.shop.catalog.infrastructure.StorefrontQueries;

/** What an admin knows a part of the catalog by, for {@link CatalogAdminAction#entityLabel}. Null without a tr name. */
public final class AdminLabels {

    private AdminLabels() {}

    static String of(Category category) {
        return category.translation(StorefrontQueries.LOCALE)
                .map(CategoryTranslation::getName)
                .orElse(null);
    }

    /** Also for the product's images. */
    public static String of(Product product) {
        return product.translation(StorefrontQueries.LOCALE)
                .map(ProductTranslation::getName)
                .orElse(null);
    }

    /** The SKU first: a long name may be cut. */
    static String of(ProductVariant variant) {
        String product = of(variant.getProduct());
        return product == null ? variant.getSku() : variant.getSku() + " · " + product;
    }
}
