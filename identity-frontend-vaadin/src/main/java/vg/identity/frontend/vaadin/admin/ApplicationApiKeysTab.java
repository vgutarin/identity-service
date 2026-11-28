package vg.identity.frontend.vaadin.admin;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.UiActions;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import vg.identity.frontend.vaadin.ui.UiLayouts;
import vg.identity.model.IdentityApiKey;
import vg.identity.model.IdentityApplication;
import vg.identity.model.access.Permission;
import vg.identity.service.AuthorityChecker;
import vg.identity.service.IdentityApiKeyService;

/** Application-owned collection; the detail header owns Refresh. */
final class ApplicationApiKeysTab extends VerticalLayout {
    private final IdentityApiKeyService keys;
    private final AuthorityChecker permissions;
    private final LocalizationService localization;
    private final ApplicationDialogs dialogs;
    private final Grid<IdentityApiKey> grid = new Grid<>(IdentityApiKey.class, false);
    private final UiFeedback feedback = new UiFeedback();
    private final Button generate;
    private IdentityApplication application;

    ApplicationApiKeysTab(IdentityApiKeyService keys, AuthorityChecker permissions,
                          LocalizationService localization, ApplicationDialogs dialogs) {
        this.keys = keys;
        this.permissions = permissions;
        this.localization = localization;
        this.dialogs = dialogs;
        setId("application-api-keys-panel");
        UiLayouts.collection(this, grid);
        localization.configureGrid(grid);
        grid.setId("application-api-keys-grid");
        grid.setSelectionMode(Grid.SelectionMode.NONE);
        grid.setEmptyStateText(localization.i18n("No API keys found"));
        grid.addColumn(IdentityApiKey::label).setHeader(localization.i18n("Label")).setAutoWidth(true);
        grid.addColumn(key -> localization.formatDateTime(key.expiresAt()))
                .setHeader(localization.i18n("Expires")).setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(key -> UiLayouts.status(
                        localization.i18n(key.revokedAt() == null ? "Active" : "Revoked"), key.revokedAt() == null))
                .setHeader(localization.i18n("Status")).setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(this::revokeButton).setKey("actions")
                .setHeader(localization.i18n("Actions")).setAutoWidth(true).setFlexGrow(0);
        generate = new Button(localization.i18n("Generate API key"), VaadinIcon.PLUS.create(), event -> {
            if (canWrite()) {
                var current = application;
                dialogs.openIssueApiKeyDialog(current, () -> refreshIfCurrent(current));
            } else if (application != null) {
                refresh(application);
            }
        });
        generate.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        add(UiActions.toolbar(generate), feedback, grid);
        clear();
    }

    void refresh(IdentityApplication application) {
        clear();
        this.application = application;
        setVisible(true);
        try {
            if (!permissions.hasAuthority(application.getUniqueId(), Permission.App.READ)) {
                feedback.error(localization.i18n("ui.error"));
                return;
            }
            grid.setItems(keys.findForApplication(application.getUniqueId()));
            grid.setVisible(true);
            var canWrite = canWrite();
            generate.setVisible(canWrite);
            grid.getColumnByKey("actions").setVisible(canWrite);
            grid.recalculateColumnWidths();
        } catch (RuntimeException ignored) {
            grid.setItems();
            grid.setVisible(false);
            feedback.error(localization.i18n("ui.error"));
        }
    }

    void clear() {
        application = null;
        grid.setItems();
        grid.setVisible(false);
        grid.getColumnByKey("actions").setVisible(false);
        generate.setVisible(false);
        feedback.clear();
        setVisible(false);
    }

    private boolean canWrite() {
        return application != null
                && permissions.hasAuthority(application.getUniqueId(), Permission.App.READ)
                && permissions.hasAuthority(application.getUniqueId(), Permission.App.UPDATE);
    }

    private void refreshIfCurrent(IdentityApplication current) {
        if (application != null && application.getUniqueId().equals(current.getUniqueId())) {
            refresh(current);
        }
    }

    private Button revokeButton(IdentityApiKey key) {
        var revoke = new Button(localization.i18n("Revoke"), VaadinIcon.BAN.create(), event -> {
            if (canWrite()) {
                var current = application;
                dialogs.confirmRevokeKey(current, key, () -> refreshIfCurrent(current), feedback::error);
            } else if (application != null) {
                refresh(application);
            }
        });
        revoke.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY);
        revoke.setVisible(key.revokedAt() == null && canWrite());
        return revoke;
    }
}
