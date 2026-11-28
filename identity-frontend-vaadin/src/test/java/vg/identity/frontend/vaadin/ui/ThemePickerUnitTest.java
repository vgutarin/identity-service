package vg.identity.frontend.vaadin.ui;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.contextmenu.ContextMenu;
import com.vaadin.flow.component.page.ColorScheme;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import vg.identity.frontend.vaadin.service.LocalizationService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ViewPackages(classes = ThemePicker.class)
class ThemePickerUnitTest extends BrowserlessTest {
    @ParameterizedTest
    @EnumSource(value = ColorScheme.Value.class, names = {"LIGHT_DARK", "LIGHT", "DARK"})
    void selectTheme_whenCurrentOptionIsSelectedAgain_keepsOneCheckedRadioChoice(ColorScheme.Value scheme) {
        var localization = mock(LocalizationService.class);
        when(localization.i18n(anyString())).thenAnswer(call -> call.getArgument(0));
        var picker = new ThemePicker(localization);
        UI.getCurrent().add(picker);
        var menu = find(ContextMenu.class).single();
        var trigger = find(com.vaadin.flow.component.button.Button.class, picker).single();
        assertThat(trigger.getElement().getAttribute("aria-expanded")).isEqualTo("false");
        assertSelection(menu, "ui.theme.system");

        var selected = switch (scheme) {
            case LIGHT -> "ui.theme.light";
            case DARK -> "ui.theme.dark";
            default -> "ui.theme.system";
        };
        for (var attempt = 0; attempt < 2; attempt++) {
            test(menu).open();
            assertThat(trigger.getElement().getAttribute("aria-expanded")).isEqualTo("true");
            test(menu).clickItem(selected);
            assertSelection(menu, selected);
            assertThat(UI.getCurrent().getPage().getColorScheme()).isEqualTo(scheme);
            test(menu).close();
            assertThat(trigger.getElement().getAttribute("aria-expanded")).isEqualTo("false");
        }

        picker.removeFromParent();
        UI.getCurrent().add(new ThemePicker(localization));
        assertSelection(find(ContextMenu.class).single(), selected);
    }

    private static void assertSelection(ContextMenu menu, String selected) {
        assertThat(menu.getItems()).hasSize(3).allSatisfy(item -> {
            assertThat(item.getElement().getAttribute("role")).isEqualTo("menuitemradio");
            assertThat(item.getElement().getAttribute("aria-checked"))
                    .isEqualTo(Boolean.toString(item.getText().equals(selected)));
            assertThat(item.isChecked()).isEqualTo(item.getText().equals(selected));
        });
    }
}
