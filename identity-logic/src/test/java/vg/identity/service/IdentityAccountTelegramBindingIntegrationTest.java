package vg.identity.service;

import org.assertj.core.data.TemporalUnitWithinOffset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import vg.identity.BaseIntegrationTest;
import vg.identity.entity.IdentityActionTokenEntity;
import vg.identity.entity.IdentityApplicationEntity;
import vg.identity.entity.IdentityPrincipalEntity;
import vg.identity.entity.IdentityUserChannelEntity;
import vg.identity.model.IdentityActionType;
import vg.identity.model.IdentityChannelType;
import vg.identity.model.UserProvisioningDetails;
import vg.identity.model.principal.IdentityInternalPrincipalStatus;
import vg.identity.model.principal.IdentityInternalPrincipalType;
import vg.identity.model.principal.IdentityInternalUser;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@TestPropertySource(properties = {"identity.telegram.bot.name=account_fixture_bot", "identity.action-token.expires-in=PT45M"})
class IdentityAccountTelegramBindingIntegrationTest extends BaseIntegrationTest {
    private static final String BOT_NAME = "account_fixture_bot";
    private static final String BOT_TOKEN = "fixture-bot-token";
    private static final String PASSWORD = "FixturePassword42";
    @Autowired private IdentityAccountService accounts;
    @Autowired private IdentityUserChannelService channelService;
    @Autowired private TelegramLoginService login;
    @Autowired private IdentityActionTokenProcessorService processor;
    @Autowired private EncryptionService encryption;
    @Autowired private PasswordEncoder passwords;
    private IdentityInternalUser user;

