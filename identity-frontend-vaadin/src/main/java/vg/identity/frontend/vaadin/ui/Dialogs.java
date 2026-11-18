package vg.identity.frontend.vaadin.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.Focusable;
import com.vaadin.flow.component.HasValidation;
import com.vaadin.flow.component.ScrollIntoViewOption;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.data.binder.Binder;
import java.util.stream.Stream;
import vg.identity.frontend.vaadin.service.LocalizationService;

/**
 * Shared helpers for the recurring dialog scaffolding used across the admin views.
 */
public final class Dialogs {
    private enum FeedbackKind { VALIDATION, REQUEST }

    public enum Size { COMPACT, STANDARD, WIDE }

    /**
     * Default maximum width, in pixels, for a form dialog on wide viewports.
     */
    private static final int DEFAULT_FORM_WIDTH_PX = 640;
    private static final String FOCUS_SURVIVING_CONTEXT = """
            if (!document.activeElement || document.activeElement === document.body || !document.activeElement.isConnected) {
                const modal = Array.from(document.querySelectorAll('vaadin-dialog[opened]')).at(-1);
                const target = modal || document.querySelector('.view-title, h1');
                if (target) { target.tabIndex = -1; target.focus(); }
            }
            """;

    private Dialogs() {
    }

    /**
     * Creates a draggable dialog with the given title, capped at {@link #DEFAULT_FORM_WIDTH_PX}.
     */
    public static Dialog form(String title) {
        return form(title, Size.STANDARD);
    }

    public static Dialog form(String title, Size size) {
        return form(title, switch (size) {
            case COMPACT -> 560;
            case STANDARD -> DEFAULT_FORM_WIDTH_PX;
            case WIDE -> 760;
        });
    }

    /**
     * Creates a draggable dialog with the given title. The width caps at {@code maxWidthPx} on wide
     * viewports but shrinks to 92% of the viewport on narrow (mobile) screens, so the dialog never
     * overflows the screen.
     */
    public static Dialog form(String title, int maxWidthPx) {
        var dialog = new DraftDialog(title);
        dialog.setDraggable(true);
        dialog.setKeepInViewport(true);
        dialog.setWidth("min(%dpx, 92vw)".formatted(maxWidthPx));
        restoreContext(dialog);
        return dialog;
    }

    public static Dialog inspector(String title) {
        var dialog = new Dialog(title);
        dialog.setCloseOnOutsideClick(false);
        dialog.setWidth("min(760px, 92vw)");
        dialog.setFocusTrap(true);
        dialog.addOpenedChangeListener(event -> {
            if (event.isOpened()) {
                dialog.getChildren().flatMap(Dialogs::focusTargets).findFirst()
                        .or(() -> dialog.getFooter().getElement().getChildren()
                                .flatMap(element -> element.getComponent().stream())
                                .flatMap(Dialogs::focusTargets).findFirst())
                        .ifPresent(target -> focusOnOpen(dialog, target, false));
            }
        });
        restoreContext(dialog);
        return dialog;
    }

    private static Stream<Component> focusTargets(Component component) {
        if (!component.isVisible() || !component.getElement().isEnabled()) return Stream.empty();
        if (component instanceof Focusable<?>) return Stream.of(component);
        return component.getChildren().flatMap(Dialogs::focusTargets);
    }

    /** Explicit invoker for a dialog opened after its pending action temporarily lost focus. */
    public static Dialog inspector(String title, Component invoker) {
        var dialog = inspector(title);
        dialog.addClosedListener(event -> invoker.getElement().executeJs("""
                requestAnimationFrame(() => {
                    const active = document.activeElement;
                    const fallback = !active || active === document.body || active.matches('.view-title, h1');
                    if (fallback && this.isConnected && !this.disabled && this.getClientRects().length &&
                            !document.querySelector('vaadin-dialog[opened], vaadin-confirm-dialog[opened]')) {
                        this.focus({focusVisible: false});
                    }
                });
                """));
        return dialog;
    }

