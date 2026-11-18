package vg.identity.frontend.vaadin.admin;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.treegrid.TreeGrid;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.EqualsAndHashCode;
import vg.identity.frontend.vaadin.MainView;
import vg.identity.frontend.vaadin.Role;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.Dialogs;
import vg.identity.frontend.vaadin.ui.Notifications;
import vg.identity.frontend.vaadin.ui.PickerFeedback;
import vg.identity.frontend.vaadin.ui.TreeExpansion;
import vg.identity.frontend.vaadin.ui.UiActions;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import vg.identity.model.IdentityResourceType;
import vg.identity.model.IdentityWorkspace;
import vg.identity.model.access.Permission;
import vg.identity.model.principal.IdentityInternalUser;
import vg.identity.service.AuthorityChecker;
import vg.identity.service.IdentityUserAuthorityService;
import vg.identity.service.IdentityUserService;
import vg.identity.service.IdentityWorkspaceService;
import vg.unique.id.jpa.UniqueIdEntity;

@PageTitle("User permissions")
@Route(value = "admin/user-permissions", layout = MainView.class)
@RolesAllowed(Role.OWNER)
public class IdentityUserPermissions extends VerticalLayout {

    private final IdentityUserService userService;
    private final IdentityWorkspaceService workspaceService;
    private final IdentityUserAuthorityService authorityService;
    private final LocalizationService localization;
    private final UiFeedback feedback = new UiFeedback();
    private final AuthorityChecker authorityChecker;
    private final Grid<IdentityInternalUser> usersGrid = new Grid<>(IdentityInternalUser.class, false);

    public IdentityUserPermissions(
            IdentityUserService userService,
            IdentityWorkspaceService workspaceService,
            IdentityUserAuthorityService authorityService,
            LocalizationService localization,
            AuthorityChecker authorityChecker
    ) {
        this.userService = userService;
        this.workspaceService = workspaceService;
        this.authorityService = authorityService;
        this.localization = localization;
        this.authorityChecker = authorityChecker;

        setSizeFull();
        setPadding(true);
        setSpacing(true);

        configureUsersGrid();
        add(UiActions.toolbar(UiActions.refresh(localization, this::refreshUsers)), feedback, usersGrid);
        expand(usersGrid);
        refreshUsers();
    }

    private void configureUsersGrid() {
        localization.configureGrid(usersGrid);
        usersGrid.setSizeFull();
        usersGrid.setSelectionMode(Grid.SelectionMode.NONE);
        usersGrid.setEmptyStateText(localization.i18n("No users found"));
        usersGrid.addColumn(IdentityInternalUser::getUsername)
                .setHeader(localization.i18n("Username"))
                .setSortable(true)
                .setAutoWidth(true);
        usersGrid.addColumn(user -> format(user.getCreatedAt()))
                .setHeader(localization.i18n("Created"))
                .setSortable(true)
                .setComparator(IdentityInternalUser::getCreatedAt)
                .setAutoWidth(true).setFlexGrow(0);
        usersGrid.addComponentColumn(user -> {
                    var edit = new Button(localization.i18n("Edit permissions"), VaadinIcon.EDIT.create());
                    edit.setVisible(authorityChecker.hasAuthority(Permission.User.UPDATE));
                    edit.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
                    edit.addClickListener(event -> openPermissionsDialog(user));
                    return edit;
                })
                .setKey("actions")
                .setHeader(localization.i18n("Actions"))
                .setAutoWidth(true)
                .setFlexGrow(0);
    }

