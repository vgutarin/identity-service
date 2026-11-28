package vg.identity.frontend.vaadin.admin;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.browserless.SpringSecurityContextHandler;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.DescriptionList;
import com.vaadin.flow.component.login.LoginForm;
import com.vaadin.flow.component.treegrid.TreeGrid;
import com.vaadin.flow.data.provider.hierarchy.HierarchicalDataProvider;
import com.vaadin.flow.data.provider.hierarchy.HierarchicalQuery;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.RouterLink;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import vg.identity.frontend.vaadin.ui.EntityTimestamps;
import vg.identity.model.IdentityWorkspace;
import vg.identity.model.access.Permission;
import vg.identity.service.AuthorityChecker;
import vg.identity.service.IdentityWorkspaceService;
import vg.unique.id.model.UniqueId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:fe-ui-consistency-test;DB_CLOSE_DELAY=-1;MODE=MySQL;DATABASE_TO_LOWER=TRUE")
@ActiveProfiles("test")
class UiConsistencyIntegrationTest extends SpringBrowserlessTest {
    @MockitoBean private IdentityWorkspaceService workspaces;
    @MockitoBean private AuthorityChecker authorityChecker;
    @MockitoBean private vg.identity.service.IdentityUserService users;
    @MockitoBean private vg.identity.service.IdentityUserAuthorityService authorities;
    @MockitoBean private vg.identity.service.IdentityRoleService roles;
    @MockitoBean private vg.identity.service.IdentityRoleTemplateService templates;
    @MockitoBean private vg.identity.service.IdentityPermissionService permissions;
    @MockitoBean private vg.identity.service.IdentityApplicationService applications;
    @MockitoBean private vg.identity.service.IdentityApiKeyService apiKeys;
    @MockitoBean private vg.identity.service.IdentityActionTokenService actionTokens;
    @MockitoBean private vg.identity.service.IdentityActionTokenProcessorService actionProcessor;
    @MockitoBean private vg.identity.service.TelegramLoginService telegram;
    @Autowired private LocalizationService localization;

    @BeforeEach
    void owner() {
        var security = new SpringSecurityContextHandler();
        security.setupAuthentication(security.createCredentials("owner", "OWNER"));
        localization.setCurrentLocale(Locale.ENGLISH);
    }

    @AfterEach
    void logout() {
        new SpringSecurityContextHandler().setupAuthentication(null);
    }

