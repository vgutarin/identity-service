package vg.identity.service;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import vg.identity.entity.IdentityUserChannelEntity;
import vg.identity.entity.IdentityUserEntity;
import vg.identity.model.IdentityChannelType;
import vg.identity.model.principal.IdentityInternalPrincipalStatus;
import vg.identity.model.principal.IdentityInternalPrincipalType;
import vg.identity.model.principal.IdentityInternalUser;
import vg.identity.repository.IdentityUserChannelRepository;
import vg.identity.repository.IdentityUserRepository;
import vg.unique.id.model.UniqueId;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

@Service
public class IdentityAccountService {
    private final CurrentPrincipalService principals;
    private final IdentityUserRepository users;
    private final IdentityUserChannelRepository channels;
    private final IdentityUserChannelService channelService;
    private final PasswordEncoder passwords;
    private final IdentityActionTokenService tokens;
    private final RequestRateLimiter bindingAttempts;

    public IdentityAccountService(CurrentPrincipalService principals, IdentityUserRepository users,
                                  IdentityUserChannelRepository channels, IdentityUserChannelService channelService, PasswordEncoder passwords,
                                  IdentityActionTokenService tokens, Clock clock) {
        this.principals = principals;
        this.users = users;
        this.channels = channels;
        this.channelService = channelService;
        this.passwords = passwords;
        this.tokens = tokens;
        this.bindingAttempts = new RequestRateLimiter(5, Duration.ofMinutes(10), clock);
    }

    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public Profile readProfile() {
        var id = currentUserId();
        var account = users.findById(id.getLongValue()).filter(IdentityAccountService::activeHuman).orElseThrow(IdentityAccountService::denied);
        var accountChannels = channels.findByIdentityUser_UniqueId(account.getUniqueId());
        var emails = accountChannels.stream().filter(channel -> channel.getChannelType() == IdentityChannelType.EMAIL)
                .map(channel -> new EmailAddress(channel.getChannelUserId(), channel.getVerifiedAt() != null))
                .sorted(Comparator.comparing(EmailAddress::address)).toList();
        var status = localBindingStatus(account, accountChannels);
        if (status == TelegramStatus.AVAILABLE && tokens.configuredBindingBot() == null) {
            status = TelegramStatus.BOT_UNAVAILABLE;
        }
        var telegramAccounts = accountChannels.stream()
                .filter(channel -> channel.getChannelType() == IdentityChannelType.TELEGRAM_USER)
                .sorted(Comparator.comparing(IdentityUserChannelEntity::getChannelUserId))
                .map(this::telegramAccount).toList();
        return new Profile(account.getPrincipal().getDisplayName(), account.getPrincipal().getName(), emails, status, telegramAccounts);
    }

    private TelegramAccount telegramAccount(IdentityUserChannelEntity channel) {
        var id = channel.getChannelUserId();
        return channelService.fromTelegramJson(channel.getPayload())
                .filter(user -> String.valueOf(user.id()).equals(id))
                .map(user -> new TelegramAccount(id, user.displayName(), user.username(), user.phoneNumber(), channel.getVerifiedAt()))
                .orElseGet(() -> new TelegramAccount(id, null, null, null, channel.getVerifiedAt()));
    }

    @PreAuthorize("isAuthenticated()")
    @Transactional
    public BindingResult requestTelegramBinding(String currentPassword) {
        var id = currentUserId();
        var account = users.findByUniqueIdForUpdate(id.getLongValue()).filter(IdentityAccountService::activeHuman)
                .orElseThrow(IdentityAccountService::denied);
        if (!bindingAttempts.tryAcquire(id.toString())) {
            return BindingResult.failure(BindingOutcome.THROTTLED);
        }
        if (localBindingStatus(account, channels.findAccountChannelsForBinding(account.getUniqueId())) != TelegramStatus.AVAILABLE) {
            return BindingResult.failure(BindingOutcome.UNAVAILABLE);
        }
        var bot = tokens.configuredBindingBot();
        if (bot == null) {
            return BindingResult.failure(BindingOutcome.UNAVAILABLE);
        }
        if (!StringUtils.hasText(currentPassword) || !passwords.matches(currentPassword, account.getPassword())) {
            return BindingResult.failure(BindingOutcome.INCORRECT_PASSWORD);
        }
        var link = tokens.issueSelfServiceBindingLink(account, bot);
        return new BindingResult(BindingOutcome.ISSUED, link.uri(), link.expiresAt());
    }

    private UniqueId currentUserId() {
        if (principals.findCurrentPrincipal() instanceof IdentityInternalUser user && user.getUniqueId() != null) {
            return user.getUniqueId();
        }
        throw denied();
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("An active user account is required");
    }

    static boolean activeHuman(IdentityUserEntity user) {
        var principal = user.getPrincipal();
        return principal != null && principal.getStatus() == IdentityInternalPrincipalStatus.ACTIVE
                && principal.getType() == IdentityInternalPrincipalType.USER;
    }

    static boolean telegramLinked(List<IdentityUserChannelEntity> channels) {
        return channels.stream().anyMatch(channel -> channel.getChannelType() == IdentityChannelType.TELEGRAM_USER);
    }

    static TelegramStatus localBindingStatus(IdentityUserEntity account, List<IdentityUserChannelEntity> channels) {
        if (telegramLinked(channels)) {
            return TelegramStatus.LINKED;
        }
        if (channels.stream().noneMatch(channel -> channel.getChannelType() == IdentityChannelType.EMAIL
                && channel.getVerifiedAt() != null)) {
            return TelegramStatus.VERIFY_EMAIL;
        }
        return StringUtils.hasText(account.getPassword()) ? TelegramStatus.AVAILABLE : TelegramStatus.PASSWORD_REQUIRED;
    }

    public enum TelegramStatus { AVAILABLE, LINKED, VERIFY_EMAIL, PASSWORD_REQUIRED, BOT_UNAVAILABLE }

    public record EmailAddress(String address, boolean verified) { }

    public record Profile(String displayName, String username, List<EmailAddress> emails,
                          TelegramStatus telegramStatus, List<TelegramAccount> telegramAccounts) { }

    public record TelegramAccount(String id, String displayName, String username, String sharedPhoneNumber, Instant verifiedAt) {
        @Override
        public String toString() {
            return "TelegramAccount[verifiedAt=" + verifiedAt + "]";
        }
    }

    public enum BindingOutcome { ISSUED, INCORRECT_PASSWORD, THROTTLED, UNAVAILABLE }

    public record BindingResult(BindingOutcome outcome, URI uri, Instant expiresAt) {
        private static BindingResult failure(BindingOutcome outcome) {
            return new BindingResult(outcome, null, null);
        }

        @Override
        public String toString() {
            return "BindingResult[outcome=" + outcome + ", expiresAt=" + expiresAt + "]";
        }
    }
}
