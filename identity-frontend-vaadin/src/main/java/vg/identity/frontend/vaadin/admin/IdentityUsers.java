package vg.identity.frontend.vaadin.admin;

import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import vg.identity.frontend.vaadin.MainView;
import vg.identity.frontend.vaadin.Role;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.UiLayouts;

@PageTitle("Users")
@Route(value = "admin/users", layout = MainView.class)
@RolesAllowed(Role.OWNER)
public class IdentityUsers extends VerticalLayout {
    public IdentityUsers(LocalizationService localization) {
        UiLayouts.guidance(this, VaadinIcon.USERS, localization.i18n("users.placeholder"));
    }
}
