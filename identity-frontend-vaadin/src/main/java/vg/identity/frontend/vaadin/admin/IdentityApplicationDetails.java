package vg.identity.frontend.vaadin.admin;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.DescriptionList;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.Tabs;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Location;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import com.vaadin.flow.router.RouterLink;
import jakarta.annotation.security.RolesAllowed;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.ObjectMapper;
import vg.identity.frontend.vaadin.MainView;
import vg.identity.frontend.vaadin.Role;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.Dialogs;
import vg.identity.frontend.vaadin.ui.EntityTimestamps;
import vg.identity.frontend.vaadin.ui.PickerFeedback;
import vg.identity.frontend.vaadin.ui.UiActions;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import vg.identity.frontend.vaadin.ui.UiLayouts;
import vg.identity.model.IdentityApplication;
import vg.identity.model.IdentityApplicationClaimUser;
import vg.identity.model.IdentityApplicationMessage;
import vg.identity.model.IdentityApplicationUser;
import vg.identity.model.IdentityMessageFailureCode;
import vg.identity.model.IdentityMessageStatus;
import vg.identity.model.access.Permission;
import vg.identity.service.AuthorityChecker;
import vg.identity.service.IdentityApiKeyService;
import vg.identity.service.IdentityApplicationClaimService;
import vg.identity.service.IdentityApplicationMessageService;
import vg.identity.service.IdentityApplicationService;
import vg.identity.service.IdentityApplicationUserService;
import vg.identity.service.IdentityUserService;
import vg.identity.service.IdentityWorkspaceService;
import vg.unique.id.model.UniqueId;

@Route(value = "admin/applications/:applicationId", layout = MainView.class)
@RolesAllowed(Role.OWNER)
public class IdentityApplicationDetails extends VerticalLayout implements BeforeEnterObserver, HasDynamicTitle {
    private static final int PAGE_SIZE = 50;
    private static final String MEMBERS = "members";
    private static final String MESSAGES = "messages";
    private static final String CLAIMS = "claims";
    private static final String API_KEYS = "api-keys";
    private final transient IdentityApplicationService applications;
    private final transient IdentityApplicationUserService members;
    private final transient IdentityApplicationMessageService messages;
    private final transient IdentityApplicationClaimService claims;
    private final transient IdentityUserService users;
    private final transient AuthorityChecker authorityChecker;
    private final LocalizationService localization;
    private final IdentityWorkspaceService workspaces;
    private final ApplicationDialogs applicationDialogs;
    private final HorizontalLayout entityActions = new HorizontalLayout();
    private final RouterLink back = new RouterLink();
    private final H2 name = new H2();
    private final DescriptionList.Description applicationId = new DescriptionList.Description();
    private final DescriptionList.Description uri = new DescriptionList.Description();
    private final EntityTimestamps timestamps;
    private final Span error = new Span();
    private final Div summary;
    private final Tabs tabs = new Tabs();
    private final Tab membersTab;
    private final Tab messagesTab;
    private final Tab claimsTab;
    private final Tab apiKeysTab;
    private final ApplicationApiKeysTab apiKeysPanel;
    private final Grid<IdentityApplicationUser> membersGrid = new Grid<>(IdentityApplicationUser.class, false);
    private final UiFeedback memberActionFeedback = new UiFeedback();
    private Grid.Column<IdentityApplicationUser> actionsColumn;
    private boolean canSendMessage;
    private boolean canReadClaims;
    private final VerticalLayout claimsPanel = new VerticalLayout();
    private final Grid<IdentityApplicationClaimUser> claimUsersGrid = new Grid<>(IdentityApplicationClaimUser.class, false);
    private final ComboBox<IdentityApplicationClaimUser> userSelect = new ComboBox<>();
    private final PickerFeedback<IdentityApplicationClaimUser> userPickerFeedback;
    private final Span usersState = new Span();
    private final Button manageClaims;
    private final Button manageUser;
    private final Dialog userPickerDialog;
    private Boolean pickerDirectoryAccess;
    private boolean pickerLoading;
    private IdentityApplicationClaimsDialog claimsDialog;
    private final Grid<IdentityApplicationMessage> messagesGrid = new Grid<>(IdentityApplicationMessage.class, false);
    private final Button refresh;
    private final Button previous;
    private final Button next;
    private final Span pageLabel = new Span();
    private final HorizontalLayout paging = UiActions.toolbar();
    private final Div membersContent;
    private final Div messagesContent;
    private IdentityApplication application;
    private UniqueId requestedApplicationId;
    private Location currentLocation;
    private int page;
    private String selectedTab = MEMBERS;
    private boolean changingTabs;

