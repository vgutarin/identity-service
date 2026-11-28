package vg.identity.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import vg.identity.entity.IdentityUserEntity;
import vg.unique.id.jpa.UniqueIdJpaRepository;

import java.util.Optional;

public interface IdentityUserRepository extends UniqueIdJpaRepository<IdentityUserEntity> {
    Optional<IdentityUserEntity> findByPrincipal_NameHash(byte[] username);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select user from IdentityUserEntity user where user.uniqueId = ?1")
    Optional<IdentityUserEntity> findByUniqueIdForUpdate(Long uniqueId);
}
