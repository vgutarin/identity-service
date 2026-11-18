package vg.identity.frontend.vaadin.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.router.RouterLink;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.springframework.security.access.AccessDeniedException;
import vg.identity.frontend.vaadin.service.LocalizationService;

/** UI operation mechanics; eligibility and domain operations remain with callers. */
public final class UiActions {
    private UiActions() { }

    public static HorizontalLayout toolbar(Component... components) {
        var toolbar = new HorizontalLayout(components);
        toolbar.addClassName("action-toolbar");
        toolbar.setWidthFull();
        toolbar.setAlignItems(FlexComponent.Alignment.CENTER);
        toolbar.setJustifyContentMode(FlexComponent.JustifyContentMode.END);
        return toolbar;
    }

    public static Button refresh(LocalizationService localization, Runnable action) {
        var button = new Button(localization.i18n("ui.refresh"), VaadinIcon.REFRESH.create());
        button.addClassName("ui-refresh-action");
        button.setDisableOnClick(true);
        var pending = new java.util.concurrent.atomic.AtomicBoolean();
        button.addClickListener(event -> {
            if (!pending.compareAndSet(false, true)) return;
            var scope = button.getParent().orElse(null);
            try {
                action.run();
            } finally {
                pending.set(false);
                button.setEnabled(true);
                if (button.isAttached()) {
                    restoreActionFocus(button);
                } else if (scope != null && scope.isAttached()) {
                    scope.getChildren().filter(Button.class::isInstance).map(Button.class::cast)
                            .filter(candidate -> candidate.hasClassName("ui-refresh-action") && candidate.isVisible())
                            .findFirst().ifPresent(UiActions::restoreActionFocus);
                }
            }
        });
        return button;
    }

    /** Restore an available action control after focus is lost, preserving native input modality. */
    public static void restoreActionFocus(Component control) {
        // Vaadin otherwise forces a ring for programmatic focus, including pointer actions.
        // Restore a lost position without taking focus from a control used during the request.
        // Native keyboard-modality handling still supplies keyboard rings with this option.
        control.getElement().executeJs("""
                requestAnimationFrame(() => {
                    const active = document.activeElement;
                    if (this.isConnected && !this.disabled &&
                            (!active || active === document.body || active === this || this.contains(active))) {
                        this.focus({focusVisible: false});
                    }
                });
                """);
    }

    public static void parentLabel(RouterLink link, String label) {
        link.removeAll();
        link.add(VaadinIcon.ARROW_LEFT.create(), new com.vaadin.flow.component.Text(label));
        link.addClassName("navigation-back-button");
    }

    public static Checkbox permissionCheckbox(boolean granted, String label, BooleanSupplier permitted,
                                               Consumer<Boolean> write, Runnable success,
                                               Consumer<Exception> failure) {
        var checkbox = new Checkbox(granted);
        checkbox.setAriaLabel(label);
        checkbox.addAttachListener(event -> checkbox.getElement().executeJs("""
                if (!this.identityPermissionChangeBound) {
                    this.identityPermissionChangeBound = true;
                    this.identityPermissionDeepFocus = () => {
                        let active = document.activeElement;
                        while (active?.shadowRoot?.activeElement) active = active.shadowRoot.activeElement;
                        return active;
                    };
                    this.addEventListener('change', () => {
                        this.setAttribute('aria-busy', 'true');
                        this.disabled = true;
                        queueMicrotask(() => this.identityPermissionFocus = this.identityPermissionDeepFocus());
                    });
                }
                """));
        boolean[] committed = {granted};
        checkbox.setEnabled(permitted.getAsBoolean());
        checkbox.addValueChangeListener(event -> {
            if (!event.isFromClient()) {
                return;
            }
            checkbox.setEnabled(false);
            try {
                if (event.getValue() == committed[0]) return;
                if (!permitted.getAsBoolean()) {
                    throw new AccessDeniedException("ui.denied");
                }
                write.accept(event.getValue());
                committed[0] = event.getValue();
                success.run();
            } catch (Exception exception) {
                checkbox.setValue(committed[0]);
                failure.accept(exception);
            } finally {
                try {
                    checkbox.setEnabled(permitted.getAsBoolean());
                } catch (RuntimeException ignored) {
                    checkbox.setEnabled(false);
                }
                checkbox.getElement().setAttribute("aria-busy", "false");
                // Client pending properties must be acknowledged explicitly even when server
                // enabled-state updates coalesce back to their original value in one request.
                checkbox.getElement().executeJs("""
                        const previous = this.identityPermissionFocus;
                        this.disabled = $0;
                        this.setAttribute('aria-busy', 'false');
                        this.identityPermissionFocus = null;
                        if (!$0 && this.isConnected) requestAnimationFrame(() => {
                            const active = this.identityPermissionDeepFocus?.();
                            if (active === document.body || active === previous || this.contains(active)) {
                                this.focus({focusVisible: false});
                            }
                        });
                        """, !checkbox.isEnabled());
            }
        });
        return checkbox;
    }
}