    public IdentityApplicationDetails(IdentityApplicationService applications, IdentityApplicationUserService members,
                                      IdentityApplicationMessageService messages, AuthorityChecker authorityChecker,
                                      IdentityApplicationClaimService claims, IdentityUserService users,
                                      LocalizationService localization,
                                      IdentityWorkspaceService workspaces,
                                      IdentityApiKeyService apiKeys,
                                      ObjectMapper objectMapper) {
        this.applications = applications;
        this.members = members;
        this.messages = messages;
        this.claims = claims;
        this.users = users;
        this.authorityChecker = authorityChecker;
        this.localization = localization;
        userPickerFeedback = new PickerFeedback<>(userSelect, text("claims.usersEmpty"), localization.i18n("ui.picker.noMatches"));
        timestamps = new EntityTimestamps(localization);
        var details = new DescriptionList();
        details.addClassNames("ui-detail-fields", "ui-detail-fields-row");
        details.add(new Div(new DescriptionList.Term(text("id")), applicationId),
                new Div(new DescriptionList.Term(text("uri")), uri));
        summary = UiLayouts.detailSummary(VaadinIcon.CUBE, name, details, timestamps);
        membersContent = UiLayouts.collectionPanel(membersGrid, memberActionFeedback);
        messagesContent = UiLayouts.collectionPanel(messagesGrid);
        messagesContent.add(paging);
        this.workspaces = workspaces;
        applicationDialogs = new ApplicationDialogs(applications, apiKeys, authorityChecker, objectMapper, localization,
                this::refreshDetails, () -> getUI().ifPresent(ui -> {
                    if (application != null) {
                        ui.navigate(IdentityWorkspaceDetails.class,
                                new RouteParameters("workspaceId", new UniqueId(application.getWorkspaceUniqueId()).toString()),
                                QueryParameters.simple(Map.of("tab", "applications")));
                    }
                }), ignored -> { }, message -> { error.setText(message); error.setVisible(true); });
        membersTab = new Tab(text("members"));
        messagesTab = new Tab(text("messages"));
        claimsTab = new Tab(text("claims"));
        apiKeysTab = new Tab(localization.i18n("API keys"));
        apiKeysPanel = new ApplicationApiKeysTab(apiKeys, authorityChecker, localization, applicationDialogs);
        manageUser = new Button(text("claims.manageUser"), VaadinIcon.USER.create(), event -> openUserPicker());
        manageUser.setDisableOnClick(true);
        userPickerDialog = Dialogs.inspector(text("claims.manageUser"), manageUser);
        manageClaims = new Button(text("claims.action"), VaadinIcon.KEY.create(), event -> {
            var user = userSelect.getValue();
            if (user != null) {
                userPickerDialog.close();
                openClaimsDialog(user.uniqueId(), user.displayName());
            }
        });
        refresh = UiActions.refresh(localization, this::refreshDetails);
        previous = new Button(text("previous"), event -> changePage(-1));
        next = new Button(text("next"), event -> changePage(1));
        configure();
    }

