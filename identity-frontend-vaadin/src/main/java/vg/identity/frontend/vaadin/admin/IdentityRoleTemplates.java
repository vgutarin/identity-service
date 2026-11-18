package vg.identity.frontend.vaadin.admin;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.treegrid.TreeGrid;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.binder.ValidationException;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import vg.identity.frontend.vaadin.MainView;
import vg.identity.frontend.vaadin.Role;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.Dialogs;
import vg.identity.frontend.vaadin.ui.Notifications;
import vg.identity.frontend.vaadin.ui.TreeExpansion;
import vg.identity.frontend.vaadin.ui.UiActions;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import vg.identity.model.IdentityPermission;
import vg.identity.model.IdentityRoleTemplate;
import vg.identity.model.access.Permission;
import vg.identity.service.AuthorityChecker;
import vg.identity.service.IdentityPermissionService;
import vg.identity.service.IdentityRoleTemplateService;

@PageTitle("Role templates")
@Route(value = "admin/role-templates", layout = MainView.class)
@RolesAllowed(Role.OWNER)
public class IdentityRoleTemplates extends VerticalLayout {

    private final transient IdentityRoleTemplateService roleTemplateService;
    private final transient IdentityPermissionService permissionService;
    private final LocalizationService localization;
    private final UiFeedback feedback = new UiFeedback();
    private final AuthorityChecker authorityChecker;
    private final TreeGrid<RoleTemplateTreeItem> grid = new TreeGrid<>();
    private final TreeExpansion<RoleTemplateTreeItem> expansion = new TreeExpansion<>(grid, item -> item.templateId() + "/" + item.permissionName());

    public IdentityRoleTemplates(
            IdentityRoleTemplateService roleTemplateService,
            IdentityPermissionService permissionService,
            LocalizationService localization,
            AuthorityChecker authorityChecker
    ) {
        this.roleTemplateService = roleTemplateService;
        this.permissionService = permissionService;
        this.localization = localization;
        this.authorityChecker = authorityChecker;

        setSizeFull();
        setPadding(true);
        setSpacing(true);

        configureGrid();

        var create = new Button(localization.i18n("Create role template"), VaadinIcon.PLUS.create());
        create.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        create.setVisible(authorityChecker.hasAuthority(Permission.Role.CREATE));
        create.addClickListener(event -> openForm(IdentityRoleTemplate.builder().build()));

        var toolbar = UiActions.toolbar(UiActions.refresh(localization, this::refreshGrid), create);
        toolbar.setWidthFull();
        toolbar.setJustifyContentMode(FlexComponent.JustifyContentMode.END);

        add(toolbar, feedback, grid);
        expand(grid);

        refreshGrid();
    }

    private void configureGrid() {
        localization.configureGrid(grid);
        grid.setSizeFull();
        grid.setEmptyStateText(localization.i18n("No role templates found"));

        grid.addHierarchyColumn(RoleTemplateTreeItem::name)
                .setHeader(localization.i18n("Name"))
                .setSortable(true)
                .setAutoWidth(true);
        grid.addColumn(RoleTemplateTreeItem::description)
                .setKey("description")
                .setHeader(localization.i18n("Description"))
                .setSortable(true)
                .setWidth("16rem")
                .setPartNameGenerator(item -> "wrap-cell");
        grid.addComponentColumn(this::permissionCheckbox)
                .setHeader(localization.i18n("Granted"))
                .setAutoWidth(true)
                .setFlexGrow(0);
        grid.addColumn(item -> format(item.createdAt()))
                .setHeader(localization.i18n("Created"))
                .setSortable(true)
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(item -> format(item.updatedAt()))
                .setHeader(localization.i18n("Updated"))
                .setSortable(true)
                .setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(this::actions)
                .setKey("actions")
                .setHeader(localization.i18n("Actions"))
                .setAutoWidth(true)
                .setFlexGrow(0);
        grid.setSelectionMode(Grid.SelectionMode.NONE);
    }

    private Component permissionCheckbox(RoleTemplateTreeItem item) {
        if (item.root()) {
            return new HorizontalLayout();
        }

        return UiActions.permissionCheckbox(item.granted(), item.permissionName(),
                () -> authorityChecker.hasAuthority(Permission.Role.UPDATE),
                granted -> {
                    var updated = granted ? roleTemplateService.addPermission(item.templateId(), item.permissionName())
                            : roleTemplateService.removePermission(item.templateId(), item.permissionName());
                    item.updateTemplate(updated);
                    item.setGranted(granted);
                }, () -> { feedback.clear(); Notifications.success(localization.i18n("Role template saved")); },
                exception -> feedback.error(localization.i18n("ui.error")));
    }

    private HorizontalLayout actions(RoleTemplateTreeItem item) {
        if (!item.root()) {
            return new HorizontalLayout();
        }

        var template = item.template();
        var edit = new Button(localization.i18n("Edit"), VaadinIcon.EDIT.create());
        edit.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        edit.addClickListener(event -> openForm(template));

        var delete = new Button(localization.i18n("Delete"), VaadinIcon.TRASH.create());
        delete.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY);
        delete.addClickListener(event -> confirmDelete(template));
        edit.setVisible(authorityChecker.hasAuthority(Permission.Role.UPDATE));
        delete.setVisible(authorityChecker.hasAuthority(Permission.Role.DELETE));

