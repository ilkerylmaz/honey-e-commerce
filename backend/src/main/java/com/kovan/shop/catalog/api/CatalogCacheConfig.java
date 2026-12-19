package com.kovan.shop.catalog.api;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.ShallowEtagHeaderFilter;

/**
 * Gives the public catalog's answers an {@code ETag} made from their content (spec F6 §5.2): a browser that already has
 * the same answer gets a 304 without a body. The answer is still built, so this saves traffic and not database work.
 * Errors get none.
 */
@Configuration(proxyBeanMethods = false)
class CatalogCacheConfig {

    @Bean
    FilterRegistrationBean<ShallowEtagHeaderFilter> catalogEtagFilter() {
        ShallowEtagHeaderFilter filter = new ShallowEtagHeaderFilter();
        // A strong ETag would keep Tomcat and some proxies from compressing the answer.
        filter.setWriteWeakETag(true);
        FilterRegistrationBean<ShallowEtagHeaderFilter> registration = new FilterRegistrationBean<>(filter);
        // The second pattern covers the list, the filter values and the product pages.
        registration.addUrlPatterns(CatalogController.PATH + "/categories", CatalogController.PATH + "/products/*");
        return registration;
    }
}
