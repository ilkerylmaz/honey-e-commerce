package com.kovan.shop.catalog;

/**
 * A product's cover image for other modules.
 *
 * @param url absolute, or a path from the site root
 * @param altText may be null
 */
public record CatalogImage(String url, String altText) {}