    @ParameterizedTest
    @CsvSource({"en,Theme: Dark,Dark", "uk-UA,Тема: Темна,Темна"})
    void changeHeaderPreferences_whenNavigatingBetweenRoutes_keepsLocalizedCompactControlsAndRestoresTheme(String language, String themeLabel, String dark) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        navigate(IdentityWorkspaces.class);
        var picker = find(vg.identity.frontend.vaadin.ui.LocalePicker.class).single();
        assertThat(picker.getLabel()).isNullOrEmpty();
        assertThat(picker.getAriaLabel()).contains(localization.i18n("Language"));
        assertThat(picker.getItemLabelGenerator().apply(Locale.ENGLISH)).isEqualTo("Eng");
        assertThat(picker.getItemLabelGenerator().apply(Locale.forLanguageTag("uk-UA"))).isEqualTo("Ukr");
        assertThat(find(com.vaadin.flow.component.html.Span.class).all())
                .filteredOn(span -> span.hasClassName("logged-user"))
                .extracting(com.vaadin.flow.component.html.Span::getText).containsExactly("owner");
        var theme = find(vg.identity.frontend.vaadin.ui.ThemePicker.class).single();
        var menu = find(com.vaadin.flow.component.contextmenu.ContextMenu.class).single();
        test(menu).open();
        assertThat(find(Button.class, theme).single().getElement().getAttribute("aria-expanded")).isEqualTo("true");
        test(menu).clickItem(dark);
        assertThemeSelection(menu, dark);
        test(menu).close();
        assertThat(find(Button.class, theme).single().getElement().getAttribute("aria-expanded")).isEqualTo("false");
        test(menu).open();
        test(menu).clickItem(dark);
        assertThemeSelection(menu, dark);
        assertThat(find(Button.class, theme).single().getAriaLabel()).contains(themeLabel);
        assertThat(com.vaadin.flow.component.UI.getCurrent().getPage().getColorScheme())
                .isEqualTo(com.vaadin.flow.component.page.ColorScheme.Value.DARK);
        navigate(vg.identity.frontend.vaadin.About.class);
        assertThemeSelection(find(com.vaadin.flow.component.contextmenu.ContextMenu.class).single(), dark);
        assertThat(find(Button.class, find(vg.identity.frontend.vaadin.ui.ThemePicker.class).single()).single().getAriaLabel()).contains(themeLabel);
        assertThat(com.vaadin.flow.component.UI.getCurrent().getPage().getColorScheme())
                .isEqualTo(com.vaadin.flow.component.page.ColorScheme.Value.DARK);
    }

    private static void assertThemeSelection(com.vaadin.flow.component.contextmenu.ContextMenu menu, String selected) {
        assertThat(menu.getItems()).hasSize(3).allSatisfy(item -> {
            assertThat(item.getElement().getAttribute("role")).isEqualTo("menuitemradio");
            assertThat(item.getElement().getAttribute("aria-checked"))
                    .isEqualTo(Boolean.toString(item.getText().equals(selected)));
            assertThat(item.isChecked()).isEqualTo(item.getText().equals(selected));
        });
    }

    @ParameterizedTest
    @CsvSource({"en,Menu", "uk-UA,Меню"})
    void navigate_whenVisitingWorkspaceAndApplicationDetails_keepsTheLocalizedDrawerAndWorkspacesHighlight(String language, String menuName) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        var workspace = workspace("Workspace");
        var app = vg.identity.model.IdentityApplication.builder().uniqueId(new UniqueId(42L))
                .workspaceUniqueId(7L).name("Application").build();
        when(workspaces.getById(workspace.getUniqueId())).thenReturn(workspace);
        when(applications.getById(app.getUniqueId())).thenReturn(app);
        var ui = com.vaadin.flow.component.UI.getCurrent();
        for (var path : List.of("admin/workspaces", "admin/workspaces/" + workspace.getUniqueId(),
                "admin/applications/" + app.getUniqueId(), "about", "admin/role-templates")) {
            ui.navigate(path, QueryParameters.simple(Map.of("tab", "roles", "context", "preserved")));
            var shell = find(vg.identity.frontend.vaadin.MainView.class).single();
            assertThat(shell.getI18n().getDrawer()).isEqualTo(menuName);
            var item = find(com.vaadin.flow.component.sidenav.SideNavItem.class).all().stream()
                    .filter(value -> "admin/workspaces".equals(value.getPath())).findFirst().orElseThrow();
            assertThat(item.getLabel()).isEqualTo(localization.i18n("Workspaces"));
            assertThat(item.isMatchNested()).isTrue();
            assertThat(item.getPathAliases()).containsExactly("admin/applications");
            assertThat(item.getPath()).isEqualTo("admin/workspaces");
        }
    }

    @Test
    void refreshCollection_whenRowsChange_updatesResultsAndPreservesPermissionVisibility() {
        when(authorityChecker.hasAuthority(any(UniqueId.class), eq(Permission.Workspace.READ))).thenReturn(true);
        when(workspaces.getAll()).thenReturn(List.of(workspace("Before")), List.of(workspace("After")));
        navigate(IdentityWorkspaces.class);
        assertThat(find(H1.class).all()).hasSize(1);
        var grid = find(Grid.class).single();
        assertThat(test(grid).getCellText(0, 0)).isEqualTo("Before");
        assertThat(find(RouterLink.class, grid).all()).isEmpty();
        assertThat(find(Button.class).all()).noneMatch(button -> button.isVisible() && button.getText().equals("Create workspace"));

        test(find(Button.class).all().stream().filter(button -> button.getText().equals("Refresh")).findFirst().orElseThrow()).click();

        assertThat(test(grid).getCellText(0, 0)).isEqualTo("After");
    }

    @Test
    void refreshCollection_whenReadFails_keepsScopedFeedbackAndSupportsExplicitRetry() {
        when(authorityChecker.hasAuthority(any(UniqueId.class), eq(Permission.Workspace.READ))).thenReturn(true);
        when(workspaces.getAll()).thenReturn(List.of(workspace("Before")))
                .thenThrow(new IllegalStateException("private response"))
                .thenReturn(List.of(workspace("Recovered")));
        navigate(IdentityWorkspaces.class);
        var grid = find(Grid.class).single();
        var refresh = find(Button.class).all().stream().filter(button -> button.hasClassName("ui-refresh-action"))
                .findFirst().orElseThrow();

        test(refresh).click();

        assertThat(refresh.isEnabled()).isTrue();
        var feedback = find(UiFeedback.class).single();
        assertThat(feedback.isVisible()).isTrue();
        assertThat(feedback.getElement().getAttribute("role")).isEqualTo("alert");
        assertThat(feedback.getText()).doesNotContain("private response");
        assertThat(grid.isVisible()).isFalse();
        assertThat(test(grid).size()).isZero();

        test(refresh).click();

        assertThat(feedback.isVisible()).isFalse();
        assertThat(grid.isVisible()).isTrue();
        assertThat(test(grid).getCellText(0, 0)).isEqualTo("Recovered");
        assertThat(refresh.isEnabled()).isTrue();
    }

    @ParameterizedTest
    @CsvSource({"workspaces,en", "workspaces,uk-UA", "applications,en", "applications,uk-UA",
            "roles,en", "roles,uk-UA", "channels,en", "channels,uk-UA",
            "templates,en", "templates,uk-UA", "permissions,en", "permissions,uk-UA"})
    void refreshCollection_whenReadRecoversWithNoRows_replacesLocalizedFailureWithEmptyState(String surface, String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        when(workspaces.getById(any())).thenReturn(workspace("Workspace"));
        var failure = new java.util.concurrent.atomic.AtomicReference<RuntimeException>();
        switch (surface) {
            case "workspaces" -> when(workspaces.getAll()).thenAnswer(call -> emptyOrFailure(failure));
            case "applications" -> when(applications.findByWorkspaceUniqueId(any())).thenAnswer(call -> emptyOrFailure(failure));
            case "roles" -> when(roles.getAll()).thenAnswer(call -> emptyOrFailure(failure));
            case "channels" -> when(workspaces.getUserChannels(any())).thenAnswer(call -> emptyOrFailure(failure));
            case "templates" -> when(templates.getAll()).thenAnswer(call -> emptyOrFailure(failure));
            case "permissions" -> when(users.findAll()).thenAnswer(call -> emptyOrFailure(failure));
            default -> throw new IllegalArgumentException(surface);
        }
        switch (surface) {
            case "workspaces" -> navigate(IdentityWorkspaces.class);
            case "templates" -> navigate(IdentityRoleTemplates.class);
            case "permissions" -> navigate(IdentityUserPermissions.class);
            default -> com.vaadin.flow.component.UI.getCurrent().navigate("admin/workspaces/" + new UniqueId(7L),
                    QueryParameters.simple(Map.of("tab", surface.equals("channels") ? "users" : surface)));
        }
        com.vaadin.flow.component.Component scope = switch (surface) {
            case "workspaces" -> find(IdentityWorkspaces.class).single();
            case "applications" -> find(IdentityWorkspaceApplicationsTab.class).single();
            case "roles" -> find(IdentityWorkspaceRolesTab.class).single();
            case "channels" -> find(IdentityWorkspaceUsersTab.class).single();
            case "templates" -> find(IdentityRoleTemplates.class).single();
            default -> find(IdentityUserPermissions.class).single();
        };
        var grid = find(Grid.class, scope).single();
        assertThat(grid.isVisible()).isTrue();
        assertThat(test(grid).size()).isZero();
        for (var exception : List.of(new IllegalStateException("private read failure"),
                new org.springframework.security.access.AccessDeniedException("private read denial"))) {
            failure.set(exception);
            test(collectionRefreshAction()).click();
            assertThat(grid.isVisible()).isFalse();
            assertThat(collectionRefreshAction().isEnabled()).isTrue();
            var feedback = find(UiFeedback.class, scope).single();
            assertThat(feedback.getText()).isEqualTo(localization.i18n("ui.error")).doesNotContain("private read");
            assertThat(feedback.getElement().getAttribute("role")).isEqualTo("alert");

            failure.set(null);
            test(collectionRefreshAction()).click();
            assertThat(feedback.isVisible()).isFalse();
            assertThat(grid.isVisible()).isTrue();
            assertThat(test(grid).size()).isZero();
        }
    }

    private static <T> List<T> emptyOrFailure(java.util.concurrent.atomic.AtomicReference<RuntimeException> failure) {
        var exception = failure.get();
        if (exception != null) throw exception;
        return List.of();
    }

    private Button collectionRefreshAction() {
        return find(Button.class).all().stream().filter(button -> button.hasClassName("ui-refresh-action"))
                .findFirst().orElseThrow();
    }

    @Test
    void renderCollection_whenDetailAccessIsMissing_omitsNavigationAffordances() {
        when(workspaces.getAll()).thenReturn(List.of(workspace("Listed workspace")));
        navigate(IdentityWorkspaces.class);
        var grid = find(Grid.class).single();
        assertThat(test(grid).getCellText(0, 0)).isEqualTo("Listed workspace");
        assertThat(find(RouterLink.class, grid).all()).isEmpty();
        assertThat(grid.getPartNameGenerator().apply(workspace("Listed workspace"))).isNull();
        test(grid).clickRow(0);
        assertThat(find(IdentityWorkspaces.class).exists()).isTrue();
        verify(workspaces, never()).getById(any());
    }

    @Test
    void openWorkspace_whenPlainRowIsClicked_opensDetailsWithoutSelecting() {
        var item = workspace("Workspace");
        when(authorityChecker.hasAuthority(item.getUniqueId(), Permission.Workspace.READ)).thenReturn(true);
        when(workspaces.getAll()).thenReturn(List.of(item));
        when(workspaces.getById(item.getUniqueId())).thenReturn(item);
        navigate(IdentityWorkspaces.class);
        var grid = find(Grid.class).single();
        assertThat(find(RouterLink.class, grid).all()).isEmpty();
        assertThat(grid.getSelectionMode()).isEqualTo(Grid.SelectionMode.NONE);

        test(grid).clickRow(0);

        assertThat(find(IdentityWorkspaceDetails.class).exists()).isTrue();
    }

    @Test
    void createWorkspace_whenSaveFails_keepsDraftAndShowsPersistentSafeFeedback() {
        when(authorityChecker.hasAuthority(Permission.Workspace.CREATE)).thenReturn(true);
        when(workspaces.getAll()).thenReturn(List.of());
        when(workspaces.create(any())).thenThrow(new IllegalStateException("private-remote-detail"));
        navigate(IdentityWorkspaces.class);
        test(find(Button.class).all().stream().filter(button -> button.getText().equals("Create workspace")).findFirst().orElseThrow()).click();
        find(TextField.class).single().setValue("Draft name");

        test(find(Button.class).all().stream().filter(button -> button.getText().equals("Save")).findFirst().orElseThrow()).click();

        assertThat(find(Dialog.class).single().isOpened()).isTrue();
        assertThat(find(TextField.class).single().getValue()).isEqualTo("Draft name");
        assertThat(find(UiFeedback.class).all()).anyMatch(feedback -> feedback.isVisible() && !feedback.getText().contains("private-remote-detail"));
        com.vaadin.flow.component.UI.getCurrent().navigate(vg.identity.frontend.vaadin.About.class);
        var confirmation = find(com.vaadin.flow.component.confirmdialog.ConfirmDialog.class).single();
        com.vaadin.flow.component.ComponentUtil.fireEvent(confirmation,
                new com.vaadin.flow.component.confirmdialog.ConfirmDialog.CancelEvent(confirmation, true));
        assertThat(find(TextField.class).single().getValue()).isEqualTo("Draft name");
        com.vaadin.flow.component.UI.getCurrent().navigate(vg.identity.frontend.vaadin.About.class);
        confirmation = find(com.vaadin.flow.component.confirmdialog.ConfirmDialog.class).single();
        com.vaadin.flow.component.ComponentUtil.fireEvent(confirmation,
                new com.vaadin.flow.component.confirmdialog.ConfirmDialog.ConfirmEvent(confirmation, true));
        assertThat(find(Dialog.class).all()).isEmpty();
        assertThat(find(vg.identity.frontend.vaadin.About.class).exists()).isTrue();
    }

    private IdentityWorkspace workspace(String name) {
        return IdentityWorkspace.builder().uniqueId(new UniqueId(7L)).name(name).build();
    }

    @ParameterizedTest
    @CsvSource({"workspace,en", "workspace,uk-UA", "application,en", "application,uk-UA"})
    void refreshDetails_whenTimestampsChangeOrAccessIsLost_localizesCurrentValuesAndClearsDeniedData(String surface, String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        var created = java.time.Instant.EPOCH;
        var updated = created.plusSeconds(7200);
        var workspace = IdentityWorkspace.builder().uniqueId(new UniqueId(7L)).name("Workspace")
                .createdAt(created).updatedAt(created).build();
        var app = vg.identity.model.IdentityApplication.builder().uniqueId(new UniqueId(42L))
                .workspaceUniqueId(7L).name("Application").createdAt(created).updatedAt(created).build();
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        if (surface.equals("workspace")) {
            when(workspaces.getById(any())).thenReturn(workspace)
                    .thenReturn(IdentityWorkspace.builder().uniqueId(workspace.getUniqueId()).name("Workspace")
                            .createdAt(created).updatedAt(updated).build())
                    .thenThrow(new org.springframework.security.access.AccessDeniedException("private response"));
            com.vaadin.flow.component.UI.getCurrent().navigate("admin/workspaces/" + workspace.getUniqueId());
        } else {
            when(workspaces.getById(any())).thenReturn(workspace);
            when(applications.getById(any())).thenReturn(app)
                    .thenReturn(vg.identity.model.IdentityApplication.builder().uniqueId(app.getUniqueId())
                            .workspaceUniqueId(7L).name("Application").createdAt(created).updatedAt(updated).build())
                    .thenThrow(new org.springframework.security.access.AccessDeniedException("private response"));
            com.vaadin.flow.component.UI.getCurrent().navigate("admin/applications/" + app.getUniqueId());
        }
        var timestamps = find(EntityTimestamps.class).single();
        var values = timestamps.getChildren().map(com.vaadin.flow.component.html.Span.class::cast).toList();
        assertThat(values).extracting(com.vaadin.flow.component.html.Span::getText).containsExactly(
                localization.i18n("Created") + ": " + localization.formatDateTime(created),
                localization.i18n("Updated") + ": " + localization.formatDateTime(created));

        test(find(Button.class).all().stream().filter(button -> button.hasClassName("ui-refresh-action")).findFirst().orElseThrow()).click();
        assertThat(values.get(1).getText()).isEqualTo(localization.i18n("Updated") + ": " + localization.formatDateTime(updated));

        test(find(Button.class).all().stream().filter(button -> button.hasClassName("ui-refresh-action")).findFirst().orElseThrow()).click();
        assertThat(timestamps.isVisible()).isFalse();
        assertThat(values).allMatch(value -> value.getText().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void localizeControls_whenLocaleChanges_updatesDatePickerAndSharedActions(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        var picker = localization.newDateTimePicker("Expires at (UTC)");
        assertThat(picker.getDatePickerI18n().getMonthNames().getFirst())
                .isEqualTo(language.equals("en") ? "January" : "січень");
        assertThat(picker.getDatePickerI18n().getToday())
                .isEqualTo(language.equals("en") ? "Today" : "Сьогодні");
        assertThat(picker.getI18n().getDateLabel()).isEqualTo(language.equals("en") ? "Date" : "Дата");
        assertThat(picker.getI18n().getTimeLabel()).isEqualTo(language.equals("en") ? "Time" : "Час");
        assertThat(picker.isAutoOpen()).isFalse();
        assertThat(picker.getI18n().getBadInputErrorMessage()).isEqualTo(language.equals("en")
                ? "Enter a valid date and time." : "Вкажіть коректні дату й час.");
        assertThat(picker.getI18n().getIncompleteInputErrorMessage()).isEqualTo(language.equals("en")
                ? "Enter both a date and a time." : "Вкажіть і дату, і час.");
        assertThat(localization.i18n("ui.password.reveal")).doesNotContain("ui.password.reveal");
        assertThat(localization.i18n("ui.navigation.toggle")).doesNotContain("ui.navigation.toggle");
        assertThat(localization.i18n("ui.sortBy"))
                .isEqualTo(language.equals("en") ? "Sort by" : "Сортувати за");
        assertThat(localization.i18n("Delete application confirmation"))
                .isNotEqualTo("Delete application confirmation");
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void navigateTelegram_whenAuthStateChanges_focusesLocalizedConsentRetryAndGreeting(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        var consentResult = mock(vg.identity.service.TelegramLoginService.Result.class);
        when(consentResult.outcome()).thenReturn(vg.identity.service.TelegramLoginService.Result.Outcome.CONSENT_REQUIRED);
        var failure = mock(vg.identity.service.TelegramLoginService.Result.class);
        when(failure.outcome()).thenReturn(vg.identity.service.TelegramLoginService.Result.Outcome.FAILED);
        when(telegram.login("fixture-init-data", false, null)).thenReturn(consentResult);
        when(telegram.login("fixture-init-data", true, null)).thenReturn(failure);
        navigate(vg.identity.frontend.vaadin.auth.TelegramAuthView.class);
        var view = find(vg.identity.frontend.vaadin.auth.TelegramAuthView.class).single();
        var ui = com.vaadin.flow.component.UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        view.authenticate("fixture-init-data");

        var consent = find(com.vaadin.flow.component.checkbox.Checkbox.class).single();
        assertThat(consent.getLabel()).isEqualTo(localization.i18n("personal.data.processing.consent.checkbox"));
        assertThat(consent.getValue()).isFalse();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(consent.getElement());
        });
        consent.setValue(true);
        ComponentUtil.fireEvent(consent, new com.vaadin.flow.component.AbstractField.ComponentValueChangeEvent<>(
                consent, consent, false, true));
        var retry = find(Button.class).single();
        assertThat(retry.getText()).isEqualTo(localization.i18n("telegram.auth.retry"));
        assertThat(find(com.vaadin.flow.component.checkbox.Checkbox.class).all()).isEmpty();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(retry.getElement());
        });

        var greeting = mock(vg.identity.service.TelegramLoginService.Result.class);
        when(greeting.outcome()).thenReturn(vg.identity.service.TelegramLoginService.Result.Outcome.GREETING);
        when(greeting.greetingName()).thenReturn("Presentation profile");
        when(telegram.login("fixture-init-data", false, null)).thenReturn(greeting);
        view.authenticate("fixture-init-data");

        var status = find(com.vaadin.flow.component.html.Span.class).all().stream()
                .filter(span -> span.getText().equals(localization.i18n("telegram.auth.greeting") + " Presentation profile"))
                .findFirst().orElseThrow();
        assertThat(status.getElement().getAttribute("role")).isEqualTo("status");
        assertThat(status.getElement().getAttribute("tabindex")).isEqualTo("-1");
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(status.getElement());
        });
        verify(telegram).login("fixture-init-data", true, null);
        verifyNoInteractions(actionTokens, actionProcessor);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void openLogin_whenLocaleIsSelected_showsNativeHeadingAndLocalizedValidation(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        navigate(vg.identity.frontend.vaadin.auth.LoginView.class);
        var login = find(LoginForm.class).single();
        assertThat(find(vg.identity.frontend.vaadin.auth.LoginView.class).single().getPageTitle())
                .isEqualTo(localization.i18n("login.form.title"));
        assertThat(find(H1.class).all()).isEmpty(); // LoginForm owns the one client-side heading.
        assertThat(login.getAction()).isEqualTo("login");
        var i18n = (tools.jackson.databind.JsonNode) login.getElement().getPropertyRaw("i18n");
        assertThat(i18n.path("errorMessage").path("username").asText()).isEqualTo(language.equals("en")
                ? "Enter your username." : "Вкажіть ім'я користувача.");
        assertThat(i18n.path("errorMessage").path("password").asText()).isEqualTo(language.equals("en")
                ? "Enter your password." : "Вкажіть пароль.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void submitRecovery_whenInputIsBlank_focusesLocalizedNeutralStatusWithoutCallingService(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        navigate(vg.identity.frontend.vaadin.auth.PasswordRecoveryRequestView.class);
        var submit = find(Button.class).all().stream()
                .filter(button -> button.getText().equals(localization.i18n("password.recovery.submit")))
                .findFirst().orElseThrow();
        var ui = com.vaadin.flow.component.UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        submit.click();

        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        var invocations = ui.getInternals().dumpPendingJavaScriptInvocations();
        var completion = find(com.vaadin.flow.component.html.Span.class).all().stream()
                .filter(span -> "status".equals(span.getElement().getAttribute("role"))).findFirst().orElseThrow();
        assertThat(completion.getText()).isEqualTo(localization.i18n("password.recovery.confirmation"));
        assertThat(completion.getElement().getAttribute("tabindex")).isEqualTo("-1");
        assertThat(invocations).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(completion.getElement());
        });
        assertThat(find(com.vaadin.flow.component.textfield.EmailField.class).all()).isEmpty();
        assertThat(find(RouterLink.class).single().getHref()).isEqualTo("login");
        verifyNoInteractions(actionTokens);
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void expandPermissionResource_whenLazyReadFails_showsScopedInspectorFeedback() {
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(users.findAll()).thenReturn(List.of(vg.identity.model.principal.IdentityInternalUser.builder()
                .uniqueId(new UniqueId(9L)).username("Operator").build()));
        when(authorities.findByUserAndResourceType(any(), any()))
                .thenThrow(new IllegalStateException("private response"));
        navigate(IdentityUserPermissions.class);
        test((Button) test(find(Grid.class).single()).getCellComponent(0, "actions")).click();
        TreeGrid tree = find(TreeGrid.class).single();
        HierarchicalDataProvider provider = tree.getDataProvider();
        var root = provider.fetchChildren(new HierarchicalQuery(null, null)).findFirst().orElseThrow();
        provider.fetchChildren(new HierarchicalQuery(null, root)).toList();
        assertThat(find(UiFeedback.class).all()).anyMatch(error -> error.isVisible()
                && error.getParent().orElse(null) == find(Dialog.class).single());
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    @SuppressWarnings({"rawtypes", "unchecked"})
    void refreshPermissionInspector_whenResourceIsExpanded_preservesExpansionAndConfirmedValues(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(users.findAll()).thenReturn(List.of(vg.identity.model.principal.IdentityInternalUser.builder()
                .uniqueId(new UniqueId(9L)).username("Operator").build()));
        var projection = mock(vg.identity.model.IdentityUserResourcePermission.class);
        var resourceEntity = mock(vg.unique.id.jpa.UniqueIdEntity.class);
        when(resourceEntity.getUniqueId()).thenReturn(7L);
        when(projection.getResource()).thenReturn(resourceEntity);
        when(projection.getResourceName()).thenReturn("Workspace");
        when(projection.getPermissionName()).thenReturn("read");
        when(authorities.findByUserAndResourceType(any(), any())).thenReturn(List.of(projection));
        navigate(IdentityUserPermissions.class);
        test((Button) test(find(Grid.class).single()).getCellComponent(0, "actions")).click();
        TreeGrid tree = find(TreeGrid.class).single();
        HierarchicalDataProvider provider = tree.getDataProvider();
        var root = provider.fetchChildren(new HierarchicalQuery(null, null)).findFirst().orElseThrow();
        tree.expand(root);
        var resource = provider.fetchChildren(new HierarchicalQuery(null, root)).findFirst().orElseThrow();
        tree.expand(resource);
        test(find(Button.class, find(Dialog.class).single()).all().stream()
                .filter(button -> button.getText().equals(localization.i18n("ui.refresh"))).findFirst().orElseThrow()).click();
        provider = tree.getDataProvider();
        var newRoot = provider.fetchChildren(new HierarchicalQuery(null, null)).findFirst().orElseThrow();
        var newResource = provider.fetchChildren(new HierarchicalQuery(null, newRoot)).findFirst().orElseThrow();
        assertThat(tree.isExpanded(newRoot)).isTrue();
        assertThat(tree.isExpanded(newResource)).isTrue();
        var values = provider.fetchChildren(new HierarchicalQuery(null, newResource)).toList();
        var renderer = (com.vaadin.flow.data.renderer.ComponentRenderer<com.vaadin.flow.component.checkbox.Checkbox, Object>)
                ((Grid.Column<?>) tree.getColumns().get(2)).getRenderer();
        assertThat(values.stream().map(value -> renderer.createComponent(value).getValue())).containsExactly(true, false, false);
        verify(authorities, never()).assignResourceAuthority(any(vg.unique.id.jpa.UniqueIdEntity.class), any(), anyString());
        verify(authorities, never()).revokeResourceAuthority(any(vg.unique.id.jpa.UniqueIdEntity.class), any(), anyString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    @SuppressWarnings({"rawtypes", "unchecked"})
    void filterPermissionResources_whenPickerIsEmptyOrReadFails_distinguishesTheOutcomes(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(users.findAll()).thenReturn(List.of(vg.identity.model.principal.IdentityInternalUser.builder()
                .uniqueId(new UniqueId(9L)).username("Operator").build()));
        when(workspaces.getAll()).thenReturn(List.of(workspace("Alpha")), List.of())
                .thenThrow(new IllegalStateException("private response"));
        navigate(IdentityUserPermissions.class);
        test((Button) test(find(Grid.class).single()).getCellComponent(0, "actions")).click();
        test(find(Button.class).all().stream().filter(button -> button.getText().equals(localization.i18n("Add")))
                .findFirst().orElseThrow()).click();
        var type = find(com.vaadin.flow.component.select.Select.class).all().stream()
                .filter(select -> localization.i18n("Resource type").equals(select.getLabel())).findFirst().orElseThrow();
        type.setValue(vg.identity.model.IdentityResourceType.WORKSPACE);
        var picker = find(com.vaadin.flow.component.combobox.ComboBox.class).single();
        picker.setOpened(true);
        picker.getElement().setProperty("filter", "not-present");
        assertThat(((com.vaadin.flow.component.html.Span) picker.getHelperComponent()).getText())
                .isEqualTo(localization.i18n("ui.picker.noMatches"));
        assertThat(picker.getValue()).isNull();
        assertThat(find(com.vaadin.flow.component.checkbox.CheckboxGroup.class).single().isEnabled()).isFalse();
        picker.getElement().setProperty("filter", "ALP");
        assertThat(picker.getHelperComponent()).isNull();

        type.clear();
        type.setValue(vg.identity.model.IdentityResourceType.WORKSPACE);
        assertThat(((com.vaadin.flow.component.html.Span) picker.getHelperComponent()).getText())
                .isEqualTo(localization.i18n("ui.resource.empty"));
        type.clear();
        type.setValue(vg.identity.model.IdentityResourceType.WORKSPACE);
        assertThat(picker.isEnabled()).isFalse();
        assertThat(picker.getHelperComponent()).isNull();
        assertThat(find(UiFeedback.class).all()).anyMatch(feedback -> feedback.getText().equals(localization.i18n("ui.error")));
        verify(authorities, never()).assignResourceAuthority(any(IdentityWorkspace.class), any(), anyString());
    }

    @Test
    void submitPermission_whenRequiredSelectionsAreMissing_validatesTheFirstSelectionWithoutWriting() {
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(users.findAll()).thenReturn(List.of(vg.identity.model.principal.IdentityInternalUser.builder()
                .uniqueId(new UniqueId(9L)).username("Operator").build()));
        navigate(IdentityUserPermissions.class);
        test((Button) test(find(Grid.class).single()).getCellComponent(0, "actions")).click();
        test(find(Button.class).all().stream().filter(button -> button.getText().equals("Add")).findFirst().orElseThrow()).click();
        test(find(Button.class).all().stream().filter(button -> button.getText().equals("Save")).findFirst().orElseThrow()).click();
        assertThat(find(com.vaadin.flow.component.select.Select.class).all()).anyMatch(select -> select.isInvalid()
                && select.getErrorMessage().equals(localization.i18n("ui.resourceType.required")));
        verify(authorities, never()).assignResourceAuthority(any(IdentityWorkspace.class), any(), anyString());
    }

    @ParameterizedTest
    @CsvSource({"en,workspace-create", "uk-UA,workspace-create", "en,workspace-edit", "uk-UA,workspace-edit",
            "en,role", "uk-UA,role", "en,template", "uk-UA,template", "en,bot-edit", "uk-UA,bot-edit",
            "en,key", "uk-UA,key"})
    void editBinderFields_whenInvalidValuesAreCorrected_clearsValidationWithoutSaving(String language, String surface) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        var workspace = workspace("Original workspace");
        when(workspaces.getById(any())).thenReturn(workspace);
        var app = vg.identity.model.IdentityApplication.builder().uniqueId(new UniqueId(42L)).workspaceUniqueId(7L)
                .name("Original application").uri("https://t.me/fixture_bot").payload("{\"token\":\"synthetic-ui-value\"}").build();
        when(applications.getById(any())).thenReturn(app);
        var ui = com.vaadin.flow.component.UI.getCurrent();
        String action;
        switch (surface) {
            case "workspace-create" -> { navigate(IdentityWorkspaces.class); action = "Create workspace"; }
            case "workspace-edit" -> { ui.navigate("admin/workspaces/" + workspace.getUniqueId(),
                    QueryParameters.simple(Map.of("tab", "users"))); action = "Edit"; }
            case "role" -> { ui.navigate("admin/workspaces/" + workspace.getUniqueId(),
                    QueryParameters.simple(Map.of("tab", "roles"))); action = "Add role"; }
            case "template" -> { navigate(IdentityRoleTemplates.class); action = "Create role template"; }
            default -> { ui.navigate("admin/applications/" + app.getUniqueId(),
                    QueryParameters.simple(Map.of("tab", "api-keys"))); action = surface.equals("key") ? "Generate API key" : "Edit"; }
        }
        test(find(Button.class).all().stream().filter(button -> button.isVisible()
                && button.getText().equals(localization.i18n(action))).findFirst().orElseThrow()).click();
        var dialog = find(Dialog.class).single();
        var field = find(TextField.class, dialog).single();
        field.clear();
        test(find(Button.class, dialog).all().stream().filter(button -> button.getText()
                .equals(localization.i18n(surface.equals("key") ? "Generate" : "Save"))).findFirst().orElseThrow()).click();
        assertThat(field.isInvalid()).isTrue();
        var feedback = find(UiFeedback.class, dialog).single();
        assertThat(feedback.isVisible()).isTrue();
        assertThat(feedback.getText()).isEqualTo(localization.i18n("Fix validation errors"));
        field.setValue("Corrected draft");
        assertThat(field.isInvalid()).isFalse();
        assertThat(feedback.isVisible()).isFalse();
        assertThat(feedback.getText()).isEmpty();
        assertThat(dialog.isOpened()).isTrue();
        assertThat(workspace.getName()).isEqualTo("Original workspace");
        assertThat(app.getName()).isEqualTo("Original application");
        verify(workspaces, never()).create(any());
        verify(workspaces, never()).update(any());
        verify(workspaces, never()).createRole(any(), any());
        verify(templates, never()).create(any());
        verify(applications, never()).updateTelegramBotApplication(any(), anyInt(), anyString(), any());
        verify(apiKeys, never()).issueForApplication(any(), anyString(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void editBinderDraft_whenRequestFailed_keepsFeedbackAfterCorrection(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        var attempts = new java.util.concurrent.atomic.AtomicInteger();
        when(workspaces.create(any())).thenAnswer(call -> {
            attempts.incrementAndGet();
            throw new IllegalStateException("private response");
        });
        navigate(IdentityWorkspaces.class);
        test(find(Button.class).all().stream().filter(button -> button.getText()
                .equals(localization.i18n("Create workspace"))).findFirst().orElseThrow()).click();
        var dialog = find(Dialog.class).single();
        var name = find(TextField.class, dialog).single();
        name.setValue("Valid draft");
        test(find(Button.class, dialog).all().stream().filter(button -> button.getText()
                .equals(localization.i18n("Save"))).findFirst().orElseThrow()).click();
        var feedback = find(UiFeedback.class, dialog).single();
        assertThat(feedback.isVisible()).isTrue();
        assertThat(feedback.getText()).isEqualTo(localization.i18n("unknown.error"));
        name.clear();
        name.setValue("Corrected draft");
        assertThat(feedback.isVisible()).isTrue();
        assertThat(attempts).hasValue(1);
        assertThat(dialog.isOpened()).isTrue();
        assertThat(name.getValue()).isEqualTo("Corrected draft");
    }

    @ParameterizedTest
    @CsvSource({"en,false", "en,true", "uk-UA,false", "uk-UA,true"})
    @SuppressWarnings({"rawtypes", "unchecked"})
    void editPermissionDraft_whenCorrectingInvalidInput_clearsValidationAndKeepsRequestFailure(String language, boolean failedWrite) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(users.findAll()).thenReturn(List.of(vg.identity.model.principal.IdentityInternalUser.builder()
                .uniqueId(new UniqueId(9L)).username("Operator").build()));
        var selected = workspace("Workspace");
        when(workspaces.getAll()).thenReturn(List.of(selected));
        navigate(IdentityUserPermissions.class);
        test((Button) test(find(Grid.class).single()).getCellComponent(0, "actions")).click();
        test(find(Button.class).all().stream().filter(button -> button.getText().equals(localization.i18n("Add")))
                .findFirst().orElseThrow()).click();
        var form = find(Dialog.class).all().stream().filter(dialog -> dialog.getHeaderTitle()
                .equals(localization.i18n("Create permission"))).findFirst().orElseThrow();
        var save = find(Button.class, form).all().stream().filter(button -> button.getText()
                .equals(localization.i18n("Save"))).findFirst().orElseThrow();
        var type = find(com.vaadin.flow.component.select.Select.class).all().stream().filter(select ->
                localization.i18n("Resource type").equals(select.getLabel())).findFirst().orElseThrow();
        var resource = find(com.vaadin.flow.component.combobox.ComboBox.class).single();
        var selections = find(com.vaadin.flow.component.checkbox.CheckboxGroup.class).single();
        save.click();
        assertThat(type.isInvalid()).isTrue();
        type.setValue(vg.identity.model.IdentityResourceType.WORKSPACE);
        save.click();
        assertThat(resource.isInvalid()).isTrue();
        resource.setValue(selected);
        save.click();
        assertThat(selections.isInvalid()).isTrue();
        var feedback = find(UiFeedback.class, form).single();
        assertThat(feedback.getText()).isEqualTo(localization.i18n("Fix validation errors"));
        selections.setValue(java.util.Set.of("read"));
        assertThat(selections.isInvalid()).isFalse();
        assertThat(feedback.isVisible()).isFalse();
        verify(authorities, never()).assignResourceAuthority(any(IdentityWorkspace.class), any(), anyString());
        if (failedWrite) {
            doThrow(new IllegalStateException("private response"))
                    .when(authorities).assignResourceAuthority(any(IdentityWorkspace.class), any(), anyString());
            save.click();
            selections.clear();
            selections.setValue(java.util.Set.of("write"));
            assertThat(feedback.isVisible()).isTrue();
            assertThat(feedback.getText()).isEqualTo(localization.i18n("ui.error"));
            verify(authorities).assignResourceAuthority(eq(selected), any(), eq("read"));
            verify(authorities, never()).assignResourceAuthority(any(IdentityWorkspace.class), any(), eq("write"));
        }
        assertThat(form.isOpened()).isTrue();
        assertThat(resource.getValue()).isEqualTo(selected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void saveTemplate_whenLongDraftFails_retainsDraftAndBringsFeedbackIntoView(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        var template = vg.identity.model.IdentityRoleTemplate.builder().id(1L).name("Fixture template")
                .description("Original description").permissions(java.util.Set.of()).build();
        when(templates.getAll()).thenReturn(List.of(template));
        when(permissions.getAll()).thenReturn(List.of());
        var submitted = new java.util.concurrent.atomic.AtomicReference<vg.identity.model.IdentityRoleTemplate>();
        when(templates.update(any())).thenAnswer(call -> {
            submitted.set(call.getArgument(0));
            throw new IllegalStateException("Private service failure");
        });
        navigate(IdentityRoleTemplates.class);
        var rowActions = test(find(TreeGrid.class).single()).getCellComponent(0, "actions");
        test(rowActions.getChildren().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.getText().equals(localization.i18n("Edit")))
                .findFirst().orElseThrow()).click();
        var dialog = find(Dialog.class).single();
        var description = find(com.vaadin.flow.component.textfield.TextArea.class).single();
        var draft = "LongUnbrokenDescription".repeat(100);
        description.setValue(draft);
        var save = find(Button.class).all().stream().filter(button -> button.getText().equals(localization.i18n("Save")))
                .findFirst().orElseThrow();
        var ui = com.vaadin.flow.component.UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        save.click();

        var feedback = dialog.getChildren().filter(UiFeedback.class::isInstance).map(UiFeedback.class::cast)
                .findFirst().orElseThrow();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        var invocations = ui.getInternals().dumpPendingJavaScriptInvocations();
        assertThat(invocations).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("scrollIntoView");
            assertThat(invocation.getInvocation().getParameters()).contains(feedback.getElement());
        });
        assertThat(feedback.getText()).isEqualTo(localization.i18n("unknown.error"));
        assertThat(description.getValue()).isEqualTo(draft);
        assertThat(template.getDescription()).isEqualTo("Original description");
        assertThat(submitted.get()).isNotSameAs(template);
        assertThat(submitted.get().getDescription()).isEqualTo(draft);
        assertThat(dialog.isOpened()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void openPermissionInspector_whenDialogIsReady_focusesRefreshWithoutChangingPermissions(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        var user = vg.identity.model.principal.IdentityInternalUser.builder().uniqueId(new UniqueId(9L))
                .username("LongUnbrokenUsername".repeat(6) + "@example.invalid").build();
        when(users.findAll()).thenReturn(List.of(user));
        navigate(IdentityUserPermissions.class);
        var ui = com.vaadin.flow.component.UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        test((Button) test(find(Grid.class).single()).getCellComponent(0, "actions")).click();

        var dialog = find(Dialog.class).single();
        var refresh = dialog.getChildren().flatMap(com.vaadin.flow.component.Component::getChildren)
                .filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.hasClassName("ui-refresh-action")).findFirst().orElseThrow();
        assertThat(dialog.getHeaderTitle()).contains(user.getUsername());
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("vaadin-overlay-open");
            assertThat(invocation.getInvocation().getParameters()).contains(refresh.getElement(), false);
        });
        verify(authorities, never()).assignResourceAuthority(any(vg.identity.model.IdentityWorkspace.class), any(), anyString());
        verify(authorities, never()).revokeResourceAuthority(any(vg.unique.id.jpa.UniqueIdEntity.class), any(), anyString());
    }

    @ParameterizedTest
    @CsvSource({"en,true", "uk-UA,true", "en,false", "uk-UA,false"})
    void openClaimsPicker_whenLoadCompletes_focusesSelectionOrCancelOnFailure(String language, boolean available) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        var app = vg.identity.model.IdentityApplication.builder().uniqueId(new UniqueId(42L))
                .workspaceUniqueId(7L).name("Bot").build();
        when(applications.getById(any())).thenReturn(app);
        when(workspaces.getById(any())).thenReturn(workspace("Workspace"));
        if (available) {
            when(users.findAll()).thenReturn(List.of(vg.identity.model.principal.IdentityInternalUser.builder()
                    .uniqueId(new UniqueId(9L)).username("Fixture member").build()));
        } else {
            when(users.findAll()).thenThrow(new IllegalStateException("Private directory failure"));
        }
        var ui = com.vaadin.flow.component.UI.getCurrent();
        ui.navigate("admin/applications/" + app.getUniqueId(), QueryParameters.simple(Map.of("tab", "claims")));
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        test(find(Button.class).all().stream()
                .filter(button -> button.getText().equals(localization.i18n("application.details.claims.manageUser")))
                .findFirst().orElseThrow()).click();

        var dialog = find(Dialog.class).single();
        com.vaadin.flow.component.Component target = available
                ? find(com.vaadin.flow.component.combobox.ComboBox.class).single()
                : dialog.getFooter().getElement().getChildren().map(element -> element.getComponent().orElseThrow())
                        .filter(Button.class::isInstance).map(Button.class::cast)
                        .filter(button -> button.getText().equals(localization.i18n("Cancel"))).findFirst().orElseThrow();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("vaadin-overlay-open");
            assertThat(invocation.getInvocation().getParameters()).contains(target.getElement(), false);
        });
        assertThat(dialog.isOpened()).isTrue();
        if (available) {
            assertThat(find(com.vaadin.flow.component.combobox.ComboBox.class).single().getValue()).isNull();
        }
    }

    @ParameterizedTest
    @CsvSource({"en,true", "uk-UA,true", "en,false", "uk-UA,false"})
    void saveRoleDescription_whenNameIsReadOnly_preservesTheName(String language, boolean template) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        var originalName = "ImmutableName".repeat(8);
        var savedName = new java.util.concurrent.atomic.AtomicReference<String>();
        var savedDescription = new java.util.concurrent.atomic.AtomicReference<String>();
        if (template) {
            var persisted = vg.identity.model.IdentityRoleTemplate.builder().id(1L).name(originalName)
                    .description("Original").permissions(java.util.Set.of()).build();
            when(templates.getAll()).thenReturn(List.of(persisted));
            when(templates.update(any())).thenAnswer(call -> {
                vg.identity.model.IdentityRoleTemplate draft = call.getArgument(0);
                savedName.set(draft.getName());
                savedDescription.set(draft.getDescription());
                assertThat(persisted.getDescription()).isEqualTo("Original");
                return draft;
            });
            navigate(IdentityRoleTemplates.class);
        } else {
            var persisted = vg.identity.model.IdentityRole.builder().uniqueId(new UniqueId(8L))
                    .workspaceUniqueId(7L).name(originalName).description("Original").permissions(java.util.Set.of()).build();
            when(roles.getAll()).thenReturn(List.of(persisted));
            when(workspaces.getById(any())).thenReturn(workspace("Workspace"));
            when(roles.update(any())).thenAnswer(call -> {
                vg.identity.model.IdentityRole draft = call.getArgument(0);
                savedName.set(draft.getName());
                savedDescription.set(draft.getDescription());
                assertThat(persisted.getDescription()).isEqualTo("Original");
                return draft;
            });
            com.vaadin.flow.component.UI.getCurrent().navigate("admin/workspaces/" + new UniqueId(7L),
                    QueryParameters.simple(Map.of("tab", "roles")));
        }
        var actions = test(find(TreeGrid.class).single()).getCellComponent(0, "actions");
        test(actions.getChildren().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.getText().equals(localization.i18n("Edit"))).findFirst().orElseThrow()).click();
        var name = find(TextField.class).single();
        assertThat(name.isEnabled()).isTrue();
        assertThat(name.isReadOnly()).isTrue();
        assertThat(name.isRequiredIndicatorVisible()).isFalse();
        assertThat(name.getValue()).isEqualTo(originalName);
        find(com.vaadin.flow.component.textfield.TextArea.class).all().stream().filter(field -> !field.isReadOnly())
                .findFirst().orElseThrow().setValue("Updated description");

        test(find(Button.class).all().stream().filter(button -> button.getText().equals(localization.i18n("Save")))
                .findFirst().orElseThrow()).click();

        assertThat(savedName.get()).isEqualTo(originalName);
        assertThat(savedDescription.get()).isEqualTo("Updated description");
        assertThat(find(Dialog.class).all()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    @SuppressWarnings({"rawtypes", "unchecked"})
    void submitPermission_whenPermissionsAreMissing_focusesAnOptionWithoutGranting(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(users.findAll()).thenReturn(List.of(vg.identity.model.principal.IdentityInternalUser.builder()
                .uniqueId(new UniqueId(9L)).username("Operator").build()));
        var resource = workspace("Workspace");
        when(workspaces.getAll()).thenReturn(List.of(resource));
        navigate(IdentityUserPermissions.class);
        test((Button) test(find(Grid.class).single()).getCellComponent(0, "actions")).click();
        test(find(Button.class).all().stream().filter(button -> button.getText().equals(localization.i18n("Add")))
                .findFirst().orElseThrow()).click();
        find(com.vaadin.flow.component.select.Select.class).all().stream()
                .filter(select -> localization.i18n("Resource type").equals(select.getLabel()))
                .findFirst().orElseThrow().setValue(vg.identity.model.IdentityResourceType.WORKSPACE);
        find(com.vaadin.flow.component.combobox.ComboBox.class).single().setValue(resource);
        com.vaadin.flow.component.checkbox.CheckboxGroup<?> group = find(com.vaadin.flow.component.checkbox.CheckboxGroup.class).single();
        var first = group.getChildren().filter(com.vaadin.flow.component.checkbox.Checkbox.class::isInstance)
                .map(com.vaadin.flow.component.checkbox.Checkbox.class::cast).findFirst().orElseThrow();
        var save = find(Button.class).all().stream().filter(button -> button.getText().equals(localization.i18n("Save")))
                .findFirst().orElseThrow();
        var ui = com.vaadin.flow.component.UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        ui.getInternals().dumpPendingJavaScriptInvocations();

        save.click();

        assertThat(group.isInvalid()).isTrue();
        assertThat(group.getValue()).isEmpty();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(first.getElement());
        });
        verify(authorities, never()).assignResourceAuthority(any(IdentityWorkspace.class), any(), anyString());
    }

    @Test
    void createApplication_whenSaveSucceeds_closesDraftAndNavigatesToTheCreatedDetails() {
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        var app = vg.identity.model.IdentityApplication.builder().uniqueId(new UniqueId(42L))
                .workspaceUniqueId(7L).name("Created bot").build();
        when(workspaces.getById(any())).thenReturn(workspace("Workspace"));
        when(applications.createTelegramBotApplication(any(), anyString(), any())).thenReturn(app);
        when(applications.getById(any())).thenReturn(app);
        com.vaadin.flow.component.UI.getCurrent().navigate("admin/workspaces/" + new UniqueId(7L));
        test(find(Button.class).all().stream().filter(button -> button.getText().equals("Add Telegram bot")).findFirst().orElseThrow()).click();
        find(TextField.class).single().setValue("Created bot");
        find(com.vaadin.flow.component.textfield.PasswordField.class).single().setValue("non-authenticating-test-value");
        test(find(Button.class).all().stream().filter(button -> button.getText().equals("Save")).findFirst().orElseThrow()).click();
        assertThat(find(IdentityApplicationDetails.class).exists()).isTrue();
        assertThat(find(Dialog.class).all()).isEmpty();
        assertThat(find(com.vaadin.flow.component.html.H2.class).single().getText()).isEqualTo("Created bot");
    }

    @ParameterizedTest
    @CsvSource({
            "en,admin/users,Manage users from a workspace's Users tab.",
            "en,admin/users-channels,View user channels from a workspace's Users tab.",
            "uk-UA,admin/users,Керуйте користувачами на вкладці «Користувачі» робочого простору.",
            "uk-UA,admin/users-channels,Переглядайте канали користувачів на вкладці «Користувачі» робочого простору."
    })
    void openPlaceholderPages_whenLocalized_showsGuidanceWithoutManagementCommands(String language, String route, String message) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        com.vaadin.flow.component.UI.getCurrent().navigate(route);
        assertThat(find(com.vaadin.flow.component.html.Paragraph.class).all())
                .anyMatch(paragraph -> paragraph.getText().equals(message))
                .noneMatch(paragraph -> paragraph.getText().contains("TODO"));
        assertThat(find(Grid.class).all()).isEmpty();
        assertThat(find(Button.class).all()).noneMatch(button -> button.hasClassName("ui-refresh-action")
                || button.getText().equals(localization.i18n("Create")) || button.getText().equals(localization.i18n("Delete")));
    }

    @ParameterizedTest
    @CsvSource({
            "en,EMAIL,false,Email,Pending verification", "en,EMAIL,true,Email,Verified",
            "en,TELEGRAM_USER,false,Telegram,Pending verification", "en,TELEGRAM_USER,true,Telegram,Verified",
            "uk-UA,EMAIL,false,Електронна пошта,Очікує підтвердження", "uk-UA,EMAIL,true,Електронна пошта,Підтверджено",
            "uk-UA,TELEGRAM_USER,false,Telegram,Очікує підтвердження", "uk-UA,TELEGRAM_USER,true,Telegram,Підтверджено"
    })
    void openWorkspaceChannels_whenDataIsLoaded_localizesTypesAndVerificationStates(String language, vg.identity.model.IdentityChannelType type,
                                                             boolean verified, String typeLabel, String statusLabel) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        when(workspaces.getById(any())).thenReturn(workspace("Fixture workspace"));
        when(workspaces.getUserChannels(any())).thenReturn(List.of(vg.identity.model.IdentityUserChannel.builder()
                .channelType(type).channelUserId("fixture-channel")
                .verifiedAt(verified ? java.time.Instant.EPOCH : null).build()));
        com.vaadin.flow.component.UI.getCurrent().navigate("admin/workspaces/" + new UniqueId(7L),
                QueryParameters.simple(Map.of("tab", "users")));
        var grid = find(Grid.class).single();
        assertThat(test(grid).getCellText(0, 0)).isEqualTo(typeLabel);
        assertThat(test(grid).getCellText(0, 2)).isEqualTo(statusLabel);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void submitMembershipEmail_whenInvalidOrRequestFails_blocksInvalidInputAndRetainsFailedDraft(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        var workspace = workspace("Fixture workspace");
        when(workspaces.getById(any())).thenReturn(workspace);
        com.vaadin.flow.component.UI.getCurrent().navigate("admin/workspaces/" + workspace.getUniqueId(),
                QueryParameters.simple(Map.of("tab", "users")));
        test(find(Button.class).all().stream()
                .filter(button -> button.getText().equals(localization.i18n("Add user"))).findFirst().orElseThrow()).click();
        var field = find(com.vaadin.flow.component.textfield.EmailField.class).single();
        var save = find(Button.class).all().stream()
                .filter(button -> button.getText().equals(localization.i18n("Save"))).findFirst().orElseThrow();
        field.setValue("invalid-email");

        test(save).click();

        assertThat(field.isInvalid()).isTrue();
        assertThat(field.getErrorMessage()).isEqualTo(language.equals("en")
                ? "Enter a valid email address" : "Введіть коректну email адресу");
        var feedback = find(UiFeedback.class, find(Dialog.class).single()).single();
        assertThat(feedback.isVisible()).isTrue();
        assertThat(feedback.getText()).isEqualTo(localization.i18n("Fix validation errors"));
        field.setValue("member@example.invalid");
        assertThat(field.isInvalid()).isFalse();
        assertThat(feedback.isVisible()).isFalse();
        verify(workspaces, never()).addUser(any(), anyString());
        field.clear();
        test(save).click();
        assertThat(field.getErrorMessage()).isEqualTo(localization.i18n("Email is required"));
        assertThat(feedback.isVisible()).isTrue();

        field.setValue("member@example.invalid");

        assertThat(field.isInvalid()).isFalse();
        assertThat(feedback.isVisible()).isFalse();
        verify(workspaces, never()).addUser(any(), anyString());
        var attempts = new java.util.concurrent.atomic.AtomicInteger();
        when(workspaces.addUser(workspace.getUniqueId(), "member@example.invalid")).thenAnswer(call -> {
            attempts.incrementAndGet();
            throw new IllegalStateException("private response");
        });
        test(save).click();
        assertThat(field.getValue()).isEqualTo("member@example.invalid");
        assertThat(find(Dialog.class).single().isOpened()).isTrue();
        assertThat(find(UiFeedback.class).all()).anyMatch(panel -> panel.isVisible()
                && panel.getText().equals(localization.i18n("unknown.error")));
        field.clear();
        field.setValue("member@example.invalid");
        assertThat(feedback.isVisible()).isTrue();
        assertThat(feedback.getText()).isEqualTo(localization.i18n("unknown.error"));
        assertThat(attempts).hasValue(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"applications", "roles", "users"})
    void refreshWorkspace_whenTabIsActive_updatesOnlyThatCollectionWithoutDuplicateButtons(String selected) {
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        var value = new java.util.concurrent.atomic.AtomicReference<>("Before");
        var appReads = new java.util.concurrent.atomic.AtomicInteger();
        var roleReads = new java.util.concurrent.atomic.AtomicInteger();
        var channelReads = new java.util.concurrent.atomic.AtomicInteger();
        var longChannel = "long-" + "x".repeat(55) + "@example.invalid";
        when(workspaces.getById(any())).thenAnswer(call -> workspace(value.get()));
        when(applications.findByWorkspaceUniqueId(any())).thenAnswer(call -> {
            appReads.incrementAndGet();
            return List.of(vg.identity.model.IdentityApplication.builder().uniqueId(new UniqueId(42L))
                    .workspaceUniqueId(7L).name(value.get()).build());
        });
        when(roles.getAll()).thenAnswer(call -> {
            roleReads.incrementAndGet();
            return List.of(vg.identity.model.IdentityRole.builder().uniqueId(new UniqueId(8L))
                    .workspaceUniqueId(7L).name(value.get()).description(value.get()).permissions(java.util.Set.of()).build());
        });
        when(workspaces.getUserChannels(any())).thenAnswer(call -> {
            var identifier = channelReads.incrementAndGet() == 1 ? "Before" : longChannel;
            return List.of(vg.identity.model.IdentityUserChannel.builder()
                    .channelType(vg.identity.model.IdentityChannelType.EMAIL).channelUserId(identifier).build());
        });
        com.vaadin.flow.component.UI.getCurrent().navigate("admin/workspaces/" + new UniqueId(7L),
                QueryParameters.simple(Map.of("tab", selected)));
        var refresh = find(Button.class).all().stream().filter(button -> button.hasClassName("ui-refresh-action")).toList();
        assertThat(refresh).hasSize(1);
        var column = selected.equals("applications") ? 0 : 1;
        assertThat(test(find(Grid.class).single()).getCellText(0, column)).isEqualTo("Before");
        value.set("After");

        test(refresh.getFirst()).click();

        assertThat(find(com.vaadin.flow.component.html.H2.class).single().getText()).isEqualTo("After");
        assertThat(test(find(Grid.class).single()).getCellText(0, column))
                .isEqualTo(selected.equals("users") ? longChannel : "After");
        assertThat(find(com.vaadin.flow.component.tabs.Tabs.class).single().getSelectedTab().getLabel())
                .isEqualTo(selected.substring(0, 1).toUpperCase() + selected.substring(1));
        assertThat(appReads).hasValue(selected.equals("applications") ? 2 : 0);
        assertThat(roleReads).hasValue(selected.equals("roles") ? 2 : 0);
        assertThat(channelReads).hasValue(selected.equals("users") ? 2 : 0);
        assertThat(find(Button.class).all()).filteredOn(button -> button.hasClassName("ui-refresh-action")).hasSize(1);
        if (selected.equals("applications")) {
            assertThat(find(Button.class).all()).anyMatch(button -> button.getText().equals(localization.i18n("telegram.webhook.refresh")));
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @SuppressWarnings({"unchecked", "rawtypes"})
    void refreshRoles_whenDescriptionChanges_showsFullValueAndKeepsPermissionsExpanded(boolean template) {
        var workspace = workspace("Fixture workspace");
        var description = "Application scope " + "x".repeat(130);
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(permissions.getAll()).thenReturn(List.of(
                vg.identity.model.IdentityPermission.builder().name("app.read").build()));
        if (template) {
            var row = vg.identity.model.IdentityRoleTemplate.builder().id(1L).name("Operator template")
                    .permissions(java.util.Set.of("app.read"));
            when(templates.getAll()).thenReturn(List.of(row.description("Short description").build()),
                    List.of(row.description(description).build()));
            navigate(IdentityRoleTemplates.class);
        } else {
            var row = vg.identity.model.IdentityRole.builder().uniqueId(new UniqueId(8L))
                    .workspaceUniqueId(7L).name("Operator").permissions(java.util.Set.of("app.read"));
            when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
            when(workspaces.getById(any())).thenReturn(workspace);
            when(roles.getAll()).thenReturn(List.of(row.description("Short description").build()),
                    List.of(row.description(description).build()));
            com.vaadin.flow.component.UI.getCurrent().navigate("admin/workspaces/" + workspace.getUniqueId(),
                    QueryParameters.simple(Map.of("tab", "roles")));
        }
        TreeGrid grid = find(TreeGrid.class).single();
        HierarchicalDataProvider provider = grid.getDataProvider();
        var root = provider.fetchChildren(new HierarchicalQuery(null, null)).findFirst().orElseThrow();
        assertThat(test(grid).getCellText(0, 1)).isEqualTo("Short description");
        grid.expand(root);
        var refresh = find(Button.class).all().stream().filter(button -> button.hasClassName("ui-refresh-action"))
                .findFirst().orElseThrow();

        test(refresh).click();

        provider = grid.getDataProvider();
        var refreshed = provider.fetchChildren(new HierarchicalQuery(null, null)).findFirst().orElseThrow();
        assertThat(test(grid).getCellText(0, 1)).isEqualTo(description);
        assertThat(grid.isExpanded(refreshed)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"roles", "users"})
    void refreshWorkspace_whenActiveTabAccessIsLost_replacesTheDeniedTabInHistory(String selected) {
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        when(workspaces.getById(any())).thenReturn(workspace("Workspace"));
        var ui = com.vaadin.flow.component.UI.getCurrent();
        ui.navigate("admin/workspaces/" + new UniqueId(7L), QueryParameters.simple(Map.of("tab", selected, "filter", "fixture")));
        ui.getInternals().dumpPendingJavaScriptInvocations();
        if (selected.equals("roles")) when(authorityChecker.hasAuthority(Permission.Role.READ)).thenReturn(false);
        else when(authorityChecker.hasAuthority(new UniqueId(7L), Permission.User.READ)).thenReturn(false);
        test(find(Button.class).all().stream().filter(button -> button.hasClassName("ui-refresh-action"))
                .findFirst().orElseThrow()).click();
        assertThat(find(com.vaadin.flow.component.tabs.Tabs.class).single().getSelectedTab().getLabel()).isEqualTo("Applications");
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("window.history.replaceState");
            assertThat(invocation.getInvocation().getParameters()).contains("tab", "applications");
        });
    }

    @Test
    void refreshWorkspace_whenWorkspaceReadAccessIsLost_clearsProtectedData() {
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        when(workspaces.getById(any())).thenReturn(IdentityWorkspace.builder().uniqueId(new UniqueId(7L))
                        .name("Protected workspace").description("Private workspace description").build())
                .thenThrow(new org.springframework.security.access.AccessDeniedException("private response"));
        com.vaadin.flow.component.UI.getCurrent().navigate("admin/workspaces/" + new UniqueId(7L));
        assertThat(find(com.vaadin.flow.component.html.H2.class).single().getText()).isEqualTo("Protected workspace");
        assertThat(find(DescriptionList.Description.class).single().getText()).isEqualTo("Private workspace description");
        test(find(Button.class).all().stream().filter(button -> button.getText().equals("Refresh")).findFirst().orElseThrow()).click();
        assertThat(find(com.vaadin.flow.component.html.H2.class).all()).isEmpty();
        assertThat(find(DescriptionList.Description.class).all()).isEmpty();
        assertThat(find(Grid.class).all()).isEmpty();
        assertThat(find(Button.class).all()).noneMatch(button -> button.getText().equals("Edit") || button.getText().equals("Delete"));
        assertThat(find(UiFeedback.class).all()).anyMatch(feedback -> feedback.isVisible());
    }

    @Test
    void saveWorkspaceEdit_whenAnotherTabIsSelected_updatesMetadataAndKeepsTab() {
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        when(workspaces.getById(any())).thenReturn(workspace("Before"));
        when(workspaces.update(any())).thenAnswer(call -> call.getArgument(0));
        com.vaadin.flow.component.UI.getCurrent().navigate("admin/workspaces/" + new UniqueId(7L),
                QueryParameters.simple(java.util.Map.of("tab", "roles")));
        test(find(Button.class).all().stream().filter(button -> button.getText().equals("Edit")).findFirst().orElseThrow()).click();
        find(TextField.class).single().setValue("After");
        test(find(Button.class).all().stream().filter(button -> button.getText().equals("Save")).findFirst().orElseThrow()).click();
        assertThat(find(com.vaadin.flow.component.html.H2.class).single().getText()).isEqualTo("After");
        assertThat(find(com.vaadin.flow.component.tabs.Tabs.class).single().getSelectedTab().getElement().getText()).isEqualTo("Roles");
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void generateApplicationKey_whenExpiryIsInvalid_explainsTheProblemWithoutIssuing(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        var app = vg.identity.model.IdentityApplication.builder().uniqueId(new UniqueId(42L))
                .workspaceUniqueId(7L).name("Bot").build();
        when(applications.getById(any())).thenReturn(app);
        when(workspaces.getById(any())).thenReturn(workspace("Workspace"));
        com.vaadin.flow.component.UI.getCurrent().navigate("admin/applications/" + app.getUniqueId());
        var tabs = find(com.vaadin.flow.component.tabs.Tabs.class).single();
        tabs.setSelectedTab(tabs.getChildren().map(com.vaadin.flow.component.tabs.Tab.class::cast)
                .filter(tab -> tab.getLabel().equals(localization.i18n("API keys")))
                .findFirst().orElseThrow());
        test(find(Button.class).all().stream()
                .filter(button -> button.getText().equals(localization.i18n("Generate API key")))
                .findFirst().orElseThrow()).click();
        find(TextField.class).single().setValue("Fixture key");
        var picker = find(com.vaadin.flow.component.datetimepicker.DateTimePicker.class).single();
        assertThat(picker.isAutoOpen()).isFalse();
        var generate = find(Button.class).all().stream()
                .filter(button -> button.getText().equals(localization.i18n("Generate"))).findFirst().orElseThrow();
        picker.getChildren().filter(com.vaadin.flow.component.timepicker.TimePicker.class::isInstance)
                .map(com.vaadin.flow.component.timepicker.TimePicker.class::cast).findFirst().orElseThrow().clear();

        test(generate).click();

        assertThat(picker.isInvalid()).isTrue();
        assertThat(picker.getErrorMessage()).isEqualTo(language.equals("en")
                ? "Enter both a date and a time." : "Вкажіть і дату, і час.");
        picker.clear();
        test(generate).click();
        assertThat(picker.getErrorMessage()).isEqualTo(localization.i18n("Expiry is required"));
        picker.setValue(java.time.LocalDateTime.now(java.time.ZoneOffset.UTC).minusDays(1));
        test(generate).click();
        assertThat(picker.getErrorMessage()).isEqualTo(localization.i18n("Expiry must be in the future"));

        picker.setValue(java.time.LocalDateTime.now(java.time.ZoneOffset.UTC).plusDays(1));

        assertThat(picker.isInvalid()).isFalse();
        assertThat(find(Dialog.class).single().isOpened()).isTrue();
        verify(apiKeys, never()).issueForApplication(any(), anyString(), any());
    }

    @Test
    void generateApplicationKey_whenIssuanceSucceeds_keepsTheOneTimeResultOpenAndReadOnly() {
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        var app = vg.identity.model.IdentityApplication.builder().uniqueId(new UniqueId(42L))
                .workspaceUniqueId(7L).name("Bot").build();
        when(applications.getById(any())).thenReturn(app);
        when(workspaces.getById(any())).thenReturn(workspace("Workspace"));
        var issued = mock(vg.identity.model.IssuedIdentityApiKey.class);
        when(issued.value()).thenReturn("non-authenticating-test-value");
        var retired = mock(vg.identity.model.IdentityApiKey.class);
        when(retired.revokedAt()).thenReturn(java.time.Instant.EPOCH);
        var active = mock(vg.identity.model.IdentityApiKey.class);
        var rows = new java.util.concurrent.atomic.AtomicReference<>(List.of(retired));
        when(apiKeys.issueForApplication(any(), anyString(), any())).thenAnswer(call -> {
            rows.set(List.of(active, retired));
            return issued;
        });
        when(apiKeys.findForApplication(any())).thenThrow(new IllegalStateException("private response"))
                .thenAnswer(call -> rows.get());
        com.vaadin.flow.component.UI.getCurrent().navigate("admin/applications/" + app.getUniqueId());
        var tabs = find(com.vaadin.flow.component.tabs.Tabs.class).single();
        tabs.setSelectedTab(tabs.getChildren().map(com.vaadin.flow.component.tabs.Tab.class::cast)
                .filter(tab -> tab.getLabel().equals("API keys")).findFirst().orElseThrow());
        assertThat(find(Dialog.class).all()).isEmpty();
        assertThat(find(Button.class).all()).filteredOn(button -> button.hasClassName("ui-refresh-action")).hasSize(1);
        assertThat(find(UiFeedback.class).all()).anyMatch(com.vaadin.flow.component.Component::isVisible);
        test(find(Button.class).all().stream().filter(button -> button.hasClassName("ui-refresh-action")).findFirst().orElseThrow()).click();
        assertThat(tabs.getSelectedTab().getLabel()).isEqualTo("API keys");
        assertThat(find(UiFeedback.class).all()).noneMatch(com.vaadin.flow.component.Component::isVisible);
        assertThat(find(Grid.class).single().getColumnByKey("actions").isVisible()).isTrue();
        test(find(Button.class).all().stream().filter(button -> button.getText().equals("Generate API key")).findFirst().orElseThrow()).click();
        find(TextField.class).single().setValue("Fixture key");
        com.vaadin.flow.component.UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations();
        test(find(Button.class).all().stream().filter(button -> button.getText().equals("Generate")).findFirst().orElseThrow()).click();
        var value = find(com.vaadin.flow.component.textfield.TextArea.class).single();
        assertThat(value.isReadOnly()).isTrue();
        assertThat(value.getValue()).isEqualTo("non-authenticating-test-value");
        assertThat(find(Dialog.class).all()).anyMatch(dialog -> dialog.getHeaderTitle().equals("Copy API key now"));
        var grid = find(Grid.class).single();
        assertThat(test(grid).size()).isEqualTo(2);
        assertThat(grid.getColumnByKey("actions").isVisible()).isTrue();
        var revoke = (Button) test(grid).getCellComponent(0, "actions");
        assertThat(revoke.getText()).isEqualTo("Revoke");
        assertThat(revoke.isVisible()).isTrue();
        var ui = com.vaadin.flow.component.UI.getCurrent();
        ui.getInternals().getStateTree().runExecutionsBeforeClientResponse();
        var invocations = ui.getInternals().dumpPendingJavaScriptInvocations();
        assertThat(invocations).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("vaadin-overlay-open");
            assertThat(invocation.getInvocation().getParameters()).contains(value.getElement(), false);
        });
        assertThat(invocations)
                .anySatisfy(invocation -> assertThat(invocation.getInvocation().getExpression())
                        .contains("recalculateColumnWidths"));
        verify(apiKeys).issueForApplication(eq(app.getUniqueId()), eq("Fixture key"), any());
    }

    @Test
    void openApplicationKeys_whenDeepLinked_enforcesConfirmationAndUpdatesReadOnlyAccess() {
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        var app = vg.identity.model.IdentityApplication.builder().uniqueId(new UniqueId(42L))
                .workspaceUniqueId(7L).name("Bot").build();
        when(applications.getById(any())).thenReturn(app);
        when(workspaces.getById(any())).thenReturn(workspace("Workspace"));
        var key = mock(vg.identity.model.IdentityApiKey.class);
        when(key.id()).thenReturn(java.util.UUID.randomUUID());
        when(key.label()).thenReturn("Fixture key");
        when(apiKeys.findForApplication(any())).thenReturn(List.of(key));
        com.vaadin.flow.component.UI.getCurrent().navigate("admin/applications/" + app.getUniqueId(),
                com.vaadin.flow.router.QueryParameters.simple(Map.of("tab", "api-keys")));
        var grid = find(Grid.class).single();
        assertThat(grid.getId()).contains("application-api-keys-grid");
        assertThat(grid.getColumnByKey("actions").isVisible()).isTrue();
        test((Button) test(grid).getCellComponent(0, "actions")).click();
        var confirmation = find(ConfirmDialog.class).single();
        ComponentUtil.fireEvent(confirmation, new ConfirmDialog.CancelEvent(confirmation, true));
        verify(apiKeys, never()).revokeForApplication(any(), any());
        confirmation.close();
        test((Button) test(grid).getCellComponent(0, "actions")).click();
        confirmation = find(ConfirmDialog.class).single();
        when(key.revokedAt()).thenReturn(java.time.Instant.now());
        ComponentUtil.fireEvent(confirmation, new ConfirmDialog.ConfirmEvent(confirmation, true));
        verify(apiKeys).revokeForApplication(app.getUniqueId(), key.id());
        assertThat(grid.getColumnByKey("actions").isVisible()).isTrue();
        assertThat(test(grid).size()).isEqualTo(1);
        assertThat(((Button) test(grid).getCellComponent(0, "actions")).isVisible()).isFalse();
        assertThat(find(Button.class).all()).anyMatch(button ->
                button.getText().equals("Generate API key") && button.isVisible());
        assertThat(find(com.vaadin.flow.component.tabs.Tabs.class).single().getSelectedTab().getLabel()).isEqualTo("API keys");
        when(authorityChecker.hasAuthority(app.getUniqueId(), vg.identity.model.access.Permission.App.UPDATE)).thenReturn(false);
        test(find(Button.class).all().stream().filter(button -> button.hasClassName("ui-refresh-action")).findFirst().orElseThrow()).click();
        assertThat(grid.getColumnByKey("actions").isVisible()).isFalse();
        assertThat(find(Button.class).all()).noneMatch(button -> button.getText().equals("Generate API key"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void submitConsent_whenAClientChangeIsRequired_advancesOnlyOnExplicitInputAndFocusesCredentials(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        var info = mock(vg.identity.model.IdentityAction.ConfirmEmailInfo.class);
        when(info.suggestedDisplayName()).thenReturn("Fixture");
        when(actionTokens.findConfirmEmailActionInfo("fixture-consent")).thenReturn(info);
        com.vaadin.flow.component.UI.getCurrent().navigate("verify/email/fixture-consent");
        var checkbox = find(com.vaadin.flow.component.checkbox.Checkbox.class).single();
        checkbox.setValue(true);
        assertThat(find(vg.identity.frontend.vaadin.ui.CredentialsForm.class).exists()).isFalse();
        checkbox.setValue(false);
        var ui = com.vaadin.flow.component.UI.getCurrent();
        ui.getInternals().dumpPendingJavaScriptInvocations();
        checkbox.setValue(true);
        com.vaadin.flow.component.ComponentUtil.fireEvent(checkbox,
                new com.vaadin.flow.component.AbstractField.ComponentValueChangeEvent<>(checkbox, checkbox, false, true));
        assertThat(find(vg.identity.frontend.vaadin.ui.CredentialsForm.class).exists()).isTrue();
        var name = find(TextField.class).single();
        assertThat(name.getLabel()).isEqualTo(localization.i18n("credentials.displayName.label"));
        assertThat(name.getValue()).isEqualTo("Fixture");
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(name.getElement());
        });
        verifyNoInteractions(actionProcessor);
    }

    @Test
    void authenticateTelegram_whenEnvironmentIsMissing_offersRetryWithoutCallingAuthentication() {
        navigate(vg.identity.frontend.vaadin.auth.TelegramAuthView.class);
        find(vg.identity.frontend.vaadin.auth.TelegramAuthView.class).single().authenticate("");
        verifyNoInteractions(telegram);
        assertThat(find(Button.class).all()).anyMatch(button -> button.getText().equals(localization.i18n("telegram.auth.retry")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "uk-UA"})
    void provisionUser_whenInitialSubmissionFails_retainsInputThenFocusesSuccessfulCompletion(String language) {
        localization.setCurrentLocale(Locale.forLanguageTag(language));
        var info = mock(vg.identity.model.IdentityAction.ConfirmEmailInfo.class);
        when(info.actionKey()).thenReturn("fixture-consent");
        when(info.suggestedDisplayName()).thenReturn("Fixture");
        when(actionTokens.findConfirmEmailActionInfo("fixture-consent")).thenReturn(info);
        var submissions = new java.util.ArrayList<vg.identity.model.UserProvisioningDetails>();
        when(actionProcessor.confirmEmail(eq("fixture-consent"), any())).thenAnswer(call -> {
            submissions.add(call.getArgument(1));
            if (submissions.size() == 1) throw new IllegalStateException("private response");
            return new vg.identity.service.IdentityActionTokenProcessorService.ConfirmationResult(true,
                    java.net.URI.create("https://example.invalid/bind"));
        });
        var ui = com.vaadin.flow.component.UI.getCurrent();
        ui.navigate("verify/email/fixture-consent");
        var checkbox = find(com.vaadin.flow.component.checkbox.Checkbox.class).single();
        checkbox.setValue(true);
        ComponentUtil.fireEvent(checkbox,
                new com.vaadin.flow.component.AbstractField.ComponentValueChangeEvent<>(checkbox, checkbox, false, true));
        find(com.vaadin.flow.component.textfield.PasswordField.class).all()
                .forEach(field -> field.setValue("Fixture-Strong-Password-123!"));

        test(find(Button.class).single()).click();

        assertThat(find(vg.identity.frontend.vaadin.ui.CredentialsForm.class).exists()).isTrue();
        assertThat(find(TextField.class).single().getValue()).isEqualTo("Fixture");
        assertThat(find(com.vaadin.flow.component.textfield.PasswordField.class).all())
                .allMatch(field -> field.getValue().equals("Fixture-Strong-Password-123!"));
        assertThat(find(Button.class).single().isEnabled()).isTrue();
        assertThat(find(com.vaadin.flow.component.html.Span.class).all()).anyMatch(span ->
                "alert".equals(span.getElement().getAttribute("role")) && !span.getText().contains("private response"));
        assertThat(submissions).hasSize(1);
        ui.getInternals().dumpPendingJavaScriptInvocations();

        test(find(Button.class).single()).click();

        assertThat(find(vg.identity.frontend.vaadin.ui.CredentialsForm.class).exists()).isFalse();
        var completion = find(com.vaadin.flow.component.html.Span.class).all().stream()
                .filter(span -> span.getText().equals(localization.i18n("email.verification.success")))
                .findFirst().orElseThrow();
        assertThat(completion.getElement().getAttribute("role")).isEqualTo("status");
        assertThat(ui.getInternals().dumpPendingJavaScriptInvocations()).anySatisfy(invocation -> {
            assertThat(invocation.getInvocation().getExpression()).contains("focus");
            assertThat(invocation.getInvocation().getParameters()).contains(completion.getElement());
        });
        assertThat(find(com.vaadin.flow.component.html.Anchor.class).single().getHref())
                .isEqualTo("https://example.invalid/bind");
        assertThat(submissions).hasSize(2).allMatch(details ->
                details.consentGranted() && details.displayName().equals("Fixture"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"admin/user-permissions", "admin/role-templates", "roles", "users"})
    void navigateAdministration_whenOpeningManagedRoutes_showsSharedRefreshAndHeadings(String route) {
        when(authorityChecker.hasAuthority(anyString())).thenReturn(true);
        when(authorityChecker.hasAuthority(any(UniqueId.class), anyString())).thenReturn(true);
        when(workspaces.getById(any())).thenReturn(workspace("Workspace"));
        when(workspaces.getAll()).thenReturn(List.of(workspace("Workspace")));
        if (route.contains("/")) {
            com.vaadin.flow.component.UI.getCurrent().navigate(route);
        } else {
            com.vaadin.flow.component.UI.getCurrent().navigate("admin/workspaces/" + new UniqueId(7L),
                    QueryParameters.simple(java.util.Map.of("tab", route)));
        }
        assertThat(find(H1.class).all()).hasSize(1);
        assertThat(find(Button.class).all()).anyMatch(button -> button.getText().equals("Refresh"));
        assertThat(find(Grid.class).all())
                .allMatch(grid -> grid.getSelectionMode() == Grid.SelectionMode.NONE);
    }
}
