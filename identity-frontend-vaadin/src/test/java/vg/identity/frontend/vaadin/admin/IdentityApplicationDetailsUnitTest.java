package vg.identity.frontend.vaadin.admin;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.DescriptionList;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.Location;
import com.vaadin.flow.router.RouteParameters;
import com.vaadin.flow.router.RouterLink;
import jakarta.persistence.EntityNotFoundException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.ObjectMapper;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import vg.identity.model.IdentityApiKey;
import vg.identity.model.IdentityApplication;
import vg.identity.model.IdentityApplicationClaimUser;
import vg.identity.model.IdentityApplicationMessage;
import vg.identity.model.IdentityApplicationUser;
import vg.identity.model.IdentityMessageStatus;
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

@ExtendWith(MockitoExtension.class)
@ViewPackages(classes = IdentityApplicationDetails.class)
class IdentityApplicationDetailsUnitTest extends BrowserlessTest {
    private static final UniqueId ID = new UniqueId(42L);
    @Mock private IdentityApplicationService applications;
    @Mock private IdentityApplicationUserService members;
    @Mock private IdentityApplicationMessageService messages;
    @Mock private AuthorityChecker permissions;
    @Mock private IdentityApplicationClaimService claims;
    @Mock private IdentityUserService users;
    @Mock private LocalizationService localization;
    @Mock private IdentityWorkspaceService workspaces;
    @Mock private IdentityApiKeyService apiKeys;
    @Mock private ObjectMapper objectMapper;
    @Mock private BeforeEnterEvent event;
    private IdentityApplicationDetails view;

    @BeforeEach
    void setUp() {
        lenient().when(localization.i18n(anyString())).thenAnswer(call -> call.getArgument(0) + " translated");
        lenient().when(localization.i18n(anyString(), any(), any(), any())).thenReturn("page summary");
        view = new IdentityApplicationDetails(applications, members, messages, permissions, claims, users, localization, workspaces, apiKeys, objectMapper);
        UI.getCurrent().add(view);
        lenient().when(permissions.hasAuthority(anyString())).thenReturn(false);
        lenient().when(permissions.hasAuthority(ID, Permission.App.MESSAGE_SEND)).thenReturn(false);
        lenient().when(permissions.hasAuthority(ID, Permission.App.UPDATE)).thenReturn(false);
        lenient().when(permissions.hasAuthority(ID, Permission.App.DELETE)).thenReturn(false);
    }

    @Test
    void beforeEnter_whenMembersIsDefault_loadsOnlyMembersAndCreatesWorkspaceBackLink() {
        prepare(null, true, true);
        when(members.findUsers(ID)).thenReturn(List.of(member()));

        view.beforeEnter(event);

        assertThat(tabs().getSelectedTab().getLabel()).contains("members");
        assertThat(test(grid("application-members-grid")).size()).isEqualTo(1);
        assertThat(back().getHref()).isEqualTo("admin/workspaces/" + new UniqueId(7L) + "?tab=applications");
        assertThat(find(DescriptionList.Term.class, view).all()).extracting(DescriptionList.Term::getText)
                .containsExactly("application.details.id translated", "application.details.uri translated");
        assertThat(find(DescriptionList.Description.class, view).all()).extracting(DescriptionList.Description::getText)
                .containsExactly(ID.toString(), "https://t.me/example");
        verifyNoInteractions(messages);
    }

    @Test
    void beforeEnter_whenSendIsNotGranted_showsOnlyClaimsAction() {
        prepare(null, true, true);
        when(members.findUsers(ID)).thenReturn(List.of(member()));

        view.beforeEnter(event);

        assertThat(grid("application-members-grid").getColumnByKey("actions").isVisible()).isTrue();
        assertThat(memberAction("send").isVisible()).isFalse();
        assertThat(memberAction("claims").isVisible()).isTrue();
        verifyNoInteractions(messages);
    }

    @Test
    void refresh_whenMemberRowsAppearAndDisappear_keepsActionsColumn() {
        prepare(null, true, false);
        when(members.findUsers(ID)).thenReturn(List.of(), List.of(member()), List.of());

        view.beforeEnter(event);
        var grid = grid("application-members-grid");
        var column = grid.getColumnByKey("actions");
        assertThat(grid.isVisible()).isTrue();
        assertThat(column.isVisible()).isTrue();

        test(button("refresh")).click();

        assertThat(column.isVisible()).isTrue();
        assertThat(memberAction("claims").isVisible()).isTrue();

        test(button("refresh")).click();

        assertThat(column.isVisible()).isTrue();
        assertThat(test(grid).size()).isZero();
    }

