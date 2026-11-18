package vg.identity.frontend.vaadin.ui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.contextmenu.ContextMenu;
import com.vaadin.flow.component.contextmenu.MenuItem;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.page.ColorScheme;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.server.VaadinSession;
import java.util.EnumMap;
import java.util.Map;
import vg.identity.frontend.vaadin.service.LocalizationService;

/** Compact appearance menu; presentation changes preserve the current page and its drafts. */
public class ThemePicker extends HorizontalLayout {
    private static final String SESSION_KEY = ThemePicker.class.getName() + ".preference";
    private final Map<ColorScheme.Value, MenuItem> choices = new EnumMap<>(ColorScheme.Value.class);
    private final LocalizationService localization;
    private final Button trigger = new Button();

    public ThemePicker(LocalizationService localization) {
        this.localization = localization;
        addClassName("theme-picker");
        setPadding(false);
        setSpacing(false);
        trigger.getElement().setAttribute("aria-haspopup", "menu");
        trigger.getElement().setAttribute("aria-expanded", "false");
        var menu = new ContextMenu(trigger);
        add(trigger, menu);
        menu.setOpenOnClick(true);
        menu.addOpenedChangeListener(event -> trigger.getElement()
                .setAttribute("aria-expanded", Boolean.toString(event.isOpened())));
        for (var scheme : new ColorScheme.Value[]{ColorScheme.Value.LIGHT_DARK, ColorScheme.Value.LIGHT, ColorScheme.Value.DARK}) {
            var item = menu.addItem(localization.i18n(key(scheme)), event -> {
                VaadinSession.getCurrent().setAttribute(SESSION_KEY, scheme);
                apply(scheme);
            });
            item.setCheckable(true);
            item.getElement().setAttribute("role", "menuitemradio");
            choices.put(scheme, item);
        }
        // Vaadin 25.2 recreates menuitem roles when rendering. Restore radio semantics before it moves focus.
        menu.getElement().executeJs("""
                this.shadowRoot.addEventListener('vaadin-overlay-open', () => {
                    for (const item of [$0, $1, $2]) item.setAttribute('role', 'menuitemradio');
                }, true);
                """, choices.get(ColorScheme.Value.LIGHT_DARK).getElement(),
                choices.get(ColorScheme.Value.LIGHT).getElement(), choices.get(ColorScheme.Value.DARK).getElement());
        present(preference());
        addAttachListener(event -> apply(preference()));
    }

    private ColorScheme.Value preference() {
        var session = VaadinSession.getCurrent();
        var stored = session == null ? null : session.getAttribute(SESSION_KEY);
        return stored instanceof ColorScheme.Value scheme ? scheme : ColorScheme.Value.LIGHT_DARK;
    }

    private void apply(ColorScheme.Value scheme) {
        present(scheme);
        getUI().ifPresent(ui -> ui.getPage().setColorScheme(scheme));
    }

    private void present(ColorScheme.Value scheme) {
        choices.forEach((value, item) -> {
            var checked = value == scheme;
            item.setChecked(checked);
            item.getElement().setAttribute("aria-checked", Boolean.toString(checked));
        });
        trigger.setIcon(switch (scheme) {
            case LIGHT -> VaadinIcon.SUN_O.create();
            case DARK -> VaadinIcon.MOON_O.create();
            default -> VaadinIcon.DESKTOP.create();
        });
        var label = localization.i18n("ui.theme.current", localization.i18n(key(scheme)));
        trigger.setAriaLabel(label);
        trigger.setTooltipText(label);
    }

    private static String key(ColorScheme.Value scheme) {
        return switch (scheme) {
            case LIGHT -> "ui.theme.light";
            case DARK -> "ui.theme.dark";
            default -> "ui.theme.system";
        };
    }
}
