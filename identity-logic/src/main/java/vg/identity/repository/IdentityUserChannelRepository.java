package vg.identity.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import vg.identity.entity.IdentityUserChannelEntity;
import vg.identity.model.IdentityChannelType;
import vg.unique.id.jpa.UniqueIdJpaRepository;

import java.util.Optional;
import java.util.List;

public interface IdentityUserChannelRepository extends UniqueIdJpaRepository<IdentityUserChannelEntity> {
    Optional<IdentityUserChannelEntity> findByChannelTypeAndChannelUserIdHash(IdentityChannelType channelType, byte[] channelUserIdHash);

    boolean existsByIdentityUserUniqueIdAndChannelType(Long identityUserUniqueId, IdentityChannelType channelType);

    List<IdentityUserChannelEntity> findByIdentityUser_UniqueId(Long identityUserUniqueId);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select channel from IdentityUserChannelEntity channel where channel.identityUser.uniqueId = ?1")
    List<IdentityUserChannelEntity> findAccountChannelsForBinding(Long identityUserUniqueId);

    List<IdentityUserChannelEntity> findByIdentityUser_UniqueIdAndChannelTypeOrderByUpdatedAtDesc(
            Long identityUserUniqueId,
            IdentityChannelType channelType
    );
}
