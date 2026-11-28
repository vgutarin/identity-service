package vg.identity.frontend.vaadin.admin;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import com.vaadin.flow.component.textfield.Autocomplete;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.ObjectMapper;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.service.TelegramWebhookUiTasks;
import vg.identity.model.IdentityApplication;
import vg.identity.model.IdentityWorkspace;
import vg.identity.model.access.Permission;
import vg.identity.model.application.TelegramBot;
import vg.identity.service.AuthorityChecker;
import vg.identity.service.IdentityApiKeyService;
import vg.identity.service.IdentityApplicationService;
import vg.unique.id.model.UniqueId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@ViewPackages(classes = IdentityApplicationDetails.class)
class IdentityWorkspaceApplicationsTabUnitTest extends BrowserlessTest {
    private static final UniqueId APP = new UniqueId(42L);
    private static final UniqueId WORKSPACE = new UniqueId(7L);
    @Mock private IdentityApplicationService applications;
    @Mock private IdentityApiKeyService apiKeys;
    @Mock private LocalizationService localization;
    @Mock private AuthorityChecker permissions;
    @Mock private ObjectMapper objectMapper;
    private IdentityWorkspaceApplicationsTab tab;
    private ApplicationDialogs dialogs;
    private final UiFeedback dialogFeedback = new UiFeedback();

    @BeforeEach
    void setUp() {
        when(localization.i18n(anyString())).thenAnswer(call -> call.getArgument(0));
        lenient().when(applications.findByWorkspaceUniqueId(WORKSPACE)).thenReturn(List.of(IdentityApplication.builder()
                .uniqueId(APP).workspaceUniqueId(7L).version(3).name("Bot").uri("https://t.me/test_bot").build()));
        lenient().when(permissions.hasAuthority(WORKSPACE, Permission.App.CREATE)).thenReturn(true);
        tab = new IdentityWorkspaceApplicationsTab(applications, apiKeys, localization, new TelegramWebhookUiTasks(Runnable::run), permissions, objectMapper);
        dialogs = new ApplicationDialogs(applications, apiKeys, permissions, objectMapper, localization, () -> {}, () -> {}, ignored -> {}, dialogFeedback::error);
        UI.getCurrent().add(tab, dialogFeedback);
        tab.setActive(true);
        tab.setWorkspace(IdentityWorkspace.builder().uniqueId(WORKSPACE).name("Workspace").build());
        lenient().when(permissions.hasAuthority(APP, Permission.App.UPDATE)).thenReturn(true);
    }

    @Test
    void openEdit_whenStoredTokenExists_prefillsMaskedTokenWithNativeRevealAndNoAutocomplete() {
        openEdit();

        assertThat(token().getValue()).isEqualTo("stored-test-token");
        assertThat(find(TextField.class).single().getValue()).isEqualTo("Current bot");
        assertThat(token().getElement().getProperty("passwordVisible", true)).isFalse();
        assertThat(token().isRevealButtonVisible()).isTrue();
        assertThat(token().getAutocomplete()).isEqualTo(Autocomplete.OFF);
        assertThat(token().getElement().getProperty("i18n")).contains("telegram.bot.token.reveal");
    }

    @Test
    void saveEdit_whenOnlyNameChanges_preservesTheStoredToken() {
        openEdit();
        find(TextField.class).single().setValue("Renamed bot");

        test(dialogButton("Save")).click();

        verify(applications).updateTelegramBotApplication(APP, 4, "Renamed bot", bot("stored-test-token"));
        assertThat(find(Dialog.class).all()).isEmpty();
    }