    @Test
    void refresh_whenSendPermissionChanges_updatesMemberActionsVisibility() {
        prepare(null, true, false);
        when(members.findUsers(ID)).thenReturn(List.of(member()));
        view.beforeEnter(event);
        var column = grid("application-members-grid").getColumnByKey("actions");
        when(permissions.hasAuthority(ID, Permission.App.MESSAGE_SEND)).thenReturn(true);

        test(button("refresh")).click();

        assertThat(column.isVisible()).isTrue();
        var send = memberAction("send");
        assertThat(send.isVisible()).isTrue();
        assertThat(send.getText()).isEmpty();
        assertThat(send.getIcon()).isNotNull();
        assertThat(send.getAriaLabel()).contains("application.details.send.action translated");
        when(permissions.hasAuthority(ID, Permission.App.MESSAGE_SEND)).thenReturn(false);

        test(button("refresh")).click();

        assertThat(column.isVisible()).isTrue();
        assertThat(memberAction("send").isVisible()).isFalse();
        verifyNoInteractions(messages);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void openMessageDialog_whenSendPermissionWasRevoked_keepsFeedbackAndRefreshRecovery(boolean permissionRestored) {
        prepare(null, true, false);
        when(members.findUsers(ID)).thenReturn(List.of(member()));
        when(permissions.hasAuthority(ID, Permission.App.MESSAGE_SEND)).thenReturn(true);
        view.beforeEnter(event);
        var send = memberAction("send");
        when(permissions.hasAuthority(ID, Permission.App.MESSAGE_SEND)).thenReturn(false);
        var ui = UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        test(send).click();

        assertThat(find(Dialog.class).all()).isEmpty();
        assertThat(grid("application-members-grid").getColumnByKey("actions").isVisible()).isTrue();
        assertThat(memberAction("send").isVisible()).isFalse();
        assertThat(memberAction("claims").isVisible()).isTrue();
        var feedback = find(UiFeedback.class, view).all().stream()
                .filter(item -> item.getText().contains("send.denied")).findFirst().orElseThrow();
        assertThat(feedback.isVisible()).isTrue();
        assertThat(feedback.getElement().getAttribute("role")).isEqualTo("alert");
        assertThat(find(com.vaadin.flow.component.notification.Notification.class).all()).isEmpty();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation ->
                assertThat(invocation.getInvocation().getParameters()).contains(button("refresh").getElement()));
        when(permissions.hasAuthority(ID, Permission.App.MESSAGE_SEND)).thenReturn(permissionRestored);
        test(button("refresh")).click();
        assertThat(feedback.isVisible()).isFalse();
        assertThat(feedback.getText()).isEmpty();
        assertThat(memberAction("send").isVisible()).isEqualTo(permissionRestored);
        assertThat(test(grid("application-members-grid")).size()).isEqualTo(1);
        verifyNoInteractions(messages);
    }

    @Test
    void beforeEnter_whenRequestedTabIsDenied_hidesItAndNeverLoadsItsData() {
        prepare("messages", true, false);
        when(members.findUsers(ID)).thenReturn(List.of());

        view.beforeEnter(event);

        assertThat(tabs().getChildren().filter(Tab.class::isInstance)).hasSize(3);
        assertThat(tabs().getSelectedTab().getLabel()).contains("members");
        verifyNoInteractions(messages);
    }

    @Test
    void beforeEnter_whenOnlyMessageReadIsGranted_fallsBackToMessagesWithoutLoadingMembers() {
        prepare("nonsense", false, true);
        when(messages.findMessages(ID, 0, 50)).thenReturn(new PageImpl<>(List.of()));

        view.beforeEnter(event);

        assertThat(tabs().getSelectedTab().getLabel()).contains("messages");
        assertThat(grid("application-messages-grid").isVisible()).isTrue();
        verifyNoInteractions(members);
    }

    @Test
    void refresh_whenPermissionIsRevoked_hidesTabAndClearsItsCachedRows() {
        prepare("messages", false, true);
        when(messages.findMessages(ID, 0, 50)).thenReturn(new PageImpl<>(List.of(message())));
        view.beforeEnter(event);
        assertThat(test(grid("application-messages-grid")).size()).isEqualTo(1);
        when(permissions.hasAuthority(ID, Permission.App.MESSAGE_READ)).thenReturn(false);

        test(button("refresh")).click();

        assertThat(tabs().isVisible()).isFalse();
        assertThat(find(Grid.class, view).all()).doesNotContain(grid("application-messages-grid"));
        assertThat(grid("application-messages-grid").getListDataView().getItemCount()).isZero();
        assertThat(errorText()).contains("noAccess");
    }

