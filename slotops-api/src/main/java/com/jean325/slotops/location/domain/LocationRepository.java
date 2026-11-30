package com.jean325.slotops.location.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface LocationRepository extends JpaRepository<Location, Long> {
    List<Location> findByOrganizationId(Long organizationId);
    Optional<Location> findByIdAndOrganizationId(Long id, Long organizationId);
    List<Location> findByOrganizationIdAndStatus(Long organizationId, LocationStatus status);

    /** Locks the location row: creating a resource and deleting the location both take it first. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Location l where l.id = :id and l.organization.id = :organizationId")
    Optional<Location> findByIdAndOrganizationIdForUpdate(
        @Param("id") Long id, @Param("organizationId") Long organizationId);
}
