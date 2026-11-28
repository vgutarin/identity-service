package vg.identity.frontend.vaadin.ui;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.AbstractField;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vg.identity.frontend.vaadin.service.LocalizationService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
@ViewPackages(classes = {vg.identity.frontend.vaadin.admin.IdentityApplicationDetails.class,
        vg.identity.frontend.vaadin.ui.fixtures.NavigationTarget.class})
class UiConsistencyUnitTest extends BrowserlessTest {
    @Mock private LocalizationService localization;

    @BeforeEach
    void translations() {
        lenient().when(localization.i18n(anyString())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void editBinderDraft_whenAllInvalidFieldsAreCorrected_clearsSummaryWithoutWriting() {
        var dialog = Dialogs.form("Draft");
        var binder = new com.vaadin.flow.data.binder.Binder<vg.identity.model.IdentityWorkspace>();
        var name = new TextField();
        var description = new TextField();
        binder.forField(name).asRequired("Name required").bind(vg.identity.model.IdentityWorkspace::getName,
                vg.identity.model.IdentityWorkspace::setName);
        binder.forField(description).asRequired("Description required").bind(vg.identity.model.IdentityWorkspace::getDescription,
                vg.identity.model.IdentityWorkspace::setDescription);
        var original = vg.identity.model.IdentityWorkspace.builder().name("Original").description("Original description").build();
        binder.readBean(original);
        Dialogs.trackValidation(dialog, binder);
        dialog.add(name, description);
        name.clear();
        description.clear();
        binder.validate();
        Dialogs.validationError(dialog, "Fix fields");
        var feedback = find(UiFeedback.class, dialog).single();
        name.setValue("Corrected");
        assertThat(feedback.isVisible()).isTrue();
        assertThat(description.isInvalid()).isTrue();
        description.setValue("Corrected description");
        assertThat(feedback.isVisible()).isFalse();
        assertThat(feedback.getText()).isEmpty();
        assertThat(name.isInvalid()).isFalse();
        assertThat(description.isInvalid()).isFalse();
        assertThat(original.getName()).isEqualTo("Original");
        assertThat(original.getDescription()).isEqualTo("Original description");
    }

    @Test
    void editBinderDraft_whenRequestFailed_keepsFeedbackAfterCorrection() {
        var dialog = Dialogs.form("Draft");
        var binder = new com.vaadin.flow.data.binder.Binder<vg.identity.model.IdentityWorkspace>();
        var name = new TextField();
        binder.forField(name).asRequired("Name required").bind(vg.identity.model.IdentityWorkspace::getName,
                vg.identity.model.IdentityWorkspace::setName);
        Dialogs.trackValidation(dialog, binder);
        dialog.add(name);
        binder.validate();
        Dialogs.validationError(dialog, "Fix fields");
        Dialogs.error(dialog, "Request failed");
        name.setValue("Corrected");
        var feedback = find(UiFeedback.class, dialog).single();
        assertThat(feedback.isVisible()).isTrue();
        assertThat(feedback.getText()).isEqualTo("Request failed");
        name.clear();
        name.setValue("Corrected again");
        assertThat(feedback.isVisible()).isTrue();
        assertThat(feedback.getText()).isEqualTo("Request failed");
        Dialogs.clearError(dialog);
        name.clear();
        binder.validate();
        Dialogs.validationError(dialog, "Fix fields again");
        name.setValue("Valid");
        assertThat(feedback.isVisible()).isFalse();
    }

    @Test
    void filterPicker_whenQueryChanges_updatesFeedbackWithoutChangingSelectionOrValidation() {
        var picker = new com.vaadin.flow.component.combobox.ComboBox<String>();
        var feedback = new PickerFeedback<>(picker, "Empty", "No matches");
        feedback.setItems(java.util.List.of("Alpha", "Київ"));
        picker.setValue("Alpha");
        picker.setOpened(true);
        picker.getElement().setProperty("filter", "not-present");
        var status = (com.vaadin.flow.component.html.Span) picker.getHelperComponent();
        assertThat(status.getText()).isEqualTo("No matches");
        assertThat(status.getElement().getAttribute("role")).isEqualTo("status");
        assertThat(picker.getValue()).isEqualTo("Alpha");
        assertThat(picker.isInvalid()).isFalse();

        for (var filter : java.util.List.of("ALP", "КИЇ")) {
            picker.getElement().setProperty("filter", filter);
            assertThat(picker.getHelperComponent()).isNull();
            assertThat(picker.getValue()).isEqualTo("Alpha");
        }
        picker.getElement().setProperty("filter", "not-present");
        picker.setOpened(false);
        assertThat(picker.getHelperComponent()).isNull();
        assertThat(picker.getListDataView().getItems()).containsExactly("Alpha", "Київ");
    }

    @Test
    void renderPicker_whenEmptyFilteredOrDisabledByReadFailure_distinguishesTheStates() {
        var picker = new com.vaadin.flow.component.combobox.ComboBox<String>();
        var feedback = new PickerFeedback<>(picker, "Empty", "No matches");
        feedback.setItems(java.util.List.of());
        assertThat(((com.vaadin.flow.component.html.Span) picker.getHelperComponent()).getText()).isEqualTo("Empty");
        picker.setEnabled(false);
        feedback.setItems(java.util.List.of());
        assertThat(picker.getHelperComponent()).isNull();
        picker.setEnabled(true);
        picker.setInvalid(true);
        feedback.setItems(java.util.List.of("Recovered"));
        assertThat(picker.getHelperComponent()).isNull();
        assertThat(picker.isInvalid()).isTrue();
    }

    @Test
    void refreshTimestamps_whenDatesChangeOrClear_updatesLabeledValuesAndRemovesStaleDates() {
        var created = java.time.Instant.EPOCH;
        var updated = created.plusSeconds(3600);
        org.mockito.Mockito.when(localization.formatDateTime(created)).thenReturn("first date");
        org.mockito.Mockito.when(localization.formatDateTime(updated)).thenReturn("later date");
        var timestamps = new EntityTimestamps(localization);
        var values = timestamps.getChildren().map(com.vaadin.flow.component.html.Span.class::cast).toList();
        assertThat(timestamps.isVisible()).isFalse();

        timestamps.setTimestamps(created, created);
        assertThat(values).extracting(com.vaadin.flow.component.html.Span::getText)
                .containsExactly("Created: first date", "Updated: first date");
        timestamps.setTimestamps(created, updated);
        assertThat(timestamps.isVisible()).isTrue();
        assertThat(values).extracting(com.vaadin.flow.component.html.Span::getText)
                .containsExactly("Created: first date", "Updated: later date");

        timestamps.clear();
        assertThat(timestamps.isVisible()).isFalse();
        assertThat(values).allMatch(value -> value.getText().isEmpty());
    }

    @Test
    void renderParentLink_whenDestinationIsSet_keepsDestinationAndAddsTheArrow() {
        var link = new com.vaadin.flow.router.RouterLink("Old", vg.identity.frontend.vaadin.ui.fixtures.NavigationTarget.class);
        UI.getCurrent().add(link);
        var destination = link.getHref();
        UiActions.parentLabel(link, "Parent");
        UiActions.parentLabel(link, "Localized parent");

        assertThat(link.getHref()).isEqualTo(destination);
        assertThat(link.getText()).isEqualTo("Localized parent");
        var arrows = link.getChildren().filter(com.vaadin.flow.component.icon.Icon.class::isInstance).toList();
        assertThat(arrows).hasSize(1).allMatch(com.vaadin.flow.component.Component::isAttached);
    }

    @Test
    void focusInspector_whenBranchesAreUnavailable_skipsThemAndReevaluatesOnReopen() {
        var hidden = new com.vaadin.flow.component.html.Div(new Button("Hidden"));
        hidden.setVisible(false);
        var disabled = new com.vaadin.flow.component.html.Div(new Button("Disabled"));
        disabled.getElement().setEnabled(false);
        var first = new Button("First");
        var next = new Button("Next");
        var dialog = Dialogs.inspector("Inspector");
        dialog.add(hidden, disabled, new com.vaadin.flow.component.orderedlayout.HorizontalLayout(first, next));
        var ui = UI.getCurrent();

        dialog.open();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("vaadin-overlay-open");
            assertThat(invocation.getInvocation().getParameters()).contains(first.getElement(), false);
        });
        dialog.close();
        first.setEnabled(false);
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        dialog.open();

        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("vaadin-overlay-open");
            assertThat(invocation.getInvocation().getParameters()).contains(next.getElement(), false);
        });
    }

    @Test
    void focusInspector_whenOnlyReadOnlyInformationIsAvailable_focusesItWithoutChangingValue() {
        var value = new com.vaadin.flow.component.textfield.TextArea("Result");
        value.setValue("Synthetic result");
        value.setReadOnly(true);
        var changes = new AtomicInteger();
        value.addValueChangeListener(event -> changes.incrementAndGet());
        var dialog = Dialogs.inspector("Result");
        dialog.add(value);
        dialog.getFooter().add(new Button("Close"));

        dialog.open();

        var ui = UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("vaadin-overlay-open");
            assertThat(invocation.getInvocation().getParameters()).contains(value.getElement(), false);
        });
        assertThat(value.getValue()).isEqualTo("Synthetic result");
        assertThat(changes).hasValue(0);
    }

    @Test
    void focusInspector_whenContentHasNoAvailableControl_focusesTheFooter() {
        var dialog = Dialogs.inspector("Unavailable");
        dialog.add(new com.vaadin.flow.component.html.Span("No data"));
        var close = new Button("Close");
        dialog.getFooter().add(close);

        dialog.open();

        var ui = UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("vaadin-overlay-open");
            assertThat(invocation.getInvocation().getParameters()).contains(close.getElement(), false);
        });
    }

    @Test
    void focusInspector_whenDialogHasNoAvailableControls_keepsNativeFallback() {
        var dialog = Dialogs.inspector("Information");
        dialog.add(new com.vaadin.flow.component.html.Span("Read only information"));

        dialog.open();

        var ui = UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).noneSatisfy(invocation ->
                assertThat(invocation.getInvocation().getExpression()).contains("vaadin-overlay-open"));
    }

    @Test
    void dismissDraft_whenDirty_offersKeepEditingOrDiscardWithoutMutatingOriginal() {
        var dialog = (DraftDialog) Dialogs.form("Editor");
        Dialogs.configure(dialog, localization);
        var field = new TextField();
        field.setValue("Original");
        dialog.add(field);
        dialog.open();
        field.setValue("Draft");

        Dialogs.cancel(dialog);

        assertThat(dialog.isOpened()).isTrue();
        var confirmation = find(ConfirmDialog.class).single();
        ComponentUtil.fireEvent(confirmation, new ConfirmDialog.CancelEvent(confirmation, true));
        assertThat(dialog.isOpened()).isTrue();
        assertThat(field.getValue()).isEqualTo("Draft");

        Dialogs.cancel(dialog);
        confirmation = find(ConfirmDialog.class).single();
        ComponentUtil.fireEvent(confirmation, new ConfirmDialog.ConfirmEvent(confirmation, true));
        assertThat(dialog.isOpened()).isFalse();
    }

    @Test
    void closeDraft_whenRevertedOrSaved_skipsDiscardConfirmation() {
        var dialog = (DraftDialog) Dialogs.form("Editor");
        Dialogs.configure(dialog, localization);
        var field = new TextField();
        dialog.add(field);
        dialog.open();
        field.setValue("temporary");
        field.clear();
        Dialogs.cancel(dialog);
        assertThat(dialog.isOpened()).isFalse();
        assertThat(find(ConfirmDialog.class).all()).isEmpty();

        dialog.open();
        field.setValue("saved");
        dialog.close();
        assertThat(find(ConfirmDialog.class).all()).isEmpty();
    }

    @Test
    void navigate_whenDraftIsDirty_waitsForDiscardDecision() {
        UI.getCurrent().navigate(vg.identity.frontend.vaadin.ui.fixtures.NavigationTarget.class);
        var dialog = (DraftDialog) Dialogs.form("Editor");
        Dialogs.configure(dialog, localization);
        var field = new TextField();
        dialog.add(field);
        dialog.open();
        assertThat(find(Dialog.class).single().isAttached()).isTrue();
        field.setValue("Draft");
        UI.getCurrent().navigate(vg.identity.frontend.vaadin.ui.fixtures.NavigationOtherTarget.class);
        var confirmation = find(ConfirmDialog.class).single();
        ComponentUtil.fireEvent(confirmation, new ConfirmDialog.CancelEvent(confirmation, true));
        assertThat(dialog.isOpened()).isTrue();
        assertThat(field.getValue()).isEqualTo("Draft");
    }

    @Test
    void confirmCommand_whenCancelledOrRepeated_allowsAtMostOneConfirmedWrite() {
        var writes = new AtomicInteger();
        Dialogs.confirmAction(localization, "Delete", "Confirmation", "Delete", "Target", writes::incrementAndGet);
        var confirmation = find(ConfirmDialog.class).single();
        assertThat(writes).hasValue(0);
        ComponentUtil.fireEvent(confirmation, new ConfirmDialog.CancelEvent(confirmation, true));
        ComponentUtil.fireEvent(confirmation, new ConfirmDialog.ConfirmEvent(confirmation, true));
        assertThat(writes).hasValue(0);

        Dialogs.confirmAction(localization, "Delete", "Confirmation", "Delete", "Target", writes::incrementAndGet);
        confirmation = find(ConfirmDialog.class).single();
        ComponentUtil.fireEvent(confirmation, new ConfirmDialog.ConfirmEvent(confirmation, true));
        ComponentUtil.fireEvent(confirmation, new ConfirmDialog.ConfirmEvent(confirmation, true));
        assertThat(writes).hasValue(1);
    }

    @Test
    void changeCheckbox_whenClientSetsOrUnsets_writesOnceAndIgnoresBindingAndRollback() {
        var writes = new ArrayList<Boolean>();
        var checkbox = UiActions.permissionCheckbox(false, "Permission", () -> true, writes::add, () -> {}, e -> {});
        UI.getCurrent().add(checkbox);
        checkbox.setValue(true);
        assertThat(writes).isEmpty();
        clientValue(checkbox, true, false);
        clientValue(checkbox, false, true);
        clientValue(checkbox, false, false);
        assertThat(writes).containsExactly(true, false);
        assertThat(checkbox.isEnabled()).isTrue();
        assertThat(find(ConfirmDialog.class).all()).isEmpty();
    }

    @Test
    void changeCheckbox_whenUnsetIsDeniedOrFails_restoresCommittedStateWithoutRecursion() {
        var allowed = new AtomicBoolean(true);
        var writes = new AtomicInteger();
        var failures = new AtomicInteger();
        var checkbox = UiActions.permissionCheckbox(true, "Permission", allowed::get, value -> {
            writes.incrementAndGet();
            throw new IllegalStateException("remote details");
        }, () -> {}, e -> failures.incrementAndGet());
        UI.getCurrent().add(checkbox);
        clientValue(checkbox, false, true);
        assertThat(checkbox.getValue()).isTrue();
        assertThat(writes).hasValue(1);
        allowed.set(false);
        clientValue(checkbox, false, true);
        assertThat(writes).hasValue(1);
        assertThat(failures).hasValue(2);
        assertThat(checkbox.getValue()).isTrue();
        assertThat(checkbox.isEnabled()).isFalse();
    }

    @Test
    void runPendingAction_whenReenteredOrFailed_rejectsReentryAndRestoresAvailability() {
        var button = new Button[1];
        var writes = new AtomicInteger();
        button[0] = UiActions.refresh(localization, () -> {
            writes.incrementAndGet();
            button[0].click();
            throw new IllegalStateException("Failed operation");
        });
        UI.getCurrent().add(button[0]);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> test(button[0]).click())
                .isInstanceOf(IllegalStateException.class);
        assertThat(writes).hasValue(1);
        assertThat(button[0].isEnabled()).isTrue();
    }

    @Test
    void refresh_whenToolbarIsRebuilt_restoresFocusToItsRefreshControl() {
        var replacement = UiActions.refresh(localization, () -> {});
        var toolbar = UiActions.toolbar();
        var original = UiActions.refresh(localization, () -> {
            toolbar.removeAll();
            toolbar.add(replacement);
        });
        toolbar.add(original);
        UI.getCurrent().add(toolbar);
        UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations();

        original.click();

        assertThat(original.isAttached()).isFalse();
        assertThat(replacement.isAttached()).isTrue();
        assertThat(replacement.isEnabled()).isTrue();
        UI.getCurrent().getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations()).singleElement()
                .satisfies(invocation -> assertThat(invocation.getInvocation().getParameters())
                        .contains(replacement.getElement()).doesNotContain(original.getElement()));
    }

    @Test
    void refresh_whenOriginalScopeIsRemoved_skipsFocusRestorationOnUnrelatedPage() {
        var toolbar = UiActions.toolbar();
        var original = UiActions.refresh(localization, toolbar::removeFromParent);
        toolbar.add(original);
        UI.getCurrent().add(toolbar);
        UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations();

        original.click();

        assertThat(toolbar.isAttached()).isFalse();
        assertThat(UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations()).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void openNavigationRow_whenPermissionIsMissingOrClickIsModified_ignoresTheClick() {
        var opened = new ArrayList<Integer>();
        var grid = new com.vaadin.flow.component.grid.Grid<Integer>();
        var allowed = new AtomicBoolean(true);
        NavigationGrids.configure(grid, item -> item == 1 && allowed.get(), opened::add);
        var event = (com.vaadin.flow.component.grid.ItemClickEvent<Integer>) org.mockito.Mockito.mock(com.vaadin.flow.component.grid.ItemClickEvent.class);
        org.mockito.Mockito.when(event.getItem()).thenReturn(2);
        ComponentUtil.fireEvent(grid, event);
        assertThat(opened).isEmpty();
        assertThat(grid.getPartNameGenerator().apply(2)).isNull();
        org.mockito.Mockito.when(event.getItem()).thenReturn(1);
        ComponentUtil.fireEvent(grid, event);
        org.mockito.Mockito.when(event.isCtrlKey()).thenReturn(true);
        ComponentUtil.fireEvent(grid, event);
        org.mockito.Mockito.when(event.isCtrlKey()).thenReturn(false);
        org.mockito.Mockito.when(event.getButton()).thenReturn(1);
        ComponentUtil.fireEvent(grid, event);
        org.mockito.Mockito.when(event.getButton()).thenReturn(0);
        allowed.set(false);
        ComponentUtil.fireEvent(grid, event);
        assertThat(grid.getPartNameGenerator().apply(1)).isNull();
        assertThat(opened).containsExactly(1);
        assertThat(grid.getSelectionMode()).isEqualTo(com.vaadin.flow.component.grid.Grid.SelectionMode.NONE);
    }

    private void clientValue(Checkbox checkbox, boolean value, boolean previous) {
        checkbox.setValue(value);
        ComponentUtil.fireEvent(checkbox, new AbstractField.ComponentValueChangeEvent<>(checkbox, checkbox, previous, true));
    }

    @Test
    void showRequestFailure_whenDraftIsOpen_scrollsFeedbackIntoViewWithoutMovingFocusOrReplacingDraft() {
        var draft = "Long draft ".repeat(200);
        var field = new com.vaadin.flow.component.textfield.TextArea();
        field.setValue(draft);
        var dialog = new Dialog(field);
        var ui = UI.getCurrent();
        ui.add(dialog);
        dialog.open();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        Dialogs.error(dialog, "Save failed");

        var feedback = dialog.getChildren().filter(UiFeedback.class::isInstance).map(UiFeedback.class::cast)
                .findFirst().orElseThrow();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        var invocations = ui.getInternals().dumpPendingJavaScriptInvocations();
        assertThat(invocations).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("scrollIntoView");
            assertThat(invocation.getInvocation().getParameters()).contains(feedback.getElement());
        });
        assertThat(invocations).noneMatch(invocation -> invocation.getInvocation().getExpression().contains("focus"));
        assertThat(field.getValue()).isEqualTo(draft);
        assertThat(dialog.isOpened()).isTrue();
    }

    @Test
    void focusInvalidCheckboxGroup_whenAnItemIsEditable_focusesTheFirstWithoutChangingSelection() {
        var group = new CheckboxGroup<String>();
        group.setItems("Disabled", "Hidden", "Read only", "Available");
        group.setInvalid(true);
        var dialog = new Dialog(group);
        UI.getCurrent().add(dialog);
        dialog.open();
        var items = group.getChildren().filter(Checkbox.class::isInstance).map(Checkbox.class::cast).toList();
        items.get(0).setEnabled(false);
        items.get(1).setVisible(false);
        items.get(2).setReadOnly(true);
        var ui = UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        Dialogs.error(dialog, "Choose an option");

        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        var invocations = ui.getInternals().dumpPendingJavaScriptInvocations();
        assertThat(invocations).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(items.get(3).getElement());
        });
        assertThat(invocations).noneMatch(invocation -> invocation.getInvocation().getExpression().contains("scrollIntoView"));
        assertThat(group.getValue()).isEmpty();
    }

    @Test
    void focusInvalidCheckboxGroup_whenNoItemIsEditable_focusesTheNextInvalidField() {
        var group = new CheckboxGroup<String>();
        group.setItems("Unavailable");
        group.setItemEnabledProvider(item -> false);
        group.setInvalid(true);
        var field = new TextField();
        field.setInvalid(true);
        var dialog = new Dialog(group, field);
        UI.getCurrent().add(dialog);
        dialog.open();
        var ui = UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        Dialogs.error(dialog, "Correct the fields");

        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(field.getElement());
        });
        assertThat(group.getValue()).isEmpty();
    }

    @Test
    void showPublicCredentials_whenFormBecomesAvailable_focusesDisplayName() {
        var submissions = new ArrayList<CredentialsForm.Credentials>();
        var form = new CredentialsForm(localization, submissions::add);
        var ui = UI.getCurrent();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        ui.add(form);

        var name = find(TextField.class).single();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(name.getElement());
        });
        assertThat(submissions).isEmpty();
    }

    @Test
    void submitPublicCredentials_whenInputIsInvalid_blocksSubmissionAndKeepsInputForCorrection() {
        var submissions = new ArrayList<CredentialsForm.Credentials>();
        var form = new CredentialsForm(localization, submissions::add);
        UI.getCurrent().add(form);
        var name = find(TextField.class).single();
        var passwords = find(PasswordField.class).all();
        test(find(Button.class).single()).click();
        assertThat(submissions).isEmpty();
        assertThat(name.isInvalid()).isTrue();
        name.setValue("Fixture user");
        passwords.get(0).setValue("Fixture-Strong-Password-123!");
        passwords.get(1).setValue("does not match");
        test(find(Button.class).single()).click();
        assertThat(submissions).isEmpty();
        assertThat(name.getValue()).isEqualTo("Fixture user");
        passwords.get(1).setValue(passwords.get(0).getValue());
        test(find(Button.class).single()).click();
        assertThat(submissions).hasSize(1);
        assertThat(submissions.getFirst().displayName()).isEqualTo("Fixture user");
    }

    @Test
    void submitPasswordReset_whenServerRejects_allowsExplicitRetry() {
        var submits = new AtomicInteger();
        var form = new SetPasswordForm(localization, value -> submits.incrementAndGet());
        UI.getCurrent().add(form);
        find(PasswordField.class).all().forEach(field -> field.setValue("Fixture-Strong-Password-123!"));
        var button = find(Button.class).single();
        test(button).click();
        assertThat(submits).hasValue(1);
        assertThat(button.isEnabled()).isFalse();
        form.resetSubmit();
        test(button).click();
        assertThat(submits).hasValue(2);
    }
}
