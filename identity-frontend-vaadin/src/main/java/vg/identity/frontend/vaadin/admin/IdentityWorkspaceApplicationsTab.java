package vg.identity.frontend.vaadin.admin;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import java.time.Instant;
import tools.jackson.databind.ObjectMapper;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.service.TelegramWebhookUiTasks;
import vg.identity.frontend.vaadin.ui.NavigationGrids;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import vg.identity.model.IdentityApplication;
import vg.identity.model.IdentityWorkspace;
import vg.identity.model.access.Permission;
import vg.identity.service.AuthorityChecker;
import vg.identity.service.IdentityApiKeyService;
import vg.identity.service.IdentityApplicationService;

class IdentityWorkspaceApplicationsTab extends VerticalLayout {

    private final transient IdentityApplicationService applicationService;
    private final transient IdentityApiKeyService apiKeyService;
    private final transient AuthorityChecker authorityChecker;
    private final transient ObjectMapper objectMapper;
    private final LocalizationService localization;
    private final HorizontalLayout actions = new HorizontalLayout();
    private final Grid<IdentityApplication> grid = new Grid<>(IdentityApplication.class, false);
    private IdentityWorkspace workspace;
    private final TelegramWebhookIndicators webhookIndicators;
    private final Button refreshWebhooks = new Button();
    private boolean active;
    private final ApplicationDialogs dialogs;
    private final UiFeedback feedback = new UiFeedback();
    private Button add;

    IdentityWorkspaceApplicationsTab(
            IdentityApplicationService applicationService,
            IdentityApiKeyService apiKeyService,
            LocalizationService localization,
            TelegramWebhookUiTasks webhookTasks,
            AuthorityChecker authorityChecker,
            ObjectMapper objectMapper
    ) {
        this.applicationService = applicationService;
        this.apiKeyService = apiKeyService;
        this.localization = localization;
        this.authorityChecker = authorityChecker;
        this.objectMapper = objectMapper;
        dialogs = new ApplicationDialogs(applicationService, apiKeyService, authorityChecker, objectMapper, localization, this::refresh, this::refresh,
                created -> getUI().ifPresent(ui -> ui.navigate(IdentityApplicationDetails.class,
                        new com.vaadin.flow.router.RouteParameters("applicationId", created.getUniqueId().toString()))), feedback::error);
        webhookIndicators = new TelegramWebhookIndicators(applicationService, webhookTasks, localization, () -> {
            refreshWebhooks.setEnabled(!webhookIndicatorsPending());
            grid.getDataProvider().refreshAll();
            grid.recalculateColumnWidths();
        }, grid::setItems);
        refreshWebhooks.setText(localization.i18n("telegram.webhook.refresh"));
        refreshWebhooks.addClickListener(event -> refreshWebhookStatuses());
        addAttachListener(event -> refreshWebhookStatuses());
        addDetachListener(event -> webhookIndicators.invalidate());

        setSizeFull();
        setPadding(false);
        setSpacing(true);

        configureActions();
        configureGrid();

        add(actions, feedback, grid);
        expand(grid);
    }

    void setWorkspace(IdentityWorkspace workspace) {
        var changed = this.workspace == null || workspace == null
                || !this.workspace.getUniqueId().equals(workspace.getUniqueId());
        this.workspace = workspace;
        if (changed) {
            webhookIndicators.reset(java.util.List.of());
        }
        if (active) {
            refresh();
            if (changed) refreshWebhookStatuses();
        } else if (changed) {
            grid.setItems();
        }
    }

    void refresh() {
        refreshActions();
        refreshGrid();
    }

    void setActive(boolean active) {
        if (this.active == active) {
            return;
        }
        this.active = active;
        if (active) {
            refresh();
            refreshWebhookStatuses();
        } else {
            webhookIndicators.invalidate();
        }
    }

    private boolean webhookIndicatorsPending() {
        return webhookIndicators.isPending();
    }

    private void refreshWebhookStatuses() {
        if (active && workspace != null && isAttached()) {
            getUI().ifPresent(webhookIndicators::refresh);
        }
    }

    private void configureActions() {
        actions.addClassName("action-toolbar");
        actions.setWidthFull();
        actions.setPadding(false);
        actions.setSpacing(true);
        actions.setJustifyContentMode(FlexComponent.JustifyContentMode.END);
        actions.setVisible(false);
        add = new Button(localization.i18n("Add Telegram bot"), VaadinIcon.PLUS.create());
        add.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        add.addClickListener(event -> dialogs.openTelegramBotForm(workspace));
        actions.add(refreshWebhooks, add);
    }

    private void configureGrid() {
        localization.configureGrid(grid);
        grid.setSizeFull();
        grid.setEmptyStateText(localization.i18n("No applications found"));

        grid.addColumn(IdentityApplication::getName)
                .setComparator(IdentityApplication::getName)
                .setKey("name")
                .setHeader(localization.i18n("Name"))
                .setSortable(true)
                .setAutoWidth(true);
        grid.addColumn(IdentityApplication::getUri)
                .setHeader(localization.i18n("URI"))
                .setSortable(true)
                .setAutoWidth(true);
        grid.addComponentColumn(webhookIndicators::indicator)
                .setKey("webhook")
                .setHeader(localization.i18n("telegram.webhook.column"))
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(application -> format(application.getCreatedAt()))
                .setHeader(localization.i18n("Created"))
                .setSortable(true)
                .setComparator(IdentityApplication::getCreatedAt)
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(application -> format(application.getUpdatedAt()))
                .setHeader(localization.i18n("Updated"))
                .setSortable(true)
                .setComparator(IdentityApplication::getUpdatedAt)
                .setAutoWidth(true).setFlexGrow(0);
        NavigationGrids.configure(grid,
                application -> authorityChecker.hasAuthority(application.getUniqueId(), Permission.App.READ), application -> {
            if (authorityChecker.hasAuthority(application.getUniqueId(), Permission.App.READ)) {
                getUI().ifPresent(ui -> ui.navigate(IdentityApplicationDetails.class, IdentityApplicationDetails.routeParameters(application)));
            }
        });
    }

    private void refreshActions() {
        actions.setVisible(workspace != null);
        add.setVisible(workspace != null && authorityChecker.hasAuthority(workspace.getUniqueId(), Permission.App.CREATE));
    }

    private void refreshGrid() {
        if (workspace == null) {
            webhookIndicators.reset(java.util.List.of());
            grid.setItems();
            return;
        }

        try {
            feedback.clear();
            var applications = applicationService.findByWorkspaceUniqueId(workspace.getUniqueId());
            webhookIndicators.reconcile(applications);
            grid.setItems(applications);
            grid.setVisible(true);
        } catch (RuntimeException exception) {
            webhookIndicators.reconcile(java.util.List.of());
            grid.setItems();
            grid.setVisible(false);
            feedback.error(localization.i18n("ui.error"));
        }
    }

    private String format(Instant instant) {
        return localization.formatDateTime(instant);
    }

}