    private void configure() {
        UiLayouts.page(this);
        UiActions.parentLabel(back, text("back"));
        back.addClassName("navigation-back-button");
        var toolbar = UiActions.toolbar(back, refresh, entityActions);
        toolbar.setWidthFull();
        toolbar.setAlignItems(FlexComponent.Alignment.CENTER);
        toolbar.expand(back);
        entityActions.addClassName("action-toolbar");
        error.getElement().setAttribute("role", "alert");
        error.addClassName("ui-feedback");
        tabs.addClassName("wrapping-tabs");
        tabs.setWidthFull();
        tabs.addSelectedChangeListener(event -> {
            if (!changingTabs) {
                selectedTab = tabs.getSelectedTab() == apiKeysTab ? API_KEYS
                        : tabs.getSelectedTab() == claimsTab ? CLAIMS
                        : tabs.getSelectedTab() == messagesTab ? MESSAGES : MEMBERS;
                refreshSelected();
                updateTabUrl();
            }
        });
        configureMembers();
        configureMessages();
        configureClaims();
        paging.addClassName("collection-paging");
        paging.add(pageLabel, previous, next);
        add(toolbar, summary, error, tabs, membersContent, messagesContent, claimsPanel, apiKeysPanel);
        addDetachListener(event -> {
            userPickerDialog.close();
            if (claimsDialog != null) {
                claimsDialog.close();
            }
        });
        clearView();
    }

    private void configureMembers() {
        localization.configureGrid(membersGrid);
        membersGrid.setId("application-members-grid");
        membersGrid.setSelectionMode(Grid.SelectionMode.NONE);
        membersGrid.setEmptyStateText(text("members.empty"));
        membersGrid.addColumn(IdentityApplicationUser::displayName).setHeader(text("member.name")).setAutoWidth(true);
        membersGrid.addColumn(IdentityApplicationUser::uniqueId).setHeader(text("recipient")).setAutoWidth(true);
        membersGrid.addColumn(user -> localization.formatDateTime(user.firstAuthenticatedAt()))
                .setHeader(text("member.first")).setAutoWidth(true);
        membersGrid.addColumn(user -> localization.formatDateTime(user.lastAuthenticatedAt()))
                .setHeader(text("member.last")).setAutoWidth(true);
        actionsColumn = membersGrid.addComponentColumn(user -> {
            var button = new Button(VaadinIcon.ENVELOPE.create(), event -> openMessageDialog(user, event.getSource()));
            button.setAriaLabel(text("send.action"));
            button.setTooltipText(text("send.action"));
            button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            button.setVisible(canSendMessage);
            var manage = new Button(VaadinIcon.KEY.create(), event -> openClaimsDialog(user.uniqueId(), user.displayName()));
            manage.setAriaLabel(text("claims.action"));
            manage.setTooltipText(text("claims.action"));
            manage.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            manage.setVisible(canReadClaims);
            return new HorizontalLayout(button, manage);
        }).setKey("actions").setHeader(localization.i18n("Actions")).setAutoWidth(true).setFlexGrow(0);
        actionsColumn.setVisible(false);
    }

    private void configureClaims() {
        localization.configureGrid(claimUsersGrid);
        claimsPanel.setId("application-claims-panel");
        UiLayouts.collection(claimsPanel, claimUsersGrid);
        userSelect.setId("application-claims-user");
        userSelect.setLabel(text("claims.user"));
        userSelect.setItemLabelGenerator(user -> user.displayName() + " (" + user.uniqueId() + ")");
        userSelect.setWidthFull();
        userSelect.setClearButtonVisible(true);
        userSelect.addValueChangeListener(event -> manageClaims.setEnabled(event.getValue() != null));
        manageClaims.setEnabled(false);
        usersState.getElement().setAttribute("role", "status");
        userPickerDialog.add(userSelect, usersState);
        userPickerDialog.getFooter().add(new Button(localization.i18n("Cancel"), event -> userPickerDialog.close()), manageClaims);
        claimUsersGrid.setId("application-claim-users-grid");
        claimUsersGrid.setEmptyStateText(text("claims.usersWithClaimsEmpty"));
        claimUsersGrid.setSelectionMode(Grid.SelectionMode.NONE);
        claimUsersGrid.addColumn(IdentityApplicationClaimUser::displayName).setHeader(text("claims.user")).setAutoWidth(true);
        claimUsersGrid.addColumn(IdentityApplicationClaimUser::uniqueId).setHeader(text("recipient")).setAutoWidth(true);
        claimUsersGrid.addComponentColumn(user -> {
            var button = new Button(VaadinIcon.KEY.create(), event -> openClaimsDialog(user.uniqueId(), user.displayName()));
            button.setAriaLabel(text("claims.action"));
            button.setTooltipText(text("claims.action"));
            button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            return button;
        }).setKey("claims").setHeader(text("claims.action")).setAutoWidth(true).setFlexGrow(0);
        claimsPanel.setHeightFull();
        claimsPanel.add(manageUser, claimUsersGrid);
        claimsPanel.expand(claimUsersGrid);
        expand(claimsPanel);
    }