        var actions = new HorizontalLayout(edit, delete);
        actions.setPadding(false);
        actions.setSpacing(true);
        return actions;
    }

    private void openForm(IdentityRoleTemplate template) {
        var editing = template.getId() != null;
        var formTemplate = editing ? copy(template) : template;

        var dialog = Dialogs.form(localization.i18n(editing ? "Edit role template" : "Create role template"));
        Dialogs.configure(dialog, localization);

        var binder = new Binder<>(IdentityRoleTemplate.class);
        Dialogs.trackValidation(dialog, binder);
        var name = new TextField(localization.i18n("Name"));
        name.setWidthFull();
        name.setRequiredIndicatorVisible(true);
        name.setReadOnly(editing);

        var description = new TextArea(localization.i18n("Description"));
        description.setWidthFull();

        binder.forField(name)
                .asRequired(localization.i18n("Name is required"))
                .withValidator(value -> !value.isBlank(), localization.i18n("Name is required"))
                .bind(IdentityRoleTemplate::getName, IdentityRoleTemplate::setName);
        binder.forField(description)
                .bind(IdentityRoleTemplate::getDescription, IdentityRoleTemplate::setDescription);
        binder.readBean(formTemplate);
        name.setRequiredIndicatorVisible(!editing);

        var form = Dialogs.singleColumnForm(name, description);

        var save = new Button(localization.i18n("Save"), event -> save(dialog, binder, formTemplate));
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        var cancel = new Button(localization.i18n("Cancel"), event -> Dialogs.cancel(dialog));

        dialog.add(new VerticalLayout(form));
        dialog.getFooter().add(Dialogs.footer(cancel, save));
        dialog.open();
    }

    private void save(
            Dialog dialog,
            Binder<IdentityRoleTemplate> binder,
            IdentityRoleTemplate template
    ) {
        try {
            binder.writeBean(template);

            if (template.getId() == null) {
                roleTemplateService.create(template);
            } else {
                roleTemplateService.update(template);
            }
            dialog.close();
            refreshGrid();
            Notifications.success(localization.i18n("Role template saved"));
        } catch (ValidationException ignored) {
            Dialogs.validationError(dialog, localization.i18n("Fix validation errors"));
        } catch (Exception e) {
            Dialogs.error(dialog, localization.i18n(e));
        }
    }

    private void confirmDelete(IdentityRoleTemplate template) {
        Dialogs.confirmAction(
                localization,
                "Delete role template",
                "Delete role template confirmation",
                "Delete", template.getName(),
                () -> delete(template)
        );
    }

    private void delete(IdentityRoleTemplate template) {
        try {
            roleTemplateService.delete(template.getId());
            refreshGrid();
            Notifications.success(localization.i18n("Role template deleted"));
        } catch (Exception e) {
            feedback.error(localization.i18n(e));
        }
    }

    private void refreshGrid() {
        feedback.clear();
        grid.getColumnByKey("actions").setVisible(authorityChecker.hasAuthority(Permission.Role.UPDATE)
                || authorityChecker.hasAuthority(Permission.Role.DELETE));
        try {
            var permissions = permissionService.getAll().stream()
                    .map(IdentityPermission::getName)
                    .sorted()
                    .toList();
            var roots = roleTemplateService.getAll().stream()
                    .map(RoleTemplateTreeItem::root)
                    .toList();
            grid.setItems(roots, item -> item.root() ? permissionItems(item.template(), permissions) : List.of());
            expansion.restore(roots, item -> item.root() ? permissionItems(item.template(), permissions) : List.of());
            grid.setVisible(true);
        } catch (RuntimeException exception) {
            grid.setItems(List.of(), item -> List.of());
            grid.setVisible(false);
            feedback.error(localization.i18n("ui.error"));
        }
    }

    private List<RoleTemplateTreeItem> permissionItems(IdentityRoleTemplate template, List<String> permissions) {
        return permissions.stream()
                .map(permission -> RoleTemplateTreeItem.permission(template, permission))
                .toList();
    }

    private String format(Instant instant) {
        return localization.formatDateTime(instant);
    }

    private IdentityRoleTemplate copy(IdentityRoleTemplate template) {
        return IdentityRoleTemplate.builder()
                .id(template.getId())
                .version(template.getVersion())
                .createdAt(template.getCreatedAt())
                .updatedAt(template.getUpdatedAt())
                .name(template.getName())
                .description(template.getDescription())
                .permissions(new HashSet<>(template.getPermissions()))
                .build();
    }

    private static class RoleTemplateTreeItem {
        private IdentityRoleTemplate template;
        private final String permissionName;
        private boolean granted;

        private RoleTemplateTreeItem(IdentityRoleTemplate template, String permissionName, boolean granted) {
            this.template = template;
            this.permissionName = permissionName;
            this.granted = granted;
        }

        private static RoleTemplateTreeItem root(IdentityRoleTemplate template) {
            return new RoleTemplateTreeItem(template, "", false);
        }

        private static RoleTemplateTreeItem permission(IdentityRoleTemplate template, String permissionName) {
            return new RoleTemplateTreeItem(template, permissionName, template.getPermissions().contains(permissionName));
        }

        private IdentityRoleTemplate template() {
            return template;
        }

        private Long templateId() {
            return template.getId();
        }

        private String permissionName() {
            return permissionName;
        }

        private String name() {
            return root() ? template.getName() : permissionName;
        }

        private String description() {
            return root() ? template.getDescription() : "";
        }

        private Instant createdAt() {
            return root() ? template.getCreatedAt() : null;
        }

        private Instant updatedAt() {
            return root() ? template.getUpdatedAt() : null;
        }

        private boolean root() {
            return permissionName.isEmpty();
        }

        private boolean granted() {
            return granted;
        }

        private void setGranted(boolean granted) {
            this.granted = granted;
        }

        private void updateTemplate(IdentityRoleTemplate template) {
            this.template = template;
        }
    }
}
