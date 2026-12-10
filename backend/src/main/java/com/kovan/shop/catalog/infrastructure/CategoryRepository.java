package com.kovan.shop.catalog.infrastructure;

import com.kovan.shop.catalog.domain.Category;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Basic access only; the list queries come with the catalog services. */
public interface CategoryRepository extends JpaRepository<Category, UUID> {}