    private void configureMessages() {
        localization.configureGrid(messagesGrid);
        messagesGrid.setId("application-messages-grid");
        messagesGrid.setSelectionMode(Grid.SelectionMode.NONE);
        messagesGrid.setEmptyStateText(text("messages.empty"));
        messagesGrid.addColumn(IdentityApplicationMessage::messageUniqueId).setHeader(text("message.id")).setAutoWidth(true);
        messagesGrid.addColumn(IdentityApplicationMessage::userUniqueId).setHeader(text("recipient")).setAutoWidth(true);
        messagesGrid.addColumn(message -> statusText(message.status())).setHeader(text("message.status")).setAutoWidth(true);
        messagesGrid.addColumn(message -> localization.formatDateTime(message.createdAt())).setHeader(text("created")).setAutoWidth(true).setFlexGrow(0);
        messagesGrid.addColumn(message -> localization.formatDateTime(message.updatedAt())).setHeader(text("updated")).setAutoWidth(true).setFlexGrow(0);
        messagesGrid.addColumn(message -> failureText(message.failureCode())).setHeader(text("message.failure")).setAutoWidth(true);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        clearView();
        currentLocation = event.getLocation();
        selectedTab = currentLocation.getQueryParameters().getSingleParameter("tab")
                .filter(value -> MESSAGES.equals(value) || CLAIMS.equals(value) || API_KEYS.equals(value)).orElse(MEMBERS);
        try {
            requestedApplicationId = UniqueId.parse(event.getRouteParameters().get("applicationId").orElseThrow());
        } catch (RuntimeException invalidRoute) {
            showUnavailable();
            return;
        }
        refreshDetails();
    }

    private void updateHeader() {
        var parentLabel = localization.i18n("ui.workspace");
        try {
            var parent = workspaces.getById(new UniqueId(application.getWorkspaceUniqueId()));
            if (parent != null) parentLabel = parent.getName();
        } catch (AccessDeniedException denied) {
            back.setRoute(IdentityWorkspaces.class);
            back.setQueryParameters(QueryParameters.empty());
            parentLabel = text("workspaces");
        } catch (RuntimeException unavailable) {
            // Retain a type label; no protected or numeric parent name is exposed.
        }
        UiActions.parentLabel(back, parentLabel);
        entityActions.removeAll();
        if (authorityChecker.hasAuthority(application.getUniqueId(), Permission.App.READ)
                && authorityChecker.hasAuthority(application.getUniqueId(), Permission.App.UPDATE)) {
            entityActions.add(new Button(localization.i18n("Edit"), VaadinIcon.EDIT.create(), event -> applicationDialogs.openEditForm(application)));
        }
        if (authorityChecker.hasAuthority(application.getUniqueId(), Permission.App.DELETE)) {
            var delete = new Button(localization.i18n("Delete"), VaadinIcon.TRASH.create(), event -> applicationDialogs.confirmDelete(application));
            delete.addThemeVariants(ButtonVariant.LUMO_ERROR);
            entityActions.add(delete);
        }
    }

