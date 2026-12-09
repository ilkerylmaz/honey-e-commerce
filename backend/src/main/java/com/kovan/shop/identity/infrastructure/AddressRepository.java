package com.kovan.shop.identity.infrastructure;

import com.kovan.shop.identity.domain.Address;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Every query is scoped by the owner: an address of another user is never found, so it answers like an unknown one
 * (404, api-conventions). Writers lock the owner's user row first (UserRepository.lockById), which serialises the limit
 * and default address rules of one user.
 */
public interface AddressRepository extends JpaRepository<Address, UUID> {

    /** Default first, then newest first; district and province loaded. */
    @Query("""
            SELECT a FROM Address a JOIN FETCH a.district d JOIN FETCH d.city
            WHERE a.userId = :userId
            ORDER BY a.isDefault DESC, a.createdAt DESC, a.id
            """)
    List<Address> findAllOfUser(@Param("userId") UUID userId);

    @Query("""
            SELECT a FROM Address a JOIN FETCH a.district d JOIN FETCH d.city
            WHERE a.id = :id AND a.userId = :userId
            """)
    Optional<Address> findOfUser(@Param("id") UUID id, @Param("userId") UUID userId);

    @Query("SELECT count(a) FROM Address a WHERE a.userId = :userId")
    long countOfUser(@Param("userId") UUID userId);

    @Query("SELECT a FROM Address a WHERE a.userId = :userId AND a.isDefault = true")
    Optional<Address> findDefaultOfUser(@Param("userId") UUID userId);

    /** The most recently created address, the next default when the default is deleted. */
    @Query("SELECT a FROM Address a WHERE a.userId = :userId ORDER BY a.createdAt DESC, a.id LIMIT 1")
    Optional<Address> findNewestOfUser(@Param("userId") UUID userId);

    /** Account deletion. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Address a WHERE a.userId = :userId")
    int deleteAllOfUser(@Param("userId") UUID userId);
}
