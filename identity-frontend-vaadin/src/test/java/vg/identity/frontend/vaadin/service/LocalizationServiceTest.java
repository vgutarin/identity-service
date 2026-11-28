package vg.identity.frontend.vaadin.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.dao.OptimisticLockingFailureException;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.datetimepicker.DateTimePicker;
import com.vaadin.flow.data.binder.ValueContext;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class LocalizationServiceTest {

    // Ukrainian is the default language, so translations resolve against it when no session locale is set.
    private static final Locale DEFAULT_LOCALE = Locale.forLanguageTag("uk-UA");

    private LocalizationService service;

    @BeforeEach
    void setUp() {
        var messageSource = new StaticMessageSource();
        messageSource.addMessage("exception.telegram.botToken.required", DEFAULT_LOCALE, "Telegram bot token is required.");
        messageSource.addMessage("exception.optimisticLocking", DEFAULT_LOCALE, "Cannot save changes. Refresh the page.");
        messageSource.addMessage("unknown.error", DEFAULT_LOCALE, "Unknown error.");
        messageSource.addMessage("ui.dateTime.date", DEFAULT_LOCALE, "Date suffix");
        messageSource.addMessage("ui.dateTime.time", DEFAULT_LOCALE, "Time suffix");
        messageSource.addMessage("ui.dateTime.invalid", DEFAULT_LOCALE, "Invalid date or time");
        messageSource.addMessage("ui.dateTime.incomplete", DEFAULT_LOCALE, "Missing date or time");
        messageSource.addMessage("ui.dateTime.required", DEFAULT_LOCALE, "Date and time required");

        service = new LocalizationService(messageSource);
    }

    @Test
    void i18n_whenExceptionMessageIsTranslationKey_returnsTranslation() {
        assertThat(service.i18n(new IllegalArgumentException("exception.telegram.botToken.required")))
                .isEqualTo("Telegram bot token is required.");
    }

    @Test
    void i18n_whenExceptionIsOptimisticLockingFailure_returnsOptimisticLockingTranslation() {
        assertThat(service.i18n(new OptimisticLockingFailureException("low-level optimistic locking message")))
                .isEqualTo("Cannot save changes. Refresh the page.");
    }

    @Test
    void i18n_whenExceptionMessageIsUnknown_returnsUnknownTranslation() {
        assertThat(service.i18n(new IllegalArgumentException("Unknown message")))
                .isEqualTo("Unknown error.");
    }

    @Test
    void localizeDateTimePicker_whenLocaleChanges_updatesNamesAndFeedbackAndPreservesConstraintsAndValue() {
        var value = LocalDateTime.of(2027, 1, 2, 12, 30);
        var picker = new DateTimePicker(value);
        picker.setMin(value.minusDays(1));
        picker.setMax(value.plusDays(1));
        picker.setI18n(new DateTimePicker.DateTimePickerI18n().setMinErrorMessage("Too early"));

        service.configureDateTimePicker(picker);

        assertThat(picker.getI18n().getDateLabel()).isEqualTo("Date suffix");
        assertThat(picker.getI18n().getTimeLabel()).isEqualTo("Time suffix");
        assertThat(picker.getI18n().getBadInputErrorMessage()).isEqualTo("Invalid date or time");
        assertThat(picker.getI18n().getMinErrorMessage()).isEqualTo("Too early");
        assertThat(picker.isAutoOpen()).isFalse();
        assertThat(picker.getValue()).isEqualTo(value);
        assertThat(picker.getMin()).isEqualTo(value.minusDays(1));
        assertThat(picker.getMax()).isEqualTo(value.plusDays(1));
    }

    @Test
    void validateDateTimePicker_whenValueIsMissingOrIncomplete_explainsErrorsAndAcceptsCorrection() {
        var picker = service.newDateTimePicker("Date and time");
        picker.setRequiredIndicatorVisible(true);
        assertThat(picker.getDefaultValidator().apply(null, null).getErrorMessage())
                .isEqualTo("Date and time required");
        var date = picker.getChildren().filter(DatePicker.class::isInstance)
                .map(DatePicker.class::cast).findFirst().orElseThrow();
        date.setValue(LocalDate.of(2027, 1, 2));
        assertThat(picker.getDefaultValidator().apply(null, new ValueContext()).getErrorMessage())
                .isEqualTo("Missing date or time");

        picker.setValue(LocalDateTime.of(2027, 1, 2, 12, 30));

        assertThat(picker.getDefaultValidator().apply(picker.getValue(), new ValueContext()).isError()).isFalse();
    }
}
