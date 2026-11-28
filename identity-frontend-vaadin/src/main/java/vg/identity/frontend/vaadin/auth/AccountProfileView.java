package vg.identity.frontend.vaadin.auth;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.clipboard.Clipboard;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.DescriptionList;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.util.StringUtils;
import vg.identity.frontend.vaadin.MainView;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.ui.Dialogs;
import vg.identity.frontend.vaadin.ui.UiActions;
import vg.identity.frontend.vaadin.ui.UiFeedback;
import vg.identity.service.IdentityAccountService;

@PermitAll
@PageTitle("profile.title")
@Route(value = "profile", layout = MainView.class)
public class AccountProfileView extends VerticalLayout implements BeforeEnterObserver {
    private final transient IdentityAccountService accounts;
    private final LocalizationService localization;
    private final UiFeedback feedback = new UiFeedback();
    private final Div identity = new Div();
    private final Div details = new Div();
    private final Div result = new Div();
    private final Button linkTelegram;
    private final Dialog confirmation;
    private final UiFeedback confirmationFeedback = new UiFeedback();
    private final PasswordField password;
    private final Button generate;
    private boolean submitting;

    public AccountProfileView(IdentityAccountService accounts, LocalizationService localization) {
        this.accounts = accounts;
        this.localization = localization;
        addClassName("account-profile");
        setWidthFull();
        setPadding(false);
        setSpacing(false);
        identity.addClassName("profile-identity");
        details.addClassName("profile-cards");
        result.addClassName("profile-link-result");
        result.getElement().setAttribute("role", "region");
        result.getElement().setAttribute("aria-label", text("linkResult"));
        result.setVisible(false);

        linkTelegram = new Button(text("link"), event -> openConfirmation());
        linkTelegram.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        linkTelegram.setVisible(false);
        confirmation = Dialogs.inspector(text("confirmTitle"), linkTelegram);
        confirmation.setWidth("min(560px, 92vw)");
        password = new PasswordField(text("currentPassword"));
        password.setWidthFull();
        password.setRequiredIndicatorVisible(true);
        password.getElement().setAttribute("autocomplete", "current-password");
        password.getElement().setPropertyMap("i18n", java.util.Map.of("reveal", localization.i18n("ui.password.reveal")));
        password.addValueChangeListener(event -> {
            if (event.isFromClient() && !event.getValue().isBlank()) password.setInvalid(false);
        });
        generate = new Button(text("generate"), event -> generateLink());
        generate.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        generate.setDisableOnClick(true);
        var cancel = new Button(localization.i18n("Cancel"), event -> confirmation.close());
        confirmation.add(password, confirmationFeedback);
        confirmation.getFooter().add(Dialogs.footer(cancel, generate));
        confirmation.addOpenedChangeListener(event -> {
            if (!event.isOpened()) {
                password.clear();
            }
        });
        addDetachListener(event -> {
            confirmation.close();
            clearLink();
        });
        var toolbar = UiActions.toolbar(UiActions.refresh(localization, this::refresh));
        toolbar.setWidth(null);
        var overview = new Div(identity, toolbar);
        overview.addClassName("profile-overview");
        add(overview, feedback, details);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        refresh();
    }

    private void refresh() {
        clearLink();
        feedback.clear();
        identity.removeAll();
        identity.setVisible(false);
        details.removeAll();
        linkTelegram.setVisible(false);
        try {
            render(accounts.readProfile());
        } catch (AccessDeniedException denied) {
            feedback.error(localization.i18n("ui.denied"));
        } catch (RuntimeException failure) {
            feedback.error(localization.i18n("ui.error"));
        }
    }

    private void render(IdentityAccountService.Profile profile) {
        var name = StringUtils.hasText(profile.displayName()) ? profile.displayName().strip() : profile.username();
        var avatar = new Span(Character.toString(Character.toUpperCase(name.codePointAt(0))));
        avatar.addClassName("profile-avatar");
        avatar.getElement().setAttribute("aria-hidden", "true");
        var heading = new H2(name);
        heading.getElement().setAttribute("dir", "auto");
        var summary = new Div(heading, new Paragraph(localization.i18n("profile.username", profile.username())));
        summary.addClassName("profile-identity-text");
        identity.add(avatar, summary);
        identity.setVisible(true);

        var emailCard = card("emails", VaadinIcon.ENVELOPE_O);
        if (profile.emails().isEmpty()) {
            emailCard.add(new Paragraph(text("noEmails")));
        } else {
            var emails = new UnorderedList();
            emails.addClassName("profile-email-list");
            emails.getElement().setAttribute("role", "list");
            for (var email : profile.emails()) {
                var address = new Span(email.address());
                address.addClassName("profile-email-address");
                address.getElement().setAttribute("dir", "auto");
                emails.add(new ListItem(address, status(email.verified() ? "verified" : "unverified", email.verified())));
            }
            emailCard.add(emails);
        }

        var telegramCard = card("telegram", VaadinIcon.PAPERPLANE_O);
        var linked = profile.telegramStatus() == IdentityAccountService.TelegramStatus.LINKED;
        telegramCard.add(status(linked ? "linked" : "notLinked", linked));
        switch (profile.telegramStatus()) {
            case LINKED -> profile.telegramAccounts().forEach(account -> telegramCard.add(telegramDetails(account)));
            case VERIFY_EMAIL -> telegramCard.add(new Paragraph(text("verifyEmail")));
            case PASSWORD_REQUIRED -> telegramCard.add(new Paragraph(text("passwordNeeded")));
            case BOT_UNAVAILABLE -> telegramCard.add(new Paragraph(text("botUnavailable")));
            case AVAILABLE -> { }
        }
        linkTelegram.setVisible(profile.telegramStatus() == IdentityAccountService.TelegramStatus.AVAILABLE);
        telegramCard.add(linkTelegram, result);
        details.add(emailCard, telegramCard);
    }

