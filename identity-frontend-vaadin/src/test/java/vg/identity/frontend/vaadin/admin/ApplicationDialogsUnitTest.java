package vg.identity.frontend.vaadin.admin;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.datetimepicker.DateTimePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import vg.identity.model.*;
import vg.identity.model.access.Permission;
import vg.identity.service.*;
import vg.unique.id.model.UniqueId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@ViewPackages(classes = IdentityApplicationDetails.class)
class ApplicationDialogsUnitTest extends BrowserlessTest {
    @Mock private IdentityApplicationService applications;
    @Mock private IdentityApiKeyService keys;
    @Mock private AuthorityChecker checker;
    @Mock private LocalizationService localization;
    private final IdentityApplication app = IdentityApplication.builder().uniqueId(new UniqueId(42L)).name("Bot").build();
    private ApplicationDialogs dialogs;
    private ApplicationApiKeysTab panel;
    private final AtomicReference<IdentityApplication> created = new AtomicReference<>();

    @BeforeEach
    void setup() {
        lenient().when(localization.i18n(anyString())).thenAnswer(call -> call.getArgument(0));
        dialogs = new ApplicationDialogs(applications, keys, checker, new ObjectMapper(), localization,
                () -> {}, () -> {}, value -> {
                    assertThat(find(Dialog.class).all()).isEmpty();
                    created.set(value);
                }, ignored -> {});
        panel = new ApplicationApiKeysTab(keys, checker, localization, dialogs);
        com.vaadin.flow.component.UI.getCurrent().add(panel);
    }

    @Test
    void createBot_whenDraftSaves_closesDialogBeforeNavigatingToCreatedBot() {
        when(applications.createTelegramBotApplication(any(), anyString(), any())).thenReturn(app);
        dialogs.openTelegramBotForm(IdentityWorkspace.builder().uniqueId(new UniqueId(7L)).build());
        find(TextField.class).single().setValue("Bot");
        find(PasswordField.class).single().setValue("non-authenticating-test-value");
        click("Save");
        assertThat(created.get()).isSameAs(app);
        verify(applications).createTelegramBotApplication(eq(new UniqueId(7L)), eq("Bot"), any());
    }

    @Test
    void generateKey_whenOnlyRevokedKeysExist_resizesTheGridAndKeepsTheOneTimeResult() {
        when(checker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        var issued = mock(IssuedIdentityApiKey.class);
        when(issued.value()).thenReturn("non-authenticating-test-value");
        var retired = mock(IdentityApiKey.class);
        when(retired.revokedAt()).thenReturn(Instant.EPOCH);
        var active = mock(IdentityApiKey.class);
        var rows = new AtomicReference<>(List.of(retired));
        when(keys.findForApplication(any())).thenAnswer(call -> rows.get());
        when(keys.issueForApplication(any(), anyString(), any())).thenAnswer(call -> {
            rows.set(List.of(active, retired));
            return issued;
        });
        panel.refresh(app);
        assertThat(grid().getColumnByKey("actions").isVisible()).isTrue();
        assertThat(((Button) test(grid()).getCellComponent(0, "actions")).isVisible()).isFalse();
        click("Generate API key");
        var date = find(DateTimePicker.class).single();
        assertThat(date.getValue().getSecond()).isZero();
        assertThat(date.getValue().getNano()).isZero();
        find(TextField.class).single().setValue("Fixture key");
        com.vaadin.flow.component.UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations();
        click("Generate");
        assertThat(find(TextArea.class).single().getValue()).isEqualTo("non-authenticating-test-value");
        assertThat(find(TextArea.class).single().isReadOnly()).isTrue();
        assertThat(grid().getSelectionMode()).isEqualTo(Grid.SelectionMode.NONE);
        assertThat(test(grid()).size()).isEqualTo(2);
        assertThat(grid().getColumnByKey("actions").isVisible()).isTrue();
        assertThat(((Button) test(grid()).getCellComponent(0, "actions")).isVisible()).isTrue();
        assertThat(((Button) test(grid()).getCellComponent(1, "actions")).isVisible()).isFalse();
        var ui = com.vaadin.flow.component.UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations())
                .anySatisfy(invocation -> assertThat(invocation.getInvocation().getExpression())
                        .contains("recalculateColumnWidths"));
        verify(keys).issueForApplication(eq(app.getUniqueId()), eq("Fixture key"), any(Instant.class));
    }

