package vg.identity.frontend.vaadin.admin;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.binder.ValidationException;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import vg.identity.frontend.vaadin.MainView;
import vg.identity.frontend.vaadin.Role;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.Dialogs;
import vg.identity.frontend.vaadin.ui.NavigationGrids;
import vg.identity.frontend.vaadin.ui.Notifications;
import vg.identity.frontend.vaadin.ui.UiActions;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import vg.identity.model.IdentityWorkspace;
import vg.identity.model.access.Permission;
import vg.identity.service.AuthorityChecker;
import vg.identity.service.IdentityWorkspaceService;

@PageTitle("Workspaces")
@Route(value = "admin/workspaces", layout = MainView.class)
@RolesAllowed(Role.OWNER)
public class IdentityWorkspaces extends VerticalLayout {

    private final transient IdentityWorkspaceService workspaceService;
    private final LocalizationService localization;
    private final Grid<IdentityWorkspace> grid = new Grid<>(IdentityWorkspace.class, false);

    private final AuthorityChecker authorityChecker;
    private final UiFeedback feedback = new UiFeedback();
    private final Button create;

    public IdentityWorkspaces(IdentityWorkspaceService workspaceService, LocalizationService localization, AuthorityChecker authorityChecker) {
        this.workspaceService = workspaceService;
        this.localization = localization;
        this.authorityChecker = authorityChecker;

        setSizeFull();
        setPadding(true);
        setSpacing(true);

        configureGrid();

        create = new Button(localization.i18n("Create workspace"), VaadinIcon.PLUS.create());
        create.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        create.addClickListener(event -> openForm(IdentityWorkspace.builder().build()));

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
        grid.setId("workspaces-grid");
        grid.setEmptyStateText(localization.i18n("No workspaces found"));

        grid.addColumn(IdentityWorkspace::getName)
                .setKey("name")
                .setComparator(IdentityWorkspace::getName)
                .setHeader(localization.i18n("Name"))
                .setSortable(true)
                .setAutoWidth(true);
        grid.addColumn(workspace -> localization.formatDateTime(workspace.getCreatedAt()))
                .setHeader(localization.i18n("Created"))
                .setSortable(true)
                .setComparator(IdentityWorkspace::getCreatedAt)
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(workspace -> localization.formatDateTime(workspace.getUpdatedAt()))
                .setHeader(localization.i18n("Updated"))
                .setSortable(true)
                .setComparator(IdentityWorkspace::getUpdatedAt)
                .setAutoWidth(true).setFlexGrow(0);
        NavigationGrids.configure(grid,
                workspace -> authorityChecker.hasAuthority(workspace.getUniqueId(), Permission.Workspace.READ), workspace -> {
            if (authorityChecker.hasAuthority(workspace.getUniqueId(), Permission.Workspace.READ)) {
                UI.getCurrent().navigate(IdentityWorkspaceDetails.class, IdentityWorkspaceDetails.routeParameters(workspace));
            }
        });
    }

    private void refreshGrid() {
        create.setVisible(authorityChecker.hasAuthority(Permission.Workspace.CREATE));
        feedback.clear();
        try {
            grid.setItems(workspaceService.getAll());
            grid.setVisible(true);
        } catch (RuntimeException exception) {
            grid.setItems();
            grid.setVisible(false);
            feedback.error(localization.i18n("ui.error"));
        }
    }

    private void openForm(IdentityWorkspace workspace) {
        var dialog = Dialogs.form(localization.i18n("Create workspace"));
        Dialogs.configure(dialog, localization);

        var binder = new Binder<>(IdentityWorkspace.class);
        Dialogs.trackValidation(dialog, binder);
        var name = new TextField(localization.i18n("Name"));
        name.setWidthFull();
        name.setRequiredIndicatorVisible(true);

        var description = new TextArea(localization.i18n("Description"));
        description.setWidthFull();

        binder.forField(name)
                .asRequired(localization.i18n("Name is required"))
                .withValidator(value -> !value.isBlank(), localization.i18n("Name is required"))
                .bind(IdentityWorkspace::getName, IdentityWorkspace::setName);
        binder.forField(description)
                .withNullRepresentation("")
                .bind(IdentityWorkspace::getDescription, IdentityWorkspace::setDescription);
        binder.readBean(workspace);

        var form = Dialogs.singleColumnForm(name, description);

        var save = new Button(localization.i18n("Save"), event -> save(dialog, binder, workspace));
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        var cancel = new Button(localization.i18n("Cancel"), event -> Dialogs.cancel(dialog));

        dialog.add(new VerticalLayout(form));
        dialog.getFooter().add(Dialogs.footer(cancel, save));
        dialog.open();
    }

    private void save(Dialog dialog, Binder<IdentityWorkspace> binder, IdentityWorkspace workspace) {
        try {
            binder.writeBean(workspace);
            var saved = workspaceService.create(workspace);
            dialog.close();
            Notifications.success(localization.i18n("Workspace saved"));
            UI.getCurrent().navigate(IdentityWorkspaceDetails.class, IdentityWorkspaceDetails.routeParameters(saved));
        } catch (ValidationException ignored) {
            Dialogs.validationError(dialog, localization.i18n("Fix validation errors"));
        } catch (Exception e) {
            Dialogs.error(dialog, localization.i18n(e));
        }
    }
}
