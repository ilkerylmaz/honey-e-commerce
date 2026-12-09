package com.kovan.shop.identity.infrastructure;

import com.kovan.shop.identity.domain.City;
import org.springframework.data.jpa.repository.JpaRepository;

/** Fixed data, loaded by migration V4. */
public interface CityRepository extends JpaRepository<City, Short> {}
