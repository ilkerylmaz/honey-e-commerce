package com.kovan.shop.identity.infrastructure;

import com.kovan.shop.identity.domain.District;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Fixed data, loaded by migration V4. */
public interface DistrictRepository extends JpaRepository<District, Short> {

    /** Every district with its province loaded. */
    @Query("SELECT d FROM District d JOIN FETCH d.city")
    List<District> findAllWithCity();

    /** With its province loaded. */
    @Query("SELECT d FROM District d JOIN FETCH d.city WHERE d.id = :id")
    Optional<District> findWithCity(@Param("id") short id);
}