    private Div card(String label, VaadinIcon icon) {
        var symbol = icon.create();
        symbol.getElement().setAttribute("aria-hidden", "true");
        var heading = new H2(text(label));
        heading.addComponentAsFirst(symbol);
        var card = new Div(heading);
        card.addClassNames("profile-card", "aura-surface-solid");
        return card;
    }

    private Span status(String label, boolean positive) {
        var status = new Span(text(label));
        status.addClassName("profile-status");
        if (positive) status.addClassName("profile-status-positive");
        return status;
    }

    private DescriptionList telegramDetails(IdentityAccountService.TelegramAccount account) {
        var fields = new DescriptionList();
        fields.addClassName("profile-fields");
        addField(fields, "telegramName", account.displayName());
        addField(fields, "telegramUsername", StringUtils.hasText(account.username()) ? "@" + account.username() : null);
        addField(fields, "telegramId", account.id());
        addField(fields, "telegramPhone", account.sharedPhoneNumber());
        if (account.verifiedAt() != null) {
            addField(fields, "telegramVerifiedAt", localization.formatDateTime(account.verifiedAt()));
        }
        return fields;
    }

    private void addField(DescriptionList fields, String label, String value) {
        if (StringUtils.hasText(value)) {
            var data = new DescriptionList.Description(value);
            data.getElement().setAttribute("dir", "auto");
            fields.add(new Div(new DescriptionList.Term(text(label)), data));
        }
    }

    private void openConfirmation() {
        password.clear();
        password.setInvalid(false);
        confirmationFeedback.clear();
        confirmation.open();
    }

    private void generateLink() {
        if (submitting || !confirmation.isOpened()) {
            return;
        }
        submitting = true;
        confirmationFeedback.clear();
        password.setInvalid(false);
        var currentPassword = password.getValue();
        password.clear();
        try {
            if (currentPassword.isBlank()) {
                passwordError("emptyPassword");
                return;
            }
            var request = accounts.requestTelegramBinding(currentPassword);
            switch (request.outcome()) {
                case ISSUED -> {
                    confirmation.close();
                    showLink(request);
                }
                case INCORRECT_PASSWORD -> passwordError("incorrectPassword");
                case THROTTLED -> confirmationFeedback.error(text("throttled"));
                case UNAVAILABLE -> {
                    confirmation.close();
                    refresh();
                    if (!feedback.isVisible()) feedback.error(text("linkUnavailable"));
                }
            }
        } catch (AccessDeniedException denied) {
            confirmation.close();
            refresh();
            feedback.error(localization.i18n("ui.denied"));
        } catch (RuntimeException failure) {
            confirmationFeedback.error(localization.i18n("ui.error"));
        } finally {
            submitting = false;
            generate.setEnabled(true);
        }
    }

    private void passwordError(String key) {
        password.setErrorMessage(text(key));
        password.setInvalid(true);
        password.focus();
    }

    private void showLink(IdentityAccountService.BindingResult request) {
        clearLink();
        var url = request.uri().toString();
        var open = new Anchor(url, text("openTelegram"));
        open.setTarget("_blank");
        open.getElement().setAttribute("rel", "noopener noreferrer");
        var copy = new Button(text("copyLink"));
        var copyFeedback = new Paragraph();
        copyFeedback.getElement().setAttribute("role", "status");
        Clipboard.onClick(copy).writeText(url,
                ignored -> copyFeedback.setText(localization.i18n("ui.copied")),
                ignored -> copyFeedback.setText(text("copyFailed")));
        var expiry = new Paragraph(localization.i18n("profile.linkExpires", localization.formatDateTime(request.expiresAt())));
        expiry.getElement().setAttribute("role", "status");
        open.addClassName("profile-open-telegram");
        var actions = UiActions.toolbar(open, copy);
        actions.setJustifyContentMode(FlexComponent.JustifyContentMode.START);
        result.add(new H3(text("linkResult")), expiry, new Paragraph(text("linkGuidance")), actions, copyFeedback);
        result.setVisible(true);
    }

    private void clearLink() {
        result.removeAll();
        result.setVisible(false);
    }

    private String text(String key) {
        return localization.i18n("profile." + key);
    }
}
