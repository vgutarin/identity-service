package vg.identity.frontend.vaadin.admin;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextField;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import vg.identity.model.access.Permission;
import vg.identity.service.AuthorityChecker;
import vg.identity.service.IdentityApplicationClaimService;
import vg.unique.id.model.UniqueId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@ViewPackages(classes = IdentityApplicationDetails.class)
class IdentityApplicationClaimsDialogTest extends BrowserlessTest {
    private static final UniqueId APP = new UniqueId(42L);
    private static final UniqueId USER = new UniqueId(2L);
    @Mock private IdentityApplicationClaimService claims;
    @Mock private AuthorityChecker permissions;
    @Mock private LocalizationService localization;
    private IdentityApplicationClaimsDialog subject;

    @BeforeEach
    void setUp() {
        when(localization.i18n(anyString())).thenAnswer(call -> call.getArgument(0));
        subject = new IdentityApplicationClaimsDialog(APP, USER, "Alice", claims, permissions, localization);
    }

    @ParameterizedTest
    @CsvSource({"false,false", "true,false", "false,true", "true,true"})
    void open_whenGrantAndRevokePermissionsDiffer_gatesTheCommandsIndependently(boolean create, boolean delete) {
        when(permissions.hasAuthority(APP, Permission.App.READ)).thenReturn(true);
        when(permissions.hasAuthority(APP, Permission.App.CLAIM_CREATE)).thenReturn(create);
        when(permissions.hasAuthority(APP, Permission.App.CLAIM_DELETE)).thenReturn(delete);
        when(claims.getUserClaims(APP, USER)).thenReturn(Map.of(), Map.of("permissions", Set.of("read")));

        subject.open();

        assertThat(button("grant").getParent().orElseThrow().isVisible()).isEqualTo(create);
        assertThat(test(grid()).size()).isZero();
        assertThat(grid().getColumnByKey("revoke").isVisible()).isEqualTo(delete);

        subject.refresh();

        assertThat(test(grid()).size()).isEqualTo(1);
        assertThat(grid().getColumnByKey("revoke").isVisible()).isEqualTo(delete);
        assertThat(field("scope").getValue()).isEqualTo("permissions");
        assertThat(find(Span.class, dialog()).all()).extracting(Span::getText).contains("Alice (" + USER + ")");
        assertThat(dialog().isCloseOnOutsideClick()).isFalse();
        assertThat(find(Button.class, dialog()).all()).noneMatch(button -> button.hasClassName("ui-refresh-action"));
    }

    @Test
    void open_whenReadPermissionIsMissing_skipsLoadingAndHidesControls() {
        subject.open();

        assertThat(grid().isVisible()).isFalse();
        assertThat(button("grant").getParent().orElseThrow().isVisible()).isFalse();
        assertThat(error()).endsWith("denied");
        verifyNoInteractions(claims);
    }

    @Test
    void open_whenClaimsHaveDifferentScopesAndNames_sortsByScopeThenClaim() {
        allowWrites();
        when(claims.getUserClaims(APP, USER)).thenReturn(Map.of("z", Set.of("a"), "a", Set.of("z", "b")));

        subject.open();

        assertThat(test(grid()).getCellText(0, 0)).isEqualTo("a");
        assertThat(test(grid()).getCellText(0, 1)).isEqualTo("b");
        assertThat(test(grid()).getCellText(1, 1)).isEqualTo("z");
        assertThat(test(grid()).getCellText(2, 0)).isEqualTo("z");
    }

