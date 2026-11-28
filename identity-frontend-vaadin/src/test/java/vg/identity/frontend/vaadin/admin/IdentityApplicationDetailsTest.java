package vg.identity.frontend.vaadin.admin;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.browserless.SpringSecurityContextHandler;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.DescriptionList;
import com.vaadin.flow.component.sidenav.SideNavItem;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.Location;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.RouteConfiguration;
import com.vaadin.flow.router.RouterLink;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;
import vg.identity.frontend.vaadin.auth.LoginView;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.service.TelegramWebhookUiTasks;
import vg.identity.frontend.vaadin.ui.LocalePicker;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import vg.identity.model.IdentityApplication;
import vg.identity.model.IdentityApplicationClaimUser;
import vg.identity.model.IdentityApplicationMessage;
import vg.identity.model.IdentityApplicationMessageRequest;
import vg.identity.model.IdentityApplicationUser;
import vg.identity.model.IdentityMessageFailureCode;
import vg.identity.model.IdentityMessageStatus;
import vg.identity.model.IdentityMessageSubmission;
import vg.identity.model.IdentityWorkspace;
import vg.identity.model.access.Permission;
import vg.identity.model.principal.IdentityInternalUser;
import vg.identity.service.AuthorityChecker;
import vg.identity.service.IdentityApiKeyService;
import vg.identity.service.IdentityApplicationClaimService;
import vg.identity.service.IdentityApplicationMessageService;
import vg.identity.service.IdentityApplicationService;
import vg.identity.service.IdentityApplicationUserService;
import vg.identity.service.IdentityUserService;
import vg.identity.service.IdentityWorkspaceService;
import vg.unique.id.model.UniqueId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:fe-application-details-test;DB_CLOSE_DELAY=-1;MODE=MySQL;DATABASE_TO_LOWER=TRUE")
@ActiveProfiles("test")
class IdentityApplicationDetailsTest extends SpringBrowserlessTest {
    private static final UniqueId ID = new UniqueId(42L);
    @MockitoBean private IdentityApplicationService applications;
    @MockitoBean private IdentityApplicationUserService members;
    @MockitoBean private IdentityApplicationMessageService messages;
    @MockitoBean private AuthorityChecker permissions;
    @MockitoBean private IdentityApplicationClaimService claims;
    @MockitoBean private IdentityUserService users;
    @MockitoBean private IdentityWorkspaceService workspaces;
    @MockitoBean private IdentityApiKeyService apiKeys;
    @Autowired private LocalizationService localization;
    @Autowired private ObjectMapper objectMapper;
    private IdentityApplication application;

