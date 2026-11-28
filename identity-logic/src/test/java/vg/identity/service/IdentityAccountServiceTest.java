package vg.identity.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import vg.identity.entity.IdentityPrincipalEntity;
import vg.identity.entity.IdentityUserChannelEntity;
import vg.identity.entity.IdentityUserEntity;
import vg.identity.model.IdentityChannelType;
import vg.identity.model.TelegramUserPrincipal;
import vg.identity.model.application.TelegramBotWithUri;
import vg.identity.model.principal.IdentityInternalPrincipalStatus;
import vg.identity.model.principal.IdentityInternalPrincipalType;
import vg.identity.model.principal.IdentityInternalUser;
import vg.identity.repository.IdentityUserChannelRepository;
import vg.identity.repository.IdentityUserRepository;
import vg.unique.id.model.UniqueId;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IdentityAccountServiceTest {
    private static final long USER = 42L;
    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");
    @Mock private CurrentPrincipalService principals;
    @Mock private IdentityUserRepository users;
    @Mock private IdentityUserChannelRepository channels;
    @Mock private IdentityUserChannelService channelService;
    @Mock private PasswordEncoder passwords;
    @Mock private IdentityActionTokenService tokens;
    @Mock private TelegramBotWithUri bot;
    private IdentityAccountService service;
    private IdentityUserEntity account;

    @BeforeEach
    void setUp() {
        service = new IdentityAccountService(principals, users, channels, channelService, passwords, tokens, Clock.fixed(NOW, ZoneOffset.UTC));
        account = IdentityUserEntity.builder().uniqueId(USER).password("fixture-hash")
                .principal(IdentityPrincipalEntity.builder().type(IdentityInternalPrincipalType.USER)
                        .status(IdentityInternalPrincipalStatus.ACTIVE).name("account").displayName("Account Name").build())
                .build();
    }

    @Test
    void readProfileAndRequestTelegramBinding_whenPrincipalIsNotAnIdentityUser_denyWithoutLoadingAccount() {
        when(principals.findCurrentPrincipal()).thenReturn(User.withUsername("account").password("ignored").roles("OWNER").build());

        assertThatThrownBy(service::readProfile).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.requestTelegramBinding("ignored")).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(users, channels, channelService, passwords, tokens);
    }

    @Test
    void readProfileAndRequestTelegramBinding_whenAccountIsInactive_denyAccess() {
        signIn();
        account.getPrincipal().setStatus(IdentityInternalPrincipalStatus.VERIFICATION);
        when(users.findById(USER)).thenReturn(Optional.of(account));
        when(users.findByUniqueIdForUpdate(USER)).thenReturn(Optional.of(account));

        assertThatThrownBy(service::readProfile).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.requestTelegramBinding("ignored")).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(channels, channelService, passwords, tokens);
    }

    @ParameterizedTest
    @EnumSource(IdentityAccountService.TelegramStatus.class)
    void readProfile_whenAccountIsActive_showsOwnFieldsAndTelegramEligibility(IdentityAccountService.TelegramStatus expected) {
        signIn();
        when(users.findById(USER)).thenReturn(Optional.of(account));
        var email = email(expected != IdentityAccountService.TelegramStatus.VERIFY_EMAIL);
        var accountChannels = List.of(email);
        if (expected == IdentityAccountService.TelegramStatus.LINKED) {
            when(channelService.fromTelegramJson("private-payload")).thenReturn(Optional.empty());
            accountChannels = List.of(email, telegram("123", "private-payload"));
        }
        when(channels.findByIdentityUser_UniqueId(USER)).thenReturn(accountChannels);
        if (expected == IdentityAccountService.TelegramStatus.PASSWORD_REQUIRED) account.setPassword(null);
        if (expected == IdentityAccountService.TelegramStatus.AVAILABLE) when(tokens.configuredBindingBot()).thenReturn(bot);

        var profile = service.readProfile();

        assertThat(profile.displayName()).isEqualTo("Account Name");
        assertThat(profile.username()).isEqualTo("account");
        assertThat(profile.emails()).containsExactly(new IdentityAccountService.EmailAddress(email.getChannelUserId(), email.getVerifiedAt() != null));
        assertThat(profile.telegramStatus()).isEqualTo(expected);
        assertThat(profile.toString()).doesNotContain("fixture-hash", "123", "private-payload");
    }

    @Test
    void readProfile_whenTelegramMetadataMatchesChannel_returnsOnlyDisplayableFields() {
        signIn();
        when(users.findById(USER)).thenReturn(Optional.of(account));
        when(channels.findByIdentityUser_UniqueId(USER)).thenReturn(List.of(telegram("123", "matching-payload")));
        when(channelService.fromTelegramJson("matching-payload")).thenReturn(Optional.of(TelegramUserPrincipal.builder().id(123)
                .firstName("Avery").lastName("Example").username("avery").phoneNumber("+12025550147")
                .photoUrl("https://fixture.invalid/avatar").build()));

        var profile = service.readProfile();

        assertThat(profile.telegramStatus()).isEqualTo(IdentityAccountService.TelegramStatus.LINKED);
        assertThat(profile.telegramAccounts()).containsExactly(
                new IdentityAccountService.TelegramAccount("123", "Avery Example", "avery", "+12025550147", NOW));
        assertThat(profile.toString()).doesNotContain("Avery", "avery", "+12025550147", "matching-payload", "fixture.invalid");
        verifyNoInteractions(tokens);
    }

    @Test
    void readProfile_whenTelegramMetadataIsMissingOrMismatched_usesOnlyChannelFields() {
        signIn();
        when(users.findById(USER)).thenReturn(Optional.of(account));
        when(channels.findByIdentityUser_UniqueId(USER)).thenReturn(List.of(telegram("222", "mismatched"), telegram("111", null)));
        when(channelService.fromTelegramJson("mismatched")).thenReturn(Optional.of(TelegramUserPrincipal.builder().id(333)
                .username("different_user").phoneNumber("+12025550148").build()));
        when(channelService.fromTelegramJson(null)).thenReturn(Optional.empty());

        var profile = service.readProfile();

        assertThat(profile.telegramStatus()).isEqualTo(IdentityAccountService.TelegramStatus.LINKED);
        assertThat(profile.telegramAccounts()).containsExactly(
                new IdentityAccountService.TelegramAccount("111", null, null, null, NOW),
                new IdentityAccountService.TelegramAccount("222", null, null, null, NOW));
    }

    @Test
    void requestTelegramBinding_whenPasswordIsConfirmed_issuesLinkAndRedactsResult() {
        stubEligibleRequest();
        when(passwords.matches("wrong", "fixture-hash")).thenReturn(false);
        when(passwords.matches("correct", "fixture-hash")).thenReturn(true);
        var link = URI.create("https://t.me/fixture_bot?startapp=fixture-only");
        when(tokens.issueSelfServiceBindingLink(account, bot))
                .thenReturn(new IdentityActionTokenService.TelegramBindingLink(link, NOW.plusSeconds(600)));

        assertThat(service.requestTelegramBinding("wrong").outcome()).isEqualTo(IdentityAccountService.BindingOutcome.INCORRECT_PASSWORD);
        verify(tokens, never()).issueSelfServiceBindingLink(any(), any());
        var result = service.requestTelegramBinding("correct");

        assertThat(result.outcome()).isEqualTo(IdentityAccountService.BindingOutcome.ISSUED);
        assertThat(result.uri()).isEqualTo(link);
        assertThat(result.expiresAt()).isEqualTo(NOW.plusSeconds(600));
        assertThat(result.toString()).doesNotContain("fixture-only", "startapp");
    }

    @Test
    void requestTelegramBinding_whenAttemptLimitIsReached_throttlesBeforePasswordVerification() {
        stubEligibleRequest();
        for (int attempt = 0; attempt < 5; attempt++) {
            assertThat(service.requestTelegramBinding("wrong").outcome()).isEqualTo(IdentityAccountService.BindingOutcome.INCORRECT_PASSWORD);
        }

        assertThat(service.requestTelegramBinding("wrong").outcome()).isEqualTo(IdentityAccountService.BindingOutcome.THROTTLED);
        verify(passwords, times(5)).matches("wrong", "fixture-hash");
        verify(tokens, never()).issueSelfServiceBindingLink(any(), any());
    }

    @Test
    void requestTelegramBinding_whenVerifiedEmailIsMissing_deniesBeforePasswordVerification() {
        signIn();
        when(users.findByUniqueIdForUpdate(USER)).thenReturn(Optional.of(account));
        when(channels.findAccountChannelsForBinding(USER)).thenReturn(List.of(email(false)));

        assertThat(service.requestTelegramBinding("correct").outcome()).isEqualTo(IdentityAccountService.BindingOutcome.UNAVAILABLE);
        verifyNoInteractions(passwords, tokens);
    }

    private void signIn() {
        when(principals.findCurrentPrincipal()).thenReturn(IdentityInternalUser.builder().uniqueId(new UniqueId(USER)).build());
    }

    private void stubEligibleRequest() {
        signIn();
        when(users.findByUniqueIdForUpdate(USER)).thenReturn(Optional.of(account));
        when(channels.findAccountChannelsForBinding(USER)).thenReturn(List.of(email(true)));
        when(tokens.configuredBindingBot()).thenReturn(bot);
    }

    private static IdentityUserChannelEntity email(boolean verified) {
        return IdentityUserChannelEntity.builder().channelType(IdentityChannelType.EMAIL).channelUserId("own@example.test")
                .verifiedAt(verified ? NOW : null).build();
    }

    private static IdentityUserChannelEntity telegram(String id, String payload) {
        return IdentityUserChannelEntity.builder().channelType(IdentityChannelType.TELEGRAM_USER).channelUserId(id)
                .payload(payload).verifiedAt(NOW).build();
    }
}
