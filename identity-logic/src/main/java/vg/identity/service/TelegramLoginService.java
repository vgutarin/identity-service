package vg.identity.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import vg.identity.audit.TelegramAuthenticationAuditor;
import vg.identity.entity.IdentityUserEntity;
import vg.identity.model.IdentityAction;
import vg.identity.model.principal.IdentityInternalUser;
import vg.identity.model.UserProvisioningDetails;
import vg.identity.model.application.TelegramBot;
import vg.identity.repository.IdentityUserChannelRepository;
import vg.identity.repository.IdentityUserRepository;
import vg.unique.id.model.UniqueId;

import java.time.Clock;

/**
 * Drives the preliminary Telegram authentication flow used by the {@code verify/telegram} mini-app view.
 * <p>
 * Two entry paths are supported, distinguished by the presence of a Telegram {@code start_param} that carries
 * an {@link IdentityAction} id:
 * <ul>
 *     <li><b>Action based</b> — the {@code start_param} references a {@code CONFIRM_EMAIL} or
 *     {@code BIND_TELEGRAM} action. Personal-data consent is enforced first; a {@code CONFIRM_EMAIL} action
 *     both verifies the email and binds the Telegram channel, a {@code BIND_TELEGRAM} action only binds it.
 *     On success the action is consumed and the owning user is returned for authentication.</li>
 *     <li><b>Plain login</b> — no {@code start_param}. The Telegram identity is validated with the bot
 *     configured via {@code identity.telegram.bot.name}; if it is already bound to a user that user is
 *     returned for authentication, otherwise a greeting is returned.</li>
 * </ul>
 * All error paths return {@link Result#failed()} so the caller can render a single neutral message.
 */
@Slf4j
@Service
public class TelegramLoginService {

    private final IdentityActionTokenService actionTokenService;
    private final IdentityActionTokenProcessorService actionTokenProcessorService;
    private final TelegramAuthenticationService telegramAuthenticationService;
    private final TelegramBotLookupService telegramBotLookupService;
    private final IdentityUserChannelService channelService;
    private final IdentityUserService userService;
    private final IdentityUserAuthorityService authorityService;
    private final IdentityUserRepository userRepository;
    private final IdentityUserChannelRepository channelRepository;
    private final IdentityApplicationUserService applicationUserService;
    private final TelegramAuthenticationAuditor audit;
    private final String telegramBotName;
    private final Clock clock;

    public TelegramLoginService(
            IdentityActionTokenService actionTokenService,
            IdentityActionTokenProcessorService actionTokenProcessorService,
            TelegramAuthenticationService telegramAuthenticationService,
            TelegramBotLookupService telegramBotLookupService,
            IdentityUserChannelService channelService,
            IdentityUserService userService,
            IdentityUserAuthorityService authorityService,
            IdentityUserRepository userRepository,
            IdentityUserChannelRepository channelRepository,
            IdentityApplicationUserService applicationUserService,
            TelegramAuthenticationAuditor audit,
            @Value("${identity.telegram.bot.name:}") String telegramBotName,
            Clock clock
    ) {
        this.actionTokenService = actionTokenService;
        this.actionTokenProcessorService = actionTokenProcessorService;
        this.telegramAuthenticationService = telegramAuthenticationService;
        this.telegramBotLookupService = telegramBotLookupService;
        this.channelService = channelService;
        this.userService = userService;
        this.authorityService = authorityService;
        this.userRepository = userRepository;
        this.channelRepository = channelRepository;
        this.applicationUserService = applicationUserService;
        this.audit = audit;
        this.telegramBotName = telegramBotName;
        this.clock = clock;
    }

    /**
     * Runs the Telegram login flow for the given Telegram Mini App {@code initData}.
     *
     * @param initData        the raw {@code Telegram.WebApp.initData} string
     * @param consentGranted  {@code true} when the user has just accepted the personal-data consent in the UI;
     *                        it lets a flow that previously returned {@link Result.Outcome#CONSENT_REQUIRED}
     *                        proceed
     */
    @Transactional
    public Result login(String initData, boolean consentGranted) {
        return login(initData, consentGranted, null);
    }

    /**
     * Runs the flow with an optional provisioning payload. The payload is consumed only by the confirm-email
     * path when a brand-new user is provisioned; all other paths ignore it.
     */
    @Transactional
    public Result login(String initData, boolean consentGranted, UserProvisioningDetails provisioning) {
        var actionKey = findActionKey(initData);
        if (actionKey != null) {
            return handleAction(actionKey, initData, consentGranted, provisioning);
        }
        return handleGreetingOrLogin(initData);
    }

    private Result handleAction(
            String actionKey,
            String initData,
            boolean consentGranted,
            UserProvisioningDetails provisioning
    ) {
        var confirmEmailInfo = actionTokenService.findConfirmEmailActionInfo(actionKey);
        if (confirmEmailInfo != null) {
            return handleConfirmEmail(confirmEmailInfo, initData, consentGranted, provisioning);
        }

        var bindInfo = actionTokenService.findBindTelegramActionInfo(actionKey);
        if (bindInfo != null) {
            return handleBindTelegram(actionKey, bindInfo, initData, consentGranted);
        }

        log.warn("No Telegram action found");
        return Result.failed();
    }

