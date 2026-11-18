package vg.identity.frontend.vaadin.ui;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.select.Select;
import java.util.Locale;
import vg.identity.frontend.vaadin.service.LocalizationService;

/**
 * Language selector bound to the {@link LocalizationService}. Switching the value updates the
 * current locale and reloads the page so all translations are re-rendered.
 */
public class LocalePicker extends Select<Locale> {

    private final transient LocalizationService localization;

    public LocalePicker(LocalizationService localization) {
        this(localization, false);
    }

    public static LocalePicker compact(LocalizationService localization) {
        return new LocalePicker(localization, true);
    }

    private LocalePicker(LocalizationService localization, boolean compact) {
        this.localization = localization;

        addClassName("locale-picker");
        if (compact) addClassName("locale-picker-compact");
        else setLabel(localization.i18n("Language"));
        setAriaLabel(localization.i18n("Language"));
        setItems(localization.getProvidedLocales());
        setItemLabelGenerator(locale -> localization.i18n(
                (compact ? "locale.short." : "locale.") + locale.toLanguageTag()));
        setValue(localization.getCurrentLocale());
        addValueChangeListener(event -> {
            if (event.isFromClient() && null != event.getValue()) {
                var next = event.getValue();
                setValue(localization.getCurrentLocale());
                Runnable change = () -> {
                    localization.setCurrentLocale(next);
                    UI.getCurrent().getPage().reload();
                };
                var draft = UI.getCurrent().getChildren().filter(DraftDialog.class::isInstance)
                        .map(DraftDialog.class::cast).filter(dialog -> dialog.isOpened() && dialog.isDirty()).findFirst();
                if (draft.isPresent()) draft.get().afterDiscard(change);
                else change.run();
            }
        });
    }

}
