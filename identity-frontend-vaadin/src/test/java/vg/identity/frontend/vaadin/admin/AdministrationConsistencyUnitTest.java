package vg.identity.frontend.vaadin.admin;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.AbstractField;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.treegrid.TreeGrid;
import com.vaadin.flow.data.provider.hierarchy.HierarchicalDataProvider;
import com.vaadin.flow.data.provider.hierarchy.HierarchicalQuery;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.Location;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.RouteParameters;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import vg.identity.model.*;
import vg.identity.service.*;
import vg.unique.id.model.UniqueId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@ViewPackages(classes = IdentityApplicationDetails.class)
class AdministrationConsistencyUnitTest extends BrowserlessTest {
    @Mock private IdentityWorkspaceService workspaces;
    @Mock private IdentityRoleService roles;
    @Mock private IdentityPermissionService permissions;
    @Mock private IdentityRoleTemplateService templates;
    @Mock private IdentityUserService users;
    @Mock private IdentityUserAuthorityService authorities;
    @Mock private EmailService email;
    @Mock private AuthorityChecker checker;
    @Mock private LocalizationService localization;
    @Mock private IdentityApplicationService applications;
    @Mock private IdentityApiKeyService apiKeys;
    @Mock private tools.jackson.databind.ObjectMapper objectMapper;
    @Mock private BeforeEnterEvent event;

    @BeforeEach
    void translations() {
        lenient().when(localization.i18n(anyString())).thenAnswer(call -> call.getArgument(0));
    }

    @ParameterizedTest
    @CsvSource({"workspaces,false", "workspaces,true", "applications,false", "applications,true",
            "roles,false", "roles,true", "channels,false", "channels,true",
            "templates,false", "templates,true", "permissions,false", "permissions,true"})
    void refresh_whenCollectionReadFails_hidesRowsUntilExplicitRetry(String surface, boolean denied) {
        var state = new AtomicReference<>("loaded");
        Component view;
        Runnable reload;
        switch (surface) {
            case "workspaces" -> {
                when(workspaces.getAll()).thenAnswer(call -> readRows(state, denied, workspace()));
                view = new IdentityWorkspaces(workspaces, localization, checker);
                reload = () -> click("ui.refresh");
            }
            case "applications" -> {
                var row = IdentityApplication.builder().uniqueId(new UniqueId(42L)).name("Application").build();
                when(applications.findByWorkspaceUniqueId(any())).thenAnswer(call -> readRows(state, denied, row));
                var tab = new IdentityWorkspaceApplicationsTab(applications, apiKeys, localization,
                        new vg.identity.frontend.vaadin.service.TelegramWebhookUiTasks(Runnable::run), checker, objectMapper);
                tab.setWorkspace(workspace());
                tab.refresh();
                tab.setVisible(true);
                view = tab;
                reload = tab::refresh;
            }
            case "roles" -> {
                var row = IdentityRole.builder().uniqueId(new UniqueId(70L)).workspaceUniqueId(7L)
                        .name("Role").permissions(Set.of()).build();
                when(roles.getAll()).thenAnswer(call -> readRows(state, denied, row));
                var tab = new IdentityWorkspaceRolesTab(workspaces, roles, permissions, localization, checker);
                tab.setWorkspace(workspace());
                tab.refresh();
                tab.setVisible(true);
                view = tab;
                reload = tab::refresh;
            }
            case "channels" -> {
                var row = IdentityUserChannel.builder().uniqueId(new UniqueId(91L)).channelType(IdentityChannelType.EMAIL)
                        .channelUserId("fixture@example.invalid").build();
                when(workspaces.getUserChannels(any())).thenAnswer(call -> readRows(state, denied, row));
                var tab = new IdentityWorkspaceUsersTab(workspaces, email, localization, checker);
                tab.setWorkspace(workspace());
                tab.refresh();
                tab.setVisible(true);
                view = tab;
                reload = tab::refresh;
            }
            case "templates" -> {
                var row = IdentityRoleTemplate.builder().id(1L).name("Template").permissions(Set.of()).build();
                when(templates.getAll()).thenAnswer(call -> readRows(state, denied, row));
                view = new IdentityRoleTemplates(templates, permissions, localization, checker);
                reload = () -> click("ui.refresh");
            }
            case "permissions" -> {
                var row = vg.identity.model.principal.IdentityInternalUser.builder()
                        .uniqueId(new UniqueId(9L)).username("fixture@example.invalid").build();
                when(users.findAll()).thenAnswer(call -> readRows(state, denied, row));
                view = new IdentityUserPermissions(users, workspaces, authorities, localization, checker);
                reload = () -> click("ui.refresh");
            }
            default -> throw new IllegalArgumentException(surface);
        }
        UI.getCurrent().add(view);
        var grid = find(Grid.class).single();
        assertThat(grid.isVisible()).isTrue();
        assertThat(test(grid).size()).isEqualTo(1);

        state.set("failed");
        reload.run();
        assertThat(grid.isVisible()).isFalse();
        assertThat(test(grid).size()).isZero();
        var feedback = find(UiFeedback.class).single();
        assertThat(feedback.getText()).isEqualTo("ui.error");

        state.set("empty");
        reload.run();
        assertThat(feedback.isVisible()).isFalse();
        assertThat(grid.isVisible()).isTrue();
        assertThat(test(grid).size()).isZero();

        state.set("loaded");
        reload.run();
        assertThat(feedback.isVisible()).isFalse();
        assertThat(grid.isVisible()).isTrue();
        assertThat(test(grid).size()).isEqualTo(1);
    }

