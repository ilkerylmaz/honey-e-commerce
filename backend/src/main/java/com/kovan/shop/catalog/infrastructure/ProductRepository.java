package com.kovan.shop.catalog.infrastructure;

import com.kovan.shop.catalog.domain.Product;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Products for the admin writes; the lists are native queries ({@link StorefrontQueries}, {@link AdminProductQueries}). */
public interface ProductRepository extends JpaRepository<Product, UUID> {

    /** Number of products, inactive ones included, per category id; categories without products are missing. */
    @Query("select p.category.id, count(p) from Product p group by p.category.id")
    List<Object[]> countPerCategory();

    @Query("select count(p) from Product p where p.category.id = :categoryId")
    long countByCategory(@Param("categoryId") UUID categoryId);

    @Query("""
            select count(t) > 0 from ProductTranslation t
            where t.id.locale = :locale and t.slug = :slug""")
    boolean existsSlug(@Param("locale") String locale, @Param("slug") String slug);

    @Query("""
            select count(t) > 0 from ProductTranslation t
            where t.id.locale = :locale and t.slug = :slug and t.product.id <> :productId""")
    boolean existsSlugOfOther(
            @Param("locale") String locale, @Param("slug") String slug, @Param("productId") UUID productId);
}
