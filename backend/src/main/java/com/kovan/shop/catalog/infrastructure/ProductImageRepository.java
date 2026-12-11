package com.kovan.shop.catalog.infrastructure;

import com.kovan.shop.catalog.domain.ProductImage;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductImageRepository extends JpaRepository<ProductImage, UUID> {

    /**
     * Locks the product row for the rest of the transaction. Every image write takes it first, so concurrent uploads
     * cannot pass the limit of 8 and positions stay dense. FOR NO KEY UPDATE does not block the FOR KEY SHARE locks of
     * foreign keys that reference the product (variants, images, later order lines).
     *
     * @return the id if the product exists
     */
    @Query(value = "SELECT id FROM shop.products WHERE id = :id FOR NO KEY UPDATE", nativeQuery = true)
    Optional<UUID> lockProduct(@Param("id") UUID productId);

    /** Cover first. */
    @Query("SELECT i FROM ProductImage i WHERE i.product.id = :productId ORDER BY i.sortOrder")
    List<ProductImage> findAllOfProduct(@Param("productId") UUID productId);

    @Query("SELECT count(i) FROM ProductImage i WHERE i.product.id = :productId")
    long countOfProduct(@Param("productId") UUID productId);

    /** The product of an image, without loading the image into the persistence context. */
    @Query("SELECT i.product.id FROM ProductImage i WHERE i.id = :id")
    Optional<UUID> findProductIdOf(@Param("id") UUID imageId);
}