    private void refreshDetails() {
        if (requestedApplicationId == null) return;
        refresh.setEnabled(false);
        try {
            application = applications.getById(requestedApplicationId);
            if (application == null) { showUnavailable(); return; }
            back.setRoute(IdentityWorkspaceDetails.class,
                    new RouteParameters("workspaceId", new UniqueId(application.getWorkspaceUniqueId()).toString()));
            back.setQueryParameters(QueryParameters.simple(Map.of("tab", "applications")));
            updateHeader();
            name.setText(application.getName());
            applicationId.setText(application.getUniqueId().toString());
            uri.setText(application.getUri() == null ? "" : application.getUri().toString());
            timestamps.setTimestamps(application.getCreatedAt(), application.getUpdatedAt());
            refreshSelected();
        } catch (EntityNotFoundException missing) {
            showUnavailable();
        } catch (AccessDeniedException denied) {
            clearView();
            showError("noAccess");
        } catch (RuntimeException failure) {
            clearApplication();
            refresh.setVisible(true);
            showError("loadError");
        } finally {
            refresh.setEnabled(true);
        }
    }

    private void clearView() {
        requestedApplicationId = null;
        currentLocation = null;
        page = 0;
        clearApplication();
    }

    private void clearApplication() {
        userPickerDialog.close();
        pickerDirectoryAccess = null;
        if (claimsDialog != null) {
            claimsDialog.close();
            claimsDialog = null;
        }
        clearClaimUsers();
        application = null;
        entityActions.removeAll();
        UiActions.parentLabel(back, text("workspaces"));
        back.setQueryParameters(QueryParameters.empty());
        back.setRoute(IdentityWorkspaces.class);
        name.setText("");
        summary.setVisible(false);
        applicationId.setText("");
        uri.setText("");
        timestamps.clear();
        error.setVisible(false);
        tabs.setVisible(false);
        refresh.setVisible(false);
        clearGrids();
    }

    private void showUnavailable() {
        clearView();
        showError("unavailable");
    }

    private void clearGrids() {
        memberActionFeedback.clear();
        apiKeysPanel.clear();
        canSendMessage = false;
        canReadClaims = false;
        actionsColumn.setVisible(false);
        membersGrid.setItems(List.of());
        messagesGrid.setItems(List.of());
        claimUsersGrid.setItems(List.of());
        membersContent.setVisible(false);
        messagesContent.setVisible(false);
        claimsPanel.setVisible(false);
        previous.setEnabled(false);
        next.setEnabled(false);
    }

    private void refreshSelected() {
        clearGrids();
        error.setVisible(false);
        if (application == null) {
            return;
        }
        try {
            var canReadMembers = authorityChecker.hasAuthority(application.getUniqueId(), Permission.App.READ);
            summary.setVisible(canReadMembers);
            entityActions.setVisible(canReadMembers);
            var canReadMessages = authorityChecker.hasAuthority(application.getUniqueId(), Permission.App.MESSAGE_READ);
            canReadClaims = canReadMembers;
            canSendMessage = canReadMembers
                    && authorityChecker.hasAuthority(application.getUniqueId(), Permission.App.MESSAGE_SEND);
            if (!canReadClaims) {
                userPickerDialog.close();
                clearClaimUsers();
            }
            if (claimsDialog != null) {
                claimsDialog.refresh();
            }
            changingTabs = true;
            try {
                updatePermittedTabs(canReadMembers, canReadMessages);
                if ((MESSAGES.equals(selectedTab) && !canReadMessages)
                        || (!MESSAGES.equals(selectedTab) && !canReadMembers)) {
                    selectedTab = canReadMembers ? MEMBERS : MESSAGES;
                    if (canReadMembers || canReadMessages) {
                        updateTabUrl();
                    }
                }
                tabs.setVisible(canReadMembers || canReadMessages);
                refresh.setVisible(canReadMembers || canReadMessages);
                if (!canReadMembers && !canReadMessages) {
                    entityActions.removeAll();
                    summary.setVisible(false);
                    showError("noAccess");
                    return;
                }
                tabs.setSelectedTab(API_KEYS.equals(selectedTab) ? apiKeysTab
                        : CLAIMS.equals(selectedTab) ? claimsTab
                        : MESSAGES.equals(selectedTab) ? messagesTab : membersTab);
            } finally {
                changingTabs = false;
            }
            if (API_KEYS.equals(selectedTab)) {
                apiKeysPanel.refresh(application);
            } else if (CLAIMS.equals(selectedTab)) {
                claimsPanel.setVisible(true);
                refreshClaimsTable();
                if (userPickerDialog.isOpened()) {
                    loadClaimUsers();
                }
            } else if (MESSAGES.equals(selectedTab)) {
                loadMessages();
            } else {
                membersGrid.setItems(members.findUsers(application.getUniqueId()));
                actionsColumn.setVisible(canReadClaims || canSendMessage);
                membersContent.setVisible(true);
                membersGrid.recalculateColumnWidths();
            }
        } catch (AccessDeniedException ignored) {
            clearClaimUsers();
            clearGrids();
            tabs.setVisible(false);
            refresh.setVisible(false);
            showError("noAccess");
        } catch (Exception ignored) {
            clearClaimUsers();
            clearGrids();
            showError("loadError");
        }
    }

