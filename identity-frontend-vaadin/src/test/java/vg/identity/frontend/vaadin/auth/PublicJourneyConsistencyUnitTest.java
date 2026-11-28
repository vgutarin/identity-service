package vg.identity.frontend.vaadin.auth;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.AbstractField;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.RouteParameters;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vg.identity.frontend.vaadin.admin.IdentityApplicationDetails;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.service.VaadinAuthenticationService;
import vg.identity.frontend.vaadin.ui.CredentialsForm;
import vg.identity.model.IdentityAction;
import vg.identity.service.IdentityActionTokenProcessorService;
import vg.identity.service.IdentityActionTokenService;
import vg.identity.service.TelegramLoginService;
import vg.unique.id.model.UniqueId;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@ViewPackages(classes = {IdentityApplicationDetails.class, LoginView.class})
class PublicJourneyConsistencyUnitTest extends BrowserlessTest {
    @Mock private LocalizationService localization;
    @Mock private IdentityActionTokenService tokens;
    @Mock private IdentityActionTokenProcessorService processor;
    @Mock private TelegramLoginService telegram;
    @Mock private VaadinAuthenticationService authentication;

    @BeforeEach
    void translations() {
        lenient().when(localization.i18n(anyString())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void renderLogin_whenPasswordFieldIsShown_localizesNativeValidationAndRevealWithoutChangingSubmission() {
        UI.getCurrent().add(new LoginView(localization));
        var login = find(com.vaadin.flow.component.login.LoginForm.class).single();

        var i18n = (tools.jackson.databind.JsonNode) login.getElement().getPropertyRaw("i18n");
        assertThat(i18n.path("errorMessage").path("username").asText()).isEqualTo("login.error.usernameRequired");
        assertThat(i18n.path("errorMessage").path("password").asText()).isEqualTo("login.error.passwordRequired");
        assertThat(login.getAction()).isEqualTo("login");
        assertThat(login.isEnabled()).isTrue();
        UI.getCurrent().getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation ->
                assertThat(invocation.getInvocation().getParameters())
                        .contains(login.getElement(), "ui.password.reveal"));
        verifyNoInteractions(tokens, authentication);
    }

    @Test
    void beforeEnter_whenLoginLocaleChanges_refreshesNativeTranslations() {
        var view = new LoginView(localization);
        UI.getCurrent().add(view);
        when(localization.i18n("login.error.usernameRequired")).thenReturn("Selected-language username error");
        when(localization.i18n("login.error.passwordRequired")).thenReturn("Selected-language password error");
        var event = mock(BeforeEnterEvent.class);
        when(event.getLocation()).thenReturn(new com.vaadin.flow.router.Location("login"));

        view.beforeEnter(event);

        var login = find(com.vaadin.flow.component.login.LoginForm.class).single();
        var i18n = (tools.jackson.databind.JsonNode) login.getElement().getPropertyRaw("i18n");
        assertThat(i18n.path("errorMessage").path("username").asText()).isEqualTo("Selected-language username error");
        assertThat(i18n.path("errorMessage").path("password").asText()).isEqualTo("Selected-language password error");
        assertThat(login.getAction()).isEqualTo("login");
        verifyNoInteractions(tokens, authentication);
    }

    @Test
    void changeEmailConsent_whenClientChecksConsent_advancesToCredentialsWithoutProvisioning() {
        openEmailConsent();
        var consent = find(Checkbox.class).single();
        consent.setValue(true);
        assertThat(find(CredentialsForm.class).exists()).isFalse();
        consent.setValue(false);
        clientCheck(consent);
        assertThat(find(CredentialsForm.class).exists()).isTrue();
        verifyNoInteractions(processor);
    }

    @Test
    void provisionUser_whenEmailProvisioningFails_retainsDraftAndFocusesCompletionOnRetry() {
        openEmailConsent();
        clientCheck(find(Checkbox.class).single());
        when(localization.i18n(any(Exception.class))).thenReturn("Safe failure");
        var submissions = new java.util.ArrayList<vg.identity.model.UserProvisioningDetails>();
        when(processor.confirmEmail(eq("fixture-action"), any())).thenAnswer(call -> {
            submissions.add(call.getArgument(1));
            if (submissions.size() == 1) throw new IllegalStateException("private response");
            return new IdentityActionTokenProcessorService.ConfirmationResult(true,
                    java.net.URI.create("https://example.invalid/bind"));
        });
        find(PasswordField.class).all().forEach(field -> field.setValue("Fixture-Strong-Password-123!"));
        test(find(Button.class).single()).click();
        assertThat(find(CredentialsForm.class).exists()).isTrue();
        assertThat(find(Button.class).single().isEnabled()).isTrue();
        assertThat(find(Span.class).all()).anyMatch(span -> span.getText().equals("Safe failure")
                && "alert".equals(span.getElement().getAttribute("role")));
        assertThat(submissions).hasSize(1);

        var ui = UI.getCurrent();
        ui.getInternals().dumpPendingJavaScriptInvocations();
        test(find(Button.class).single()).click();

        assertThat(find(CredentialsForm.class).exists()).isFalse();
        var completion = find(Span.class).all().stream()
                .filter(span -> span.getText().equals("email.verification.success")).findFirst().orElseThrow();
        assertThat(completion.getElement().getAttribute("role")).isEqualTo("status");
        assertThat(completion.getElement().getAttribute("tabindex")).isEqualTo("-1");
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(completion.getElement());
        });
        assertThat(find(com.vaadin.flow.component.html.Anchor.class).single().getHref())
                .isEqualTo("https://example.invalid/bind");
        assertThat(submissions).hasSize(2).allMatch(details ->
                details.consentGranted() && details.displayName().equals("Fixture"));
    }

    @Test
    void beforeEnter_whenConfirmingEmailForAnExistingAccount_showsTelegramLink() {
        var view = new IdentityUserEmailVerificationView(tokens, processor, localization);
        UI.getCurrent().add(view);
        var event = mock(BeforeEnterEvent.class);
        when(event.getRouteParameters()).thenReturn(new RouteParameters("id", "fixture-action"));
        when(tokens.findConfirmEmailActionInfo("fixture-action")).thenReturn(IdentityAction.ConfirmEmailInfo.builder()
                .actionKey("fixture-action").personalInformationConsentGiven(true)
                .userUniqueId(new UniqueId(17L)).build());
        var expected = URI.create("https://example.invalid/bind");
        when(processor.confirmEmail("fixture-action")).thenReturn(
                new IdentityActionTokenProcessorService.ConfirmationResult(true, expected));

        view.beforeEnter(event);

        assertThat(find(Span.class).all()).anyMatch(span -> span.getText().equals("email.verification.success"));
        var link = find(Anchor.class).single();
        assertThat(link.getText()).isEqualTo("email.verification.telegram.bind.link");
        assertThat(link.getHref()).isEqualTo(expected.toString());
        assertThat(link.getElement().getAttribute("target")).isEqualTo("_blank");
    }

    @Test
    void changeTelegramConsent_whenProgrammaticAndClientEventsOccur_advancesOnlyOnPositiveClientInput() {
        var needsConsent = mock(TelegramLoginService.Result.class);
        when(needsConsent.outcome()).thenReturn(TelegramLoginService.Result.Outcome.CONSENT_REQUIRED);
        var needsCredentials = mock(TelegramLoginService.Result.class);
        when(needsCredentials.outcome()).thenReturn(TelegramLoginService.Result.Outcome.CREDENTIALS_REQUIRED);
        when(needsCredentials.suggestedDisplayName()).thenReturn("Fixture");
        when(telegram.login("fixture-init-data", false, null)).thenReturn(needsConsent);
        when(telegram.login("fixture-init-data", true, null)).thenReturn(needsCredentials);
        var view = new TelegramAuthView(telegram, authentication, localization);
        UI.getCurrent().add(view);
        view.authenticate("fixture-init-data");
        var consent = find(Checkbox.class).single();
        assertThat(consent.getValue()).isFalse();
        assertFocusTargets(consent);
        consent.setValue(true);
        verify(telegram, never()).login("fixture-init-data", true, null);
        consent.setValue(false);
        clientCheck(consent);
        assertThat(find(CredentialsForm.class).exists()).isTrue();
        verify(telegram).login("fixture-init-data", true, null);
        verifyNoInteractions(authentication);
    }

    @Test
    void authenticate_whenTelegramReturnsGreeting_focusesPersistentStatusAndHidesRetry() {
        var greeting = mock(TelegramLoginService.Result.class);
        when(greeting.outcome()).thenReturn(TelegramLoginService.Result.Outcome.GREETING);
        when(greeting.greetingName()).thenReturn("Fixture profile");
        when(telegram.login("fixture-init-data", false, null)).thenReturn(greeting);
        var view = new TelegramAuthView(telegram, authentication, localization);
        UI.getCurrent().add(view);

        view.authenticate("fixture-init-data");

        var status = find(Span.class).all().stream()
                .filter(span -> span.getText().equals("telegram.auth.greeting Fixture profile")).findFirst().orElseThrow();
        assertThat(status.getElement().getAttribute("role")).isEqualTo("status");
        assertThat(status.getElement().getAttribute("tabindex")).isEqualTo("-1");
        assertFocusTargets(status);
        assertThat(view.getChildren().filter(Button.class::isInstance).map(Button.class::cast)
                .allMatch(button -> !button.isVisible())).isTrue();
        verifyNoInteractions(authentication, tokens);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void submitTelegramConsent_whenAuthenticationFails_focusesRetry(boolean exception) {
        var needsConsent = mock(TelegramLoginService.Result.class);
        when(needsConsent.outcome()).thenReturn(TelegramLoginService.Result.Outcome.CONSENT_REQUIRED);
        when(telegram.login("fixture-init-data", false, null)).thenReturn(needsConsent);
        if (exception) {
            when(telegram.login("fixture-init-data", true, null))
                    .thenThrow(new IllegalStateException("private response"));
        } else {
            var failed = mock(TelegramLoginService.Result.class);
            when(failed.outcome()).thenReturn(TelegramLoginService.Result.Outcome.FAILED);
            when(telegram.login("fixture-init-data", true, null)).thenReturn(failed);
        }
        var view = new TelegramAuthView(telegram, authentication, localization);
        UI.getCurrent().add(view);
        view.authenticate("fixture-init-data");
        UI.getCurrent().getInternals().getStateTree().runExecutionsBeforeClientResponse();
        UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations();

        clientCheck(find(Checkbox.class).single());

        assertThat(find(Checkbox.class).all()).isEmpty();
        assertThat(find(CredentialsForm.class).all()).isEmpty();
        var retry = find(Button.class).single();
        assertThat(retry.getText()).isEqualTo("telegram.auth.retry");
        assertThat(retry.isEnabled()).isTrue();
        assertFocusTargets(retry);
        assertThat(find(Span.class).all()).anyMatch(span -> span.getText().equals("telegram.auth.failed")
                && "status".equals(span.getElement().getAttribute("role")));
        verify(telegram).login("fixture-init-data", true, null);
        verifyNoInteractions(authentication, tokens);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "invalid-email", "fixture@example.invalid"})
    void submitRecovery_whenRequestIsBlankOrFails_keepsNeutralFeedback(String address) {
        if (!address.isBlank()) {
            doThrow(new IllegalStateException("private response")).when(tokens).requestPasswordReset(eq(address), any());
        }
        UI.getCurrent().add(new PasswordRecoveryRequestView(tokens, localization));
        find(com.vaadin.flow.component.textfield.EmailField.class).single().setValue(address);
        var ui = UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();
        find(Button.class).single().click();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        var invocations = ui.getInternals().dumpPendingJavaScriptInvocations();
        assertThat(find(Span.class).all()).anyMatch(span -> span.getText().equals("password.recovery.confirmation")
                && "status".equals(span.getElement().getAttribute("role")));
        assertThat(find(com.vaadin.flow.component.textfield.EmailField.class).exists()).isFalse();
        assertThat(find(com.vaadin.flow.router.RouterLink.class).single().getHref()).isEqualTo("login");
        var completion = find(Span.class).all().stream()
                .filter(span -> span.getText().equals("password.recovery.confirmation")).findFirst().orElseThrow();
        assertThat(completion.getElement().getAttribute("tabindex")).isEqualTo("-1");
        assertThat(invocations).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(completion.getElement());
        });
        if (address.isBlank()) verifyNoInteractions(tokens);
        else verify(tokens).requestPasswordReset(eq(address), any());
    }

    @Test
    void editRecoveryEmail_whenNonblankAddressIsMalformed_explainsFormatErrorWithoutRequiringAnAddress() {
        UI.getCurrent().add(new PasswordRecoveryRequestView(tokens, localization));

        var email = find(com.vaadin.flow.component.textfield.EmailField.class).single();
        assertThat(email.getErrorMessage()).isEqualTo("password.recovery.email.invalid");
        assertThat(email.isRequiredIndicatorVisible()).isFalse();
        assertThat(email.isInvalid()).isFalse();
        verifyNoInteractions(tokens);
    }

    private void openEmailConsent() {
        var info = mock(IdentityAction.ConfirmEmailInfo.class);
        lenient().when(info.actionKey()).thenReturn("fixture-action");
        when(info.suggestedDisplayName()).thenReturn("Fixture");
        when(tokens.findConfirmEmailActionInfo("fixture")).thenReturn(info);
        var event = mock(BeforeEnterEvent.class);
        when(event.getRouteParameters()).thenReturn(new RouteParameters("id", "fixture"));
        var view = new IdentityUserEmailVerificationView(tokens, processor, localization);
        UI.getCurrent().add(view);
        view.beforeEnter(event);
    }

    private void assertFocusTargets(com.vaadin.flow.component.Component target) {
        var ui = UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(target.getElement());
        });
    }

    private void clientCheck(Checkbox checkbox) {
        checkbox.setValue(true);
        ComponentUtil.fireEvent(checkbox, new AbstractField.ComponentValueChangeEvent<>(checkbox, checkbox, false, true));
    }
}
