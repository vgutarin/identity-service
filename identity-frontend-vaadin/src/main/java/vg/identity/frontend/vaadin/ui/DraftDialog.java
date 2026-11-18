package vg.identity.frontend.vaadin.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.Focusable;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.shared.Registration;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import vg.identity.frontend.vaadin.service.LocalizationService;

/** Administrative draft lifetime. Successful operations still close explicitly without a discard prompt. */
public final class DraftDialog extends Dialog {
    private final Map<HasValue<?, ?>, Object> initialValues = new IdentityHashMap<>();
    private LocalizationService localization;
    private Registration navigationGuard;
    private boolean confirming;

    public DraftDialog(String title) {
        setHeaderTitle(title);
        setCloseOnOutsideClick(false);
        setFocusTrap(true);
        addDialogCloseActionListener(event -> requestClose());
        addOpenedChangeListener(event -> {
            if (event.isOpened()) {
                acceptChanges();
                descendants(this).filter(component -> component instanceof HasValue<?, ?> value
                                && !value.isReadOnly() && component instanceof Focusable<?>
                                && component.isVisible() && component.getElement().isEnabled())
                        .findFirst().ifPresent(field -> Dialogs.focusOnOpen(this, field));
                registerNavigationGuard();
            } else {
                initialValues.clear();
                if (navigationGuard != null) {
                    navigationGuard.remove();
                    navigationGuard = null;
                }
            }
        });
        addAttachListener(event -> registerNavigationGuard());
        addDetachListener(event -> {
            if (navigationGuard != null) {
                navigationGuard.remove();
                navigationGuard = null;
            }
        });
    }

    private void registerNavigationGuard() {
        if (navigationGuard != null || !isOpened()) return;
        getUI().ifPresent(ui -> navigationGuard = ui.addBeforeLeaveListener(leave -> {
            if (isOpened() && isDirty()) {
                var continuation = leave.postpone();
                confirmDiscard(() -> { close(); continuation.proceed(); }, continuation::cancel);
            }
        }));
    }

    public void configure(LocalizationService localization) {
        this.localization = localization;
    }

    public boolean isDirty() {
        return initialValues.entrySet().stream().anyMatch(entry ->
                !Objects.equals(entry.getValue(), entry.getKey().getValue()));
    }

    public void acceptChanges() {
        initialValues.clear();
        descendants(this).filter(HasValue.class::isInstance).forEach(component -> {
            var field = (HasValue<?, ?>) component;
            initialValues.put(field, field.getValue());
        });
    }

    public void requestClose() {
        if (isDirty() && localization != null) {
            confirmDiscard(this::close, () -> { });
        } else {
            close();
        }
    }

    public void afterDiscard(Runnable action) {
        if (isDirty() && localization != null) {
            confirmDiscard(() -> { close(); action.run(); }, () -> { });
        } else {
            action.run();
        }
    }

    private void confirmDiscard(Runnable discard, Runnable keep) {
        if (confirming) {
            keep.run();
            return;
        }
        confirming = true;
        Dialogs.confirm(localization, "ui.discard.title", "ui.discard.message", "ui.discard", "",
                () -> { confirming = false; discard.run(); }, () -> { confirming = false; keep.run(); });
    }

    private static Stream<Component> descendants(Component component) {
        return component.getChildren().flatMap(child -> Stream.concat(Stream.of(child), descendants(child)));
    }
}