    private void updatePermittedTabs(boolean canReadMembers, boolean canReadMessages) {
        if (!canReadMembers && apiKeysTab.getParent().isPresent()) {
            tabs.remove(apiKeysTab);
        }
        if (!canReadMembers && membersTab.getParent().isPresent()) {
            tabs.remove(membersTab);
        }
        if (!canReadMessages && messagesTab.getParent().isPresent()) {
            tabs.remove(messagesTab);
        }
        if (!canReadMembers && claimsTab.getParent().isPresent()) {
            tabs.remove(claimsTab);
        }
        if (canReadMembers && membersTab.getParent().isEmpty()) {
            tabs.addTabAtIndex(0, membersTab);
        }
        if (canReadMessages && messagesTab.getParent().isEmpty()) {
            tabs.addTabAtIndex(canReadMembers ? 1 : 0, messagesTab);
        }
        if (canReadMembers && claimsTab.getParent().isEmpty()) {
            tabs.addTabAtIndex(canReadMessages ? 2 : 1, claimsTab);
        }
        if (canReadMembers && apiKeysTab.getParent().isEmpty()) {
            tabs.add(apiKeysTab);
        }
    }

    private void clearClaimUsers() {
        userSelect.clear();
        userPickerFeedback.setItems(List.of());
        userSelect.setVisible(false);
        manageClaims.setEnabled(false);
        manageClaims.setVisible(false);
        usersState.setVisible(false);
    }

    private void loadClaimUsers() {
        var selected = userSelect.getValue();
        clearClaimUsers();
        try {
            if (application == null || !authorityChecker.hasAuthority(application.getUniqueId(), Permission.App.READ)) {
                showUsersState("claims.usersDenied");
                return;
            }
            var canReadDirectory = authorityChecker.hasAuthority(Permission.User.READ);
            if (pickerDirectoryAccess != null && pickerDirectoryAccess != canReadDirectory) {
                selected = null;
            }
            pickerDirectoryAccess = canReadDirectory;
            var available = canReadDirectory
                    ? users.findAll().stream().map(user -> IdentityApplicationClaimUser.builder()
                            .uniqueId(user.getUniqueId()).displayName(user.getUsername()).build()).toList()
                    : members.findUsers(application.getUniqueId()).stream().map(user -> IdentityApplicationClaimUser.builder()
                            .uniqueId(user.uniqueId()).displayName(user.displayName()).build()).toList();
            userPickerFeedback.setItems(available);
            userSelect.setVisible(true);
            manageClaims.setVisible(true);
            if (selected != null) {
                var selectedId = selected.uniqueId();
                available.stream().filter(user -> user.uniqueId().equals(selectedId)).findFirst()
                        .ifPresent(userSelect::setValue);
            }
        } catch (AccessDeniedException ignored) {
            showUsersState("claims.usersDenied");
        } catch (RuntimeException ignored) {
            showUsersState("claims.loadError");
        }
    }

    private void openUserPicker() {
        if (pickerLoading) return;
        pickerLoading = true;
        manageUser.setEnabled(false);
        try {
            loadClaimUsers();
            userPickerDialog.open();
        } finally {
            pickerLoading = false;
            manageUser.setEnabled(true);
        }
    }

