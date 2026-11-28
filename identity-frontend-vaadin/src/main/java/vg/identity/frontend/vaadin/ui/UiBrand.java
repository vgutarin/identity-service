package vg.identity.frontend.vaadin.ui;

import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;

/** Text and a decorative mark shared by the app drawer and public entry screens. */
public final class UiBrand extends Span {
    public UiBrand(String label) {
        addClassName("ui-brand");
        var icon = VaadinIcon.SHIELD.create();
        icon.getElement().setAttribute("aria-hidden", "true");
        add(icon, new Span(label));
    }
}