    @Test
    void paging_whenNextAndPreviousAreClicked_requestsBoundedPages() {
        prepare("messages", true, true);
        var requestedPages = new ArrayList<Integer>();
        when(messages.findMessages(eq(ID), anyInt(), eq(50))).thenAnswer(call -> {
            int page = call.getArgument(1);
            requestedPages.add(page);
            return new PageImpl<>(List.of(message()), PageRequest.of(page, 50), 101);
        });
        view.beforeEnter(event);
        assertThat(button("previous").isEnabled()).isFalse();

        test(button("next")).click();
        test(button("previous")).click();

        assertThat(requestedPages).containsExactly(0, 1, 0);
        assertThat(button("previous").isEnabled()).isFalse();
        verifyNoInteractions(members);
    }

    @Test
    void refresh_whenCurrentPageWasRemoved_returnsToLastAvailablePage() {
        prepare("messages", true, true);
        when(messages.findMessages(ID, 0, 50)).thenReturn(new PageImpl<>(List.of(message()), PageRequest.of(0, 50), 51));
        when(messages.findMessages(ID, 1, 50)).thenReturn(new PageImpl<>(List.of(), PageRequest.of(1, 50), 0));
        view.beforeEnter(event);

        test(button("next")).click();

        assertThat(button("previous").isEnabled()).isFalse();
        assertThat(grid("application-messages-grid").getListDataView().getItemCount()).isEqualTo(1);
    }

    @Test
    void beforeEnter_whenServiceFails_showsSanitizedErrorInsteadOfEmptyResults() {
        prepare("messages", true, true);
        when(messages.findMessages(ID, 0, 50)).thenThrow(new IllegalStateException("private-token-and-text"));

        view.beforeEnter(event);

        assertThat(errorText()).contains("loadError").doesNotContain("private-token-and-text");
        assertThat(find(Grid.class, view).all()).doesNotContain(grid("application-messages-grid"));
    }

    @Test
    void beforeEnter_whenMemberServiceDeniesAccess_clearsDataAndShowsPermissionError() {
        prepare(null, true, true);
        when(members.findUsers(ID)).thenThrow(new AccessDeniedException("private details"));

        view.beforeEnter(event);

        assertThat(errorText()).contains("noAccess").doesNotContain("private details");
        assertThat(find(Grid.class, view).all()).doesNotContain(grid("application-members-grid"));
        verifyNoInteractions(messages);
    }

    @Test
    void refresh_whenPermissionsAreUnchanged_keepsTabsAttachedAndSelectionStableDuringPaging() {
        prepare("messages", true, true);
        when(messages.findMessages(eq(ID), anyInt(), eq(50))).thenAnswer(call ->
                new PageImpl<>(List.of(message()), PageRequest.of(call.getArgument(1), 50), 101));
        view.beforeEnter(event);
        var originalTabs = tabs().getChildren().map(Tab.class::cast).toList();
        var detached = new AtomicInteger();
        var selectionChanges = new AtomicInteger();
        originalTabs.forEach(tab -> tab.addDetachListener(detach -> detached.incrementAndGet()));
        tabs().addSelectedChangeListener(change -> selectionChanges.incrementAndGet());

        test(button("refresh")).click();
        test(button("next")).click();
        test(button("previous")).click();

        assertThat(tabs().getChildren()).containsExactlyElementsOf(originalTabs);
        assertThat(tabs().getSelectedTab()).isSameAs(originalTabs.get(1));
        assertThat(detached).hasValue(0);
        assertThat(selectionChanges).hasValue(0);
    }

    @Test
    void refresh_whenPermissionsChange_updatesOnlyAffectedTabsAndRetainsTheirOrder() {
        prepare("messages", false, true);
        var messageLoads = new AtomicInteger();
        when(messages.findMessages(ID, 0, 50)).thenAnswer(call -> {
            messageLoads.incrementAndGet();
            return new PageImpl<>(List.of(message()));
        });
        view.beforeEnter(event);
        var messageTab = tabs().getSelectedTab();
        var messageDetached = new AtomicInteger();
        messageTab.addDetachListener(detach -> messageDetached.incrementAndGet());
        when(permissions.hasAuthority(ID, Permission.App.READ)).thenReturn(true);

        test(button("refresh")).click();

        assertThat(tabs().getTabCount()).isEqualTo(4);
        assertThat(tabs().getTabAt(1)).isSameAs(messageTab);
        assertThat(tabs().getSelectedTab()).isSameAs(messageTab);
        assertThat(messageDetached).hasValue(0);
        var memberTab = tabs().getTabAt(0);
        var memberDetached = new AtomicInteger();
        memberTab.addDetachListener(detach -> memberDetached.incrementAndGet());
        when(permissions.hasAuthority(ID, Permission.App.MESSAGE_READ)).thenReturn(false);
        when(members.findUsers(ID)).thenReturn(List.of(member()));

        test(button("refresh")).click();

        assertThat(tabs().getChildren()).containsExactly(memberTab, tabs().getTabAt(1), tabs().getTabAt(2));
        assertThat(tabs().getTabAt(1).getLabel()).contains("claims");
        assertThat(tabs().getSelectedTab()).isSameAs(memberTab);
        assertThat(messageTab.getParent()).isEmpty();
        assertThat(messageDetached).hasValue(1);
        assertThat(memberDetached).hasValue(0);
        assertThat(messageLoads).hasValue(2);
    }

