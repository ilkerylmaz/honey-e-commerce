package com.kovan.shop.catalog.infrastructure;

import com.kovan.shop.catalog.domain.Category;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Categories for the admin API; the storefront reads them through {@link StorefrontQueries}. */
public interface CategoryRepository extends JpaRepository<Category, UUID> {

    /** All categories, inactive ones included, with their translations in one statement. */
    @Query("select distinct c from Category c left join fetch c.translations order by c.sortOrder, c.createdAt, c.id")
    List<Category> findAllWithTranslations();

    @Query("""
            select count(t) > 0 from CategoryTranslation t
            where t.id.locale = :locale and t.slug = :slug""")
    boolean existsSlug(@Param("locale") String locale, @Param("slug") String slug);

    @Query("""
            select count(t) > 0 from CategoryTranslation t
            where t.id.locale = :locale and t.slug = :slug and t.category.id <> :categoryId""")
    boolean existsSlugOfOther(
            @Param("locale") String locale, @Param("slug") String slug, @Param("categoryId") UUID categoryId);
}