    private void openAddPermissionDialog(IdentityInternalUser user, TreeGrid<PermissionTreeItem> tree) {
        var dialog = Dialogs.form(localization.i18n("Create permission"), Dialogs.Size.COMPACT);
        Dialogs.configure(dialog, localization);

        var resourceType = new Select<IdentityResourceType>();
        resourceType.setLabel(localization.i18n("Resource type"));
        resourceType.setItems(IdentityResourceType.values());
        resourceType.setItemLabelGenerator(type -> localization.i18n(type.name()));
        resourceType.setWidthFull();
        resourceType.setRequiredIndicatorVisible(true);
        resourceType.setErrorMessage(localization.i18n("ui.resourceType.required"));

        var resource = new ComboBox<IdentityWorkspace>(localization.i18n("Resource"));
        resource.setItemLabelGenerator(IdentityWorkspace::getName);
        resource.setWidthFull();
        resource.setRequiredIndicatorVisible(true);
        resource.setErrorMessage(localization.i18n("ui.resource.required"));
        resource.setEnabled(false);
        var resourceFeedback = new PickerFeedback<>(resource, localization.i18n("ui.resource.empty"),
                localization.i18n("ui.picker.noMatches"));

        var permissions = new CheckboxGroup<String>();
        permissions.setLabel(localization.i18n("Permissions"));
        permissions.setItemLabelGenerator(localization::i18n);
        permissions.setWidthFull();
        permissions.setRequiredIndicatorVisible(true);
        permissions.setErrorMessage(localization.i18n("ui.permissions.required"));
        permissions.setEnabled(false);

        var validationFailed = new java.util.concurrent.atomic.AtomicBoolean();
        Runnable clearCorrectedValidation = () -> {
            if (validationFailed.get() && resourceType.getValue() != null && resource.getValue() != null
                    && !permissions.getValue().isEmpty()) {
                validationFailed.set(false);
                Dialogs.clearError(dialog);
            }
        };

        resourceType.addValueChangeListener(event -> {
            if (event.getValue() != null) resourceType.setInvalid(false);
            resource.clear();
            resource.setInvalid(false);
            permissions.clear();
            permissions.setInvalid(false);
            permissions.setEnabled(false);
            permissions.setItems();
            resource.setEnabled(event.getValue() != null);
            resourceFeedback.setItems(List.of());

            try {
                if (event.getValue() == IdentityResourceType.WORKSPACE) {
                    resourceFeedback.setItems(workspaceService.getAll());
                }
                if (event.getValue() != null) {
                    permissions.setItems(event.getValue().getPermissions());
                }
            } catch (RuntimeException exception) {
                validationFailed.set(false);
                resource.setEnabled(false);
                resourceFeedback.setItems(List.of());
                Dialogs.error(dialog, localization.i18n("ui.error"));
            }
        });
        resource.addValueChangeListener(event -> {
            if (event.getValue() != null) resource.setInvalid(false);
            permissions.setEnabled(event.getValue() != null && resourceType.getValue() != null);
            if (!permissions.isEnabled()) permissions.setInvalid(false);
            clearCorrectedValidation.run();
        });
        permissions.addValueChangeListener(event -> {
            if (!event.getValue().isEmpty()) permissions.setInvalid(false);
            clearCorrectedValidation.run();
        });

        var save = new Button(localization.i18n("Save"), event -> {
            var selectedPermissions = permissions.getValue();
            resourceType.setInvalid(resourceType.getValue() == null);
            resource.setInvalid(resource.isEnabled() && resource.getValue() == null);
            permissions.setInvalid(permissions.isEnabled() && selectedPermissions.isEmpty());
            if (resourceType.getValue() == null || resource.getValue() == null || selectedPermissions.isEmpty()) {
                validationFailed.set(true);
                Dialogs.error(dialog, localization.i18n("Fix validation errors"));
                return;
            }
            validationFailed.set(false);
            try {
                selectedPermissions.forEach(permission ->
                        authorityService.assignResourceAuthority(resource.getValue(), user, permission));
                dialog.close();
                refreshTree(user, tree);
                Notifications.success(localization.i18n("Permission saved"));
            } catch (RuntimeException exception) {
                Dialogs.error(dialog, localization.i18n("ui.error"));
            }
        });
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        var cancel = new Button(localization.i18n("Cancel"), event -> Dialogs.cancel(dialog));

        dialog.add(new VerticalLayout(resourceType, resource, permissions));
        dialog.getFooter().add(Dialogs.footer(cancel, save));
        dialog.open();
    }

