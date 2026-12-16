package com.kovan.shop.payment.infrastructure;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * iyzico ({@code app.payment.provider=iyzico}). Bound and checked only when that provider is selected, so a missing key
 * stops the application at startup.
 *
 * <p>Only the sandbox is accepted, in every profile, prod included (ADR-0004): this shop never takes real money. Going
 * live would take more than another address, so it must not be possible by a setting.
 *
 * @param baseUrl {@code IYZICO_BASE_URL}; nothing but {@value #SANDBOX_URL}
 * @param apiKey {@code IYZICO_API_KEY}
 * @param secretKey {@code IYZICO_SECRET_KEY}; a secret, never logged or printed
 * @param identityNumber iyzico wants one of every buyer; customers are not asked, this test value is sent instead
 */
@ConfigurationProperties("app.payment.iyzico")
@Validated
public record IyzicoProperties(
        @NotBlank String baseUrl,
        @NotBlank String apiKey,
        @NotBlank String secretKey,
        @NotBlank @Size(min = 5, max = 50) String identityNumber,
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout) {

    static final String SANDBOX_URL = "https://sandbox-api.iyzipay.com";

    public IyzicoProperties {
        baseUrl = baseUrl == null ? null : baseUrl.strip().replaceAll("/+$", "");
        apiKey = apiKey == null ? null : apiKey.strip();
        secretKey = secretKey == null ? null : secretKey.strip();
        if (baseUrl != null && !baseUrl.isEmpty() && !baseUrl.equals(SANDBOX_URL)) {
            throw new IllegalArgumentException("app.payment.iyzico.base-url (IYZICO_BASE_URL) must be " + SANDBOX_URL
                    + ": payments only ever run in the sandbox (ADR-0004)");
        }
    }

    /** Without the keys: records print every component otherwise. */
    @Override
    public String toString() {
        return "IyzicoProperties[baseUrl=" + baseUrl + ", apiKey=***, secretKey=***, connectTimeout=" + connectTimeout
                + ", readTimeout=" + readTimeout + "]";
    }
}
