package vg.identity.frontend.vaadin.admin;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.TextField;
import java.util.Comparator;
import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.Dialogs;
import vg.identity.frontend.vaadin.ui.Notifications;
import vg.identity.frontend.vaadin.ui.UiActions;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import vg.identity.model.IdentityApplicationUserPrincipal;
import vg.identity.model.access.Permission;
import vg.identity.service.AuthorityChecker;
import vg.identity.service.IdentityApplicationClaimService;
import vg.unique.id.model.UniqueId;

final class IdentityApplicationClaimsDialog {
    private final UniqueId applicationUniqueId;
    private final UniqueId userUniqueId;
    private final IdentityApplicationClaimService claims;
    private final AuthorityChecker authorityChecker;
    private final LocalizationService localization;
    private final Dialog dialog;
    private final Grid<ClaimRow> grid = new Grid<>();
    private final Grid.Column<ClaimRow> revokeColumn;
    private final TextField scope;
    private final TextField claim;
    private final HorizontalLayout grantBar;
    private final Button close;
    private Runnable onClaimsChanged = () -> { };
    private final UiFeedback error = new UiFeedback();

    IdentityApplicationClaimsDialog(UniqueId applicationUniqueId, UniqueId userUniqueId, String userLabel,
                                    IdentityApplicationClaimService claims, AuthorityChecker authorityChecker,
                                    LocalizationService localization) {
        this.applicationUniqueId = applicationUniqueId;
        this.userUniqueId = userUniqueId;
        this.claims = claims;
        this.authorityChecker = authorityChecker;
        this.localization = localization;
        dialog = Dialogs.form(label("title"), Dialogs.Size.WIDE);
        Dialogs.configure(dialog, localization);
        dialog.setCloseOnOutsideClick(false);
        localization.configureGrid(grid);
        grid.setId("application-user-claims-grid");
        grid.setWidthFull();
        grid.setSelectionMode(Grid.SelectionMode.NONE);
        grid.setHeight("360px");
        grid.setEmptyStateText(label("empty"));
        grid.addColumn(ClaimRow::scope).setHeader(label("scope")).setAutoWidth(true);
        grid.addColumn(ClaimRow::claim).setHeader(label("claim")).setAutoWidth(true).setFlexGrow(1);
        revokeColumn = grid.addComponentColumn(this::revokeButton).setKey("revoke")
                .setHeader(localization.i18n("Actions")).setAutoWidth(true).setFlexGrow(0);
        revokeColumn.setVisible(false);
        scope = new TextField(label("scope"));
        scope.setValue(IdentityApplicationUserPrincipal.PERMISSIONS_SCOPE);
        scope.setRequiredIndicatorVisible(true);
        scope.setManualValidation(true);
        scope.setErrorMessage(label("scopeError"));
        claim = new TextField(label("claim"));
        claim.setRequiredIndicatorVisible(true);
        claim.setManualValidation(true);
        claim.setErrorMessage(label("claimError"));
        scope.addValueChangeListener(event -> {
            if (scope.isInvalid()) {
                scope.setInvalid(invalidScope());
                clearCorrectedValidation();
            }
        });
        claim.addValueChangeListener(event -> {
            if (claim.isInvalid()) {
                claim.setInvalid(claim.getValue().isBlank());
                clearCorrectedValidation();
            }
        });
        var grant = new Button(label("grant"), VaadinIcon.PLUS.create(), event -> grant());
        grant.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
        grantBar = new HorizontalLayout(scope, claim, grant);
        grantBar.setWidthFull();
        grantBar.setWrap(true);
        grantBar.setAlignItems(FlexComponent.Alignment.END);
        grantBar.setVisible(false);
        var recipient = userLabel == null || userLabel.isBlank() ? userUniqueId.toString()
                : userLabel + " (" + userUniqueId + ")";
        var recipientText = new Span(recipient);
        recipientText.addClassName("dialog-recipient");
        dialog.add(recipientText, grantBar, error, grid);
        close = new Button(localization.i18n("Close"), event -> Dialogs.cancel(dialog));
        dialog.getFooter().add(close);
    }

    void open() {
        dialog.open();
        refresh();
    }

    void close() {
        dialog.close();
    }

    void onClaimsChanged(Runnable listener) {
        onClaimsChanged = listener;
    }

