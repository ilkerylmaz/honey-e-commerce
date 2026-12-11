package com.kovan.shop.catalog.api.admin;

import com.kovan.shop.catalog.api.admin.dto.AdminCategoryResponse;
import com.kovan.shop.catalog.api.admin.dto.AdminImageResponse;
import com.kovan.shop.catalog.api.admin.dto.AdminProductResponse;
import com.kovan.shop.catalog.api.admin.dto.AdminProductSummaryResponse;
import com.kovan.shop.catalog.api.admin.dto.AdminVariantResponse;
import com.kovan.shop.catalog.api.admin.dto.CategoryTranslationRequest;
import com.kovan.shop.catalog.api.admin.dto.CategoryTranslationResponse;
import com.kovan.shop.catalog.api.admin.dto.ProductTranslationRequest;
import com.kovan.shop.catalog.api.admin.dto.ProductTranslationResponse;
import com.kovan.shop.catalog.api.admin.dto.VariantCreateRequest;
import com.kovan.shop.catalog.api.admin.dto.VariantUpdateRequest;
import com.kovan.shop.catalog.api.dto.CoverImageResponse;
import com.kovan.shop.catalog.api.validation.PlainText;
import com.kovan.shop.catalog.application.AdminCommands.CategoryCommand;
import com.kovan.shop.catalog.application.AdminCommands.CategoryTexts;
import com.kovan.shop.catalog.application.AdminCommands.ProductCommand;
import com.kovan.shop.catalog.application.AdminCommands.ProductTexts;
import com.kovan.shop.catalog.application.AdminCommands.VariantChange;
import com.kovan.shop.catalog.application.AdminCommands.VariantCommand;
import com.kovan.shop.catalog.application.AdminViews.AdminCategoryView;
import com.kovan.shop.catalog.application.AdminViews.AdminProductSummaryView;
import com.kovan.shop.catalog.application.AdminViews.AdminProductView;
import com.kovan.shop.catalog.application.AdminViews.AdminVariantView;
import com.kovan.shop.catalog.domain.ProductType;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Between the admin DTOs and the services' commands and views; the services never see the api layer. Free texts are
 * checked here for control and format characters ({@link PlainText}): single-line fields allow none, descriptions and
 * notes keep line feeds and tabs.
 */
final class AdminMapping {

    /** Defaults of a new variant (spec §6, V8 column defaults). */
    static final int DEFAULT_LOW_STOCK_THRESHOLD = 5;

    private AdminMapping() {}

    static CategoryCommand categoryCommand(
            int sortOrder, boolean active, Map<String, CategoryTranslationRequest> translations) {
        translations.forEach((locale, texts) -> {
            PlainText.requireLine(translationField(locale, "name"), texts.name());
            PlainText.requireText(translationField(locale, "description"), texts.description());
        });
        return new CategoryCommand(
                sortOrder,
                active,
                mapValues(translations, texts -> new CategoryTexts(texts.slug(), texts.name(), texts.description())));
    }

    static ProductCommand productCommand(
            UUID categoryId,
            ProductType productType,
            int taxRate,
            String originRegion,
            Integer harvestYear,
            boolean featured,
            Map<String, ProductTranslationRequest> translations) {
        PlainText.requireLine("originRegion", originRegion);
        translations.forEach((locale, texts) -> {
            PlainText.requireLine(translationField(locale, "name"), texts.name());
            PlainText.requireLine(translationField(locale, "shortDescription"), texts.shortDescription());
            PlainText.requireText(translationField(locale, "description"), texts.description());
            PlainText.requireText(translationField(locale, "usageWarnings"), texts.usageWarnings());
            PlainText.requireText(translationField(locale, "storageInfo"), texts.storageInfo());
        });
        return new ProductCommand(
                categoryId,
                productType,
                taxRate,
                originRegion,
                harvestYear,
                featured,
                mapValues(
                        translations,
                        texts -> new ProductTexts(
                                texts.slug(),
                                texts.name(),
                                texts.shortDescription(),
                                texts.description(),
                                texts.usageWarnings(),
                                texts.storageInfo())));
    }

    static VariantCommand variantCommand(VariantCreateRequest request) {
        return new VariantCommand(
                request.sku(),
                request.weightGrams(),
                request.volumeMl(),
                request.packaging(),
                request.price(),
                request.compareAtPrice(),
                request.stockQuantity() == null ? 0 : request.stockQuantity(),
                request.lowStockThreshold() == null ? DEFAULT_LOW_STOCK_THRESHOLD : request.lowStockThreshold(),
                request.sortOrder() == null ? 0 : request.sortOrder());
    }

    static List<VariantCommand> variantCommands(List<VariantCreateRequest> requests) {
        return requests == null
                ? List.of()
                : requests.stream().map(AdminMapping::variantCommand).toList();
    }

    static VariantChange variantChange(VariantUpdateRequest request) {
        return new VariantChange(
                request.sku(),
                request.weightGrams(),
                request.volumeMl(),
                request.packaging(),
                request.price(),
                request.compareAtPrice(),
                request.lowStockThreshold(),
                request.sortOrder(),
                request.isActive());
    }

    static AdminCategoryResponse category(AdminCategoryView view) {
        return new AdminCategoryResponse(
                view.id(),
                view.sortOrder(),
                view.active(),
                view.productCount(),
                mapValues(
                        view.translations(),
                        texts -> new CategoryTranslationResponse(texts.slug(), texts.name(), texts.description())),
                view.version(),
                view.updatedAt());
    }

    static AdminVariantResponse variant(AdminVariantView view) {
        return new AdminVariantResponse(
                view.id(),
                view.sku(),
                view.weightGrams(),
                view.volumeMl(),
                view.packaging(),
                view.price(),
                view.compareAtPrice(),
                view.stockQuantity(),
                view.lowStockThreshold(),
                view.stockStatus(),
                view.active(),
                view.sortOrder(),
                view.version());
    }

    static AdminProductResponse product(AdminProductView view) {
        return new AdminProductResponse(
                view.id(),
                view.categoryId(),
                view.productType(),
                view.taxRate(),
                view.originRegion(),
                view.harvestYear(),
                view.active(),
                view.featured(),
                mapValues(
                        view.translations(),
                        texts -> new ProductTranslationResponse(
                                texts.slug(),
                                texts.name(),
                                texts.shortDescription(),
                                texts.description(),
                                texts.usageWarnings(),
                                texts.storageInfo())),
                view.variants().stream().map(AdminMapping::variant).toList(),
                view.images().stream().map(AdminImageResponse::of).toList(),
                view.version(),
                view.createdAt(),
                view.updatedAt());
    }

    static AdminProductSummaryResponse productSummary(AdminProductSummaryView view) {
        return new AdminProductSummaryResponse(
                view.id(),
                view.name(),
                view.slug(),
                view.productType(),
                view.categoryId(),
                view.categoryName(),
                view.active(),
                view.featured(),
                view.variantCount(),
                view.totalStock(),
                view.outOfStockVariantCount(),
                view.cover() == null ? null : CoverImageResponse.of(view.cover()),
                view.updatedAt(),
                view.version());
    }

    /** The field path Bean Validation would report, e.g. {@code translations[tr].name}. */
    private static String translationField(String locale, String field) {
        return "translations[" + locale + "]." + field;
    }

    private static <A, B> Map<String, B> mapValues(Map<String, A> map, Function<A, B> mapper) {
        Map<String, B> mapped = new LinkedHashMap<>();
        map.forEach((key, value) -> mapped.put(key, mapper.apply(value)));
        return mapped;
    }
}
