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

@PageTitle("Channels")
@Route(value = "admin/users-channels", layout = MainView.class)
@RolesAllowed(Role.OWNER)
public class IdentityUsersChannels extends VerticalLayout {
    public IdentityUsersChannels(LocalizationService localization) {
        UiLayouts.guidance(this, VaadinIcon.CONNECT, localization.i18n("userChannels.placeholder"));
    }
}
