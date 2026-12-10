package com.kovan.shop.catalog.infrastructure;

import com.kovan.shop.catalog.domain.Product;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Basic access only; the list and search queries come with the catalog services. */
public interface ProductRepository extends JpaRepository<Product, UUID> {}
