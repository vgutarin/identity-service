package vg.identity.frontend.vaadin.ui;

import com.vaadin.flow.component.html.Div;

/** Persistent, scoped feedback; callers supply safe localized text. */
public final class UiFeedback extends Div {
    public UiFeedback() {
        addClassName("ui-feedback");
        getElement().setAttribute("role", "alert");
        setVisible(false);
    }

    public void error(String text) {
        setText(text);
        setVisible(true);
    }

    public void clear() {
        setText("");
        setVisible(false);
    }
}
