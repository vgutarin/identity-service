package vg.identity.frontend.vaadin.admin;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.clipboard.Clipboard;
import com.vaadin.flow.component.datetimepicker.DateTimePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.Autocomplete;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.binder.ValidationException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.ObjectMapper;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.Dialogs;
import vg.identity.frontend.vaadin.ui.Notifications;
import vg.identity.model.IdentityApiKey;
import vg.identity.model.IdentityApplication;
import vg.identity.model.IdentityWorkspace;
import vg.identity.model.access.Permission;
import vg.identity.model.application.TelegramBot;
import vg.identity.service.AuthorityChecker;
import vg.identity.service.IdentityApiKeyService;
import vg.identity.service.IdentityApplicationService;

@lombok.RequiredArgsConstructor(access = lombok.AccessLevel.PACKAGE)
final class ApplicationDialogs {
    private final IdentityApplicationService applicationService;
    private final IdentityApiKeyService apiKeyService;
    private final AuthorityChecker authorityChecker;
    private final ObjectMapper objectMapper;
    private final LocalizationService localization;
    private final Runnable onSaved;
    private final Runnable onDeleted;
    private final Consumer<IdentityApplication> onCreated;
    private final Consumer<String> failure;

    void openTelegramBotForm(IdentityWorkspace workspace) {
        openBotDialog(localization.i18n("Add Telegram bot"), TelegramBotForm.builder().build(), formBot ->
                applicationService.createTelegramBotApplication(
                        workspace.getUniqueId(),
                        formBot.getName(),
                        TelegramBot.builder()
                                .token(formBot.getBotToken())
                                .build()
                ), true);
    }

    void openEditForm(IdentityApplication application) {
        try {
            if (!authorityChecker.hasAuthority(application.getUniqueId(), Permission.App.UPDATE)) {
                failure.accept(localization.i18n("application.edit.denied"));
                return;
            }
            var current = applicationService.getById(application.getUniqueId());
            var bot = objectMapper.readValue(current.getPayload(), TelegramBot.class);
            var formBot = TelegramBotForm.builder().build();
            formBot.setName(current.getName());
            formBot.setBotToken(bot.token());
            openBotDialog(localization.i18n("Edit Telegram bot"), formBot, form ->
                    applicationService.updateTelegramBotApplication(
                            current.getUniqueId(),
                            current.getVersion(),
                            form.getName(),
                            TelegramBot.builder().token(form.getBotToken()).build()
                    ), false);
        } catch (AccessDeniedException ignored) {
            failure.accept(localization.i18n("application.edit.denied"));
        } catch (RuntimeException ignored) {
            failure.accept(localization.i18n("application.edit.loadError"));
        }
    }

    private void openBotDialog(String title, TelegramBotForm formBot, Function<TelegramBotForm, IdentityApplication> onSave, boolean creating) {
        var dialog = Dialogs.form(title);
        Dialogs.configure(dialog, localization);

        var binder = new Binder<>(TelegramBotForm.class);
        Dialogs.trackValidation(dialog, binder);
        var name = new TextField(localization.i18n("Name"));
        name.setWidthFull();
        name.setRequiredIndicatorVisible(true);

        var botToken = new PasswordField(localization.i18n("Bot token"));
        botToken.setWidthFull();
        botToken.setRequiredIndicatorVisible(true);
        botToken.setHelperText(localization.i18n("Telegram bot token helper"));
        botToken.setRevealButtonVisible(true);
        botToken.setAutocomplete(Autocomplete.OFF);
        botToken.getElement().setProperty("passwordVisible", false);
        // The reveal label is a web-component i18n property without a Flow I18n setter.
        botToken.getElement().setPropertyMap("i18n", Map.of("reveal", localization.i18n("telegram.bot.token.reveal")));

        binder.forField(name)
                .asRequired(localization.i18n("Name is required"))
                .withValidator(value -> !value.isBlank(), localization.i18n("Name is required"))
                .bind(TelegramBotForm::getName, TelegramBotForm::setName);
        binder.forField(botToken)
                .asRequired(localization.i18n("Bot token is required"))
                .withValidator(value -> !value.isBlank(), localization.i18n("Bot token is required"))
                .bind(TelegramBotForm::getBotToken, TelegramBotForm::setBotToken);
        binder.readBean(formBot);

        var form = Dialogs.singleColumnForm(name, botToken);

        var save = new Button(localization.i18n("Save"), event -> saveBot(dialog, binder, formBot, onSave, creating));
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        var cancel = new Button(localization.i18n("Cancel"), event -> Dialogs.cancel(dialog));

        dialog.add(new VerticalLayout(form));
        dialog.getFooter().add(Dialogs.footer(cancel, save));
        dialog.open();
    }

    private void saveBot(Dialog dialog, Binder<TelegramBotForm> binder, TelegramBotForm formBot, Function<TelegramBotForm, IdentityApplication> onSave, boolean creating) {
        try {
            binder.writeBean(formBot);
            var saved = onSave.apply(formBot);
            dialog.close();
            if (creating) onCreated.accept(saved);
            else onSaved.run();
            Notifications.success(localization.i18n("Application saved"));
        } catch (ValidationException ignored) {
            Dialogs.validationError(dialog, localization.i18n("Fix validation errors"));
        } catch (Exception e) {
            Dialogs.error(dialog, localization.i18n(e));
        }
    }

