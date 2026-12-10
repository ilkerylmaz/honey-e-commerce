package com.kovan.shop.catalog.infrastructure;

import com.kovan.shop.catalog.domain.ProductImage;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductImageRepository extends JpaRepository<ProductImage, UUID> {}