    private void openPermissionsDialog(IdentityInternalUser user) {
        var dialog = Dialogs.inspector(localization.i18n("Permissions") + ": " + user.getUsername());
        Dialogs.configure(dialog, localization);

        var tree = new PermissionTree();
        localization.configureGrid(tree);
        tree.setWidthFull();
        tree.setHeight("420px");
        tree.addHierarchyColumn(PermissionTreeItem::name)
                .setHeader(localization.i18n("Resource"))
                .setAutoWidth(true);
        tree.addColumn(PermissionTreeItem::permissionName)
                .setHeader(localization.i18n("Permission"))
                .setAutoWidth(true);
        tree.addComponentColumn(item -> permissionCheckbox(user, item, tree.feedback))
                .setHeader(localization.i18n("Granted"))
                .setAutoWidth(true)
                .setFlexGrow(0);
        tree.setSelectionMode(Grid.SelectionMode.NONE);

        refreshTree(user, tree);

        var add = new Button(localization.i18n("Add"), VaadinIcon.PLUS.create());
        add.setVisible(authorityChecker.hasAuthority(Permission.User.UPDATE));
        add.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        add.addClickListener(event -> openAddPermissionDialog(user, tree));

        var toolbar = new HorizontalLayout(add);
        toolbar.addClassName("action-toolbar");
        toolbar.addComponentAtIndex(0, UiActions.refresh(localization, () -> refreshTree(user, tree)));
        toolbar.setWidthFull();
        toolbar.setJustifyContentMode(FlexComponent.JustifyContentMode.END);

        var close = new Button(localization.i18n("Close"), event -> dialog.close());
        dialog.add(toolbar, tree.feedback, tree);
        dialog.getFooter().add(close);
        dialog.open();
    }

    private Component permissionCheckbox(IdentityInternalUser user, PermissionTreeItem item, UiFeedback targetFeedback) {
        if (!item.permission()) {
            return new HorizontalLayout();
        }

        return UiActions.permissionCheckbox(item.granted(), item.permissionName(),
                () -> authorityChecker.hasAuthority(Permission.User.UPDATE),
                granted -> {
                    if (granted) authorityService.assignResourceAuthority(item.resource(), user, item.permissionName());
                    else authorityService.revokeResourceAuthority(item.resource(), user, item.permissionName());
                    item.setGranted(granted);
                }, () -> { targetFeedback.clear(); Notifications.success(localization.i18n("Permission saved")); },
                exception -> targetFeedback.error(localization.i18n("ui.error")));
    }

    private void refreshTree(IdentityInternalUser user, TreeGrid<PermissionTreeItem> tree) {
        var targetFeedback = tree instanceof PermissionTree permissionsTree ? permissionsTree.feedback : feedback;
        targetFeedback.clear();
        var roots = Arrays.stream(IdentityResourceType.values())
                .map(type -> PermissionTreeItem.root(type, localization.i18n(type.name())))
                .toList();
        tree.setItems(roots, item -> children(user, item, targetFeedback));
        if (tree instanceof PermissionTree permissionsTree) {
            permissionsTree.expansion.restore(roots, item -> children(user, item, targetFeedback));
        }
    }

    private List<PermissionTreeItem> children(IdentityInternalUser user, PermissionTreeItem item, UiFeedback targetFeedback) {
        try {
            if (item.root()) return resources(user, item.type());
            if (item.resourceNode()) return permissionItems(item);
            return List.of();
        } catch (RuntimeException exception) {
            targetFeedback.error(localization.i18n("ui.error"));
            return List.of();
        }
    }

    private static final class PermissionTree extends TreeGrid<PermissionTreeItem> {
        private final UiFeedback feedback = new UiFeedback();
        private final TreeExpansion<PermissionTreeItem> expansion =
                new TreeExpansion<>(this, PermissionTreeItem::identity);
    }

