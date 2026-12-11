package com.kovan.shop.storage.infrastructure;

import com.kovan.shop.storage.FileStorage;
import com.kovan.shop.storage.FileStorageException;
import java.io.InputStream;
import java.net.URI;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Supabase Storage over its REST API (prod). The bucket is public, so a file's URL needs no signature:
 * {@code <url>/storage/v1/object/public/<bucket>/<key>}. Uploads and deletes authenticate with the service role key,
 * which bypasses the bucket's row level security; it travels only in request headers and never appears in a log line
 * or exception message.
 */
public final class SupabaseFileStorage implements FileStorage {

    static final String API_KEY_HEADER = "apikey";
    static final String UPSERT_HEADER = "x-upsert";

    private final String url;
    private final String bucket;
    private final RestClient client;

    /**
     * @param builder supplies the HTTP client (timeouts) or, in tests, a mock server; the credentials are added here
     */
    SupabaseFileStorage(SupabaseStorageProperties properties, RestClient.Builder builder) {
        this.url = properties.url();
        this.bucket = properties.bucket();
        String serviceKey = properties.serviceKey();
        this.client = builder.defaultHeaders(headers -> {
                    headers.setBearerAuth(serviceKey);
                    headers.set(API_KEY_HEADER, serviceKey);
                })
                .build();
    }

    @Override
    public void put(String key, InputStream content, long contentLength, String contentType) {
        Objects.requireNonNull(content, "content");
        URI uri = objectUri(key);
        try {
            client.post()
                    .uri(uri)
                    .contentType(MediaType.parseMediaType(contentType))
                    .contentLength(contentLength)
                    // Keys are unique; never replace an existing file.
                    .header(UPSERT_HEADER, "false")
                    .body(output -> content.transferTo(output))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            // Status and key only: the response body is not kept, not even as the cause.
            throw new FileStorageException("Supabase refused to store " + key + ": HTTP "
                    + ex.getStatusCode().value());
        } catch (RestClientException ex) {
            throw new FileStorageException("Could not reach Supabase to store " + key, ex);
        }
    }

    @Override
    public void delete(String key) {
        URI uri = objectUri(key);
        try {
            client.delete().uri(uri).retrieve().toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (!isNotFound(ex)) {
                throw new FileStorageException("Supabase refused to delete " + key + ": HTTP "
                        + ex.getStatusCode().value());
            }
        } catch (RestClientException ex) {
            throw new FileStorageException("Could not reach Supabase to delete " + key, ex);
        }
    }

    @Override
    public String publicUrl(String key) {
        return url + "/storage/v1/object/public/" + bucket + "/" + key;
    }

    /** Key and bucket are checked to contain only URL-safe characters, so they are joined as they are. */
    private URI objectUri(String key) {
        return URI.create(url + "/storage/v1/object/" + bucket + "/" + StorageKeys.require(key));
    }

    /**
     * A missing object is not an error for delete. Supabase Storage answers it with 404, or, in its default (legacy)
     * error mode, with 400 and {@code "error": "not_found"} / {@code "statusCode": "404"} in the body.
     */
    private static boolean isNotFound(RestClientResponseException ex) {
        if (ex.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
            return true;
        }
        if (ex.getStatusCode().value() != HttpStatus.BAD_REQUEST.value()) {
            return false;
        }
        String body = ex.getResponseBodyAsString().replace(" ", "");
        return body.contains("\"error\":\"not_found\"") || body.contains("\"statusCode\":\"404\"");
    }
}