    @BeforeEach
    void setUp() {
        authenticate("owner", "OWNER");
        localization.setCurrentLocale(Locale.ENGLISH);
        application = IdentityApplication.builder().uniqueId(ID).workspaceUniqueId(7L).name("Sample app")
                .uri("https://t.me/sample_app").payload("never-show-this-token").createdAt(Instant.EPOCH)
                .updatedAt(Instant.EPOCH).build();
        when(applications.getById(ID)).thenReturn(application);
        when(permissions.hasAuthority(eq(ID), anyString())).thenReturn(true);
        when(permissions.hasAuthority(eq(new UniqueId(7L)), anyString())).thenReturn(true);
        when(members.findUsers(ID)).thenReturn(List.of(IdentityApplicationUser.builder().uniqueId(new UniqueId(2L))
                .displayName("Alice").firstAuthenticatedAt(Instant.EPOCH).lastAuthenticatedAt(Instant.EPOCH).build()));
        when(messages.findMessages(ID, 0, 50)).thenReturn(new PageImpl<>(List.of(message())));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void navigate_whenOwnerOpensDetails_showsLocalizedShellAndSafeDetails() {
        var view = navigate("admin/applications/" + ID, IdentityApplicationDetails.class);

        assertThat(view.getPageTitle()).isEqualTo("Application details");
        assertThat(find(H1.class).all()).anyMatch(title -> title.getText().equals("Application details"));
        assertThat(view.getElement().getOuterHTML()).doesNotContain("never-show-this-token");
        assertThat(find(DescriptionList.Term.class, view).all()).extracting(DescriptionList.Term::getText)
                .containsExactly(localization.i18n("application.details.id"), localization.i18n("application.details.uri"));
        assertThat(find(DescriptionList.Description.class, view).all()).extracting(DescriptionList.Description::getText)
                .containsExactly(ID.toString(), "https://t.me/sample_app");
        assertThat(test(grid("application-members-grid")).getCellText(0, 0)).isEqualTo("Alice");
        verifyNoInteractions(messages);
        verifyNoInteractions(users, claims);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void openMemberClaims_whenMemberIsSelected_showsLocalizedSharedDialogWithoutLoadingDirectory(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(claims.getUserClaims(ID, new UniqueId(2L))).thenReturn(Map.of("permissions", Set.of("orders.read")));
        navigate("admin/applications/" + ID, IdentityApplicationDetails.class);
        var action = memberAction("claims");
        assertThat(action.getText()).isEmpty();
        assertThat(action.getTooltip().getText()).isEqualTo(localization.i18n("application.details.claims.action"));

        test(action).click();

        var dialog = find(Dialog.class).single();
        assertThat(dialog.getHeaderTitle()).isEqualTo(localization.i18n("application.details.claims.title"));
        assertThat(find(Span.class, dialog).all()).extracting(Span::getText).contains("Alice (" + new UniqueId(2L) + ")");
        assertThat(test(grid("application-user-claims-grid")).getCellText(0, 1)).isEqualTo("orders.read");
        assertThat(claimField("scope").getLabel()).isEqualTo(localization.i18n("application.details.claims.scope"));
        verifyNoInteractions(users);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void grantClaim_whenMemberInputIsInvalid_focusesTheLocalizedErrorAndClearsItOnCorrection(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        navigate("admin/applications/" + ID, IdentityApplicationDetails.class);
        test(memberAction("claims")).click();
        var dialog = find(Dialog.class).single();
        var scope = claimField("scope");
        var claim = claimField("claim");
        scope.clear();
        var ui = UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        claimButton("grant").click();

        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        var invocations = ui.getInternals().dumpPendingJavaScriptInvocations();
        assertThat(scope.isInvalid()).isTrue();
        assertThat(claim.isInvalid()).isTrue();
        assertThat(scope.getErrorMessage()).isEqualTo(localization.i18n("application.details.claims.scopeError"));
        assertThat(claim.getErrorMessage()).isEqualTo(localization.i18n("application.details.claims.claimError"));
        var feedback = find(UiFeedback.class, dialog).single();
        assertThat(feedback.getText()).isEqualTo(localization.i18n("application.details.claims.validation"));
        assertThat(feedback.getElement().getAttribute("role")).isEqualTo("alert");
        assertThat(invocations).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(scope.getElement());
        });

        scope.setValue("permissions");
        assertThat(scope.isInvalid()).isFalse();
        assertThat(claim.isInvalid()).isTrue();
        assertThat(feedback.isVisible()).isTrue();
        claim.setValue("orders.read");
        assertThat(claim.isInvalid()).isFalse();
        assertThat(feedback.isVisible()).isFalse();
        assertThat(dialog.isOpened()).isTrue();
        verify(claims, never()).grantClaim(any(), any(), anyString(), anyString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void grantClaim_whenWriteFailsAndControlsDisappear_keepsSafeFeedbackAndFocusesClose(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        navigate("admin/applications/" + ID, IdentityApplicationDetails.class);
        test(memberAction("claims")).click();
        var dialog = find(Dialog.class).single();
        var claim = claimField("claim");
        claim.setValue("draft.read");
        doThrow(new IllegalStateException("private-details"))
                .when(claims).grantClaim(ID, new UniqueId(2L), "permissions", "draft.read");
        var ui = UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        claimButton("grant").click();

        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        var invocations = ui.getInternals().dumpPendingJavaScriptInvocations();
        var feedback = find(UiFeedback.class, dialog).single();
        assertThat(feedback.getText()).isEqualTo(localization.i18n("application.details.claims.error"))
                .doesNotContain("private-details");
        assertThat(claim.getValue()).isEqualTo("draft.read");
        var close = find(Button.class, dialog).all().stream()
                .filter(button -> button.getText().equals(localization.i18n("Close"))).findFirst().orElseThrow();
        assertThat(invocations).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(close.getElement());
        });
        assertThat(dialog.isOpened()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void openClaims_whenNonmemberIsSelected_supportsGrantAndRevokeInSharedDialog(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        var outside = IdentityInternalUser.builder().uniqueId(new UniqueId(99L)).username("outside-app").build();
        when(permissions.hasAuthority(Permission.User.READ)).thenReturn(true);
        when(users.findAll()).thenReturn(List.of(outside));
        var row = IdentityApplicationClaimUser.builder().uniqueId(outside.getUniqueId()).displayName(outside.getUsername()).build();
        when(claims.findUsersWithClaims(ID)).thenReturn(List.of(), List.of(row), List.of());
        when(claims.getUserClaims(ID, outside.getUniqueId())).thenReturn(Map.of(),
                Map.of("permissions", Set.of("orders.read")), Map.of());
        UI.getCurrent().navigate("admin/applications/" + ID, QueryParameters.simple(Map.of("tab", "claims")));
        var claimUsers = grid("application-claim-users-grid");
        assertThat(claimUsers.getColumnByKey("claims").isVisible()).isTrue();
        openUserPicker();
        var picker = userPicker();
        var option = picker.getListDataView().getItem(0);
        assertThat(picker.getItemLabelGenerator().apply(option)).isEqualTo("outside-app (" + outside.getUniqueId() + ")");
        var manage = claimButton("action");
        assertThat(manage.isEnabled()).isFalse();
        picker.setValue(option);
        test(manage).click();
        var grid = grid("application-user-claims-grid");
        assertThat(grid.getColumnByKey("revoke").isVisible()).isTrue();
        claimField("claim").setValue("orders.read");

        test(claimButton("grant")).click();

        verify(claims).grantClaim(ID, outside.getUniqueId(), "permissions", "orders.read");
        assertThat(claimField("claim").getValue()).isEmpty();
        assertThat(claimUsers.getListDataView().getItemCount()).isEqualTo(1);
        assertThat(claimUsers.getColumnByKey("claims").isVisible()).isTrue();
        assertThat(grid.getColumnByKey("revoke").isVisible()).isTrue();
        test((Button) test(grid).getCellComponent(0, "revoke")).click();
        var confirmation = find(ConfirmDialog.class).single();
        ComponentUtil.fireEvent(confirmation, new ConfirmDialog.ConfirmEvent(confirmation, true));
        verify(claims).revokeClaim(ID, outside.getUniqueId(), "permissions", "orders.read");
        assertThat(test(grid).size()).isZero();
        assertThat(grid.getColumnByKey("revoke").isVisible()).isTrue();
        assertThat(claimUsers.getListDataView().getItemCount()).isZero();
        assertThat(claimUsers.getColumnByKey("claims").isVisible()).isTrue();
        verifyNoInteractions(members, messages);
    }

    @Test
    void refreshMembers_whenResultsBecomeEmptyOrPopulated_keepsAuthorizedActionsColumn() {
        var member = IdentityApplicationUser.builder().uniqueId(new UniqueId(2L)).displayName("Member").build();
        when(members.findUsers(ID)).thenReturn(List.of(), List.of(member), List.of());
        navigate("admin/applications/" + ID, IdentityApplicationDetails.class);
        var grid = grid("application-members-grid");
        var actions = grid.getColumnByKey("actions");
        var refresh = find(Button.class).all().stream().filter(button -> button.hasClassName("ui-refresh-action"))
                .findFirst().orElseThrow();
        assertThat(actions.isVisible()).isTrue();

        test(refresh).click();

        assertThat(actions.isVisible()).isTrue();
        assertThat(memberAction("claims").isVisible()).isTrue();

        test(refresh).click();

        assertThat(actions.isVisible()).isTrue();
        assertThat(test(grid).size()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void refresh_whenApplicationLookupRecovers_restoresLocalizedDetails(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        UI.getCurrent().navigate("admin/applications/" + ID, QueryParameters.simple(Map.of("tab", "messages")));
        var view = (IdentityApplicationDetails) getCurrentView();
        var refresh = find(Button.class, view).all().stream().filter(button -> button.hasClassName("ui-refresh-action"))
                .findFirst().orElseThrow();
        when(applications.getById(ID)).thenThrow(new IllegalStateException("private lookup failure")).thenReturn(application);

        test(refresh).click();

        assertThat(find(Span.class, view).all()).extracting(Span::getText)
                .contains(localization.i18n("application.details.loadError")).doesNotContain("private lookup failure");
        assertThat(find(Grid.class, view).all()).isEmpty();
        assertThat(refresh.isEnabled()).isTrue();
        test(refresh).click();

        assertThat(find(Tabs.class, view).single().getSelectedTab().getLabel())
                .isEqualTo(localization.i18n("application.details.messages"));
        assertThat(test(grid("application-messages-grid")).size()).isEqualTo(1);
        verifyNoInteractions(members, claims, apiKeys);
    }

    @Test
    void openClaims_whenAccessIsReadOnly_hidesWriteControls() {
        when(permissions.hasAuthority(ID, Permission.App.CLAIM_CREATE)).thenReturn(false);
        when(permissions.hasAuthority(ID, Permission.App.CLAIM_DELETE)).thenReturn(false);
        when(claims.getUserClaims(ID, new UniqueId(2L))).thenReturn(Map.of("permissions", Set.of("read")));
        navigate("admin/applications/" + ID, IdentityApplicationDetails.class);

        test(memberAction("claims")).click();

        assertThat(claimButton("grant").getParent().orElseThrow().isVisible()).isFalse();
        assertThat(grid("application-user-claims-grid").getColumnByKey("revoke").isVisible()).isFalse();
        assertThat(test(grid("application-user-claims-grid")).size()).isEqualTo(1);
    }

    @Test
    void changeLocale_whenClaimsTabIsOpen_reloadsItWithoutAnOldDrawerRoute() {
        when(permissions.hasAuthority(Permission.User.READ)).thenReturn(true);
        when(users.findAll()).thenReturn(List.of());
        navigate("admin/applications/" + ID, IdentityApplicationDetails.class);
        UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations();
        test(find(Tabs.class).single()).select(localization.i18n("application.details.claims"));
        var location = historyLocation();
        assertThat(location.getQueryParameters().getSingleParameter("tab")).contains("claims");
        var picker = find(LocalePicker.class).single();
        test(picker).selectItem(localization.i18n("locale.short.uk-UA"));

        UI.getCurrent().navigate(location.getPath(), location.getQueryParameters());

        assertThat(find(Tabs.class).single().getSelectedTab().getLabel()).isEqualTo(localization.i18n("application.details.claims"));
        openUserPicker();
        assertThat(userPicker().getLabel()).isEqualTo(localization.i18n("application.details.claims.user"));
        assertThat(find(SideNavItem.class).all()).extracting(SideNavItem::getPath).doesNotContain("admin/application-claims");
        assertThat(RouteConfiguration.forSessionScope().getRoute("admin/application-claims")).isEmpty();
    }

    @Test
    void navigate_whenApplicationChanges_closesClaimsDialogAndClearsSelection() {
        when(permissions.hasAuthority(Permission.User.READ)).thenReturn(true);
        var user = IdentityInternalUser.builder().uniqueId(new UniqueId(99L)).username("outside-app").build();
        when(users.findAll()).thenReturn(List.of(user));
        UI.getCurrent().navigate("admin/applications/" + ID, QueryParameters.simple(Map.of("tab", "claims")));
        openUserPicker();
        userPicker().setValue(userPicker().getListDataView().getItem(0));
        var manage = claimButton("action");
        test(manage).click();
        var dialog = find(Dialog.class).single();
        var other = new UniqueId(43L);
        when(applications.getById(other)).thenReturn(IdentityApplication.builder().uniqueId(other)
                .workspaceUniqueId(7L).name("Other app").build());
        when(permissions.hasAuthority(eq(other), anyString())).thenReturn(true);

        UI.getCurrent().navigate("admin/applications/" + other, QueryParameters.simple(Map.of("tab", "claims")));

        assertThat(dialog.isOpened()).isFalse();
        openUserPicker();
        assertThat(userPicker().getValue()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"messages", "claims", "api-keys"})
    void refresh_whenTabAccessIsLost_updatesHistoryToThePermittedTab(String selected) {
        UI.getCurrent().navigate("admin/applications/" + ID,
                QueryParameters.simple(Map.of("tab", selected, "filter", "fixture")));
        UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations();
        when(permissions.hasAuthority(ID, selected.equals("messages") ? Permission.App.MESSAGE_READ : Permission.App.READ))
                .thenReturn(false);
        var refresh = find(Button.class).all().stream().filter(button -> button.hasClassName("ui-refresh-action"))
                .findFirst().orElseThrow();

        test(refresh).click();

        var expected = selected.equals("messages") ? "members" : "messages";
        assertThat(historyLocation().getQueryParameters().getParameters())
                .isEqualTo(Map.of("tab", List.of(expected), "filter", List.of("fixture")));
        assertThat(find(Tabs.class).single().getSelectedTab().getLabel())
                .isEqualTo(localization.i18n("application.details." + expected));
    }

    private void openUserPicker() {
        var action = find(Button.class).all().stream().filter(button -> button.getText().equals(
                localization.i18n("application.details.claims.manageUser"))).findFirst().orElseThrow();
        test(action).click();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void filterUsers_whenPickerHasNoMatches_showsLocalizedEmptyAndFilteredStatesWithoutGranting(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(permissions.hasAuthority(Permission.User.READ)).thenReturn(true);
        var user = IdentityInternalUser.builder().uniqueId(new UniqueId(99L)).username("Alpha").build();
        when(users.findAll()).thenReturn(List.of(), List.of(user));
        UI.getCurrent().navigate("admin/applications/" + ID, QueryParameters.simple(Map.of("tab", "claims")));
        var invoker = find(Button.class).all().stream().filter(button -> button.getText().equals(
                localization.i18n("application.details.claims.manageUser"))).findFirst().orElseThrow();
        openUserPicker();
        assertThat(((Span) userPicker().getHelperComponent()).getText())
                .isEqualTo(localization.i18n("application.details.claims.usersEmpty"));
        assertThat(claimButton("action").isEnabled()).isFalse();
        UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations();
        find(Dialog.class).single().close();
        UI.getCurrent().getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations())
                .anySatisfy(invocation -> assertThat(invocation.getInvocation().getParameters()).contains(invoker.getElement()));

        openUserPicker();
        var picker = userPicker();
        picker.setOpened(true);
        picker.getElement().setProperty("filter", "not-present");
        var status = (Span) picker.getHelperComponent();
        assertThat(status.getText()).isEqualTo(localization.i18n("ui.picker.noMatches"));
        assertThat(status.getElement().getAttribute("role")).isEqualTo("status");
        assertThat(picker.getValue()).isNull();
        assertThat(claimButton("action").isEnabled()).isFalse();
        picker.getElement().setProperty("filter", "ALP");
        assertThat(picker.getHelperComponent()).isNull();
        picker.setValue(picker.getListDataView().getItem(0));
        assertThat(claimButton("action").isEnabled()).isTrue();
        verify(claims, never()).grantClaim(any(), any(), anyString(), anyString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void openClaimsRow_whenExistingGrantIsSelected_showsLocalizedDialogWithoutLoadingDirectory(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        var user = IdentityApplicationClaimUser.builder().uniqueId(new UniqueId(2L)).displayName("Alice").build();
        when(claims.findUsersWithClaims(ID)).thenReturn(List.of(user));
        when(claims.getUserClaims(ID, user.uniqueId())).thenReturn(Map.of("features", Set.of("beta")));
        UI.getCurrent().navigate("admin/applications/" + ID, QueryParameters.simple(Map.of("tab", "claims")));
        var grid = grid("application-claim-users-grid");
        assertThat(test(grid).getHeaderCell(0)).isEqualTo(localization.i18n("application.details.claims.user"));
        assertThat(test(grid).getCellText(0, 0)).isEqualTo("Alice");
        assertThat(test(grid).getCellText(0, 1)).isEqualTo(user.uniqueId().toString());
        var action = (Button) test(grid).getCellComponent(0, "claims");
        assertThat(action.getAriaLabel()).contains(localization.i18n("application.details.claims.action"));
        assertThat(action.getTooltip().getText()).isEqualTo(localization.i18n("application.details.claims.action"));

        test(action).click();

        assertThat(find(Dialog.class).single().getHeaderTitle()).isEqualTo(localization.i18n("application.details.claims.title"));
        assertThat(test(grid("application-user-claims-grid")).getCellText(0, 0)).isEqualTo("features");
        verifyNoInteractions(users, members, messages);
    }

    @Test
    void openClaimPicker_whenUserReadIsMissing_offersMembersWithoutGrantsAndAllowsFirstGrant() {
        var member = IdentityApplicationClaimUser.builder().uniqueId(new UniqueId(2L)).displayName("Alice").build();
        when(claims.findUsersWithClaims(ID)).thenReturn(List.of(), List.of(member));
        when(claims.getUserClaims(ID, member.uniqueId())).thenReturn(Map.of(), Map.of("features", Set.of("beta")));
        UI.getCurrent().navigate("admin/applications/" + ID, QueryParameters.simple(Map.of("tab", "claims")));
        assertThat(grid("application-claim-users-grid").getListDataView().getItemCount()).isZero();
        openUserPicker();
        var picker = userPicker();
        assertThat(picker.getListDataView().getItems()).containsExactly(member);
        picker.setValue(member);
        test(claimButton("action")).click();
        claimField("scope").setValue("features");
        claimField("claim").setValue("beta");

        test(claimButton("grant")).click();

        assertThat(find(Button.class, find(Dialog.class).single()).all())
                .noneMatch(button -> button.hasClassName("ui-refresh-action"));
        assertThat(grid("application-claim-users-grid").getListDataView().getItems()
                .map(IdentityApplicationClaimUser.class::cast)).containsExactly(member);
        assertThat(find(Dialog.class).single().isOpened()).isTrue();
        verify(claims).grantClaim(ID, member.uniqueId(), "features", "beta");
        verifyNoInteractions(users);
    }

    @Test
    void refreshClaims_whenPermissionsChange_replacesRowsAndRestrictsPickerOptions() {
        var member = IdentityApplicationClaimUser.builder().uniqueId(new UniqueId(2L)).displayName("Alice").build();
        var outside = IdentityApplicationClaimUser.builder().uniqueId(new UniqueId(99L)).displayName("Outside").build();
        when(permissions.hasAuthority(Permission.User.READ)).thenReturn(true);
        when(claims.findUsersWithClaims(ID)).thenReturn(List.of(member, outside), List.of(member));
        when(users.findAll()).thenReturn(List.of(IdentityInternalUser.builder().uniqueId(outside.uniqueId()).username("Outside").build()));
        UI.getCurrent().navigate("admin/applications/" + ID, QueryParameters.simple(Map.of("tab", "claims")));
        openUserPicker();
        var picker = userPicker();
        picker.setValue(picker.getListDataView().getItem(0));
        find(Dialog.class).single().close();
        when(permissions.hasAuthority(Permission.User.READ)).thenReturn(false);
        var refresh = find(Button.class).all().stream().filter(button -> button.getText().equals(
                localization.i18n("ui.refresh"))).findFirst().orElseThrow();

        test(refresh).click();

        assertThat(grid("application-claim-users-grid").getListDataView().getItems()
                .map(IdentityApplicationClaimUser.class::cast)).containsExactly(member);
        openUserPicker();
        assertThat(picker.getValue()).isNull();
        assertThat(picker.getListDataView().getItems()).containsExactly(member);
    }

    private TextField claimField(String key) {
        return find(TextField.class, find(Dialog.class).single()).all().stream()
                .filter(field -> field.getLabel().equals(localization.i18n("application.details.claims." + key)))
                .findFirst().orElseThrow();
    }

    private Button claimButton(String key) {
        var dialog = find(Dialog.class).single();
        var buttons = key.equals("action") ? find(Button.class, dialog).all().stream()
                : descendants(dialog).filter(Button.class::isInstance).map(Button.class::cast);
        return buttons
                .filter(button -> button.getText().equals(localization.i18n("application.details.claims." + key)))
                .findFirst().orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private ComboBox<IdentityApplicationClaimUser> userPicker() {
        return (ComboBox<IdentityApplicationClaimUser>) find(ComboBox.class).all().stream()
                .filter(picker -> picker.getId().orElse("").equals("application-claims-user")).findFirst().orElseThrow();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void sendMessage_whenSendIsGrantedWithoutHistoryRead_opensLocalizedDialogAndSubmitsToSelectedMember(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(permissions.hasAuthority(ID, Permission.App.MESSAGE_READ)).thenReturn(false);
        var submitted = new AtomicReference<IdentityApplicationMessageRequest>();
        when(messages.submitMessage(eq(ID), eq(new UniqueId(2L)), any())).thenAnswer(call -> {
            submitted.set(call.getArgument(2));
            return IdentityMessageSubmission.builder().message(message()).build();
        });
        navigate("admin/applications/" + ID, IdentityApplicationDetails.class);
        var grid = grid("application-members-grid");
        var action = memberAction("send");
        assertThat(test(grid).getHeaderCell(4)).isEqualTo(localization.i18n("Actions"));
        assertThat(action.getText()).isEmpty();
        assertThat(action.getIcon()).isNotNull();
        assertThat(action.getAriaLabel()).contains(localization.i18n("application.details.send.action"));
        assertThat(action.getTooltip().getText()).isEqualTo(localization.i18n("application.details.send.action"));
        assertThat(find(Tabs.class).single().getChildren().map(component -> ((Tab) component).getLabel()))
                .containsExactly(localization.i18n("application.details.members"),
                        localization.i18n("application.details.claims"), localization.i18n("API keys"));

        test(action).click();

        var dialog = find(Dialog.class).single();
        assertThat(dialog.getHeaderTitle()).isEqualTo(localization.i18n("application.details.send.action"));
        var field = find(TextArea.class).single();
        assertThat(field.getLabel()).isEqualTo(localization.i18n("application.details.send.text"));
        assertThat(find(Button.class, dialog).all()).extracting(Button::getText).contains(
                localization.i18n("application.details.send.cancel"), localization.i18n("application.details.send.submit"));
        field.setValue(" \n");
        var ui = UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();
        dialogButton("submit").click();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        var invocations = ui.getInternals().dumpPendingJavaScriptInvocations();
        assertThat(field.getErrorMessage()).isEqualTo(localization.i18n("application.details.send.validation"));
        assertThat(invocations).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(field.getElement());
        });
        assertThat(submitted.get()).isNull();
        field.setValue("Hello, Alice");
        assertThat(field.isInvalid()).isFalse();
        assertThat(submitted.get()).isNull();

        test(dialogButton("submit")).click();

        assertThat(dialog.isOpened()).isFalse();
        assertThat(submitted.get().content().text()).isEqualTo("Hello, Alice");
        assertThat(submitted.get().idempotencyKey()).isNotNull();
    }

    @Test
    void navigate_whenOnlyReadPermissionsAreGranted_showsClaimsInspectionAction() {
        when(permissions.hasAuthority(ID, Permission.App.MESSAGE_SEND)).thenReturn(false);

        navigate("admin/applications/" + ID, IdentityApplicationDetails.class);

        assertThat(grid("application-members-grid").getColumnByKey("actions").isVisible()).isTrue();
        assertThat(memberAction("send").isVisible()).isFalse();
        assertThat(memberAction("claims").isVisible()).isTrue();
        assertThat(find(Dialog.class).all()).isEmpty();
        verifyNoInteractions(messages);
    }

    @Test
    void sendMessage_whenServiceRejectsRevokedPermission_preservesTextAndShowsSanitizedDenial() {
        when(messages.submitMessage(eq(ID), eq(new UniqueId(2L)), any()))
                .thenThrow(new AccessDeniedException("private-token-and-text"));
        navigate("admin/applications/" + ID, IdentityApplicationDetails.class);
        test(memberAction("send")).click();
        find(TextArea.class).single().setValue("Keep this draft");

        test(dialogButton("submit")).click();

        var dialog = find(Dialog.class).single();
        assertThat(dialog.isOpened()).isTrue();
        assertThat(find(TextArea.class).single().getValue()).isEqualTo("Keep this draft");
        assertThat(find(UiFeedback.class, dialog).single().getText())
                .isEqualTo(localization.i18n("application.details.send.denied"));
        assertThat(dialog.getElement().getOuterHTML()).doesNotContain("private-token-and-text");
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"en,false", "en,true", "uk-UA,false", "uk-UA,true"})
    void memberSend_whenOpeningPermissionIsLost_keepsLocalizedFeedbackUntilExplicitRefresh(String language, boolean restored) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        var view = navigate("admin/applications/" + ID, IdentityApplicationDetails.class);
        when(permissions.hasAuthority(ID, Permission.App.MESSAGE_SEND)).thenReturn(false);
        test(memberAction("send")).click();

        var feedback = find(UiFeedback.class, view).all().stream().filter(Component::isVisible).findFirst().orElseThrow();
        assertThat(feedback.getText()).isEqualTo(localization.i18n("application.details.send.denied"));
        assertThat(feedback.getElement().getAttribute("role")).isEqualTo("alert");
        assertThat(find(Dialog.class).all()).isEmpty();
        assertThat(find(com.vaadin.flow.component.notification.Notification.class).all()).isEmpty();
        assertThat(memberAction("send").isVisible()).isFalse();
        assertThat(memberAction("claims").isVisible()).isTrue();
        assertThat(test(grid("application-members-grid")).size()).isEqualTo(1);
        verifyNoInteractions(messages);

        when(permissions.hasAuthority(ID, Permission.App.MESSAGE_SEND)).thenReturn(restored);
        test(find(Button.class, view).all().stream().filter(button -> button.getText()
                .equals(localization.i18n("ui.refresh"))).findFirst().orElseThrow()).click();
        assertThat(feedback.isVisible()).isFalse();
        assertThat(feedback.getText()).isEmpty();
        assertThat(memberAction("send").isVisible()).isEqualTo(restored);
        verifyNoInteractions(messages);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void sendMessage_whenLongDraftRequestFails_keepsScopedFeedbackAndRetryIdentity(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        var requests = new java.util.ArrayList<IdentityApplicationMessageRequest>();
        when(messages.submitMessage(eq(ID), eq(new UniqueId(2L)), any())).thenAnswer(call -> {
            requests.add(call.getArgument(2));
            throw new IllegalStateException("private-token-and-text");
        });
        navigate("admin/applications/" + ID, IdentityApplicationDetails.class);
        test(memberAction("send")).click();
        var dialog = find(Dialog.class).single();
        var field = find(TextArea.class).single();
        var draft = "Synthetic message line.\n".repeat(100);
        field.setValue(draft);
        var send = dialogButton("submit");
        var ui = UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        send.click();

        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        var invocations = ui.getInternals().dumpPendingJavaScriptInvocations();
        var feedback = find(UiFeedback.class, dialog).single();
        assertThat(feedback.getText()).isEqualTo(localization.i18n("application.details.send.error"))
                .doesNotContain("private-token-and-text");
        assertThat(invocations).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("scrollIntoView");
            assertThat(invocation.getInvocation().getParameters()).contains(feedback.getElement());
        });
        assertThat(field.getValue()).isEqualTo(draft);
        assertThat(send.isEnabled()).isTrue();
        assertThat(dialog.isOpened()).isTrue();
        assertThat(requests).hasSize(1);

        test(send).click();

        assertThat(requests).hasSize(2);
        assertThat(requests.get(1)).isSameAs(requests.getFirst());
        assertThat(requests.getFirst().content().text()).isEqualTo(draft);
        field.setValue(draft + "Edited");
        test(send).click();
        assertThat(requests).hasSize(3);
        assertThat(requests.get(2).idempotencyKey()).isNotEqualTo(requests.getFirst().idempotencyKey());
        assertThat(requests.get(2).content().text()).isEqualTo(draft + "Edited");
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void navigate_whenLocaleIsSelected_translatesHeadersDatesStatusesAndFailures(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        var view = openMessages();
        var grid = grid("application-messages-grid");

        assertThat(view.getPageTitle()).isEqualTo(localization.i18n("application.details.title"));
        assertThat(test(grid).getHeaderCell(0)).isEqualTo(localization.i18n("application.details.message.id"));
        assertThat(test(grid).getCellText(0, 2)).isEqualTo(localization.i18n("application.details.status.UNKNOWN"));
        assertThat(test(grid).getCellText(0, 3)).isEqualTo(localization.formatDateTime(Instant.EPOCH));
        assertThat(test(grid).getCellText(0, 5)).isEqualTo(localization.i18n("application.details.failure.DELIVERY_UNKNOWN"));
        assertThat(find(Tab.class).all()).extracting(Tab::getLabel)
                .contains(localization.i18n("application.details.members"), localization.i18n("application.details.messages"));
        assertThat(find(Button.class).all()).extracting(Button::getText)
                .contains(localization.i18n("application.details.previous"), localization.i18n("application.details.next"));
        for (var status : IdentityMessageStatus.values()) {
            assertThat(view.statusText(status)).isNotEqualTo(status.name()).doesNotContain("application.details.");
        }
        for (var failure : IdentityMessageFailureCode.values()) {
            assertThat(view.failureText(failure)).isNotEqualTo(failure.name()).doesNotContain("application.details.");
        }
        assertThat(view.statusText(null)).isEqualTo(localization.i18n("application.details.unknown"));
        verifyNoInteractions(members);
    }

    @Test
    void tabSelection_whenHistoryChanges_keepsViewAndUnrelatedQueryParameters() {
        var loads = new AtomicInteger();
        when(applications.getById(ID)).thenAnswer(call -> {
            loads.incrementAndGet();
            return application;
        });
        UI.getCurrent().navigate("admin/applications/" + ID,
                QueryParameters.simple(Map.of("tab", "members", "filter", "a b")));
        var view = getCurrentView();
        UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations();

        test(find(Tabs.class).single()).select("Messages");

        var location = historyLocation();
        assertThat(location.getPath()).isEqualTo("admin/applications/" + ID);
        assertThat(location.getQueryParameters().getParameters()).isEqualTo(Map.of(
                "tab", List.of("messages"), "filter", List.of("a b")));
        assertThat(getCurrentView()).isSameAs(view);
        assertThat(loads).hasValue(1);
        assertThat(test(grid("application-messages-grid")).size()).isEqualTo(1);
    }

    @Test
    void localePicker_whenLanguageChanges_reloadsSameApplicationAndTab() {
        navigate("admin/applications/" + ID, IdentityApplicationDetails.class);
        UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations();
        test(find(Tabs.class).single()).select("Messages");
        var location = historyLocation();
        var picker = find(LocalePicker.class).single();

        // The picker persists the locale and requests a browser reload; re-navigation models that request.
        test(picker).selectItem(localization.i18n("locale.short.uk-UA"));
        UI.getCurrent().navigate(location.getPath(), location.getQueryParameters());
        var view = (IdentityApplicationDetails) getCurrentView();

        assertThat(view.getPageTitle()).isEqualTo("Деталі застосунку");
        assertThat(find(Tabs.class).single().getSelectedTab().getLabel()).isEqualTo("Повідомлення");
        assertThat(find(RouterLink.class, view).single().getHref()).contains("?tab=applications");
    }

    @Test
    void openWorkspace_whenRowHasPlainName_opensDetailsWithoutSelectionAndPreservesSorting() {
        when(applications.findByWorkspaceUniqueId(new UniqueId(7L))).thenReturn(List.of(application));
        var tab = new IdentityWorkspaceApplicationsTab(applications, apiKeys, localization,
                new TelegramWebhookUiTasks(Runnable::run), permissions, objectMapper);
        UI.getCurrent().add(tab);
        tab.setActive(true);
        tab.setWorkspace(IdentityWorkspace.builder().uniqueId(new UniqueId(7L)).name("Workspace").build());
        var grid = find(Grid.class, tab).single();
        assertThat(test(grid).getCellText(0, 0)).isEqualTo("Sample app");
        assertThat(find(RouterLink.class, grid).all()).isEmpty();
        assertThat(grid.getSelectionMode()).isEqualTo(Grid.SelectionMode.NONE);
        assertThat(test(grid).isColumnSortable("name")).isTrue();
        test(grid).clickRow(0);
        assertThat(getCurrentView()).isInstanceOf(IdentityApplicationDetails.class);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void openWorkspace_whenCurrentReadAccessIsMissing_blocksNavigation(boolean initiallyPermitted) {
        when(permissions.hasAuthority(ID, Permission.App.READ)).thenReturn(initiallyPermitted);
        when(applications.findByWorkspaceUniqueId(new UniqueId(7L))).thenReturn(List.of(application));
        var tab = new IdentityWorkspaceApplicationsTab(applications, apiKeys, localization,
                new TelegramWebhookUiTasks(Runnable::run), permissions, objectMapper);
        UI.getCurrent().add(tab);
        tab.setActive(true);
        tab.setWorkspace(IdentityWorkspace.builder().uniqueId(new UniqueId(7L)).name("Workspace").build());
        var grid = find(Grid.class, tab).single();
        assertThat(test(grid).getCellText(0, 0)).isEqualTo("Sample app");
        assertThat(find(RouterLink.class, grid).all()).isEmpty();
        when(permissions.hasAuthority(ID, Permission.App.READ)).thenReturn(false);

        test(grid).clickRow(0);

        assertThat(find(IdentityApplicationDetails.class).all()).isEmpty();
        assertThat(grid.getPartNameGenerator().apply(application)).isNull();
        verify(applications, never()).getById(ID);
    }

    @Test
    void backLink_whenClicked_returnsToWorkspaceApplicationsTabAndSupportsStaticShellTitle() {
        when(workspaces.getById(new UniqueId(7L))).thenReturn(IdentityWorkspace.builder()
                .uniqueId(new UniqueId(7L)).name("Workspace").build());
        when(applications.findByWorkspaceUniqueId(new UniqueId(7L))).thenReturn(List.of());
        var view = navigate("admin/applications/" + ID, IdentityApplicationDetails.class);

        test(find(RouterLink.class, view).single()).click();

        assertThat(getCurrentView()).isInstanceOf(IdentityWorkspaceDetails.class);
        assertThat(find(Tabs.class).single().getSelectedTab().getLabel()).isEqualTo("Applications");
        assertThat(find(H1.class).all()).anyMatch(title -> title.getText().equals("Workspace details"));
    }

    @Test
    void navigate_whenUserIsNotOwner_deniesPageBeforeDataAccess() {
        authenticate("member", "USER");
        UI.getCurrent().navigate("admin/applications/" + ID);

        assertThat(getCurrentView()).isNotInstanceOf(IdentityApplicationDetails.class);
        verifyNoInteractions(applications, members, messages, users, claims);
    }

    @Test
    void navigate_whenAnonymous_redirectsToLoginWithoutLoadingData() {
        new SpringSecurityContextHandler().setupAuthentication(null);
        UI.getCurrent().navigate("admin/applications/" + ID);

        assertThat(getCurrentView()).isInstanceOf(LoginView.class);
        verifyNoInteractions(applications, members, messages, users, claims);
    }

    private IdentityApplicationDetails openMessages() {
        UI.getCurrent().navigate("admin/applications/" + ID, QueryParameters.simple(Map.of("tab", "messages")));
        return (IdentityApplicationDetails) getCurrentView();
    }

    private Button dialogButton(String key) {
        return find(Button.class, find(Dialog.class).single()).all().stream()
                .filter(button -> button.getText().equals(localization.i18n("application.details.send." + key)))
                .findFirst().orElseThrow();
    }

    private Location historyLocation() {
        var paths = UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations().stream()
                .flatMap(invocation -> invocation.getInvocation().getParameters().stream())
                .filter(String.class::isInstance).map(String.class::cast)
                .filter(path -> path.startsWith("admin/applications/" + ID)).toList();
        assertThat(paths).hasSize(1);
        return new Location(paths.getFirst());
    }

    private void authenticate(String username, String role) {
        var security = new SpringSecurityContextHandler();
        security.setupAuthentication(security.createCredentials(username, role));
    }

    private Grid<?> grid(String id) {
        return find(Grid.class).all().stream().filter(grid -> grid.getId().orElse("").equals(id)).findFirst().orElseThrow();
    }

    private Stream<Component> descendants(Component root) {
        return root.getChildren().flatMap(child -> Stream.concat(
                Stream.of(child), descendants(child)));
    }

    private Button memberAction(String action) {
        var cell = test(grid("application-members-grid")).getCellComponent(0, "actions");
        return cell.getChildren().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.getAriaLabel().orElse("").equals(localization.i18n("application.details." + action + ".action")))
                .findFirst().orElseThrow();
    }

    private IdentityApplicationMessage message() {
        return IdentityApplicationMessage.builder().messageUniqueId(new UniqueId(3L)).userUniqueId(new UniqueId(2L))
                .status(IdentityMessageStatus.UNKNOWN).failureCode(IdentityMessageFailureCode.DELIVERY_UNKNOWN)
                .createdAt(Instant.EPOCH).updatedAt(Instant.EPOCH).build();
    }
}