    private List<PermissionTreeItem> resources(IdentityInternalUser user, IdentityResourceType type) {
        if (type != IdentityResourceType.WORKSPACE) {
            return List.of();
        }

        var treeItemByResourceUniqueId = new HashMap<Long, PermissionTreeItem>();
        authorityService.findByUserAndResourceType(user, type)
                .forEach(permission -> treeItemByResourceUniqueId
                        .computeIfAbsent(
                                permission.getResource().getUniqueId(),
                                ignored -> PermissionTreeItem.resource(
                                        type,
                                        permission.getResource(),
                                        permission.getResourceName(),
                                        new HashSet<>()
                                )
                        )
                        .permissions()
                        .add(permission.getPermissionName()));

        return treeItemByResourceUniqueId.values().stream().toList();
    }

    private List<PermissionTreeItem> permissionItems(PermissionTreeItem resource) {
        return Arrays.stream(resource.type().getPermissions())
                .map(permission -> PermissionTreeItem.permission(
                        resource.type(),
                        resource.resource(),
                        resource.resourceName(),
                        permission,
                        resource.permissions(),
                        resource.hasPermission(permission)
                ))
                .toList();
    }

    private void refreshUsers() {
        feedback.clear();
        usersGrid.getColumnByKey("actions").setVisible(authorityChecker.hasAuthority(Permission.User.UPDATE));
        try {
            usersGrid.setItems(userService.findAll());
            usersGrid.setVisible(true);
        } catch (RuntimeException exception) {
            usersGrid.setItems();
            usersGrid.setVisible(false);
            feedback.error(localization.i18n("ui.error"));
        }
    }

    private String format(Instant instant) {
        return localization.formatDateTime(instant);
    }

    @EqualsAndHashCode(onlyExplicitlyIncluded = true)
    private static class PermissionTreeItem {
        private final IdentityResourceType type;
        private final UniqueIdEntity resource;
        private final String name;
        private final String resourceName;
        private final String permissionName;
        private final Set<String> permissions;
        private boolean granted;

        private PermissionTreeItem(
                IdentityResourceType type,
                UniqueIdEntity resource,
                String name,
                String resourceName,
                String permissionName,
                Set<String> permissions,
                boolean granted
        ) {
            this.type = type;
            this.resource = resource;
            this.name = name;
            this.resourceName = resourceName;
            this.permissionName = permissionName;
            this.permissions = permissions;
            this.granted = granted;
        }

        private static PermissionTreeItem root(IdentityResourceType type, String name) {
            return new PermissionTreeItem(type, null, name, "", "", Set.of(), false);
        }

        private static PermissionTreeItem resource(
                IdentityResourceType type,
                UniqueIdEntity resource,
                String resourceName,
                Set<String> permissions
        ) {
            return new PermissionTreeItem(type, resource, resourceName, resourceName, "", permissions, false);
        }

        private static PermissionTreeItem permission(
                IdentityResourceType type,
                UniqueIdEntity resource,
                String resourceName,
                String permissionName,
                Set<String> permissions,
                boolean granted
        ) {
            return new PermissionTreeItem(type, resource, "", resourceName, permissionName, permissions, granted);
        }

        private IdentityResourceType type() {
            return type;
        }

        private UniqueIdEntity resource() {
            return resource;
        }

        private String name() {
            return name;
        }

        private String resourceName() {
            return resourceName;
        }

        private String permissionName() {
            return permissionName;
        }

        private Set<String> permissions() {
            return permissions;
        }

        private boolean root() {
            return resource == null;
        }

        @EqualsAndHashCode.Include
        private String identity() {
            return type.name() + (root() ? "" : "/" + resource.getUniqueId() + "/" + permissionName);
        }

        private boolean resourceNode() {
            return resource != null && permissionName.isEmpty();
        }

        private boolean permission() {
            return resource != null && !permissionName.isEmpty();
        }

        private boolean expandable() {
            return root() || resourceNode();
        }

        private boolean hasPermission(String permission) {
            return permissions.contains(permission);
        }

        private boolean granted() {
            return granted;
        }

        private void setGranted(boolean granted) {
            this.granted = granted;
            if (granted) {
                permissions.add(permissionName);
            } else {
                permissions.remove(permissionName);
            }
        }
    }
}
