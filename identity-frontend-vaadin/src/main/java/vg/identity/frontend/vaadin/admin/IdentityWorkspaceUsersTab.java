package vg.identity.frontend.vaadin.admin;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.binder.ValidationException;
import java.time.Instant;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.Dialogs;
import vg.identity.frontend.vaadin.ui.Notifications;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import vg.identity.model.IdentityUserChannel;
import vg.identity.model.IdentityWorkspace;
import vg.identity.model.access.Permission;
import vg.identity.service.AuthorityChecker;
import vg.identity.service.EmailService;
import vg.identity.service.IdentityWorkspaceService;

class IdentityWorkspaceUsersTab extends VerticalLayout {

    private final transient IdentityWorkspaceService workspaceService;
    private final transient EmailService emailService;
    private final LocalizationService localization;
    private final UiFeedback feedback = new UiFeedback();
    private Button add;
    private final AuthorityChecker authorityChecker;
    private final HorizontalLayout actions = new HorizontalLayout();
    private final Grid<IdentityUserChannel> grid = new Grid<>(IdentityUserChannel.class, false);
    private IdentityWorkspace workspace;

    IdentityWorkspaceUsersTab(
            IdentityWorkspaceService workspaceService,
            EmailService emailService,
            LocalizationService localization,
            AuthorityChecker authorityChecker
    ) {
        this.workspaceService = workspaceService;
        this.emailService = emailService;
        this.localization = localization;
        this.authorityChecker = authorityChecker;

        setSizeFull();
        setPadding(false);
        setSpacing(true);
        setVisible(false);

        configureActions();
        configureGrid();

        add(actions, feedback, grid);
        expand(grid);
    }

    void setWorkspace(IdentityWorkspace workspace) {
        this.workspace = workspace;
    }

    void refresh() {
        refreshActions();
        refreshGrid();
    }

    private void configureActions() {
        actions.addClassName("action-toolbar");
        actions.setWidthFull();
        actions.setPadding(false);
        actions.setSpacing(true);
        actions.setJustifyContentMode(FlexComponent.JustifyContentMode.END);
        actions.setVisible(false);
        add = new Button(localization.i18n("Add user"), VaadinIcon.PLUS.create());
        add.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        add.addClickListener(event -> openForm());
        actions.add(add);
    }

    private void configureGrid() {
        localization.configureGrid(grid);
        grid.setSizeFull();
        grid.setSelectionMode(Grid.SelectionMode.NONE);
        grid.setEmptyStateText(localization.i18n("No users found"));

        grid.addColumn(channel -> localization.i18n("channel.type." + channel.getChannelType().name()))
                .setHeader(localization.i18n("Channel type"))
                .setSortable(true)
                .setAutoWidth(true);
        grid.addColumn(IdentityUserChannel::getChannelUserId)
                .setKey("channel")
                .setHeader(localization.i18n("Channel"))
                .setSortable(true)
                .setWidth("16rem")
                .setPartNameGenerator(channel -> "wrap-cell");
        grid.addColumn(channel -> localization.i18n(channel.isVerified() ? "channel.status.verified" : "channel.status.pending"))
                .setHeader(localization.i18n("Status"))
                .setSortable(true)
                .setComparator(IdentityUserChannel::isVerified)
                .setAutoWidth(true);
        grid.addColumn(channel -> format(channel.getCreatedAt()))
                .setHeader(localization.i18n("Created"))
                .setSortable(true)
                .setComparator(IdentityUserChannel::getCreatedAt)
                .setAutoWidth(true).setFlexGrow(0);
    }

    private void refreshActions() {
        var canCreate = workspace != null
                && authorityChecker.hasAuthority(workspace.getUniqueId(), Permission.User.CREATE);
        add.setVisible(canCreate);
        actions.setVisible(canCreate);
    }

    private void openForm() {
        var formUser = new UserForm();

        var dialog = Dialogs.form(localization.i18n("Add user"));
        Dialogs.configure(dialog, localization);

        var binder = new Binder<>(UserForm.class);
        Dialogs.trackValidation(dialog, binder);
        var email = new EmailField(localization.i18n("Email"));
        email.setWidthFull();
        email.setRequiredIndicatorVisible(true);
        email.setPlaceholder("user@example.com");
        email.setHelperText(localization.i18n("Username must be a valid email address"));
        email.setI18n(new EmailField.EmailFieldI18n()
                .setRequiredErrorMessage(localization.i18n("Email is required"))
                .setPatternErrorMessage(localization.i18n("Enter a valid email address")));

        binder.forField(email)
                .asRequired(localization.i18n("Email is required"))
                .withValidator(emailService::validateEmail, localization.i18n("Enter a valid email address"))
                .bind(UserForm::email, UserForm::email);
        binder.readBean(formUser);

        var form = Dialogs.singleColumnForm(email);

        var save = new Button(localization.i18n("Save"), event -> save(dialog, binder, formUser));
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        var cancel = new Button(localization.i18n("Cancel"), event -> Dialogs.cancel(dialog));

        dialog.add(new VerticalLayout(form));
        dialog.getFooter().add(Dialogs.footer(cancel, save));
        dialog.open();
    }

    private void save(Dialog dialog, Binder<UserForm> binder, UserForm user) {
        try {
            binder.writeBean(user);
            workspace = workspaceService.addUser(workspace.getUniqueId(), user.email());
            dialog.close();
            refreshGrid();
            Notifications.success(localization.i18n("User saved"));
        } catch (ValidationException ignored) {
            Dialogs.validationError(dialog, localization.i18n("Fix validation errors"));
        } catch (Exception e) {
            Dialogs.error(dialog, localization.i18n(e));
        }
    }

    private void refreshGrid() {
        feedback.clear();
        try {
            if (workspace == null) {
                grid.setItems();
                return;
            }

            grid.setItems(workspaceService.getUserChannels(workspace.getUniqueId()));
            grid.setVisible(true);
        } catch (RuntimeException exception) {
            grid.setItems();
            grid.setVisible(false);
            feedback.error(localization.i18n("ui.error"));
        }
    }

    private String format(Instant instant) {
        return localization.formatDateTime(instant);
    }

    private static class UserForm {
        private String email;

        private String email() {
            return email;
        }

        private void email(String email) {
            this.email = email;
        }
    }
}
