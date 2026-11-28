package vg.identity.frontend.vaadin.auth;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.browserless.SpringSecurityContextHandler;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.DescriptionList;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.sidenav.SideNavItem;
import com.vaadin.flow.component.textfield.PasswordField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import vg.identity.frontend.vaadin.About;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import vg.identity.model.principal.IdentityInternalUser;
import vg.identity.service.IdentityAccountService;
import vg.unique.id.model.UniqueId;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:fe-account-profile-test;DB_CLOSE_DELAY=-1;MODE=MySQL;DATABASE_TO_LOWER=TRUE")
@ActiveProfiles("test")
class AccountProfileViewTest extends SpringBrowserlessTest {
    private static final Instant VERIFIED_AT = Instant.parse("2026-11-28T10:00:00Z");
    @MockitoBean private IdentityAccountService accounts;
    @Autowired private LocalizationService localization;

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void openProfile_whenVisitorIsAnonymous_deniesNavigationAndOmitsDrawerEntry() {
        new SpringSecurityContextHandler().setupAuthentication(null);
        UI.getCurrent().navigate("profile");
        assertThat(getCurrentView()).isInstanceOf(LoginView.class);
        verifyNoInteractions(accounts);
    }

    @Test
    void renderDrawer_whenPrincipalIsNotAnIdentityAccount_omitsProfileEntry() {
        var security = new SpringSecurityContextHandler();
        security.setupAuthentication(security.createCredentials("fixture", "USER"));
        navigate("about", About.class);

        assertThat(find(SideNavItem.class).all()).noneMatch(item -> "profile".equals(item.getPath()));
        verifyNoInteractions(accounts);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void linkTelegram_whenSignedInUserRetriesPasswordAndRefreshes_showsLinkedStatus(String language) {
        signIn();
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(accounts.readProfile()).thenReturn(profile(IdentityAccountService.TelegramStatus.AVAILABLE),
                profile(IdentityAccountService.TelegramStatus.LINKED,
                        new IdentityAccountService.TelegramAccount("123456789", "Fixture Telegram", "fixture_user", "+12025550147", VERIFIED_AT)));
        var link = URI.create("https://t.me/profile_fixture_bot?startapp=fixture-only");
        when(accounts.requestTelegramBinding("wrong")).thenReturn(new IdentityAccountService.BindingResult(
                IdentityAccountService.BindingOutcome.INCORRECT_PASSWORD, null, null));
        when(accounts.requestTelegramBinding("correct")).thenReturn(new IdentityAccountService.BindingResult(
                IdentityAccountService.BindingOutcome.ISSUED, link, Instant.parse("2026-11-28T10:10:00Z")));

        var view = navigate("profile", AccountProfileView.class);

        assertThat(find(SideNavItem.class).all()).extracting(SideNavItem::getPath).containsExactly("profile", "about");
        assertThat(find(H1.class).single().getText()).isEqualTo(localization.i18n("profile.title"));
        assertThat(find(H2.class, view).all()).extracting(H2::getText).contains("Fixture User");
        assertThat(find(Span.class, find(ListItem.class, view).single()).all()).extracting(Span::getText)
                .containsExactly("fixture@example.test", localization.i18n("profile.verified"));
        test(button("profile.link")).click();
        var dialog = find(Dialog.class).single();
        var password = find(PasswordField.class, dialog).single();
        var generate = button("profile.generate");
        password.setValue("wrong");
        test(generate).click();

        assertThat(password.getValue()).isEmpty();
        assertThat(password.getErrorMessage()).isEqualTo(localization.i18n("profile.incorrectPassword"));
        assertThat(dialog.isOpened()).isTrue();
        assertThat(find(Anchor.class, view).all()).isEmpty();
        password.setValue("correct");
        test(generate).click();

        assertThat(password.getValue()).isEmpty();
        assertThat(dialog.isOpened()).isFalse();
        assertThat(find(Anchor.class, view).single().getHref()).isEqualTo(link.toString());
        assertThat(button("profile.copyLink").isEnabled()).isTrue();

        test(button("ui.refresh")).click();

        assertThat(find(Anchor.class, view).all()).isEmpty();
        assertThat(find(Span.class, view).all()).extracting(Span::getText).contains(localization.i18n("profile.linked"));
        assertThat(find(DescriptionList.Term.class, view).all()).extracting(DescriptionList.Term::getText)
                .containsExactly(localization.i18n("profile.telegramName"), localization.i18n("profile.telegramUsername"),
                        localization.i18n("profile.telegramId"), localization.i18n("profile.telegramPhone"), localization.i18n("profile.telegramVerifiedAt"));
        assertThat(find(DescriptionList.Description.class, view).all()).extracting(DescriptionList.Description::getText)
                .containsExactly("Fixture Telegram", "@fixture_user", "123456789", "+12025550147", localization.formatDateTime(VERIFIED_AT));
        assertThat(find(Button.class, view).all()).noneMatch(candidate -> candidate.getText().equals(localization.i18n("profile.link")));
    }

    @Test
    void refreshProfile_whenLinkedMetadataIsPartial_showsKnownFieldsAndClearsThemOnAccessLoss() {
        signIn();
        when(accounts.readProfile()).thenReturn(profile(IdentityAccountService.TelegramStatus.LINKED,
                        new IdentityAccountService.TelegramAccount("234567891", null, null, null, null)))
                .thenThrow(new AccessDeniedException("private diagnostic"));

        var view = navigate("profile", AccountProfileView.class);

        assertThat(find(DescriptionList.Term.class, view).single().getText()).isEqualTo(localization.i18n("profile.telegramId"));
        assertThat(find(DescriptionList.Description.class, view).single().getText()).isEqualTo("234567891");

        test(button("ui.refresh")).click();

        assertThat(find(DescriptionList.class, view).all()).isEmpty();
        assertThat(find(H2.class, view).all()).isEmpty();
        assertThat(find(UiFeedback.class, view).single().getText()).isEqualTo(localization.i18n("ui.denied"));
    }

    @Test
    void refreshProfile_whenLinkDialogWasCancelledAndAccessIsDenied_clearsDataWithoutIssuingLink() {
        signIn();
        when(accounts.readProfile()).thenReturn(profile(IdentityAccountService.TelegramStatus.AVAILABLE))
                .thenThrow(new AccessDeniedException("private diagnostic"));
        var view = navigate("profile", AccountProfileView.class);
        test(button("profile.link")).click();
        var password = find(PasswordField.class).single();
        password.setValue("typed but cancelled");
        test(button("Cancel")).click();
        assertThat(password.getValue()).isEmpty();
        verify(accounts, never()).requestTelegramBinding(anyString());

        test(button("ui.refresh")).click();

        assertThat(find(ListItem.class, view).all()).isEmpty();
        assertThat(find(UiFeedback.class, view).single().getText()).isEqualTo(localization.i18n("ui.denied"));
    }

    private Button button(String key) {
        return find(Button.class).all().stream().filter(button -> button.getText().equals(localization.i18n(key)))
                .findFirst().orElseThrow();
    }

    private static void signIn() {
        var user = IdentityInternalUser.builder().uniqueId(new UniqueId(42L)).username("fixture")
                .authorities(List.of()).build();
        new SpringSecurityContextHandler().setupAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, List.of()));
    }

    private static IdentityAccountService.Profile profile(IdentityAccountService.TelegramStatus status,
                                                           IdentityAccountService.TelegramAccount... telegram) {
        return new IdentityAccountService.Profile("Fixture User", "fixture",
                List.of(new IdentityAccountService.EmailAddress("fixture@example.test", true)), status, List.of(telegram));
    }
}