    private Result handleConfirmEmail(
            IdentityAction.ConfirmEmailInfo info,
            String initData,
            boolean consentGranted,
            UserProvisioningDetails provisioning
    ) {
        if (!info.personalInformationConsentGiven() && !consentGranted) {
            return Result.consentRequired();
        }

        var bot = configuredBot();
        if (bot == null) {
            return Result.failed();
        }

        var telegramUser = telegramAuthenticationService.parseUser(bot, initData).orElse(null);
        if (telegramUser == null) {
            log.warn("Telegram init data is invalid for confirm-email action");
            return Result.failed();
        }

        IdentityUserEntity user;
        try {
            user = actionTokenProcessorService.confirmEmailWithTelegram(info.actionKey(), telegramUser, provisioning);
        } catch (IdentityActionTokenProcessorService.TelegramChannelConflictException e) {
            log.warn("Telegram bind conflicted for confirm-email action");
            return Result.failed();
        } catch (IdentityActionTokenProcessorService.CredentialsRequiredException e) {
            return Result.credentialsRequired(telegramUser.displayName());
        }
        if (user == null) {
            log.warn("Confirm-email action cannot resolve a single user");
            return Result.failed();
        }

        return Result.authenticated(toAuthenticatedUser(bot, user));
    }

    private Result handleBindTelegram(String actionKey, IdentityAction.BindTelegramInfo info, String initData, boolean consentGranted) {
        var telegramUser = telegramAuthenticationService.parseUser(info.telegramBot(), initData).orElse(null);
        if (telegramUser == null) {
            log.warn("Telegram init data is invalid for bind-telegram action {}", info.tokenId());
            return Result.failed();
        }

        var userId = info.principal().getUniqueId();
        var user = userRepository.findByUniqueIdForUpdate(userId).filter(IdentityAccountService::activeHuman).orElse(null);
        if (user == null || actionTokenService.findBindTelegramActionForUpdate(actionKey, userId) == null) {
            return Result.failed();
        }

        var channels = channelRepository.findAccountChannelsForBinding(userId);
        if (IdentityAccountService.telegramLinked(channels) || (info.userVersion() != null
                && (user.getVersion() != info.userVersion()
                || IdentityAccountService.localBindingStatus(user, channels) != IdentityAccountService.TelegramStatus.AVAILABLE))) {
            return Result.failed();
        }
        if (user.getConsentToKeepPersonalDataAt() == null && !consentGranted) {
            return Result.consentRequired();
        }

        var bindResult = channelService.bindTelegramUser(telegramUser, user);
        if (bindResult != IdentityUserChannelService.TelegramBindResult.SUCCESS) {
            log.warn("Telegram bind failed with {} for bind-telegram action {}", bindResult, info.tokenId());
            return Result.failed();
        }

        if (user.getConsentToKeepPersonalDataAt() == null) {
            user.setConsentToKeepPersonalDataAt(clock.instant());
            userRepository.save(user);
        }
        actionTokenProcessorService.consumeAction(info.tokenId());
        audit.bindingCompletedAfterCommit(info.telegramBot().applicationId(), new UniqueId(userId));

        return Result.authenticated(toAuthenticatedUser(info.telegramBot(), user));
    }

    private Result handleGreetingOrLogin(String initData) {
        var bot = configuredBot();
        if (bot == null) {
            return Result.failed();
        }

        var telegramUser = telegramAuthenticationService.parseUser(bot, initData).orElse(null);
        if (telegramUser == null) {
            log.warn("Telegram init data is invalid for the configured bot");
            return Result.failed();
        }

        var user = channelService.findUserByTelegramId(telegramUser.id());
        if (user != null) {
            return Result.authenticated(toAuthenticatedUser(bot, user));
        }

        return Result.greeting(telegramUser.displayName());
    }

    private TelegramBot configuredBot() {
        if (!StringUtils.hasText(telegramBotName)) {
            log.warn("Telegram bot name is not configured (identity.telegram.bot.name)");
            return null;
        }

        var bot = telegramBotLookupService.findTelegramBotByUsername(telegramBotName);
        if (bot == null) {
            log.warn("Telegram bot application is not found by configured name {}", telegramBotName);
            return null;
        }
        return bot.bot();
    }

    private IdentityInternalUser toAuthenticatedUser(TelegramBot bot, IdentityUserEntity entity) {
        var user = userService.toModel(entity);
        authorityService.loadAuthorities(user);
        applicationUserService.recordAuthentication(bot.applicationId(), entity.getUniqueId());
        return user;
    }

    private String findActionKey(String initData) {
        return telegramAuthenticationService.findStartParam(initData);
    }

    public record Result(Outcome outcome, IdentityInternalUser user, String greetingName, String suggestedDisplayName) {

        public enum Outcome {
            AUTHENTICATED,
            GREETING,
            CONSENT_REQUIRED,
            CREDENTIALS_REQUIRED,
            FAILED
        }

        static Result authenticated(IdentityInternalUser user) {
            return new Result(Outcome.AUTHENTICATED, user, null, null);
        }

        static Result greeting(String greetingName) {
            return new Result(Outcome.GREETING, null, greetingName, null);
        }

        static Result consentRequired() {
            return new Result(Outcome.CONSENT_REQUIRED, null, null, null);
        }

        static Result credentialsRequired(String suggestedDisplayName) {
            return new Result(Outcome.CREDENTIALS_REQUIRED, null, null, suggestedDisplayName);
        }

        static Result failed() {
            return new Result(Outcome.FAILED, null, null, null);
        }
    }
}
