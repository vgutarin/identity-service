package vg.identity.frontend.vaadin;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.applayout.DrawerToggle;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.sidenav.SideNav;
import com.vaadin.flow.component.sidenav.SideNavItem;
import com.vaadin.flow.router.AfterNavigationEvent;
import com.vaadin.flow.router.AfterNavigationObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;
import java.util.Set;
import org.springframework.security.core.userdetails.UserDetails;
import vg.identity.frontend.vaadin.admin.IdentityRoleTemplates;
import vg.identity.frontend.vaadin.admin.IdentityUserPermissions;
import vg.identity.frontend.vaadin.admin.IdentityUsers;
import vg.identity.frontend.vaadin.admin.IdentityUsersChannels;
import vg.identity.frontend.vaadin.admin.IdentityWorkspaces;
import vg.identity.frontend.vaadin.auth.AccountProfileView;
import vg.identity.frontend.vaadin.auth.LoginView;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.LocalePicker;
import vg.identity.frontend.vaadin.ui.ThemePicker;
import vg.identity.model.principal.IdentityInternalUser;

@PermitAll
public class MainView extends AppLayout implements AfterNavigationObserver {

    private final transient AuthenticationContext authContext;
    private final LocalizationService localization;

    private H1 viewTitle;

    public MainView(LocalizationService localizationService, AuthenticationContext authContext) {
        this.authContext = authContext;
        this.localization = localizationService;
        setI18n(new AppLayoutI18n().setDrawer(localization.i18n("Menu")));
        // Use the drawer for the menu
        setPrimarySection(Section.DRAWER);

        // Make the nav bar a header
        addToNavbar(true, createHeaderContent());

        // Put the menu in the drawer
        var menu = createMenu();
        addToDrawer(createDrawerContent(menu));
    }

    private Component createHeaderContent() {
        var layout = new HorizontalLayout();

        // Configure styling for the header
        layout.addClassName("main-header");
        layout.setWidthFull();
        layout.setSpacing(false);
        layout.setAlignItems(FlexComponent.Alignment.CENTER);

        // Have the drawer toggle button on the left
        var drawerToggle = new DrawerToggle();
        drawerToggle.getElement().setAttribute("aria-label", localization.i18n("Menu"));
        layout.add(drawerToggle);

        // Placeholder for the title of the current view.
        // The title will be set after navigation.
        viewTitle = new H1();
        viewTitle.addClassName("view-title");
        layout.add(viewTitle);
        layout.expand(viewTitle);

        var preferences = new HorizontalLayout(LocalePicker.compact(localization), new ThemePicker(localization));
        preferences.addClassName("header-preferences");
        preferences.setAlignItems(FlexComponent.Alignment.CENTER);
        layout.add(preferences);

        layout.add(
                authContext.getAuthenticatedUser(UserDetails.class)
                        .map(user -> {
                            var logout = new Button(
                                    localization.i18n("Logout"),
                                    VaadinIcon.SIGN_OUT.create(),
                                    click -> this.authContext.logout()
                            );
                            var loggedUser = new Span(user.getUsername());
                            loggedUser.addClassName("logged-user");
                            loggedUser.getElement().setAttribute("title", loggedUser.getText());
                            var userActions = new HorizontalLayout(loggedUser, logout);
                            userActions.addClassName("user-actions");
                            userActions.setAlignItems(FlexComponent.Alignment.CENTER);
                            return userActions;
                        }).orElseGet(() ->
                                {
                                    var userActions = new HorizontalLayout(
                                            new RouterLink(localization.i18n("Login"), LoginView.class)
                                    );
                                    userActions.addClassName("user-actions");
                                    userActions.setAlignItems(FlexComponent.Alignment.CENTER);
                                    return userActions;
                                }
                        )
        );

        // A user icon
        //layout.add(new Image("images/user.svg", "Avatar"));

        return layout;
    }

    private Component createDrawerContent(SideNav menu) {
        var layout = new VerticalLayout();

        // Configure styling for the drawer
        layout.addClassName("drawer-content");
        layout.setSizeFull();
        layout.setPadding(false);
        layout.setSpacing(false);
        layout.setAlignItems(FlexComponent.Alignment.STRETCH);

        // Have a drawer header with an application logo
        var logoLayout = new HorizontalLayout();
        logoLayout.addClassName("drawer-logo");
        logoLayout.setAlignItems(FlexComponent.Alignment.CENTER);
        //logoLayout.add(new Image("images/logo.jpeg", "My Project logo"));
        logoLayout.add(new Span(localization.i18n("project.name")));

        // Display the logo and the menu in the drawer
        layout.add(logoLayout, menu);
        return layout;
    }

    private SideNav createMenu() {
        var navMenu = new SideNav();
        // Flow does not expose the component's toggle localization through a typed setter.
        navMenu.getElement().setPropertyMap("i18n", java.util.Map.of("toggle", localization.i18n("ui.navigation.toggle")));

        if (authContext.hasRole(Role.OWNER)) {
            var adminGroup = new SideNavItem(localization.i18n("Admin"));
            adminGroup.setPrefixComponent(VaadinIcon.COG.create());
            adminGroup.addItem(
                    sideNavItem(IdentityWorkspaces.class),
                    sideNavItem(IdentityRoleTemplates.class),
                    sideNavItem(IdentityUserPermissions.class),
                    sideNavItem(IdentityUsers.class),
                    sideNavItem(IdentityUsersChannels.class)
            );
            navMenu.addItem(adminGroup);
        }

        if (authContext.getAuthenticatedUser(UserDetails.class).filter(IdentityInternalUser.class::isInstance).isPresent()) {
            navMenu.addItem(sideNavItem(AccountProfileView.class, VaadinIcon.USER.create()));
        }
        navMenu.addItem(
                sideNavItem(About.class)
        );
        return navMenu;
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {

        // Set the view title in the header
        var title = getCurrentPageTitle();
        viewTitle.setText(title);
        // Router applies static @PageTitle after navigation listeners. Set the localized title
        // when the response is prepared so it remains consistent with the visible heading.
        getUI().ifPresent(ui -> ui.beforeClientResponse(this, context -> ui.getPage().setTitle(title)));
    }

    private String getCurrentPageTitle() {
        if (getContent() instanceof HasDynamicTitle dynamicTitle) {
            return dynamicTitle.getPageTitle();
        }
        return getPageTitle(getContent().getClass());
    }

    private SideNavItem sideNavItem(Class<? extends Component> navigationTarget, Component prefix) {
        var item = new SideNavItem(getPageTitle(navigationTarget), navigationTarget, prefix);
        if (navigationTarget == IdentityWorkspaces.class) {
            item.setMatchNested(true);
            // Application details belong to the Workspaces navigation section.
            item.setPathAliases(Set.of("admin/applications"));
        }
        return item;
    }

    private SideNavItem sideNavItem(Class<? extends Component> navigationTarget) {
        return sideNavItem(navigationTarget, null);
    }

    private String getPageTitle(Class<?> c) {
        var title = c.getAnnotation(PageTitle.class);
        return title == null ? "" : localization.i18n(title.value());
    }
}