    @Test
    void revokeKey_whenConfirmedWriteFails_showsFailureInsideTheTab() {
        when(checker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        var key = mock(IdentityApiKey.class);
        when(key.id()).thenReturn(UUID.randomUUID());
        when(key.label()).thenReturn("Fixture key");
        when(keys.findForApplication(any())).thenReturn(List.of(key));
        doThrow(new IllegalStateException("private response")).when(keys).revokeForApplication(any(), any());
        panel.refresh(app);
        test((Button) test(grid()).getCellComponent(0, "actions")).click();
        verify(keys, never()).revokeForApplication(any(), any());
        var confirmation = find(ConfirmDialog.class).single();
        ComponentUtil.fireEvent(confirmation, new ConfirmDialog.ConfirmEvent(confirmation, true));
        assertThat(feedback().getText()).doesNotContain("private response");
        assertThat(feedback().getParent()).contains(panel);
        verify(keys).revokeForApplication(app.getUniqueId(), key.id());
        panel.refresh(app);
        assertThat(feedback().isVisible()).isFalse();
    }

    @Test
    void renderKeys_whenReadOnly_omitsMutationControlsAndDuplicateRefresh() {
        when(checker.hasAuthority(app.getUniqueId(), Permission.App.READ)).thenReturn(true);
        when(keys.findForApplication(app.getUniqueId())).thenReturn(List.of(mock(IdentityApiKey.class)));
        panel.refresh(app);
        assertThat(test(grid()).size()).isEqualTo(1);
        assertThat(find(Button.class).all()).noneMatch(button -> button.getText().equals("ui.refresh"));
        assertThat(find(Button.class).all()).filteredOn(button -> button.getText().equals("Generate API key"))
                .allMatch(button -> !button.isVisible());
        assertThat(grid().getColumnByKey("actions").isVisible()).isFalse();
        verify(keys, never()).issueForApplication(any(), anyString(), any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void renderKeys_whenListIsEmpty_showsCommandsAndActionsAccordingToWritePermission(boolean canWrite) {
        when(checker.hasAuthority(app.getUniqueId(), Permission.App.READ)).thenReturn(true);
        when(checker.hasAuthority(app.getUniqueId(), Permission.App.UPDATE)).thenReturn(canWrite);
        when(keys.findForApplication(app.getUniqueId())).thenReturn(List.of());
        panel.refresh(app);

        assertThat(test(grid()).size()).isZero();
        assertThat(grid().getColumnByKey("actions").isVisible()).isEqualTo(canWrite);
        assertThat(find(Button.class).all().stream().anyMatch(button ->
                button.getText().equals("Generate API key") && button.isVisible())).isEqualTo(canWrite);
    }

    @Test
    void refreshKeys_whenReadPermissionIsLost_clearsRowsAndCommandsWithoutQuerying() {
        when(checker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        when(keys.findForApplication(any())).thenReturn(List.of(mock(IdentityApiKey.class)));
        panel.refresh(app);
        assertThat(test(grid()).size()).isEqualTo(1);
        when(checker.hasAuthority(app.getUniqueId(), Permission.App.READ)).thenReturn(false);
        panel.refresh(app);
        assertThat(test(grid()).size()).isZero();
        assertThat(grid().isVisible()).isFalse();
        assertThat(find(Button.class).all()).noneMatch(Button::isVisible);
        verify(keys, times(1)).findForApplication(any());
    }

    @Test
    void revokeKey_whenCancelledThenConfirmed_writesOnlyAfterConfirmationAndReloadsMetadata() {
        when(checker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        var key = mock(IdentityApiKey.class);
        when(key.id()).thenReturn(UUID.randomUUID());
        when(key.label()).thenReturn("Fixture key");
        when(keys.findForApplication(any())).thenReturn(List.of(key));
        panel.refresh(app);
        test((Button) test(grid()).getCellComponent(0, "actions")).click();
        var confirmation = find(ConfirmDialog.class).single();
        ComponentUtil.fireEvent(confirmation, new ConfirmDialog.CancelEvent(confirmation, true));
        verify(keys, never()).revokeForApplication(any(), any());
        confirmation.close();
        test((Button) test(grid()).getCellComponent(0, "actions")).click();
        confirmation = find(ConfirmDialog.class).single();
        ComponentUtil.fireEvent(confirmation, new ConfirmDialog.ConfirmEvent(confirmation, true));
        verify(keys).revokeForApplication(app.getUniqueId(), key.id());
        verify(keys, times(2)).findForApplication(app.getUniqueId());
    }

    @Test
    void generateKey_whenWritePermissionIsLost_rechecksEligibilityWithoutOpeningDraft() {
        when(checker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        panel.refresh(app);
        var generate = find(Button.class).all().stream()
                .filter(button -> button.getText().equals("Generate API key")).findFirst().orElseThrow();
        when(checker.hasAuthority(app.getUniqueId(), Permission.App.UPDATE)).thenReturn(false);
        test(generate).click();
        assertThat(find(Dialog.class).all()).isEmpty();
        assertThat(generate.isVisible()).isFalse();
        verify(keys, never()).issueForApplication(any(), anyString(), any());
    }

    private Grid<?> grid() {
        return panel.getChildren().filter(Grid.class::isInstance).map(Grid.class::cast).findFirst().orElseThrow();
    }

    private UiFeedback feedback() {
        return panel.getChildren().filter(UiFeedback.class::isInstance).map(UiFeedback.class::cast).findFirst().orElseThrow();
    }

    private void click(String label) {
        test(find(Button.class).all().stream().filter(button -> button.getText().equals(label)).findFirst().orElseThrow()).click();
    }
}
