package vg.identity.frontend.vaadin.ui;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.contextmenu.ContextMenu;
import com.vaadin.flow.component.page.ColorScheme;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vg.identity.frontend.vaadin.admin.IdentityApplicationDetails;
import vg.identity.frontend.vaadin.service.LocalizationService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@ViewPackages(classes = IdentityApplicationDetails.class)
class HeaderPreferencesUnitTest extends BrowserlessTest {
    @Mock private LocalizationService localization;

    @BeforeEach
    void translations() {
        lenient().when(localization.i18n(anyString())).thenAnswer(call -> call.getArgument(0));
        lenient().when(localization.i18n(eq("ui.theme.current"), anyString()))
                .thenAnswer(call -> "Theme: " + call.getArgument(1));
    }

    @Test
    void renderLanguagePicker_whenUsedInHeader_hasAnAccessibleNameAndKeepsPublicPresentationSeparate() {
        when(localization.getProvidedLocales()).thenReturn(List.of(Locale.ENGLISH, Locale.forLanguageTag("uk-UA")));
        when(localization.getCurrentLocale()).thenReturn(Locale.ENGLISH);
        var compact = LocalePicker.compact(localization);
        var ordinary = new LocalePicker(localization);

        assertThat(compact.getLabel()).isNullOrEmpty();
        assertThat(compact.getAriaLabel()).contains("Language");
        assertThat(compact.getItemLabelGenerator().apply(Locale.ENGLISH)).isEqualTo("locale.short.en");
        assertThat(ordinary.getLabel()).isEqualTo("Language");
        assertThat(ordinary.getItemLabelGenerator().apply(Locale.ENGLISH)).isEqualTo("locale.en");
        assertThat(compact.getValue()).isEqualTo(Locale.ENGLISH);
        verify(localization, never()).setCurrentLocale(any());
    }

    @Test
    void selectTheme_whenChoiceChanges_appliesImmediatelyAndRestoresTheSessionChoice() {
        var ui = UI.getCurrent();
        var picker = new ThemePicker(localization);
        ui.add(picker);
        var menu = find(ContextMenu.class).single();
        assertThat(ui.getPage().getColorScheme()).isEqualTo(ColorScheme.Value.LIGHT_DARK);
        assertThat(menu.getItems()).filteredOn(item -> item.isChecked()).hasSize(1)
                .allMatch(item -> item.getText().equals("ui.theme.system"));

        test(menu).open();
        test(menu).clickItem("ui.theme.dark");
        assertThat(ui.getPage().getColorScheme()).isEqualTo(ColorScheme.Value.DARK);
        assertThat(find(com.vaadin.flow.component.button.Button.class, picker).single().getAriaLabel()).contains("Theme: ui.theme.dark");
        ui.remove(picker);
        var replacement = new ThemePicker(localization);
        ui.add(replacement);
        assertThat(ui.getPage().getColorScheme()).isEqualTo(ColorScheme.Value.DARK);
        assertThat(find(com.vaadin.flow.component.button.Button.class, replacement).single().getAriaLabel()).contains("Theme: ui.theme.dark");
        var restoredMenu = find(ContextMenu.class).single();
        test(restoredMenu).open();
        test(restoredMenu).clickItem("ui.theme.light");
        assertThat(ui.getPage().getColorScheme()).isEqualTo(ColorScheme.Value.LIGHT);
        test(restoredMenu).close();
        test(restoredMenu).open();
        test(restoredMenu).clickItem("ui.theme.system");
        assertThat(ui.getPage().getColorScheme()).isEqualTo(ColorScheme.Value.LIGHT_DARK);
        assertThat(restoredMenu.getItems()).filteredOn(item -> item.isChecked()).hasSize(1)
                .allMatch(item -> item.getText().equals("ui.theme.system"));
    }
}
