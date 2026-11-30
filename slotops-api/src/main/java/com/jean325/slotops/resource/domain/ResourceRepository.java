package com.jean325.slotops.resource.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ResourceRepository extends JpaRepository<Resource, Long> {
    Optional<Resource> findByIdAndStatus(Long id, ResourceStatus status);

    /**
     * Locks the resource row until the transaction ends. Booking, adding or changing availability
     * rules/blackouts, and deleting the resource all take this lock first, so an overlap, duplicate or
     * in-use check cannot be invalidated by a concurrent transaction.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Resource r where r.id = :id and r.status = :status")
    Optional<Resource> findByIdAndStatusForUpdate(@Param("id") Long id, @Param("status") ResourceStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Resource r where r.id = :id")
    Optional<Resource> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Resource r where r.id = :id and r.location.id = :locationId")
    Optional<Resource> findByIdAndLocationIdForUpdate(@Param("id") Long id, @Param("locationId") Long locationId);

    @Query("select r from Resource r where r.id = :id and r.location.id = :locationId")
    Optional<Resource> findByIdAndLocationId(@Param("id") Long id, @Param("locationId") Long locationId);

    @Query("select r from Resource r where r.id = :id and r.organization.id = :organizationId")
    Optional<Resource> findByIdAndOrganizationId(@Param("id") Long id, @Param("organizationId") Long organizationId);

    boolean existsByLocation_Id(Long locationId);

    @Query("select r from Resource r where r.location.id = :locationId")
    List<Resource> findByLocationId(@Param("locationId") Long locationId);

    @Query("select r from Resource r where r.location.id = :locationId and r.status = :status")
    List<Resource> findByLocationIdAndStatus(@Param("locationId") Long locationId, @Param("status") ResourceStatus status);

    @Query("select r from Resource r where r.organization.id = :organizationId")
    List<Resource> findByOrganizationId(@Param("organizationId") Long organizationId);
}