    void confirmDelete(IdentityApplication application) {
        Dialogs.confirmAction(
                localization,
                "Delete application",
                "Delete application confirmation",
                "Delete", application.getName(),
                () -> delete(application)
        );
    }

    private void delete(IdentityApplication application) {
        try {
            applicationService.delete(application.getUniqueId());
            onDeleted.run();
            Notifications.success(localization.i18n("Application deleted"));
        } catch (Exception e) {
            failure.accept(localization.i18n(e));
        }
    }

    void confirmRevokeKey(IdentityApplication application, IdentityApiKey key, Runnable refresh, Consumer<String> failure) {
        Dialogs.confirmAction(
                localization,
                "Revoke API key",
                "Revoke API key confirmation",
                "Revoke", key.label(),
                () -> revokeKey(application, key, refresh, failure)
        );
    }

    private void revokeKey(IdentityApplication application, IdentityApiKey key, Runnable refresh, Consumer<String> failure) {
        try {
            apiKeyService.revokeForApplication(application.getUniqueId(), key.id());
            refresh.run();
            Notifications.success(localization.i18n("API key revoked"));
        } catch (Exception e) {
            failure.accept(localization.i18n("ui.error"));
        }
    }

    void openIssueApiKeyDialog(IdentityApplication application, Runnable refresh) {
        var dialog = Dialogs.form(localization.i18n("Generate API key"));
        Dialogs.configure(dialog, localization);
        var formApiKey = ApiKeyForm.builder().build();
        formApiKey.setExpiresAt(LocalDateTime.now(ZoneOffset.UTC).plusDays(90).truncatedTo(java.time.temporal.ChronoUnit.MINUTES));

        var binder = new Binder<>(ApiKeyForm.class);
        Dialogs.trackValidation(dialog, binder);
        var label = new TextField(localization.i18n("Label"));
        label.setWidthFull();
        label.setRequiredIndicatorVisible(true);

        var expiresAt = new DateTimePicker(localization.i18n("Expires at (UTC)"));
        localization.configureDateTimePicker(expiresAt);
        expiresAt.setWidthFull();
        expiresAt.setRequiredIndicatorVisible(true);

        binder.forField(label)
                .asRequired(localization.i18n("Label is required"))
                .withValidator(value -> !value.isBlank() && value.strip().length() <= IdentityApiKeyService.MAX_LABEL_LENGTH,
                        localization.i18n("Label must be 256 characters or fewer"))
                .bind(ApiKeyForm::getLabel, ApiKeyForm::setLabel);
        binder.forField(expiresAt)
                .asRequired(localization.i18n("Expiry is required"))
                .withValidator(value -> value != null && value.toInstant(ZoneOffset.UTC).isAfter(Instant.now()),
                        localization.i18n("Expiry must be in the future"))
                .bind(ApiKeyForm::getExpiresAt, ApiKeyForm::setExpiresAt);
        binder.readBean(formApiKey);

        var generate = new Button(localization.i18n("Generate"), event -> {
            try {
                binder.writeBean(formApiKey);
                var issued = apiKeyService.issueForApplication(
                        application.getUniqueId(),
                        formApiKey.getLabel(),
                        formApiKey.getExpiresAt().toInstant(ZoneOffset.UTC)
                );
                dialog.close();
                refresh.run();
                showIssuedApiKey(issued.value());
            } catch (ValidationException ignored) {
                Dialogs.validationError(dialog, localization.i18n("Fix validation errors"));
            } catch (Exception e) {
                Dialogs.error(dialog, localization.i18n(e));
            }
        });
        generate.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        var cancel = new Button(localization.i18n("Cancel"), event -> Dialogs.cancel(dialog));

        dialog.add(new VerticalLayout(Dialogs.singleColumnForm(label, expiresAt)));
        dialog.getFooter().add(Dialogs.footer(cancel, generate));
        dialog.open();
    }

    private void showIssuedApiKey(String value) {
        var dialog = Dialogs.inspector(localization.i18n("Copy API key now"));
        Dialogs.configure(dialog, localization);
        var apiKey = new TextArea(localization.i18n("API key"));
        apiKey.setValue(value);
        apiKey.setReadOnly(true);
        apiKey.setWidthFull();
        apiKey.setHelperText(localization.i18n("This key will not be shown again"));

        var copy = new Button(localization.i18n("Copy"));
        Clipboard.onClick(copy).writeText(apiKey,
                ignored -> Notifications.success(localization.i18n("ui.copied")),
                ignored -> Dialogs.error(dialog, localization.i18n("ui.copy.failed")));
        copy.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        var close = new Button(localization.i18n("Close"), event -> dialog.close());

        dialog.add(new VerticalLayout(apiKey));
        dialog.getFooter().add(Dialogs.footer(close, copy));
        dialog.open();
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    private static class TelegramBotForm {
        private String name;
        private String botToken;
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    private static class ApiKeyForm {
        private String label;
        private LocalDateTime expiresAt;
    }
}
