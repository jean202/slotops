package com.jean325.slotops.organization.domain;

import com.jean325.slotops.auth.domain.UserStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface OrganizationMemberRepository extends JpaRepository<OrganizationMember, Long> {
    List<OrganizationMember> findByOrganizationId(Long organizationId);
    Optional<OrganizationMember> findByOrganizationIdAndUserId(Long organizationId, Long userId);
    List<OrganizationMember> findByUserId(Long userId);

    /**
     * Membership that also requires the user's account to have the given status.
     * A JWT stays valid until it expires, so access checks read the account
     * status here to cut off a suspended user on the next request.
     */
    @Query("select m from OrganizationMember m, User u "
            + "where u.id = m.userId and m.organization.id = :organizationId "
            + "and m.userId = :userId and u.status = :status")
    Optional<OrganizationMember> findMembershipWithUserStatus(
            @Param("organizationId") Long organizationId,
            @Param("userId") Long userId,
            @Param("status") UserStatus status);

    default Optional<OrganizationMember> findActiveMembership(Long organizationId, Long userId) {
        return findMembershipWithUserStatus(organizationId, userId, UserStatus.ACTIVE);
    }

    default boolean existsActiveMembership(Long organizationId, Long userId) {
        return findActiveMembership(organizationId, userId).isPresent();
    }
}