    private static void restoreContext(Dialog dialog) {
        var restore = focusRestorer(dialog);
        dialog.addClosedListener(event -> restore.run());
    }

    private static Runnable restoreContext(ConfirmDialog dialog) {
        var restore = focusRestorer(dialog);
        // Closing can precede the server response that removes the invoking row action.
        // Cover both overlay completion and completion of that server-side command.
        dialog.getElement().executeJs("this.shadowRoot.addEventListener('vaadin-overlay-closed', "
                + "() => requestAnimationFrame(() => {" + FOCUS_SURVIVING_CONTEXT + "}), {once: true});");
        return restore;
    }

    private static Runnable focusRestorer(Component dialog) {
        var owner = new java.util.concurrent.atomic.AtomicReference<>(com.vaadin.flow.component.UI.getCurrent());
        dialog.addAttachListener(event -> owner.set(event.getUI()));
        return () -> {
            var ui = owner.get();
            if (ui == null) return;
            ui.getPage().executeJs("requestAnimationFrame(() => {" + FOCUS_SURVIVING_CONTEXT + "});");
        };
    }

    public static void configure(Dialog dialog, LocalizationService localization) {
        if (dialog instanceof DraftDialog draft) {
            draft.configure(localization);
        }
    }

    static void focusOnOpen(Component dialog, Component target) {
        focusOnOpen(dialog, target, true);
    }

    private static void focusOnOpen(Component dialog, Component target, boolean focusVisible) {
        dialog.getElement().executeJs("this.shadowRoot.addEventListener('vaadin-overlay-open', "
                + "() => $0.focus({focusVisible: $1}), {once: true});", target.getElement(), focusVisible);
    }

    public static void cancel(Dialog dialog) {
        if (dialog instanceof DraftDialog draft) {
            draft.requestClose();
        } else {
            dialog.close();
        }
    }

    public static void acceptChanges(Dialog dialog) {
        if (dialog instanceof DraftDialog draft) draft.acceptChanges();
    }

    public static void error(Dialog dialog, String message) {
        showError(dialog, message, FeedbackKind.REQUEST);
    }

    public static void validationError(Dialog dialog, String message) {
        showError(dialog, message, FeedbackKind.VALIDATION);
    }

    /** Clear a corrected field-validation summary, retaining request failures and the buffered draft. */
    public static void trackValidation(Dialog dialog, Binder<?> binder) {
        binder.addStatusChangeListener(event -> {
            if (!event.hasValidationErrors()
                    && ComponentUtil.getData(dialog, FeedbackKind.class) == FeedbackKind.VALIDATION
                    && binder.isValid()) {
                clearError(dialog);
            }
        });
    }

    private static void showError(Dialog dialog, String message, FeedbackKind kind) {
        ComponentUtil.setData(dialog, FeedbackKind.class, kind);
        var feedback = dialog.getChildren().filter(UiFeedback.class::isInstance).map(UiFeedback.class::cast)
                .findFirst().orElseGet(() -> {
                    var added = new UiFeedback();
                    dialog.add(added);
                    return added;
                });
        feedback.error(message);
        if (!focusInvalid(dialog)) {
            feedback.scrollIntoView(ScrollIntoViewOption.Block.NEAREST);
        }
    }

    public static void clearError(Dialog dialog) {
        ComponentUtil.setData(dialog, FeedbackKind.class, null);
        dialog.getChildren().filter(UiFeedback.class::isInstance).map(UiFeedback.class::cast).forEach(UiFeedback::clear);
    }