    private void refreshClaimsTable() {
        if (application == null || !CLAIMS.equals(selectedTab)) {
            return;
        }
        claimUsersGrid.setItems(List.of());
        claimUsersGrid.setVisible(false);
        error.setVisible(false);
        try {
            if (!authorityChecker.hasAuthority(application.getUniqueId(), Permission.App.READ)) {
                userPickerDialog.close();
                clearClaimUsers();
                manageUser.setVisible(false);
                showError("noAccess");
                return;
            }
            manageUser.setVisible(true);
            var canReadDirectory = authorityChecker.hasAuthority(Permission.User.READ);
            if (pickerDirectoryAccess != null && pickerDirectoryAccess != canReadDirectory) {
                clearClaimUsers();
            }
            pickerDirectoryAccess = canReadDirectory;
            claimUsersGrid.setItems(claims.findUsersWithClaims(application.getUniqueId()));
            claimUsersGrid.setVisible(true);
            claimUsersGrid.recalculateColumnWidths();
        } catch (AccessDeniedException ignored) {
            userPickerDialog.close();
            clearClaimUsers();
            manageUser.setVisible(false);
            showError("noAccess");
        } catch (RuntimeException ignored) {
            showError("claims.loadError");
        }
    }

    private void showUsersState(String key) {
        usersState.setText(text(key));
        usersState.setVisible(true);
    }

    private void openClaimsDialog(UniqueId userUniqueId, String userLabel) {
        if (application == null) {
            return;
        }
        if (claimsDialog != null) {
            claimsDialog.close();
        }
        claimsDialog = new IdentityApplicationClaimsDialog(application.getUniqueId(), userUniqueId, userLabel,
                claims, authorityChecker, localization);
        claimsDialog.onClaimsChanged(this::refreshClaimsTable);
        claimsDialog.open();
    }

    private void openMessageDialog(IdentityApplicationUser user, Button invoker) {
        if (application == null) {
            return;
        }
        if (!authorityChecker.hasAuthority(application.getUniqueId(), Permission.App.MESSAGE_SEND)) {
            canSendMessage = false;
            invoker.setVisible(false);
            membersGrid.getDataProvider().refreshAll();
            memberActionFeedback.error(text("send.denied"));
            UiActions.restoreActionFocus(refresh);
            return;
        }
        new IdentityApplicationMessageDialog(application.getUniqueId(), user, messages, localization).open();
    }

    private void loadMessages() {
        var result = messages.findMessages(application.getUniqueId(), page, PAGE_SIZE);
        if (page > 0 && page >= result.getTotalPages()) {
            page = Math.max(0, result.getTotalPages() - 1);
            result = messages.findMessages(application.getUniqueId(), page, PAGE_SIZE);
        }
        messagesGrid.setItems(result.getContent());
        messagesContent.setVisible(true);
        previous.setEnabled(result.hasPrevious());
        next.setEnabled(result.hasNext());
        pageLabel.setText(localization.i18n("application.details.page", result.getTotalPages() == 0 ? 0 : page + 1,
                result.getTotalPages(), result.getTotalElements()));
    }

    private void changePage(int delta) {
        page = Math.max(0, page + delta);
        refreshSelected();
    }

    private void showError(String key) {
        error.setText(text(key));
        error.setVisible(true);
    }

    private void updateTabUrl() {
        if (application != null) {
            var query = currentLocation.getQueryParameters().excluding("tab").merging("tab", selectedTab);
            currentLocation = new Location(currentLocation.getPath(), query);
            UI.getCurrent().getPage().getHistory().replaceState(null, currentLocation);
        }
    }

    String statusText(IdentityMessageStatus status) {
        return status == null ? text("unknown") : text("status." + status.name());
    }

    String failureText(IdentityMessageFailureCode failure) {
        return failure == null ? text("failure.none") : text("failure." + failure.name());
    }

    private String text(String key) {
        var translationKey = "application.details." + key;
        var translated = localization.i18n(translationKey);
        return translationKey.equals(translated) ? localization.i18n("application.details.unknown") : translated;
    }

    @Override
    public String getPageTitle() {
        return text("title");
    }

    static RouteParameters routeParameters(IdentityApplication application) {
        return new RouteParameters("applicationId", application.getUniqueId().toString());
    }
}
