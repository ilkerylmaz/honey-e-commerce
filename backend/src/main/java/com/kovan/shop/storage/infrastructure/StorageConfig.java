package com.kovan.shop.storage.infrastructure;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.ResourceResolver;
import org.springframework.web.servlet.resource.ResourceResolverChain;

/**
 * Selects the {@link com.kovan.shop.storage.FileStorage} adapter by {@code app.storage.provider}: {@code local}
 * (default) or {@code supabase}. Only the selected adapter's settings are bound and validated.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(StorageProperties.class)
class StorageConfig {

    /** Where the local adapter's files are served; {@code app.storage.local.public-base-url} must point here. */
    static final String MEDIA_PATH = "/media";

    static final String NOSNIFF_HEADER = "X-Content-Type-Options";

    static final String CSP_HEADER = "Content-Security-Policy";

    /** An image needs neither: should a browser ever render a file as a document, it loads and runs nothing. */
    static final String MEDIA_CSP = "default-src 'none'; sandbox";

    /** Every upload gets a name of its own, so a file never changes (spec F6 §5.2). */
    private static final CacheControl FOREVER =
            CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = "app.storage.provider", havingValue = "local", matchIfMissing = true)
    @EnableConfigurationProperties(LocalStorageProperties.class)
    static class Local {

        @Bean
        LocalFileStorage localFileStorage(LocalStorageProperties properties) {
            return new LocalFileStorage(properties);
        }

        /**
         * Serves the stored files read-only under {@code /media/**}. Only valid keys under the root are resolved (the
         * standard PathResourceResolver then checks the location again); the content type follows the extension,
         * which is one of jpg, png, webp. {@code nosniff} keeps browsers from guessing another type, and the
         * Content-Security-Policy {@value #MEDIA_CSP} disarms the file should it be opened as a document.
         */
        @Bean
        WebMvcConfigurer localMediaHandler(LocalFileStorage storage) {
            String location = storage.root().toUri().toString();
            String rootLocation = location.endsWith("/") ? location : location + "/";
            return new WebMvcConfigurer() {
                @Override
                public void addResourceHandlers(ResourceHandlerRegistry registry) {
                    registry.addResourceHandler(MEDIA_PATH + "/**")
                            .addResourceLocations(rootLocation)
                            .setCacheControl(FOREVER)
                            .resourceChain(false)
                            .addResolver(new StorageKeyResolver(storage));
                }

                @Override
                public void addInterceptors(InterceptorRegistry registry) {
                    registry.addInterceptor(new HandlerInterceptor() {
                                @Override
                                public boolean preHandle(
                                        HttpServletRequest request, HttpServletResponse response, Object handler) {
                                    response.setHeader(NOSNIFF_HEADER, "nosniff");
                                    response.setHeader(CSP_HEADER, MEDIA_CSP);
                                    return true;
                                }
                            })
                            .addPathPatterns(MEDIA_PATH + "/**");
                }
            };
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = "app.storage.provider", havingValue = "supabase")
    @EnableConfigurationProperties(SupabaseStorageProperties.class)
    static class Supabase {

        @Bean
        SupabaseFileStorage supabaseFileStorage(SupabaseStorageProperties properties) {
            return new SupabaseFileStorage(properties, restClient(properties));
        }

        static RestClient.Builder restClient(SupabaseStorageProperties properties) {
            HttpClient httpClient = HttpClient.newBuilder()
                    .connectTimeout(properties.connectTimeout())
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();
            JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
            factory.setReadTimeout(properties.readTimeout());
            return RestClient.builder().requestFactory(factory);
        }
    }

    /** Lets only valid storage keys through to the next resolver; anything else is a 404. */
    private record StorageKeyResolver(LocalFileStorage storage) implements ResourceResolver {

        @Override
        public Resource resolveResource(
                HttpServletRequest request,
                String requestPath,
                List<? extends Resource> locations,
                ResourceResolverChain chain) {
            return storage.accepts(requestPath) ? chain.resolveResource(request, requestPath, locations) : null;
        }

        @Override
        public String resolveUrlPath(
                String resourcePath, List<? extends Resource> locations, ResourceResolverChain chain) {
            return storage.accepts(resourcePath) ? chain.resolveUrlPath(resourcePath, locations) : null;
        }
    }
}