    private static <T> List<T> readRows(AtomicReference<String> state, boolean denied, T row) {
        if (state.get().equals("failed")) {
            if (denied) throw new org.springframework.security.access.AccessDeniedException("private read failure");
            throw new IllegalStateException("private read failure");
        }
        return state.get().equals("empty") ? List.of() : List.of(row);
    }

    @Test
    @SuppressWarnings("unchecked")
    void refresh_whenWebhookInspectionReplacesLoadingContent_recalculatesColumnWidths() {
        var pending = new java.util.ArrayDeque<Runnable>();
        var application = IdentityApplication.builder().uniqueId(new UniqueId(42L))
                .version(1).name("Bot").uri("https://t.me/fixture_bot").build();
        when(applications.findByWorkspaceUniqueId(workspace().getUniqueId())).thenReturn(List.of(application));
        when(applications.getTelegramWebhookStatus(application.getUniqueId())).thenReturn(
                vg.identity.model.application.TelegramWebhookStatus.builder()
                        .state(vg.identity.model.application.TelegramWebhookState.YES_BUT_URI_INCORRECT)
                        .applicationVersion(1).toggleAllowed(true).build());
        var tab = new IdentityWorkspaceApplicationsTab(applications, apiKeys, localization,
                new vg.identity.frontend.vaadin.service.TelegramWebhookUiTasks(pending::add), checker, objectMapper);
        var ui = UI.getCurrent();
        ui.add(tab);
        tab.setWorkspace(workspace());
        tab.setActive(true);
        var grid = (Grid<IdentityApplication>) find(Grid.class).single();
        assertThat(((Button) test(grid).getCellComponent(0, "webhook")).getText())
                .isEqualTo("telegram.webhook.loading");
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        pending.remove().run();
        var session = ui.getSession();
        session.getService().runPendingAccessTasks(session);
        roundTrip();

        assertThat(((Button) test(grid).getCellComponent(0, "webhook")).getText())
                .isEqualTo("telegram.webhook.incorrect");
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation ->
                assertThat(invocation.getInvocation().getExpression()).contains("recalculateColumnWidths"));
        verify(applications, never()).setTelegramWebhookEnabled(any(), anyInt(), anyBoolean());
    }

    @ParameterizedTest
    @ValueSource(strings = {"applications", "roles", "users"})
    void refresh_whenWorkspaceHeaderIsUsed_reloadsMetadataAndOnlyTheActiveTab(String selected) {
        var value = new AtomicReference<>("Before");
        var appReads = new AtomicInteger();
        var roleReads = new AtomicInteger();
        var userReads = new AtomicInteger();
        when(checker.hasAuthority(anyString())).thenReturn(true);
        when(checker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        when(workspaces.getById(workspace().getUniqueId())).thenAnswer(call -> IdentityWorkspace.builder()
                .uniqueId(workspace().getUniqueId()).name(value.get()).build());
        lenient().when(applications.findByWorkspaceUniqueId(any())).thenAnswer(call -> {
            appReads.incrementAndGet();
            return List.of(IdentityApplication.builder().uniqueId(new UniqueId(42L))
                    .workspaceUniqueId(7L).name(value.get()).build());
        });
        lenient().when(roles.getAll()).thenAnswer(call -> {
            roleReads.incrementAndGet();
            return List.of(IdentityRole.builder().uniqueId(new UniqueId(8L)).workspaceUniqueId(7L)
                    .name(value.get()).description(value.get()).permissions(Set.of()).build());
        });
        lenient().when(workspaces.getUserChannels(any())).thenAnswer(call -> {
            userReads.incrementAndGet();
            return List.of(IdentityUserChannel.builder().channelType(IdentityChannelType.EMAIL)
                    .channelUserId(value.get()).build());
        });
        when(event.getRouteParameters()).thenReturn(new RouteParameters("workspaceId", workspace().getUniqueId().toString()));
        when(event.getLocation()).thenReturn(new Location("admin/workspaces/" + workspace().getUniqueId(),
                QueryParameters.simple(Map.of("tab", selected))));
        var view = new IdentityWorkspaceDetails(workspaces, applications, apiKeys, roles, permissions, email,
                localization, new vg.identity.frontend.vaadin.service.TelegramWebhookUiTasks(Runnable::run),
                checker, objectMapper);
        UI.getCurrent().add(view);
        view.beforeEnter(event);
        var column = selected.equals("applications") ? 0 : 1;
        assertThat(test(find(Grid.class).single()).getCellText(0, column)).isEqualTo("Before");
        var refresh = find(Button.class).all().stream().filter(button -> button.hasClassName("ui-refresh-action")).toList();
        assertThat(refresh).hasSize(1);
        value.set("After");

        test(refresh.getFirst()).click();

        assertThat(find(com.vaadin.flow.component.html.H2.class).single().getText()).isEqualTo("After");
        assertThat(test(find(Grid.class).single()).getCellText(0, column)).isEqualTo("After");
        assertThat(find(com.vaadin.flow.component.tabs.Tabs.class).single().getSelectedTab().getLabel())
                .isEqualTo(selected.substring(0, 1).toUpperCase() + selected.substring(1));
        assertThat(appReads).hasValue(selected.equals("applications") ? 2 : 0);
        assertThat(roleReads).hasValue(selected.equals("roles") ? 2 : 0);
        assertThat(userReads).hasValue(selected.equals("users") ? 2 : 0);
        assertThat(find(Button.class).all()).filteredOn(button -> button.hasClassName("ui-refresh-action")).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"roles", "users"})
    void workspaceRefresh_whenTabIsDenied_replacesItsUrlWithThePermittedTab(String selected) {
        when(checker.hasAuthority(anyString())).thenReturn(true);
        when(checker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        when(workspaces.getById(workspace().getUniqueId())).thenReturn(workspace());
        when(event.getRouteParameters()).thenReturn(new RouteParameters("workspaceId", workspace().getUniqueId().toString()));
        when(event.getLocation()).thenReturn(new Location("admin/workspaces/" + workspace().getUniqueId(),
                QueryParameters.simple(Map.of("tab", selected, "filter", "fixture"))));
        var view = new IdentityWorkspaceDetails(workspaces, applications, apiKeys, roles, permissions, email,
                localization, new vg.identity.frontend.vaadin.service.TelegramWebhookUiTasks(Runnable::run), checker, objectMapper);
        UI.getCurrent().add(view);
        view.beforeEnter(event);
        UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations();
        if (selected.equals("roles")) when(checker.hasAuthority(vg.identity.model.access.Permission.Role.READ)).thenReturn(false);
        else when(checker.hasAuthority(workspace().getUniqueId(), vg.identity.model.access.Permission.User.READ)).thenReturn(false);

        click("ui.refresh");

        assertThat(find(com.vaadin.flow.component.tabs.Tabs.class).single().getSelectedTab().getLabel()).isEqualTo("Applications");
        assertThat(UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("window.history.replaceState");
            assertThat(invocation.getInvocation().getParameters()).contains("tab", "applications");
        });
    }

    @Test
    void selectTab_whenRolesAreInactive_defersTheirQueryUntilActivation() {
        var view = new IdentityWorkspaceRolesTab(workspaces, roles, permissions, localization, checker);
        UI.getCurrent().add(view);
        view.setWorkspace(workspace());
        verifyNoInteractions(roles, permissions);
        view.setVisible(true);
        view.refresh();
        assertThat(find(TreeGrid.class).single().getSelectionMode()).isEqualTo(Grid.SelectionMode.NONE);
        assertThat(view.getChildren().findFirst().orElseThrow().isVisible()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @SuppressWarnings({"unchecked", "rawtypes"})
    void render_whenRolesHaveDescriptions_showsFlexibleSortableWrappingColumn(boolean template) {
        var description = "Application scope " + "x".repeat(130);
        if (template) {
            when(templates.getAll()).thenReturn(List.of(IdentityRoleTemplate.builder().id(1L)
                    .name("Operator template").description(description).build()));
            UI.getCurrent().add(new IdentityRoleTemplates(templates, permissions, localization, checker));
        } else {
            when(roles.getAll()).thenReturn(List.of(IdentityRole.builder().uniqueId(new UniqueId(8L))
                    .workspaceUniqueId(7L).name("Operator").description(description).build()));
            var view = new IdentityWorkspaceRolesTab(workspaces, roles, permissions, localization, checker);
            UI.getCurrent().add(view);
            view.setWorkspace(workspace());
            view.setVisible(true);
            view.refresh();
        }
        TreeGrid grid = find(TreeGrid.class).single();
        var row = provider(grid).fetchChildren(new HierarchicalQuery(null, null)).findFirst().orElseThrow();
        var column = grid.getColumnByKey("description");
        assertThat(column.isSortable()).isTrue();
        assertThat(column.isAutoWidth()).isFalse();
        assertThat(column.getFlexGrow()).isPositive();
        assertThat(column.getPartNameGenerator().apply(row)).isEqualTo("wrap-cell");
        assertThat(test(grid).getCellText(0, 1)).isEqualTo(description);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void unsetPermission_whenWriteFails_restoresStateWithoutRetryAndRetainsExpansionOnRefresh() {
        var role = IdentityRole.builder().uniqueId(new UniqueId(8L)).workspaceUniqueId(7L)
                .name("Operators").permissions(Set.of("app.read")).build();
        when(roles.getAll()).thenReturn(List.of(role));
        when(permissions.getAll()).thenReturn(List.of(IdentityPermission.builder().name("app.read").build()));
        when(checker.hasAuthority(anyString())).thenReturn(true);
        when(checker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        var attempted = new AtomicInteger();
        when(roles.removePermission(role.getUniqueId(), "app.read")).thenAnswer(call -> {
            attempted.incrementAndGet();
            throw new IllegalStateException("remote detail");
        });
        var view = new IdentityWorkspaceRolesTab(workspaces, roles, permissions, localization, checker);
        UI.getCurrent().add(view);
        view.setWorkspace(workspace());
        view.setVisible(true);
        view.refresh();
        TreeGrid tree = find(TreeGrid.class).single();
        var provider = (HierarchicalDataProvider) tree.getDataProvider();
        Object parent = provider.fetchChildren(new HierarchicalQuery(null, null)).findFirst().orElseThrow();
        tree.expand(parent);
        Object child = provider.fetchChildren(new HierarchicalQuery(null, parent)).findFirst().orElseThrow();
        var column = (Grid.Column<?>) tree.getColumns().get(2);
        var renderer = (ComponentRenderer<Component, Object>) column.getRenderer();
        var checkbox = (Checkbox) renderer.createComponent(child);
        UI.getCurrent().add(checkbox);
        checkbox.setValue(false);
        assertThat(attempted).hasValue(0);
        ComponentUtil.fireEvent(checkbox, new AbstractField.ComponentValueChangeEvent<>(checkbox, checkbox, true, true));
        assertThat(attempted).hasValue(1);
        assertThat(checkbox.getValue()).isTrue();
        assertThat(find(UiFeedback.class).single().isVisible()).isTrue();
        doReturn(IdentityRole.builder().uniqueId(role.getUniqueId()).workspaceUniqueId(7L)
                .name("Operators").permissions(Set.of()).build()).when(roles).removePermission(role.getUniqueId(), "app.read");
        checkbox.setValue(false);
        ComponentUtil.fireEvent(checkbox, new AbstractField.ComponentValueChangeEvent<>(checkbox, checkbox, true, true));
        assertThat(checkbox.getValue()).isFalse();
        assertThat(find(UiFeedback.class).all()).isEmpty();
        verify(roles, times(2)).removePermission(role.getUniqueId(), "app.read");
        view.refresh();
        Object replacement = provider(tree).fetchChildren(new HierarchicalQuery(null, null)).findFirst().orElseThrow();
        assertThat(tree.isExpanded(replacement)).isTrue();
    }

    @Test
    void open_whenTemplateReadFails_showsPersistentErrorAndHidesUnavailableCommands() {
        when(permissions.getAll()).thenThrow(new IllegalStateException("private response"));
        var view = new IdentityRoleTemplates(templates, permissions, localization, checker);
        UI.getCurrent().add(view);
        assertThat(find(UiFeedback.class).single().getText()).isEqualTo("ui.error");
        var grid = view.getChildren().flatMap(Component::getChildren)
                .filter(TreeGrid.class::isInstance).map(TreeGrid.class::cast).findFirst().orElseThrow();
        assertThat(grid.isVisible()).isFalse();
        assertThat(grid.getColumnByKey("actions").isVisible()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"true,true", "true,false", "false,true", "false,false"})
    void editRole_whenRoleAlreadyExists_keepsItsNameReadableAndImmutable(boolean template, boolean editing) {
        when(checker.hasAuthority(anyString())).thenReturn(true);
        if (template) {
            when(templates.getAll()).thenReturn(List.of(IdentityRoleTemplate.builder().id(1L)
                    .name("Immutable template").description("Original").permissions(Set.of()).build()));
            UI.getCurrent().add(new IdentityRoleTemplates(templates, permissions, localization, checker));
        } else {
            when(checker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
            when(roles.getAll()).thenReturn(List.of(IdentityRole.builder().uniqueId(new UniqueId(8L))
                    .workspaceUniqueId(7L).name("Immutable role").description("Original").permissions(Set.of()).build()));
            var view = new IdentityWorkspaceRolesTab(workspaces, roles, permissions, localization, checker);
            UI.getCurrent().add(view);
            view.setWorkspace(workspace());
            view.setVisible(true);
            view.refresh();
        }
        if (editing) {
            var actions = test(find(TreeGrid.class).single()).getCellComponent(0, "actions");
            test(actions.getChildren().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(button -> button.getText().equals("Edit")).findFirst().orElseThrow()).click();
        } else {
            click(template ? "Create role template" : "Add role");
        }

        var name = find(com.vaadin.flow.component.textfield.TextField.class).single();
        assertThat(name.isEnabled()).isTrue();
        assertThat(name.isReadOnly()).isEqualTo(editing);
        assertThat(name.isRequiredIndicatorVisible()).isEqualTo(!editing);
        assertThat(name.getValue()).isEqualTo(editing ? (template ? "Immutable template" : "Immutable role") : "");
        verify(templates, never()).update(any());
        verify(roles, never()).update(any());
    }

    @Test
    void openUserPermissions_whenDirectoryReadFails_showsFailureInAnActionOnlyGrid() {
        when(users.findAll()).thenThrow(new IllegalStateException("private response"));
        var view = new IdentityUserPermissions(users, workspaces, authorities, localization, checker);
        UI.getCurrent().add(view);
        var grid = view.getChildren().flatMap(Component::getChildren)
                .filter(Grid.class::isInstance).map(Grid.class::cast).findFirst().orElseThrow();
        assertThat(grid.isVisible()).isFalse();
        assertThat(grid.getSelectionMode()).isEqualTo(Grid.SelectionMode.NONE);
        assertThat(find(UiFeedback.class).single().getText()).isEqualTo("ui.error");
        assertThat(grid.getColumnByKey("actions").isVisible()).isFalse();
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void refresh_whenPermissionInspectorReloadsChildren_retainsResourceExpansion() {
        when(checker.hasAuthority(anyString())).thenReturn(true);
        when(users.findAll()).thenReturn(List.of(vg.identity.model.principal.IdentityInternalUser.builder()
                .uniqueId(new UniqueId(9L)).username("Operator").build()));
        var projection = mock(vg.identity.model.IdentityUserResourcePermission.class);
        var resourceEntity = mock(vg.unique.id.jpa.UniqueIdEntity.class);
        when(resourceEntity.getUniqueId()).thenReturn(7L);
        when(projection.getResource()).thenReturn(resourceEntity);
        when(projection.getResourceName()).thenReturn("Workspace");
        when(projection.getPermissionName()).thenReturn("read");
        when(authorities.findByUserAndResourceType(any(), any())).thenReturn(List.of(projection));
        UI.getCurrent().add(new IdentityUserPermissions(users, workspaces, authorities, localization, checker));
        test((Button) test(find(Grid.class).single()).getCellComponent(0, "actions")).click();
        TreeGrid tree = find(TreeGrid.class).single();
        var root = provider(tree).fetchChildren(new HierarchicalQuery(null, null)).findFirst().orElseThrow();
        tree.expand(root);
        var resource = provider(tree).fetchChildren(new HierarchicalQuery(null, root)).findFirst().orElseThrow();
        tree.expand(resource);
        test(find(Button.class, find(Dialog.class).single()).all().stream()
                .filter(button -> button.getText().equals("ui.refresh")).findFirst().orElseThrow()).click();
        var refreshedRoot = provider(tree).fetchChildren(new HierarchicalQuery(null, null)).findFirst().orElseThrow();
        var refreshedResource = provider(tree).fetchChildren(new HierarchicalQuery(null, refreshedRoot)).findFirst().orElseThrow();
        assertThat(refreshedResource).isNotSameAs(resource);
        assertThat(tree.isExpanded(refreshedRoot)).isTrue();
        assertThat(tree.isExpanded(refreshedResource)).isTrue();
        assertThat(provider(tree).fetchChildren(new HierarchicalQuery(null, refreshedResource))).hasSize(3);
        verify(authorities, never()).assignResourceAuthority(any(vg.unique.id.jpa.UniqueIdEntity.class), any(), anyString());
        verify(authorities, never()).revokeResourceAuthority(any(vg.unique.id.jpa.UniqueIdEntity.class), any(), anyString());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void expand_whenPermissionInspectorLazyReadFails_showsFailureInTheDialog() {
        when(checker.hasAuthority(anyString())).thenReturn(true);
        when(users.findAll()).thenReturn(List.of(vg.identity.model.principal.IdentityInternalUser.builder()
                .uniqueId(new UniqueId(9L)).username("Operator").build()));
        when(authorities.findByUserAndResourceType(any(), any()))
                .thenThrow(new IllegalStateException("private response"));
        UI.getCurrent().add(new IdentityUserPermissions(users, workspaces, authorities, localization, checker));
        var grid = find(Grid.class).single();
        test((Button) test(grid).getCellComponent(0, "actions")).click();
        TreeGrid tree = find(TreeGrid.class).single();
        var root = provider(tree).fetchChildren(new HierarchicalQuery(null, null)).findFirst().orElseThrow();
        provider(tree).fetchChildren(new HierarchicalQuery(null, root)).toList();
        var error = find(UiFeedback.class).all().stream().filter(Component::isVisible).findFirst().orElseThrow();
        assertThat(error.getText()).isEqualTo("ui.error");
        assertThat(error.getParent()).contains(find(Dialog.class).single());
        verify(authorities, never()).revokeResourceAuthority(any(vg.unique.id.jpa.UniqueIdEntity.class), any(), anyString());
    }

    @ParameterizedTest
    @CsvSource({"EMAIL,false", "EMAIL,true", "TELEGRAM_USER,false", "TELEGRAM_USER,true"})
    void render_whenChannelsAreLoaded_localizesTypesAndVerificationStates(IdentityChannelType type, boolean verified) {
        var channel = IdentityUserChannel.builder().channelType(type).channelUserId("fixture-channel")
                .verifiedAt(verified ? java.time.Instant.EPOCH : null).build();
        when(workspaces.getUserChannels(workspace().getUniqueId())).thenReturn(List.of(channel));
        var view = new IdentityWorkspaceUsersTab(workspaces, email, localization, checker);
        UI.getCurrent().add(view);
        view.setWorkspace(workspace());
        view.setVisible(true);
        view.refresh();
        var grid = find(Grid.class).single();
        assertThat(test(grid).getCellText(0, 0)).isEqualTo("channel.type." + type.name());
        assertThat(test(grid).getCellText(0, 2)).isEqualTo(verified ? "channel.status.verified" : "channel.status.pending");
    }

    @Test
    void render_whenChannelIdentifierIsLong_wrapsFullValueInAFlexibleColumn() {
        var identifier = "long-" + "x".repeat(55) + "@example.invalid";
        var channel = IdentityUserChannel.builder().channelType(IdentityChannelType.EMAIL)
                .channelUserId(identifier).build();
        when(workspaces.getUserChannels(workspace().getUniqueId())).thenReturn(List.of(channel));
        var view = new IdentityWorkspaceUsersTab(workspaces, email, localization, checker);
        UI.getCurrent().add(view);
        view.setWorkspace(workspace());
        view.setVisible(true);
        view.refresh();

        var grid = find(Grid.class).single();
        var column = grid.getColumnByKey("channel");
        assertThat(column.isAutoWidth()).isFalse();
        assertThat(column.getFlexGrow()).isPositive();
        assertThat(column.getPartNameGenerator().apply(channel)).isEqualTo("wrap-cell");
        assertThat(test(grid).getCellText(0, 1)).isEqualTo(identifier);
    }

    @ParameterizedTest
    @ValueSource(strings = {"invalid-email", "name@"})
    void submitInvitation_whenEmailFailsNativeValidation_preservesInlineErrorAndSkipsInvite(String address) {
        var field = openMembershipForm();
        field.setValue(address);
        var ui = UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        click("Save");

        assertThat(field.isInvalid()).isTrue();
        assertThat(field.getErrorMessage()).isEqualTo("Enter a valid email address");
        assertThat(field.getValue()).isEqualTo(address);
        assertThat(field.getDefaultValidator().apply(address, new com.vaadin.flow.data.binder.ValueContext())
                .getErrorMessage()).isEqualTo("Enter a valid email address");
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(field.getElement());
        });
        verify(workspaces, never()).addUser(any(), anyString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "invalid-email", "name@"})
    void editEmail_whenInvalidAddressIsCorrected_clearsValidationWithoutInviting(String address) {
        var field = openMembershipForm();
        when(email.validateEmail("member@example.invalid")).thenReturn(true);
        field.setValue(address);
        click("Save");
        var feedback = find(UiFeedback.class, find(Dialog.class).single()).single();
        assertThat(feedback.isVisible()).isTrue();
        assertThat(field.getErrorMessage()).isEqualTo(address.isEmpty() ? "Email is required" : "Enter a valid email address");

        field.setValue("member@example.invalid");

        assertThat(field.isInvalid()).isFalse();
        assertThat(feedback.isVisible()).isFalse();
        assertThat(field.getValue()).isEqualTo("member@example.invalid");
        assertThat(find(Dialog.class).single().isOpened()).isTrue();
        verify(workspaces, never()).addUser(any(), anyString());
        field.clear();
        click("Save");
        assertThat(field.isInvalid()).isTrue();
        assertThat(field.getErrorMessage()).isEqualTo("Email is required");
        verify(workspaces, never()).addUser(any(), anyString());
    }

    @Test
    void editEmail_whenInvitationRequestFailed_keepsFeedbackWithoutRetry() {
        var field = openMembershipForm();
        when(email.validateEmail("member@example.invalid")).thenReturn(true);
        var attempts = new java.util.concurrent.atomic.AtomicInteger();
        when(workspaces.addUser(any(), anyString())).thenAnswer(call -> {
            attempts.incrementAndGet();
            throw new IllegalStateException("private response");
        });
        field.setValue("member@example.invalid");
        click("Save");
        var feedback = find(UiFeedback.class, find(Dialog.class).single()).single();
        assertThat(feedback.isVisible()).isTrue();
        var message = feedback.getText();

        field.clear();
        field.setValue("member@example.invalid");

        assertThat(feedback.isVisible()).isTrue();
        assertThat(feedback.getText()).isEqualTo(message);
        assertThat(attempts).hasValue(1);
        assertThat(find(Dialog.class).single().isOpened()).isTrue();
    }

    private com.vaadin.flow.component.textfield.EmailField openMembershipForm() {
        when(checker.hasAuthority(workspace().getUniqueId(), vg.identity.model.access.Permission.User.CREATE)).thenReturn(true);
        var view = new IdentityWorkspaceUsersTab(workspaces, email, localization, checker);
        UI.getCurrent().add(view);
        view.setWorkspace(workspace());
        view.setVisible(true);
        view.refresh();
        click("Add user");
        return find(com.vaadin.flow.component.textfield.EmailField.class).single();
    }

    @Test
    void openChannels_whenActivatedAndReadFails_discardsOldRowsAndShowsFailure() {
        var view = new IdentityWorkspaceUsersTab(workspaces, email, localization, checker);
        UI.getCurrent().add(view);
        view.setWorkspace(workspace());
        verifyNoInteractions(workspaces);
        when(workspaces.getUserChannels(workspace().getUniqueId())).thenThrow(new IllegalStateException("private response"));
        view.setVisible(true);
        view.refresh();
        assertThat(find(UiFeedback.class).single().getText()).isEqualTo("ui.error");
        assertThat(view.getChildren().findFirst().orElseThrow().isVisible()).isFalse();
    }

    @Test
    void refresh_whenWorkspaceReadAccessIsLost_clearsMetadataAndStopsChildQueries() {
        var applications = mock(IdentityApplicationService.class);
        var keys = mock(IdentityApiKeyService.class);
        var view = new IdentityWorkspaceDetails(workspaces, applications, keys, roles, permissions, email,
                localization, new vg.identity.frontend.vaadin.service.TelegramWebhookUiTasks(Runnable::run),
                checker, new tools.jackson.databind.ObjectMapper());
        UI.getCurrent().add(view);
        var title = view.getChildren().flatMap(Component::getChildren).flatMap(Component::getChildren)
                .filter(com.vaadin.flow.component.html.H2.class::isInstance)
                .map(com.vaadin.flow.component.html.H2.class::cast).findFirst().orElseThrow();
        title.setText("Protected workspace");
        view.clearProtectedData();
        assertThat(title.getText()).isEmpty();
        assertThat(find(com.vaadin.flow.component.html.H2.class).all()).isEmpty();
        assertThat(find(Grid.class).all()).isEmpty();
        verifyNoInteractions(applications, keys, workspaces, roles, users);
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void submitPermission_whenRequiredSelectionsAreMissing_blocksWriteAndClearsCorrectedErrors() {
        when(workspaces.getAll()).thenReturn(List.of(workspace()));
        var user = openPermissionAddition();
        click("Save");
        var type = find(com.vaadin.flow.component.select.Select.class).single();
        assertThat(type.isInvalid()).isTrue();
        verify(authorities, never()).assignResourceAuthority(any(IdentityWorkspace.class), any(), anyString());
        type.setValue(IdentityResourceType.WORKSPACE);
        assertThat(type.isInvalid()).isFalse();
        find(com.vaadin.flow.component.combobox.ComboBox.class).single().setValue(workspace());
        click("Save");
        var selections = find(com.vaadin.flow.component.checkbox.CheckboxGroup.class).single();
        assertThat(selections.isInvalid()).isTrue();
        assertThat(find(UiFeedback.class).all()).anyMatch(error -> error.isVisible()
                && error.getText().equals("Fix validation errors"));
        selections.setValue(Set.of("read"));
        assertThat(selections.isInvalid()).isFalse();
        assertThat(find(UiFeedback.class).all()).noneMatch(Component::isVisible);
        verify(authorities, never()).assignResourceAuthority(any(IdentityWorkspace.class), any(), anyString());
        click("Save");
        verify(authorities).assignResourceAuthority(workspace(), user, "read");
        assertThat(find(Dialog.class).all()).hasSize(1);
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void editPermissionDraft_whenWriteFailed_keepsFeedbackWithoutRetry() {
        when(workspaces.getAll()).thenReturn(List.of(workspace()));
        var user = openPermissionAddition();
        find(com.vaadin.flow.component.select.Select.class).single().setValue(IdentityResourceType.WORKSPACE);
        var resource = find(com.vaadin.flow.component.combobox.ComboBox.class).single();
        resource.setValue(workspace());
        var selections = find(com.vaadin.flow.component.checkbox.CheckboxGroup.class).single();
        selections.setValue(Set.of("read"));
        doThrow(new IllegalStateException("private response"))
                .when(authorities).assignResourceAuthority(any(IdentityWorkspace.class), any(), anyString());
        click("Save");
        var error = find(UiFeedback.class).all().stream().filter(Component::isVisible).findFirst().orElseThrow();
        assertThat(error.getText()).isEqualTo("ui.error");
        selections.clear();
        selections.setValue(Set.of("write"));
        resource.clear();
        resource.setValue(workspace());
        selections.setValue(Set.of("read"));
        assertThat(error.isVisible()).isTrue();
        assertThat(error.getText()).isEqualTo("ui.error");
        assertThat(selections.getValue()).isEqualTo(Set.of("read"));
        assertThat(find(Dialog.class).all()).hasSize(2);
        verify(authorities).assignResourceAuthority(workspace(), user, "read");
        verify(authorities, times(1)).assignResourceAuthority(any(IdentityWorkspace.class), any(), anyString());
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void openPermissionForm_whenResourceReadFails_showsScopedFeedbackWithoutWriting() {
        when(workspaces.getAll()).thenThrow(new IllegalStateException("private response"));
        openPermissionAddition();
        find(com.vaadin.flow.component.select.Select.class).single().setValue(IdentityResourceType.WORKSPACE);
        assertThat(find(com.vaadin.flow.component.combobox.ComboBox.class).single().isEnabled()).isFalse();
        assertThat(find(UiFeedback.class).all()).anyMatch(error -> error.isVisible() && error.getText().equals("ui.error")
                && error.getParent().map(parent -> parent instanceof Dialog dialog && dialog.getHeaderTitle().equals("Create permission")).orElse(false));
        verify(authorities, never()).assignResourceAuthority(any(IdentityWorkspace.class), any(), anyString());
    }

    private vg.identity.model.principal.IdentityInternalUser openPermissionAddition() {
        when(checker.hasAuthority(anyString())).thenReturn(true);
        var user = vg.identity.model.principal.IdentityInternalUser.builder().uniqueId(new UniqueId(9L)).username("Operator").build();
        when(users.findAll()).thenReturn(List.of(user));
        UI.getCurrent().add(new IdentityUserPermissions(users, workspaces, authorities, localization, checker));
        test((Button) test(find(Grid.class).single()).getCellComponent(0, "actions")).click();
        click("Add");
        return user;
    }

    private void click(String label) {
        test(find(Button.class).all().stream().filter(button -> button.getText().equals(label)).findFirst().orElseThrow()).click();
    }

    private IdentityWorkspace workspace() {
        return IdentityWorkspace.builder().uniqueId(new UniqueId(7L)).name("Workspace").build();
    }

    @SuppressWarnings("rawtypes")
    private HierarchicalDataProvider provider(TreeGrid grid) {
        return (HierarchicalDataProvider) grid.getDataProvider();
    }
}