    private static boolean focusInvalid(Component component) {
        if (component instanceof HasValidation validation && validation.isInvalid()
                && component instanceof Focusable<?> focusable) {
            focusable.focus();
            return true;
        }
        if (component instanceof CheckboxGroup<?> group && group.isInvalid()) {
            var first = group.getChildren().filter(Checkbox.class::isInstance).map(Checkbox.class::cast)
                    .filter(checkbox -> checkbox.isVisible() && checkbox.isEnabled() && !checkbox.isReadOnly())
                    // Group item providers can set the native property without changing HasEnabled.
                    .filter(checkbox -> !checkbox.getElement().getProperty("disabled", false))
                    .findFirst();
            if (first.isPresent()) {
                first.get().focus();
                return true;
            }
        }
        return component.getChildren().anyMatch(Dialogs::focusInvalid);
    }

    /**
     * Builds a single-column {@link FormLayout} for the given fields. A single column keeps the
     * form readable on both desktop and mobile.
     */
    public static FormLayout singleColumnForm(Component... fields) {
        var form = new FormLayout(fields);
        form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1));
        return form;
    }

    /**
     * Builds a right-aligned footer row for the given buttons (typically cancel + save).
     */
    public static HorizontalLayout footer(Button... buttons) {
        for (var button : buttons) {
            button.setDisableOnClick(true);
            button.addClickListener(event -> button.setEnabled(true));
        }
        var footer = new HorizontalLayout(buttons);
        footer.setJustifyContentMode(FlexComponent.JustifyContentMode.END);
        return footer;
    }

    /**
     * Opens a delete confirmation dialog with the shared "error primary" styling. Header and text
     * are given as i18n keys and localized here; the confirm action runs {@code onConfirm}.
     */
    public static void confirmDelete(
            LocalizationService localization,
            String headerKey,
            String textKey,
            Runnable onConfirm
    ) {
        confirmAction(localization, headerKey, textKey, "Delete", onConfirm);
    }

    /**
     * Opens a confirmation dialog for an irreversible action using the shared error styling.
     * Header, text, and action label are given as i18n keys.
     */
    public static void confirmAction(
            LocalizationService localization,
            String headerKey,
            String textKey,
            String confirmTextKey,
            Runnable onConfirm
    ) {
        confirm(localization, headerKey, textKey, confirmTextKey, "", onConfirm, () -> { });
    }

    public static void confirmAction(LocalizationService localization, String headerKey, String textKey,
                                     String confirmTextKey, String target, Runnable onConfirm) {
        confirm(localization, headerKey, textKey, confirmTextKey, target, onConfirm, () -> { });
    }

    public static void confirm(LocalizationService localization, String headerKey, String textKey,
                               String confirmTextKey, String target, Runnable onConfirm, Runnable onCancel) {
        var dialog = new ConfirmDialog();
        var restore = restoreContext(dialog);
        dialog.setHeader(localization.i18n(headerKey));
        dialog.setText(localization.i18n(textKey) + (target == null || target.isBlank() ? "" : "\n" + target));
        dialog.setCancelable(true);
        var cancelText = localization.i18n("ui.discard.title".equals(headerKey) ? "ui.keepEditing" : "Cancel");
        dialog.setCancelText(cancelText);
        var cancel = new Button(cancelText);
        cancel.setAutofocus(true);
        dialog.setCancelButton(cancel);
        dialog.setConfirmText(localization.i18n(confirmTextKey));
        dialog.setConfirmButtonTheme("error primary");
        var submitted = new java.util.concurrent.atomic.AtomicBoolean();
        dialog.addConfirmListener(event -> {
            if (submitted.compareAndSet(false, true)) {
                dialog.close();
                try {
                    onConfirm.run();
                } finally {
                    restore.run();
                }
            }
        });
        dialog.addCancelListener(event -> {
            if (submitted.compareAndSet(false, true)) {
                dialog.close();
                try {
                    onCancel.run();
                } finally {
                    restore.run();
                }
            }
        });
        dialog.open();
        // Vaadin 25.2 focuses Confirm when its overlay opens, overriding autofocus.
        // Handle that overlay event after the component's own listener, before keyboard input.
        focusOnOpen(dialog, cancel);
    }
}