    @Test
    void tabSelection_whenQueryHasOtherParameters_replacesHistoryWithoutLosingRouteOrValues() {
        prepare("members&filter=a%20b&tag=one&tag=two", true, true);
        when(members.findUsers(ID)).thenReturn(List.of(member()));
        when(messages.findMessages(ID, 0, 50)).thenReturn(new PageImpl<>(List.of(message())));
        view.beforeEnter(event);
        UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations();

        tabs().setSelectedTab(tabs().getTabAt(1));

        var messageLocation = historyLocation();
        assertThat(messageLocation.getPath()).isEqualTo("admin/applications/" + ID);
        assertThat(messageLocation.getQueryParameters().getParameters()).isEqualTo(Map.of(
                "tab", List.of("messages"), "filter", List.of("a b"), "tag", List.of("one", "two")));

        tabs().setSelectedTab(tabs().getTabAt(0));

        assertThat(historyLocation().getQueryParameters().getParameters()).isEqualTo(Map.of(
                "tab", List.of("members"), "filter", List.of("a b"), "tag", List.of("one", "two")));
    }

    @Test
    void statusText_whenTranslationIsMissing_usesLocalizedUnknownInsteadOfRawEnumOrKey() {
        when(localization.i18n("application.details.status.SENT")).thenReturn("application.details.status.SENT");

        assertThat(view.statusText(IdentityMessageStatus.SENT)).isEqualTo("application.details.unknown translated");
    }

    @Test
    void beforeEnter_whenApplicationIsMissing_showsUnavailableWithoutLoadingTabs() {
        when(event.getRouteParameters()).thenReturn(new RouteParameters("applicationId", ID.toString()));
        when(event.getLocation()).thenReturn(new Location("admin/applications/" + ID));
        when(applications.getById(ID)).thenReturn(null);

        view.beforeEnter(event);

        assertThat(errorText()).contains("unavailable");
        assertThat(back().getHref()).isEqualTo("admin/workspaces");
        verifyNoInteractions(members, messages, permissions);
    }

    @Test
    void beforeEnter_whenIdentifierIsInvalid_showsUnavailableWithoutQueryingServices() {
        when(event.getRouteParameters()).thenReturn(new RouteParameters("applicationId", "%%%"));
        when(event.getLocation()).thenReturn(new Location("admin/applications/invalid"));

        view.beforeEnter(event);

        assertThat(errorText()).contains("unavailable");
        verifyNoInteractions(applications, members, messages, permissions);
    }

