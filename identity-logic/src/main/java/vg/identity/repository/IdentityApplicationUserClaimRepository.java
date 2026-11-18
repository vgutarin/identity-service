package vg.identity.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import vg.identity.entity.IdentityApplicationUserClaimEntity;
import vg.identity.entity.IdentityApplicationUserClaimEntityId;

import java.util.List;

public interface IdentityApplicationUserClaimRepository extends JpaRepository<IdentityApplicationUserClaimEntity, IdentityApplicationUserClaimEntityId> {

    interface UserWithClaims {
        Long getUniqueId();
        String getDisplayName();
    }

    @Query("""
            select distinct claimGrant.identityUser.uniqueId as uniqueId,
                            claimGrant.identityUser.principal.name as displayName
            from IdentityApplicationUserClaimEntity claimGrant
            where claimGrant.application.uniqueId = :applicationUniqueId
              and (:includeNonmembers = true or exists (
                  select 1 from IdentityApplicationUserEntity member
                  where member.application.uniqueId = :applicationUniqueId
                    and member.identityUser.uniqueId = claimGrant.identityUser.uniqueId
              ))
            """)
    List<UserWithClaims> findUsersWithClaims(Long applicationUniqueId, boolean includeNonmembers);

    /**
     * All claim grants for one user within one application, across every scope. The {@code scope}/{@code claim}
     * dictionary entries are eagerly loaded ({@code @ManyToOne}) and their names are decrypted by the JPA
     * converter on read, so callers can group them into a {@code scope -> claims} map in memory.
     */
    List<IdentityApplicationUserClaimEntity> findByApplication_UniqueIdAndIdentityUser_UniqueId(
            Long applicationUniqueId, Long identityUserUniqueId);
}