    @Test
    void saveEdit_whenTokenChanges_savesTheReplacement() {
        openEdit();
        token().setValue("replacement-test-token");

        test(dialogButton("Save")).click();

        verify(applications).updateTelegramBotApplication(APP, 4, "Current bot", bot("replacement-test-token"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void saveEdit_whenTokenIsCleared_showsValidationAndSkipsSave(String value) {
        openEdit();
        token().setValue(value);

        test(dialogButton("Save")).click();

        assertThat(token().isInvalid()).isTrue();
        assertThat(find(Dialog.class).single().isOpened()).isTrue();
        verify(applications, never()).updateTelegramBotApplication(any(), anyInt(), anyString(), any());
    }

    @Test
    void cancelEdit_whenDraftWasChanged_skipsSaveAndMasksTokenOnReopen() {
        openEdit();
        token().getElement().setProperty("passwordVisible", true);
        token().setValue("unsaved-test-token");

        test(dialogButton("Cancel")).click();
        if (find(ConfirmDialog.class).exists()) {
            var confirmation = find(ConfirmDialog.class).single();
            ComponentUtil.fireEvent(confirmation, new ConfirmDialog.ConfirmEvent(confirmation, true));
        }
        dialogs.openEditForm(IdentityApplication.builder().uniqueId(APP).build());

        assertThat(token().getValue()).isEqualTo("stored-test-token");
        assertThat(token().getElement().getProperty("passwordVisible", true)).isFalse();
        verify(applications, never()).updateTelegramBotApplication(any(), anyInt(), anyString(), any());
    }

    @Test
    void openCreate_whenAddingAnApplication_startsWithBlankTokenWithoutLoadingCredentials() {
        var add = find(Button.class, tab).all().stream().filter(button -> button.getText().equals("Add Telegram bot"))
                .findFirst().orElseThrow();

        test(add).click();

        assertThat(token().getValue()).isEmpty();
        assertThat(token().getElement().getProperty("passwordVisible", true)).isFalse();
        verify(applications, never()).getById(any());
        verifyNoInteractions(objectMapper);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void openEdit_whenCredentialReadFails_keepsDialogClosedAndHidesException(boolean denied) {
        when(applications.getById(APP)).thenThrow(denied
                ? new AccessDeniedException("private-test-token") : new IllegalStateException("private-test-token"));

        dialogs.openEditForm(IdentityApplication.builder().uniqueId(APP).build());

        assertThat(find(Dialog.class).all()).isEmpty();
        assertThat(dialogFeedback.getText())
                .isEqualTo(denied ? "application.edit.denied" : "application.edit.loadError")
                .doesNotContain("private-test-token");
    }

    private void openEdit() {
        when(applications.getById(APP)).thenReturn(IdentityApplication.builder().uniqueId(APP).workspaceUniqueId(7L)
                .version(4).name("Current bot").uri("https://t.me/test_bot").payload("stored-bot-payload").build());
        when(objectMapper.readValue("stored-bot-payload", TelegramBot.class)).thenReturn(bot("stored-test-token"));
        dialogs.openEditForm(IdentityApplication.builder().uniqueId(APP).build());
    }

    @Test
    void openEdit_whenUpdatePermissionIsMissing_skipsLoadingAndDecodingApplication() {
        when(permissions.hasAuthority(APP, Permission.App.UPDATE)).thenReturn(false);

        dialogs.openEditForm(IdentityApplication.builder().uniqueId(APP).build());

        assertThat(find(Dialog.class).all()).isEmpty();
        assertThat(dialogFeedback.getText()).isEqualTo("application.edit.denied");
        verify(applications, never()).getById(any());
        verifyNoInteractions(objectMapper);
    }

    @Test
    void openEdit_whenStoredPayloadIsMalformed_keepsDialogClosedAndHidesParserDetails() {
        when(applications.getById(APP)).thenReturn(IdentityApplication.builder().uniqueId(APP)
                .name("Current bot").payload("malformed-test-payload").build());
        when(objectMapper.readValue("malformed-test-payload", TelegramBot.class))
                .thenThrow(new IllegalArgumentException("private-test-token"));

        dialogs.openEditForm(IdentityApplication.builder().uniqueId(APP).build());

        assertThat(find(Dialog.class).all()).isEmpty();
        assertThat(dialogFeedback.getText()).isEqualTo("application.edit.loadError")
                .doesNotContain("private-test-token");
    }

    private Button dialogButton(String label) {
        return find(Button.class, find(Dialog.class).single()).all().stream()
                .filter(button -> button.getText().equals(label)).findFirst().orElseThrow();
    }

    private PasswordField token() {
        return find(PasswordField.class).single();
    }

    private TelegramBot bot(String token) {
        return TelegramBot.builder().token(token).build();
    }
}
