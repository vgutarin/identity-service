package vg.identity.frontend.vaadin.service;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.datetimepicker.DateTimePicker;
import com.vaadin.flow.i18n.I18NProvider;
import com.vaadin.flow.server.VaadinSession;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

/**
 * TODO implement real logic
 * Expectation are
 *  1. Correct handling user timezone
 *  2. Correct date time formatting (??? based on explicit user choice)
 */
@Service
@Slf4j
public class LocalizationService implements I18NProvider {

    private static final Locale DEFAULT_LOCALE = Locale.forLanguageTag("uk-UA");
    private static final List<Locale> PROVIDED_LOCALES = List.of(
            DEFAULT_LOCALE,
            Locale.ENGLISH
    );
    private final MessageSource messageSource;

    public LocalizationService(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    public DateTimePicker newDateTimePicker(String label) {
        var dateTimePicker = new DateTimePicker(i18n(label));
        configureDateTimePicker(dateTimePicker);
        return dateTimePicker;
    }

    /** Localizes the sortable-header accessible names created by the 25.2 Flow connector. */
    public void configureGrid(com.vaadin.flow.component.grid.Grid<?> grid) {
        grid.addAttachListener(event -> grid.getElement().executeJs("""
                if (this.identitySorterLabels) this.identitySorterLabels.disconnect();
                const update = () => this.querySelectorAll('vaadin-grid-sorter').forEach(sorter => {
                    sorter.setAttribute('aria-label', $0 + ' ' + sorter.textContent.trim());
                });
                this.identitySorterLabels = new MutationObserver(update);
                this.identitySorterLabels.observe(this, {childList: true, subtree: true, characterData: true});
                update();
                """, i18n("ui.sortBy")));
    }

    public void configureDateTimePicker(DateTimePicker picker) {
        var locale = currentLocale();
        picker.setLocale(locale);
        picker.setAutoOpen(false);
        var fieldI18n = picker.getI18n() == null ? new DateTimePicker.DateTimePickerI18n() : picker.getI18n();
        picker.setI18n(fieldI18n
                .setDateLabel(i18n("ui.dateTime.date"))
                .setTimeLabel(i18n("ui.dateTime.time"))
                .setBadInputErrorMessage(i18n("ui.dateTime.invalid"))
                .setIncompleteInputErrorMessage(i18n("ui.dateTime.incomplete"))
                .setRequiredErrorMessage(i18n("ui.dateTime.required")));
        var symbols = java.text.DateFormatSymbols.getInstance(locale);
        picker.setDatePickerI18n(new com.vaadin.flow.component.datepicker.DatePicker.DatePickerI18n()
                .setMonthNames(java.util.Arrays.stream(java.time.Month.values())
                        .map(month -> month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, locale)).toList())
                .setWeekdays(java.util.Arrays.asList(symbols.getWeekdays()).subList(1, 8))
                .setWeekdaysShort(java.util.Arrays.asList(symbols.getShortWeekdays()).subList(1, 8))
                .setFirstDayOfWeek(java.time.temporal.WeekFields.of(locale).getFirstDayOfWeek().getValue() % 7)
                .setToday(i18n("ui.today"))
                .setCancel(i18n("Cancel")));
    }

    public void setValue(DateTimePicker dateTimePicker, Instant value) {
        dateTimePicker.setValue(toLocalDateTime(value));
    }

    public Instant getInstant(DateTimePicker dateTimePicker) {
        return dateTimePicker
                .getOptionalValue()
                .map(v -> v.toInstant(ZoneOffset.UTC))
                .orElse(null);
    }

    public String formatDateTime(Instant instant) {
        if (instant == null) {
            return "";
        }

        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                .withLocale(currentLocale())
                .withZone(ZoneId.systemDefault())
                .format(instant);
    }

    private LocalDateTime toLocalDateTime(Instant instant) {
        //TODO implement real logic
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    public String i18n(Exception e) {
        var key = toKey(e);
        if (key != null) {
            var result = i18n(key);
            if (!key.equals(result)) {
                return result;
            }
        }

        log.warn("Cannot find localized feedback for exception type {}", e == null ? "none" : e.getClass().getSimpleName());
        return i18n("unknown.error");
    }

    public String i18n(String key) {
        return getTranslation(key, currentLocale());
    }

    public String i18n(String key, Object... parameters) {
        return getTranslation(key, currentLocale(), parameters);
    }

    public Locale getCurrentLocale() {
        return currentLocale();
    }

    public void setCurrentLocale(Locale locale) {
        var normalizedLocale = normalizeLocale(locale);
        var session = VaadinSession.getCurrent();
        if (null != session) {
            session.setAttribute(Locale.class, normalizedLocale);
        }

        var ui = UI.getCurrent();
        if (null != ui) {
            ui.setLocale(normalizedLocale);
        }
    }

    @Override
    public List<Locale> getProvidedLocales() {
        return PROVIDED_LOCALES;
    }

    @Override
    public String getTranslation(String key, Locale locale, Object... params) {
        if (null == key) {
            return null;
        }
        return messageSource.getMessage(key, params, key, normalizeLocale(locale));
    }

    private Locale currentLocale() {
        // Ukrainian is the default language: fall back to it unless the user has explicitly chosen a
        // language for this session (stored by setCurrentLocale), rather than following the browser locale.
        var session = VaadinSession.getCurrent();
        if (null != session) {
            var sessionLocale = session.getAttribute(Locale.class);
            if (null != sessionLocale) {
                return sessionLocale;
            }
        }

        return DEFAULT_LOCALE;
    }

    private Locale normalizeLocale(Locale locale) {
        if (null == locale) {
            return DEFAULT_LOCALE;
        }
        return locale;
    }


    private String toKey(Exception e) {
        if (null == e) {
            return null;
        }

        if (e instanceof OptimisticLockingFailureException) {
            return "exception.optimisticLocking";
        }

        return e.getMessage();
    }

}