    void refresh() {
        if (!dialog.isOpened()) {
            return;
        }
        error.clear();
        try {
            if (!updatePermissions()) {
                return;
            }
            var rows = claims.getUserClaims(applicationUniqueId, userUniqueId).entrySet().stream()
                    .flatMap(entry -> entry.getValue().stream().map(value -> new ClaimRow(entry.getKey(), value)))
                    .sorted(Comparator.comparing(ClaimRow::scope).thenComparing(ClaimRow::claim)).toList();
            grid.setItems(rows);
            grid.setVisible(true);
            grid.recalculateColumnWidths();
        } catch (AccessDeniedException ignored) {
            denyRead();
        } catch (RuntimeException ignored) {
            clearClaims();
            showError("loadError");
        }
    }

    private boolean updatePermissions() {
        if (!authorityChecker.hasAuthority(applicationUniqueId, Permission.App.READ)) {
            denyRead();
            return false;
        }
        grantBar.setVisible(authorityChecker.hasAuthority(applicationUniqueId, Permission.App.CLAIM_CREATE));
        revokeColumn.setVisible(authorityChecker.hasAuthority(applicationUniqueId, Permission.App.CLAIM_DELETE));
        return true;
    }

    private void grant() {
        mutate(Permission.App.CLAIM_CREATE, () -> {
            scope.setInvalid(invalidScope());
            claim.setInvalid(claim.getValue().isBlank());
            if (scope.isInvalid() || claim.isInvalid()) {
                showError("validation");
                return;
            }
            claims.grantClaim(applicationUniqueId, userUniqueId, scope.getValue(), claim.getValue());
            claim.clear();
            Dialogs.acceptChanges(dialog);
            Notifications.success(label("saved"));
            refresh();
            onClaimsChanged.run();
        });
    }

    private Button revokeButton(ClaimRow row) {
        var revoke = new Button(VaadinIcon.TRASH.create(), event -> mutate(Permission.App.CLAIM_DELETE, () ->
                Dialogs.confirmAction(localization, "ui.claim.revoke.title", "ui.claim.revoke.message", "Revoke",
                        userUniqueId + " / " + row.scope() + " / " + row.claim(),
                        () -> mutate(Permission.App.CLAIM_DELETE, () -> {
                            claims.revokeClaim(applicationUniqueId, userUniqueId, row.scope(), row.claim());
                            Notifications.success(label("removed"));
                            refresh();
                            onClaimsChanged.run();
                        }))));
        revoke.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
        revoke.setAriaLabel(label("revoke"));
        revoke.setTooltipText(label("revoke"));
        revoke.setVisible(revokeColumn.isVisible());
        return revoke;
    }

    private void mutate(String permission, Runnable action) {
        if (!dialog.isOpened()) {
            return;
        }
        error.clear();
        try {
            if (!updatePermissions()) {
                return;
            }
            if (!authorityChecker.hasAuthority(applicationUniqueId, permission)) {
                showError("denied");
                return;
            }
            action.run();
        } catch (AccessDeniedException ignored) {
            // A service can reject an authority that changed since rendering the dialog.
            clearClaims();
            try {
                if (updatePermissions()) {
                    showError("denied");
                }
            } catch (RuntimeException unavailable) {
                clearClaims();
                showError("denied");
            }
        } catch (IllegalArgumentException ignored) {
            showError("validation");
        } catch (RuntimeException ignored) {
            clearClaims();
            showError("error");
        }
    }

    private void denyRead() {
        clearClaims();
        showError("denied");
    }

    private void clearClaims() {
        grid.setItems(List.of());
        grid.setVisible(false);
        grantBar.setVisible(false);
        revokeColumn.setVisible(false);
    }

    private void showError(String key) {
        Dialogs.error(dialog, label(key));
        if (!grantBar.isVisible()) {
            UiActions.restoreActionFocus(close);
        }
    }

    private boolean invalidScope() {
        return scope.getValue().isBlank() || scope.getValue().trim().length() > 64;
    }

    private void clearCorrectedValidation() {
        if (!scope.isInvalid() && !claim.isInvalid()) {
            error.clear();
        }
    }

    private String label(String key) {
        return localization.i18n("application.details.claims." + key);
    }

    private record ClaimRow(String scope, String claim) {
    }
}