    @Test
    void refresh_whenMetadataReadFails_clearsStaleDataAndRetriesTheSameTab() {
        prepare("api-keys", true, true);
        var key = new IdentityApiKey(UUID.randomUUID(), "Original key", Instant.EPOCH, Instant.EPOCH.plusSeconds(3600), null);
        when(apiKeys.findForApplication(ID)).thenReturn(List.of(key), List.of());
        view.beforeEnter(event);
        var refresh = button("refresh");
        var keyGrid = grid("application-api-keys-grid");
        assertThat(keyGrid.getListDataView().getItemCount()).isEqualTo(1);
        var updated = IdentityApplication.builder().uniqueId(ID).workspaceUniqueId(7L).name("Updated name").build();
        when(applications.getById(ID)).thenThrow(new IllegalStateException("private lookup failure")).thenReturn(updated);

        test(refresh).click();

        assertThat(errorText()).isEqualTo("application.details.loadError translated");
        assertThat(keyGrid.getListDataView().getItemCount()).isZero();
        assertThat(find(Grid.class, view).all()).isEmpty();
        assertThat(refresh.isVisible()).isTrue();
        test(refresh).click();

        assertThat(tabs().getSelectedTab().getLabel()).isEqualTo("API keys translated");
        assertThat(keyGrid.isVisible()).isTrue();
        assertThat(find(com.vaadin.flow.component.html.H2.class, view).single().getText()).isEqualTo("Updated name");
        assertThat(find(Span.class, view).all()).noneMatch(span -> "alert".equals(span.getElement().getAttribute("role")));
        verifyNoInteractions(members, messages, claims);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void refresh_whenApplicationIsDeletedOrDenied_clearsDataAndHidesRefresh(boolean denied) {
        prepare(null, true, true);
        view.beforeEnter(event);
        var refresh = button("refresh");
        when(applications.getById(ID)).thenThrow(denied
                ? new AccessDeniedException("private denial reason") : new EntityNotFoundException());

        test(refresh).click();

        assertThat(errorText()).isEqualTo(denied
                ? "application.details.noAccess translated" : "application.details.unavailable translated");
        assertThat(find(Grid.class, view).all()).isEmpty();
        assertThat(back().getHref()).isEqualTo("admin/workspaces");
        assertThat(refresh.isVisible()).isFalse();
    }

    @Test
    void beforeEnter_whenApiKeysAreDeepLinked_loadsOnlyKeysAndKeepsTabOnRefresh() {
        prepare("api-keys", true, true);
        view.beforeEnter(event);
        assertThat(tabs().getSelectedTab().getLabel()).isEqualTo("API keys translated");
        assertThat(tabs().getChildren().map(component -> ((Tab) component).getLabel())).containsExactly(
                "application.details.members translated", "application.details.messages translated",
                "application.details.claims translated", "API keys translated");
        assertThat(find(Button.class, view).all()).noneMatch(button -> button.getText().equals("API keys translated"));
        assertThat(find(Button.class, view).all()).filteredOn(button -> button.hasClassName("ui-refresh-action")).hasSize(1);
        assertThat(grid("application-api-keys-grid").isVisible()).isTrue();
        verifyNoInteractions(members, messages, claims);
        test(button("refresh")).click();
        assertThat(tabs().getSelectedTab().getLabel()).isEqualTo("API keys translated");
        verify(applications, times(2)).getById(ID);
        verify(apiKeys, times(2)).findForApplication(ID);
    }

    @Test
    void refreshKeys_whenTabIsInactiveOrAccessIsLost_skipsQueryAndClearsDeniedRows() {
        prepare(null, true, true);
        view.beforeEnter(event);
        verifyNoInteractions(apiKeys);
        var tab = tabs().getChildren().map(Tab.class::cast)
                .filter(item -> item.getLabel().equals("API keys translated")).findFirst().orElseThrow();
        when(apiKeys.findForApplication(ID)).thenReturn(List.of(mock(vg.identity.model.IdentityApiKey.class)));
        UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations();
        tabs().setSelectedTab(tab);
        assertThat(historyLocation().getQueryParameters().getSingleParameter("tab")).contains("api-keys");
        assertThat(test(grid("application-api-keys-grid")).size()).isEqualTo(1);
        when(permissions.hasAuthority(ID, Permission.App.READ)).thenReturn(false);
        test(button("refresh")).click();
        assertThat(tabs().getSelectedTab().getLabel()).contains("messages");
        assertThat(tab.getParent()).isEmpty();
        assertThat(test(grid("application-api-keys-grid")).size()).isZero();
        verify(apiKeys, times(1)).findForApplication(ID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"messages", "claims", "api-keys"})
    void refresh_whenSelectedTabBecomesDenied_updatesUrlAndPreservesOtherParameters(String selected) {
        prepare(selected + "&filter=a%20b", true, true);
        lenient().when(messages.findMessages(ID, 0, 50)).thenReturn(new PageImpl<>(List.of()));
        view.beforeEnter(event);
        UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations();
        var denied = selected.equals("messages") ? Permission.App.MESSAGE_READ : Permission.App.READ;
        when(permissions.hasAuthority(ID, denied)).thenReturn(false);

        test(button("refresh")).click();

        var expected = selected.equals("messages") ? "members" : "messages";
        assertThat(tabs().getSelectedTab().getLabel()).contains(expected);
        assertThat(historyLocation().getQueryParameters().getParameters())
                .isEqualTo(Map.of("tab", List.of(expected), "filter", List.of("a b")));
    }

    private void prepare(String tab, boolean memberRead, boolean messageRead) {
        when(event.getRouteParameters()).thenReturn(new RouteParameters("applicationId", ID.toString()));
        when(event.getLocation()).thenReturn(new Location("admin/applications/" + ID + (tab == null ? "" : "?tab=" + tab)));
        when(applications.getById(ID)).thenReturn(IdentityApplication.builder().uniqueId(ID).workspaceUniqueId(7L)
                .name("Example").uri("https://t.me/example").payload("private-token-and-text").build());
        when(permissions.hasAuthority(ID, Permission.App.READ)).thenReturn(memberRead);
        when(permissions.hasAuthority(ID, Permission.App.MESSAGE_READ)).thenReturn(messageRead);
    }

    @Test
    void claims_whenSelected_loadsGrantedUsersWithoutLoadingDirectoryOrMembers() {
        prepare("claims", true, true);
        when(claims.findUsersWithClaims(ID)).thenReturn(List.of(), List.of(claimUser()));

        view.beforeEnter(event);

        assertThat(tabs().getSelectedTab().getLabel()).contains("claims");
        var grid = grid("application-claim-users-grid");
        assertThat(test(grid).size()).isZero();
        assertThat(grid.getColumnByKey("claims").isVisible()).isTrue();

        test(button("refresh")).click();

        assertThat(test(grid).getCellText(0, 0)).isEqualTo("Existing user");
        assertThat(grid.getColumnByKey("claims").isVisible()).isTrue();
        verifyNoInteractions(users, members, messages);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void openUserPicker_whenReadIsPending_disablesInvokerRejectsReentryAndRecovers(boolean denied) {
        prepare("claims", true, true);
        when(permissions.hasAuthority(Permission.User.READ)).thenReturn(true);
        var reads = new AtomicInteger();
        when(users.findAll()).thenAnswer(call -> {
            var add = button("claims.manageUser");
            assertThat(add.isEnabled()).isFalse();
            if (reads.incrementAndGet() == 1) add.click();
            if (denied) throw new AccessDeniedException("private directory response");
            return List.of(IdentityInternalUser.builder().uniqueId(new UniqueId(99L)).username("Alpha").build());
        });
        view.beforeEnter(event);
        var add = button("claims.manageUser");
        test(add).click();
        assertThat(reads).hasValue(1);
        assertThat(add.isEnabled()).isTrue();
        assertThat(find(Dialog.class).all()).hasSize(1);
        if (denied) assertThat(find(ComboBox.class).all()).isEmpty();
        else assertThat(userPicker().isVisible()).isTrue();
        UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations();
        find(Dialog.class).single().close();
        UI.getCurrent().getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations())
                .anySatisfy(invocation -> assertThat(invocation.getInvocation().getParameters()).contains(add.getElement()));
        verify(claims, never()).grantClaim(any(), any(), anyString(), anyString());
    }

    @Test
    void refreshUserPicker_whenDirectoryChanges_matchesSelectionByIdAndDropsDeletedUsers() {
        prepare("claims", true, true);
        when(permissions.hasAuthority(Permission.User.READ)).thenReturn(true);
        var user = IdentityInternalUser.builder().uniqueId(new UniqueId(99L)).username("outside-app").build();
        var refreshed = IdentityInternalUser.builder().uniqueId(user.getUniqueId()).username("renamed").build();
        when(users.findAll()).thenReturn(List.of(user), List.of(refreshed), List.of());
        view.beforeEnter(event);
        test(button("claims.manageUser")).click();
        var picker = userPicker();
        assertThat(pickerManage().isEnabled()).isFalse();
        picker.setValue(picker.getListDataView().getItem(0));
        assertThat(pickerManage().isEnabled()).isTrue();
        closePicker();
        test(button("refresh")).click();
        test(button("claims.manageUser")).click();
        assertThat(picker.getValue().displayName()).isEqualTo("renamed");
        closePicker();
        test(button("claims.manageUser")).click();
        assertThat(picker.getValue()).isNull();
        assertThat(pickerManage().isEnabled()).isFalse();
        verifyNoInteractions(members, messages);
    }

    @Test
    void openUserPicker_whenUserReadIsMissing_listsMembersWithOrWithoutClaims() {
        prepare("claims", true, false);
        when(members.findUsers(ID)).thenReturn(List.of(member()));
        view.beforeEnter(event);

        test(button("claims.manageUser")).click();

        assertThat(userPicker().getListDataView().getItems()).containsExactly(
                IdentityApplicationClaimUser.builder().uniqueId(member().uniqueId()).displayName(member().displayName()).build());
        verifyNoInteractions(users, messages);
    }

    @Test
    void claims_whenReadIsDenied_fallsBackWithoutLoadingDirectoryOrClaims() {
        prepare("claims", false, true);
        when(messages.findMessages(ID, 0, 50)).thenReturn(new PageImpl<>(List.of()));

        view.beforeEnter(event);

        assertThat(tabs().getSelectedTab().getLabel()).contains("messages");
        verifyNoInteractions(users, claims);
    }

    @Test
    void claims_whenDirectoryFails_keepsTableIndependentAndShowsSafePickerError() {
        prepare("claims", true, false);
        when(permissions.hasAuthority(Permission.User.READ)).thenReturn(true);
        when(users.findAll()).thenThrow(new IllegalStateException("private-data")).thenReturn(List.of());
        when(claims.findUsersWithClaims(ID)).thenReturn(List.of(claimUser()));
        view.beforeEnter(event);
        test(button("claims.manageUser")).click();

        assertThat(find(Span.class, find(Dialog.class).single()).all()).extracting(Span::getText)
                .anyMatch(text -> text.contains("claims.loadError"));
        assertThat(test(grid("application-claim-users-grid")).size()).isEqualTo(1);
        assertThat(find(Dialog.class).single().getElement().getOuterHTML()).doesNotContain("private-data");
        closePicker();
        test(button("claims.manageUser")).click();
        assertThat(userPicker().isVisible()).isTrue();
    }

    @Test
    void claims_whenUserReadIsRevoked_restrictsPickerToMembersAndClearsOldSelection() {
        prepare("claims", true, false);
        when(permissions.hasAuthority(Permission.User.READ)).thenReturn(true);
        var user = IdentityInternalUser.builder().uniqueId(new UniqueId(99L)).username("outside-app").build();
        when(users.findAll()).thenReturn(List.of(user));
        when(members.findUsers(ID)).thenReturn(List.of(member()));
        view.beforeEnter(event);
        test(button("claims.manageUser")).click();
        var picker = userPicker();
        picker.setValue(picker.getListDataView().getItem(0));
        closePicker();
        when(permissions.hasAuthority(Permission.User.READ)).thenReturn(false);

        test(button("refresh")).click();
        test(button("claims.manageUser")).click();

        assertThat(picker.getValue()).isNull();
        assertThat(picker.getListDataView().getItems()).extracting(IdentityApplicationClaimUser::uniqueId)
                .containsExactly(member().uniqueId());
    }

    @Test
    void claims_whenApplicationChanges_clearsPickerAndClosesClaimsDialog() {
        prepare("claims", true, false);
        when(permissions.hasAuthority(Permission.User.READ)).thenReturn(true);
        var user = IdentityInternalUser.builder().uniqueId(new UniqueId(99L)).username("outside-app").build();
        when(users.findAll()).thenReturn(List.of(user));
        view.beforeEnter(event);
        test(button("claims.manageUser")).click();
        var picker = userPicker();
        picker.setValue(picker.getListDataView().getItem(0));
        test(pickerManage()).click();
        var dialog = find(Dialog.class).single();
        var anotherId = new UniqueId(43L);
        when(event.getRouteParameters()).thenReturn(new RouteParameters("applicationId", anotherId.toString()));
        when(event.getLocation()).thenReturn(new Location("admin/applications/" + anotherId));
        when(applications.getById(anotherId)).thenReturn(IdentityApplication.builder().uniqueId(anotherId)
                .workspaceUniqueId(7L).name("Another").build());
        when(permissions.hasAuthority(anotherId, Permission.App.READ)).thenReturn(false);
        when(permissions.hasAuthority(anotherId, Permission.App.MESSAGE_READ)).thenReturn(false);

        view.beforeEnter(event);

        assertThat(picker.getValue()).isNull();
        assertThat(picker.getListDataView().getItemCount()).isZero();
        assertThat(dialog.isOpened()).isFalse();
    }

    @Test
    void openClaimsRow_whenGrantIsSelected_usesSharedDialogWithoutLoadingDirectory() {
        prepare("claims", true, false);
        when(claims.findUsersWithClaims(ID)).thenReturn(List.of(claimUser()));
        when(claims.getUserClaims(ID, claimUser().uniqueId())).thenReturn(Map.of("features", java.util.Set.of("beta")));
        view.beforeEnter(event);

        test((Button) test(grid("application-claim-users-grid")).getCellComponent(0, "claims")).click();

        assertThat(find(Span.class, find(Dialog.class).single()).all()).extracting(Span::getText)
                .contains("Existing user (" + claimUser().uniqueId() + ")");
        verifyNoInteractions(users, members);
    }

    @Test
    void claims_whenQueryFails_clearsStaleRowsAndShowsSafeError() {
        prepare("claims", true, false);
        when(claims.findUsersWithClaims(ID)).thenReturn(List.of(claimUser())).thenThrow(new IllegalStateException("private-data"));
        view.beforeEnter(event);

        test(button("refresh")).click();

        assertThat(grid("application-claim-users-grid").getListDataView().getItemCount()).isZero();
        assertThat(grid("application-claim-users-grid").isVisible()).isFalse();
        assertThat(errorText()).contains("claims.loadError").doesNotContain("private-data");
    }

    @Test
    void claims_whenAppReadIsRevoked_clearsTableAndPickerSelection() {
        prepare("claims", true, false);
        when(claims.findUsersWithClaims(ID)).thenReturn(List.of(claimUser()));
        when(members.findUsers(ID)).thenReturn(List.of(member()));
        view.beforeEnter(event);
        test(button("claims.manageUser")).click();
        var picker = userPicker();
        picker.setValue(picker.getListDataView().getItem(0));
        closePicker();
        when(permissions.hasAuthority(ID, Permission.App.READ)).thenReturn(false);

        test(button("refresh")).click();

        assertThat(grid("application-claim-users-grid").getListDataView().getItemCount()).isZero();
        assertThat(picker.getValue()).isNull();
        assertThat(picker.getListDataView().getItemCount()).isZero();
        assertThat(tabs().isVisible()).isFalse();
        assertThat(errorText()).contains("noAccess");
    }

    @Test
    void memberClaims_whenReadWasRevoked_doesNotLoadClaimsOrDirectory() {
        prepare(null, true, false);
        when(members.findUsers(ID)).thenReturn(List.of(member()));
        view.beforeEnter(event);
        var action = memberAction("claims");
        when(permissions.hasAuthority(ID, Permission.App.READ)).thenReturn(false);

        test(action).click();

        assertThat(descendants(find(Dialog.class).single()).filter(Grid.class::isInstance).findFirst().orElseThrow().isVisible()).isFalse();
        verifyNoInteractions(users, claims);
    }

    @Test
    void selectClaimsTab_whenRouteHasParameters_keepsUrlAndAvoidsDuplicateQueries() {
        prepare("members&filter=a%20b", true, false);
        when(members.findUsers(ID)).thenReturn(List.of());
        view.beforeEnter(event);
        UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations();

        tabs().setSelectedTab(tabs().getTabAt(1));

        assertThat(historyLocation().getQueryParameters().getParameters()).isEqualTo(
                Map.of("tab", List.of("claims"), "filter", List.of("a b")));
        verifyNoInteractions(messages, users);
    }

    private IdentityApplicationClaimUser claimUser() {
        return IdentityApplicationClaimUser.builder().uniqueId(new UniqueId(3L)).displayName("Existing user").build();
    }

    @SuppressWarnings("unchecked")
    private ComboBox<IdentityApplicationClaimUser> userPicker() {
        return (ComboBox<IdentityApplicationClaimUser>) find(ComboBox.class).single();
    }

    private Button pickerManage() {
        return find(Button.class, find(Dialog.class).single()).all().stream()
                .filter(button -> button.getText().equals("application.details.claims.action translated")).findFirst().orElseThrow();
    }

    private void closePicker() {
        find(Dialog.class).single().close();
    }

    private Tabs tabs() {
        return view.getChildren().filter(Tabs.class::isInstance).map(Tabs.class::cast).findFirst().orElseThrow();
    }

    private Location historyLocation() {
        var paths = UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations().stream()
                .flatMap(invocation -> invocation.getInvocation().getParameters().stream())
                .filter(String.class::isInstance).map(String.class::cast)
                .filter(path -> path.startsWith("admin/applications/" + ID)).toList();
        assertThat(paths).hasSize(1);
        return new Location(paths.getFirst());
    }

    private RouterLink back() {
        return find(RouterLink.class, view).single();
    }

    private Grid<?> grid(String id) {
        return descendants(view).filter(Grid.class::isInstance).map(Grid.class::cast)
                .filter(grid -> grid.getId().orElse("").equals(id)).findFirst().orElseThrow();
    }

    private Button button(String key) {
        return find(Button.class, view).all().stream()
                .filter(button -> button.getText().equals((key.equals("refresh") ? "ui.refresh" : "application.details." + key) + " translated"))
                .findFirst().orElseThrow();
    }

    private String errorText() {
        return find(Span.class, view).all().stream().filter(span -> "alert".equals(span.getElement().getAttribute("role")))
                .map(Span::getText).findFirst().orElseThrow();
    }

    private IdentityApplicationUser member() {
        return IdentityApplicationUser.builder().uniqueId(new UniqueId(2L)).displayName("A user")
                .firstAuthenticatedAt(Instant.EPOCH).lastAuthenticatedAt(Instant.EPOCH).build();
    }

    private Stream<Component> descendants(Component root) {
        return root.getChildren().flatMap(child -> Stream.concat(
                Stream.of(child), descendants(child)));
    }

    private Button memberAction(String action) {
        var cell = test(grid("application-members-grid")).getCellComponent(0, "actions");
        return cell.getChildren().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.getAriaLabel().orElse("").equals("application.details." + action + ".action translated"))
                .findFirst().orElseThrow();
    }

    private IdentityApplicationMessage message() {
        return IdentityApplicationMessage.builder().messageUniqueId(new UniqueId(3L)).userUniqueId(new UniqueId(2L))
                .status(IdentityMessageStatus.SENT).build();
    }
}