    @BeforeEach
    void setUp() {
        var workspace = createWorkspace();
        var uri = TelegramUriBuilder.botUri(BOT_NAME).toString();
        var bot = principalRepository.saveWithNewUniqueId(IdentityPrincipalEntity.builder().name(uri)
                .nameHash(encryption.hashPrincipalName(uri)).displayName("Binding fixture")
                .type(IdentityInternalPrincipalType.APPLICATION).status(IdentityInternalPrincipalStatus.ACTIVE).build(), uniqueIdService);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> entityManager.persist(IdentityApplicationEntity.builder()
                .uniqueId(bot.getUniqueId()).principal(entityManager.getReference(IdentityPrincipalEntity.class, bot.getUniqueId()))
                .workspace(workspace).payload("{\"token\":\"" + BOT_TOKEN + "\"}").build()));
        user = newUser("owner@example.test");
        signIn(user);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void readProfileAndRequestTelegramBinding_whenPrincipalIsNotAnIdentityUser_denyAccess() {
        assertThat(accounts.readProfile().emails()).containsExactly(new IdentityAccountService.EmailAddress("owner@example.test", true));
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                User.withUsername(user.getUsername()).password("unused").roles("OWNER").build(), null, List.of()));

        assertThatThrownBy(accounts::readProfile).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> accounts.requestTelegramBinding(PASSWORD)).isInstanceOf(AccessDeniedException.class);
        assertThat(actionTokenRepository.count()).isZero();
    }

    @Test
    void readProfile_whenTwoAccountsHaveTelegramChannels_returnsOnlySignedInAccountsDetails() throws Exception {
        var proof = signedProof(actionKey(issue()), 111);
        assertThat(login.login(proof, true).outcome()).isEqualTo(TelegramLoginService.Result.Outcome.AUTHENTICATED);
        assertThat(channelService.recordTelegramPhone(111, "+12025550147")).isTrue();
        var other = newUser("other@example.test");
        var otherEntity = userRepository.findById(other.getUniqueId()).orElseThrow();
        Map.of("112", "unreadable legacy metadata", "113", "null").forEach((id, payload) ->
                channelRepository.saveWithNewUniqueId(IdentityUserChannelEntity.builder()
                        .identityUser(otherEntity).channelType(IdentityChannelType.TELEGRAM_USER).channelUserId(id)
                        .channelUserIdHash(encryption.hashCaseSensitive(id)).payload(payload).build(), uniqueIdService));

        signIn(user);
        assertThat(accounts.readProfile().telegramAccounts()).singleElement().satisfies(telegram -> {
            assertThat(telegram.id()).isEqualTo("111");
            assertThat(telegram.displayName()).isEqualTo("Fixture");
            assertThat(telegram.username()).isEqualTo("fixture_user");
            assertThat(telegram.sharedPhoneNumber()).isEqualTo("+12025550147");
            assertThat(telegram.verifiedAt()).isNotNull();
        });

        signIn(other);
        var profile = accounts.readProfile();
        assertThat(profile.telegramStatus()).isEqualTo(IdentityAccountService.TelegramStatus.LINKED);
        assertThat(profile.telegramAccounts()).containsExactly(
                new IdentityAccountService.TelegramAccount("112", null, null, null, null),
                new IdentityAccountService.TelegramAccount("113", null, null, null, null));
    }

    @Test
    void login_whenBindingLinkIsReplacedOrReplayed_rejectsIt() throws Exception {
        var first = issue();
        var latest = issue();
        var oldProof = signedProof(actionKey(first), 101);
        var newProof = signedProof(actionKey(latest), 102);

        assertThat(latest).isNotEqualTo(first);
        assertThat(actionTokenRepository.count()).isEqualTo(1);
        assertThat(login.login(oldProof, true).outcome()).isEqualTo(TelegramLoginService.Result.Outcome.FAILED);
        assertThat(login.login(newProof, false).outcome()).isEqualTo(TelegramLoginService.Result.Outcome.CONSENT_REQUIRED);
        assertThat(actionTokenRepository.count()).isEqualTo(1);
        assertThat(login.login(newProof, true).outcome()).isEqualTo(TelegramLoginService.Result.Outcome.AUTHENTICATED);
        assertThat(login.login(newProof, true).outcome()).isEqualTo(TelegramLoginService.Result.Outcome.FAILED);
        assertThat(accounts.readProfile().telegramStatus()).isEqualTo(IdentityAccountService.TelegramStatus.LINKED);
        assertThat(accounts.requestTelegramBinding(PASSWORD).outcome()).isEqualTo(IdentityAccountService.BindingOutcome.UNAVAILABLE);
        assertThat(actionTokenRepository.count()).isZero();
    }

    @Test
    void login_whenPasswordChangedAfterLinkIssuance_rejectsTheOutstandingLink() throws Exception {
        var link = issue();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> userRepository.findById(user.getUniqueId())
                .orElseThrow().setPassword(passwords.encode("NewFixturePassword42")));

        assertThat(login.login(signedProof(actionKey(link), 103), true).outcome()).isEqualTo(TelegramLoginService.Result.Outcome.FAILED);
        assertThat(accounts.readProfile().telegramStatus()).isEqualTo(IdentityAccountService.TelegramStatus.AVAILABLE);
    }

    @Test
    void login_whenTelegramChannelBelongsToAnotherAccount_refusesAttachment() throws Exception {
        var link = issue();
        var other = newUser("other@example.test");
        signIn(other);
        var otherLink = issue();
        assertThat(login.login(signedProof(actionKey(otherLink), 104), true).outcome())
                .isEqualTo(TelegramLoginService.Result.Outcome.AUTHENTICATED);
        signIn(user);

        assertThat(login.login(signedProof(actionKey(link), 104), true).outcome()).isEqualTo(TelegramLoginService.Result.Outcome.FAILED);
        assertThat(accounts.readProfile().telegramStatus()).isEqualTo(IdentityAccountService.TelegramStatus.AVAILABLE);
        assertThat(actionTokenRepository.count()).isEqualTo(1);
    }

    @Test
    void login_whenTwoRequestsRedeemTheSameLinkConcurrently_commitsOnlyOneAttachment() throws Exception {
        var key = actionKey(issue());
        var first = signedProof(key, 105);
        var second = signedProof(key, 106);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstResult = executor.submit(() -> redeemWhenReady(first, ready, start));
            var secondResult = executor.submit(() -> redeemWhenReady(second, ready, start));
            try {
                assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            } finally {
                start.countDown();
            }
            assertThat(List.of(firstResult.get(20, TimeUnit.SECONDS), secondResult.get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(TelegramLoginService.Result.Outcome.AUTHENTICATED, TelegramLoginService.Result.Outcome.FAILED);
        }
        assertThat(channelRepository.findByIdentityUser_UniqueId(user.getUniqueId().getLongValue()))
                .filteredOn(channel -> channel.getChannelType() == IdentityChannelType.TELEGRAM_USER).hasSize(1);
        assertThat(actionTokenRepository.count()).isZero();
    }

    @Test
    void confirmEmail_whenAccountAlreadyExists_issuesRedeemableTelegramLinkWithConfiguredLifetime() throws Exception {
        var email = channelRepository.findByIdentityUser_UniqueId(user.getUniqueId().getLongValue()).getFirst();
        var confirmation = issueEmailConfirmation(email);
        var result = processor.confirmEmail(confirmation.key());

        assertThat(result.success()).isTrue();
        var token = actionTokenRepository.findAll().getFirst();
        assertThat(token.getActionType()).isEqualTo(IdentityActionType.BIND_TELEGRAM);
        assertThat(token.getExpireAt()).isCloseTo(clock.instant().plusSeconds(2700), new TemporalUnitWithinOffset(1, ChronoUnit.SECONDS));
        assertThat(token.getPayload()).doesNotContain("userVersion");
        assertThat(login.login(signedProof(actionKey(result.bindTelegramUrl()), 107), false).outcome())
                .isEqualTo(TelegramLoginService.Result.Outcome.AUTHENTICATED);
    }

    @Test
    void confirmEmail_whenSameAccountRequestsTelegramBindingConcurrently_bothTransactionsCommit() throws Exception {
        var address = "secondary-address@example.com";
        var email = channelRepository.saveWithNewUniqueId(IdentityUserChannelEntity.builder()
                .identityUser(userRepository.findById(user.getUniqueId()).orElseThrow())
                .channelType(IdentityChannelType.EMAIL).channelUserId(address)
                .channelUserIdHash(encryption.hashCaseSensitive(address)).build(), uniqueIdService);
        var confirmation = issueEmailConfirmation(email);
        var locked = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var transactions = new TransactionTemplate(transactionManager);
        IdentityActionTokenProcessorService.ConfirmationResult verification;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var verifying = executor.submit(() -> transactions.execute(status -> {
                // Verification takes the token lock before it reaches the account.
                actionTokenRepository.findByIdForUpdate(confirmation.id()).orElseThrow();
                awaitStart(locked, start);
                return processor.confirmEmail(confirmation.key());
            }));
            var generating = executor.submit(() -> {
                signIn(user);
                try {
                    return transactions.execute(status -> {
                        // Link generation takes the account lock before replacing outstanding links.
                        userRepository.findByUniqueIdForUpdate(user.getUniqueId().getLongValue()).orElseThrow();
                        awaitStart(locked, start);
                        return accounts.requestTelegramBinding(PASSWORD);
                    });
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
            try {
                assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
            } finally {
                start.countDown();
            }
            verification = verifying.get(25, TimeUnit.SECONDS);
            assertThat(generating.get(25, TimeUnit.SECONDS).outcome()).isEqualTo(IdentityAccountService.BindingOutcome.ISSUED);
        }

        assertThat(verification.success()).isTrue();
        assertThat(channelRepository.findById(email.getUniqueId()).orElseThrow().getVerifiedAt()).isNotNull();
        assertThat(actionTokenRepository.findById(confirmation.id())).isEmpty();
        assertThat(actionTokenRepository.findAll()).extracting(IdentityActionTokenEntity::getActionType)
                .containsExactly(IdentityActionType.BIND_TELEGRAM);
        assertThat(login.login(signedProof(actionKey(verification.bindTelegramUrl()), 108), false).outcome())
                .isEqualTo(TelegramLoginService.Result.Outcome.AUTHENTICATED);
    }

    @Test
    void login_whenExistingUserConfirmsEmail_verifiesAddressAndLinksTelegram() throws Exception {
        var email = channelRepository.findByIdentityUser_UniqueId(user.getUniqueId().getLongValue()).getFirst();
        email.setVerifiedAt(null);
        channelRepository.saveAndFlush(email);
        var confirmation = issueEmailConfirmation(email);
        var proof = signedProof(confirmation.key(), 109);
        SecurityContextHolder.clearContext();

        assertThat(login.login(proof, false).outcome()).isEqualTo(TelegramLoginService.Result.Outcome.CONSENT_REQUIRED);
        assertThat(actionTokenRepository.findById(confirmation.id())).isPresent();

        var completion = login.login(proof, true);

        assertThat(completion.outcome()).isEqualTo(TelegramLoginService.Result.Outcome.AUTHENTICATED);
        assertThat(completion.user().getUniqueId()).isEqualTo(user.getUniqueId());
        assertThat(channelRepository.findById(email.getUniqueId()).orElseThrow().getVerifiedAt()).isNotNull();
        assertThat(actionTokenRepository.findById(confirmation.id())).isEmpty();
        signIn(user);
        assertThat(accounts.readProfile().telegramStatus()).isEqualTo(IdentityAccountService.TelegramStatus.LINKED);
    }

    @Test
    void login_whenPendingInviteeConfirmsEmailWithCredentials_provisionsUser() throws Exception {
        var address = "invitee@example.com";
        var email = channelRepository.saveWithNewUniqueId(IdentityUserChannelEntity.builder()
                .channelType(IdentityChannelType.EMAIL).channelUserId(address)
                .channelUserIdHash(encryption.hashCaseSensitive(address)).build(), uniqueIdService);
        var confirmation = issueEmailConfirmation(email);
        var proof = signedProof(confirmation.key(), 110);
        SecurityContextHolder.clearContext();

        assertThat(login.login(proof, false).outcome()).isEqualTo(TelegramLoginService.Result.Outcome.CONSENT_REQUIRED);
        assertThat(login.login(proof, true).outcome()).isEqualTo(TelegramLoginService.Result.Outcome.CREDENTIALS_REQUIRED);
        assertThat(channelRepository.findById(email.getUniqueId()).orElseThrow().getIdentityUser()).isNull();
        assertThat(actionTokenRepository.findById(confirmation.id())).isPresent();

        var completion = login.login(proof, true, new UserProvisioningDetails("Invitee", PASSWORD, true));

        assertThat(completion.outcome()).isEqualTo(TelegramLoginService.Result.Outcome.AUTHENTICATED);
        assertThat(completion.user().getUsername()).isEqualTo(address);
        assertThat(channelRepository.findById(email.getUniqueId()).orElseThrow().getVerifiedAt()).isNotNull();
        assertThat(actionTokenRepository.findById(confirmation.id())).isEmpty();
    }

    private TelegramLoginService.Result.Outcome redeemWhenReady(String proof, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Redemption did not start");
        return login.login(proof, true).outcome();
    }

    private static void awaitStart(CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        try {
            if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent operation did not start");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for the concurrent operation", interrupted);
        }
    }

    private EmailConfirmation issueEmailConfirmation(IdentityUserChannelEntity email) {
        var secret = OpaqueKey.newSecret();
        var account = email.getIdentityUser();
        var action = actionTokenRepository.save(IdentityActionTokenEntity.builder()
                .actionType(IdentityActionType.CONFIRM_EMAIL).identityUserChannel(email).secretHash(OpaqueKey.sha256(secret))
                .principalType(account == null ? null : IdentityInternalPrincipalType.USER)
                .principal(account == null ? null : account.getPrincipal())
                .createdAt(clock.instant()).expireAt(clock.instant().plusSeconds(600)).build());
        return new EmailConfirmation(action.getId(), OpaqueKey.format(action.getId().toString(), '_', secret));
    }

    private record EmailConfirmation(long id, String key) { }

    private IdentityInternalUser newUser(String email) {
        var account = createIdentityUser(email);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            var entity = userRepository.findById(account.getUniqueId()).orElseThrow();
            entity.setPassword(passwords.encode(PASSWORD));
            channelRepository.saveWithNewUniqueId(IdentityUserChannelEntity.builder().identityUser(entity)
                    .channelType(IdentityChannelType.EMAIL).channelUserId(email).channelUserIdHash(encryption.hashCaseSensitive(email))
                    .verifiedAt(clock.instant()).build(), uniqueIdService);
        });
        return account;
    }

    private URI issue() {
        var result = accounts.requestTelegramBinding(PASSWORD);
        assertThat(result.outcome()).isEqualTo(IdentityAccountService.BindingOutcome.ISSUED);
        return result.uri();
    }

    private static void signIn(IdentityInternalUser user) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, List.of()));
    }

    private static String actionKey(URI uri) {
        return uri.getQuery().substring("startapp=".length());
    }

    private static String signedProof(String actionKey, long telegramId) throws Exception {
        var fields = new TreeMap<>(Map.of("auth_date", Long.toString(clock.instant().getEpochSecond()),
                "start_param", actionKey, "user", "{\"id\":" + telegramId + ",\"first_name\":\"Fixture\",\"username\":\"fixture_user\"}"));
        var check = fields.entrySet().stream().map(entry -> entry.getKey() + "=" + entry.getValue()).collect(Collectors.joining("\n"));
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("WebAppData".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        var secret = mac.doFinal(BOT_TOKEN.getBytes(StandardCharsets.UTF_8));
        mac.init(new SecretKeySpec(secret, "HmacSHA256"));
        fields.put("hash", HexFormat.of().formatHex(mac.doFinal(check.getBytes(StandardCharsets.UTF_8))));
        return fields.entrySet().stream().map(entry -> entry.getKey() + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }
}