    @ParameterizedTest
    @ValueSource(strings = {"blankScope", "blankClaim", "longScope"})
    void grant_whenRequiredFieldsAreInvalid_blocksTheServiceCall(String invalid) {
        allowWrites();
        subject.open();
        field("scope").setValue(invalid.equals("blankScope") ? "   "
                : invalid.equals("longScope") ? "x".repeat(65) : "permissions");
        field("claim").setValue(invalid.equals("blankClaim") ? "   " : "read");

        var ui = UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();
        button("grant").click();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        var invocations = ui.getInternals().dumpPendingJavaScriptInvocations();

        assertThat(error()).endsWith("validation");
        assertThat(field("scope").isInvalid()).isEqualTo(!invalid.equals("blankClaim"));
        assertThat(field("claim").isInvalid()).isEqualTo(invalid.equals("blankClaim"));
        var firstInvalid = invalid.equals("blankClaim") ? field("claim") : field("scope");
        assertThat(invocations).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(firstInvalid.getElement());
        });
        assertThat(invocations).noneMatch(invocation -> invocation.getInvocation().getExpression().contains("scrollIntoView"));
        verify(claims, never()).grantClaim(any(), any(), anyString(), anyString());
    }

    @Test
    void editGrantFields_whenInvalidValuesAreCorrected_clearsOnlyTheirErrorsWithoutGranting() {
        allowWrites();
        subject.open();
        field("scope").clear();
        test(button("grant")).click();
        assertThat(field("scope").isInvalid()).isTrue();
        assertThat(field("claim").isInvalid()).isTrue();

        field("scope").setValue(" " + "x".repeat(64) + " ");

        assertThat(field("scope").isInvalid()).isFalse();
        assertThat(field("claim").isInvalid()).isTrue();
        assertThat(feedback().isVisible()).isTrue();

        field("claim").setValue("orders.read");

        assertThat(field("claim").isInvalid()).isFalse();
        assertThat(feedback().isVisible()).isFalse();
        verify(claims, never()).grantClaim(any(), any(), anyString(), anyString());
    }

    @Test
    void editGrantFields_whenDraftWasNeverSubmitted_leavesValidationAndRequestFeedbackAlone() {
        allowWrites();
        subject.open();
        field("scope").clear();
        field("claim").setValue("draft");
        assertThat(field("scope").isInvalid()).isFalse();
        assertThat(field("claim").isInvalid()).isFalse();
        assertThat(feedback().isVisible()).isFalse();
        field("scope").setValue("permissions");
        doThrow(new IllegalStateException("private-details")).when(claims).grantClaim(APP, USER, "permissions", "draft");
        test(button("grant")).click();

        field("claim").setValue("changed draft");

        assertThat(feedback().isVisible()).isTrue();
        assertThat(error()).endsWith("error").doesNotContain("private-details");
    }

    @Test
    void grant_whenMaximumLengthScopeHasPadding_delegatesNormalizationToTheService() {
        allowWrites();
        subject.open();
        var scope = " " + "x".repeat(64) + " ";
        field("scope").setValue(scope);
        field("claim").setValue("read");

        test(button("grant")).click();

        verify(claims).grantClaim(APP, USER, scope, "read");
    }

    @Test
    void grant_whenSelectedIdsAndClaimAreValid_savesClearsClaimAndReloadsRows() {
        allowWrites();
        var changes = new AtomicInteger();
        subject.onClaimsChanged(changes::incrementAndGet);
        when(claims.getUserClaims(APP, USER)).thenReturn(Map.of(), Map.of("permissions", Set.of("orders.read")));
        subject.open();
        assertThat(grid().getColumnByKey("revoke").isVisible()).isTrue();
        field("claim").setValue("Orders.READ");

        test(button("grant")).click();

        verify(claims).grantClaim(APP, USER, "permissions", "Orders.READ");
        assertThat(field("claim").getValue()).isEmpty();
        assertThat(grid().getColumnByKey("revoke").isVisible()).isTrue();
        assertThat(test(grid()).getCellText(0, 1)).isEqualTo("orders.read");
        assertThat(changes).hasValue(1);
    }

    @Test
    void revoke_whenSelectedClaimIsConfirmed_removesItAndReloadsRows() {
        allowWrites();
        var changes = new AtomicInteger();
        subject.onClaimsChanged(changes::incrementAndGet);
        when(claims.getUserClaims(APP, USER)).thenReturn(Map.of("features", Set.of("beta")), Map.of());
        subject.open();
        var revoke = (Button) test(grid()).getCellComponent(0, "revoke");
        assertThat(revoke.getAriaLabel()).contains("application.details.claims.revoke");

        test(revoke).click();
        if (find(ConfirmDialog.class).exists()) {
            var confirmation = find(ConfirmDialog.class).single();
            ComponentUtil.fireEvent(confirmation, new ConfirmDialog.ConfirmEvent(confirmation, true));
        }

        verify(claims).revokeClaim(APP, USER, "features", "beta");
        assertThat(grid().getListDataView().getItemCount()).isZero();
        assertThat(grid().getColumnByKey("revoke").isVisible()).isTrue();
        assertThat(changes).hasValue(1);
    }

    @Test
    void grant_whenCreateWasRevoked_preservesDraftAndHidesGrant() {
        allowWrites();
        subject.open();
        var grant = button("grant");
        field("claim").setValue("draft");
        when(permissions.hasAuthority(APP, Permission.App.CLAIM_CREATE)).thenReturn(false);

        test(grant).click();

        assertThat(field("claim").getValue()).isEqualTo("draft");
        assertThat(grant.getParent().orElseThrow().isVisible()).isFalse();
        assertThat(error()).endsWith("denied");
        verify(claims, never()).grantClaim(any(), any(), anyString(), anyString());
    }

    @Test
    void revoke_whenDeleteWasRevoked_doesNotCallService() {
        allowWrites();
        when(claims.getUserClaims(APP, USER)).thenReturn(Map.of("permissions", Set.of("read")));
        subject.open();
        var revoke = (Button) test(grid()).getCellComponent(0, "revoke");
        when(permissions.hasAuthority(APP, Permission.App.CLAIM_DELETE)).thenReturn(false);

        test(revoke).click();
        if (find(ConfirmDialog.class).exists()) {
            var confirmation = find(ConfirmDialog.class).single();
            ComponentUtil.fireEvent(confirmation, new ConfirmDialog.ConfirmEvent(confirmation, true));
        }

        assertThat(grid().getColumnByKey("revoke").isVisible()).isFalse();
        assertThat(error()).endsWith("denied");
        verify(claims, never()).revokeClaim(any(), any(), anyString(), anyString());
    }

    @Test
    void refresh_whenReadWasRevoked_clearsPreviouslyLoadedClaims() {
        allowWrites();
        when(claims.getUserClaims(APP, USER)).thenReturn(Map.of("permissions", Set.of("read")));
        subject.open();
        when(permissions.hasAuthority(APP, Permission.App.READ)).thenReturn(false);

        subject.refresh();

        assertThat(grid().getListDataView().getItemCount()).isZero();
        assertThat(grid().isVisible()).isFalse();
        assertThat(button("grant").getParent().orElseThrow().isVisible()).isFalse();
        assertThat(error()).endsWith("denied");
    }

    @Test
    void grant_whenServiceDenies_preservesDraftAndRechecksControls() {
        allowWrites();
        var changes = new AtomicInteger();
        subject.onClaimsChanged(changes::incrementAndGet);
        subject.open();
        field("claim").setValue("draft");
        doAnswer(call -> {
            when(permissions.hasAuthority(APP, Permission.App.CLAIM_CREATE)).thenReturn(false);
            throw new AccessDeniedException("private-details");
        }).when(claims).grantClaim(APP, USER, "permissions", "draft");

        test(button("grant")).click();

        assertThat(field("claim").getValue()).isEqualTo("draft");
        assertThat(button("grant").getParent().orElseThrow().isVisible()).isFalse();
        assertThat(error()).endsWith("denied").doesNotContain("private-details");
        assertThat(changes).hasValue(0);
    }

    @Test
    void grant_whenUnexpectedFailure_preservesDraftAndSanitizesError() {
        allowWrites();
        subject.open();
        field("claim").setValue("draft");
        doThrow(new IllegalStateException("private-details")).when(claims).grantClaim(APP, USER, "permissions", "draft");

        var ui = UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();
        button("grant").click();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        var invocations = ui.getInternals().dumpPendingJavaScriptInvocations();

        assertThat(field("claim").getValue()).isEqualTo("draft");
        assertThat(error()).endsWith("error").doesNotContain("private-details");
        var close = find(Button.class, dialog()).all().stream()
                .filter(button -> button.getText().equals("Close")).findFirst().orElseThrow();
        assertThat(invocations).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(close.getElement());
        });
    }

    @Test
    void open_whenReopenedAfterReadFailure_retriesWithoutARefreshButton() {
        allowWrites();
        when(claims.getUserClaims(APP, USER)).thenThrow(new IllegalStateException("private-details"))
                .thenReturn(Map.of("permissions", Set.of("read")));
        subject.open();
        assertThat(error()).endsWith("loadError").doesNotContain("private-details");
        assertThat(grid().isVisible()).isFalse();

        assertThat(find(Button.class, dialog()).all()).noneMatch(button -> button.hasClassName("ui-refresh-action"));
        subject.close();
        subject.open();

        assertThat(test(grid()).size()).isEqualTo(1);
    }

    private Stream<Component> descendants(Component root) {
        return root.getChildren().flatMap(child -> Stream.concat(
                Stream.of(child), descendants(child)));
    }

    private void allowWrites() {
        lenient().when(permissions.hasAuthority(eq(APP), anyString())).thenReturn(true);
    }

    private Dialog dialog() {
        return find(Dialog.class).single();
    }

    private Grid<?> grid() {
        return dialog().getChildren().filter(Grid.class::isInstance).map(Grid.class::cast).findFirst().orElseThrow();
    }

    private TextField field(String key) {
        return descendants(dialog()).filter(TextField.class::isInstance).map(TextField.class::cast)
                .filter(field -> field.getLabel().equals("application.details.claims." + key)).findFirst().orElseThrow();
    }

    private Button button(String key) {
        return descendants(dialog()).filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.getText().equals("application.details.claims." + key))
                .findFirst().orElseThrow();
    }

    private UiFeedback feedback() {
        return dialog().getChildren().filter(UiFeedback.class::isInstance).map(UiFeedback.class::cast)
                .findFirst().orElseThrow();
    }

    private String error() {
        return feedback().getText();
    }
}
