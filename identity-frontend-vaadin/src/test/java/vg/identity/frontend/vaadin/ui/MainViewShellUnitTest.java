package vg.identity.frontend.vaadin.ui;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.applayout.DrawerToggle;
import com.vaadin.flow.component.sidenav.SideNavItem;
import com.vaadin.flow.spring.security.AuthenticationContext;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vg.identity.frontend.vaadin.MainView;
import vg.identity.frontend.vaadin.Role;
import vg.identity.frontend.vaadin.admin.IdentityWorkspaces;
import vg.identity.frontend.vaadin.service.LocalizationService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@ViewPackages(classes = IdentityWorkspaces.class)
class MainViewShellUnitTest extends BrowserlessTest {
    @Mock private LocalizationService localization;
    @Mock private AuthenticationContext authentication;

    @BeforeEach
    void translations() {
        com.vaadin.flow.router.RouteConfiguration.forSessionScope()
                .setRoute("about", vg.identity.frontend.vaadin.About.class);
        com.vaadin.flow.router.RouteConfiguration.forSessionScope()
                .setRoute("login", vg.identity.frontend.vaadin.auth.LoginView.class);
        lenient().when(localization.i18n(anyString())).thenAnswer(call -> call.getArgument(0));
        lenient().when(localization.i18n(anyString(), anyString())).thenAnswer(call -> call.getArgument(0));
        when(localization.getProvidedLocales()).thenReturn(List.of(Locale.ENGLISH));
        when(localization.getCurrentLocale()).thenReturn(Locale.ENGLISH);
    }

    @Test
    void renderShell_whenHeaderIsCreated_placesNavigationAndPreferencesInTopNavbar() {
        var shell = new MainView(localization, authentication);
        com.vaadin.flow.component.UI.getCurrent().add(shell);
        var header = shell.getChildren().filter(child -> child.getElement().getClassList().contains("main-header"))
                .findFirst().orElseThrow();

        assertThat(header.getElement().getAttribute("slot")).isEqualTo("navbar");
        assertThat(find(DrawerToggle.class, header).exists()).isTrue();
        assertThat(find(LocalePicker.class, header).exists()).isTrue();
        assertThat(find(ThemePicker.class, header).exists()).isTrue();
    }

    @Test
    void renderShell_whenUserIsOwner_localizesDrawerAndHighlightsWorkspacesWithoutChangingItsLink() {
        when(authentication.hasRole(Role.OWNER)).thenReturn(true);
        var shell = new MainView(localization, authentication);
        com.vaadin.flow.component.UI.getCurrent().add(shell);

        assertThat(shell.getI18n().getDrawer()).isEqualTo("Menu");
        var workspaces = find(SideNavItem.class).all().stream()
                .filter(item -> "admin/workspaces".equals(item.getPath())).findFirst().orElseThrow();
        assertThat(workspaces.isMatchNested()).isTrue();
        assertThat(workspaces.getPathAliases()).containsExactly("admin/applications");
        assertThat(find(SideNavItem.class).all()).filteredOn(item -> item != workspaces)
                .allMatch(item -> !item.isMatchNested() && !item.getPathAliases().contains("admin/applications"));
    }

    @Test
    void renderShell_whenUserIsNotOwner_omitsAdministrationAndMatchingAliases() {
        var shell = new MainView(localization, authentication);
        com.vaadin.flow.component.UI.getCurrent().add(shell);

        assertThat(find(SideNavItem.class).all()).extracting(SideNavItem::getPath).containsExactly("about");
        assertThat(find(SideNavItem.class).all()).allMatch(item -> !item.getPathAliases().contains("admin/applications"));
    }
}
