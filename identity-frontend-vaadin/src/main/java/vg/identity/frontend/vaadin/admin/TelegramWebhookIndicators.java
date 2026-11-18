package vg.identity.frontend.vaadin.admin;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import vg.identity.frontend.vaadin.service.LocalizationService;
import vg.identity.frontend.vaadin.service.TelegramWebhookUiTasks;
import vg.identity.frontend.vaadin.ui.Dialogs;
import vg.identity.frontend.vaadin.ui.Notifications;
import vg.identity.model.IdentityApplication;
import vg.identity.model.application.TelegramWebhookState;
import vg.identity.model.application.TelegramWebhookStatus;
import vg.identity.service.IdentityApplicationService;
import vg.identity.service.TelegramUriBuilder;
import vg.unique.id.model.UniqueId;

/** UI-owned cache and lifecycle; background submissions carry only IDs, versions, and desired states. */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class TelegramWebhookIndicators {
    private static final int POLL_INTERVAL_MS = 1000;
    private final IdentityApplicationService applicationService;
    private final TelegramWebhookUiTasks tasks;
    private final LocalizationService localization;
    private final Runnable onChange;
    private final Consumer<List<IdentityApplication>> onApplicationsReloaded;
    private final AtomicLong generation = new AtomicLong();
    private final AtomicLong inspectionGeneration = new AtomicLong();
    private final Map<UniqueId, Display> displays = new HashMap<>();
    private List<IdentityApplication> applications = List.of();
    private long operation;
    private boolean inspecting;
    private int pendingToggles;
    private UI pollingUi;
    private int previousPollInterval;
    private boolean changedPollInterval;

    void reset(List<IdentityApplication> applications) {
        this.applications = List.copyOf(applications);
        invalidate();
    }

    void reconcile(List<IdentityApplication> updated) {
        inspectionGeneration.incrementAndGet();
        inspecting = false;
        var retained = new HashMap<UniqueId, Display>();
        for (var application : updated) {
            var display = displays.get(application.getUniqueId());
            if (display != null && display.status() != null
                    && display.status().applicationVersion() == application.getVersion()) {
                retained.put(application.getUniqueId(), display);
            }
        }
        applications = List.copyOf(updated);
        displays.clear();
        displays.putAll(retained);
        finish();
    }

    void invalidate() {
        generation.incrementAndGet();
        inspectionGeneration.incrementAndGet();
        pendingToggles = 0;
        inspecting = false;
        displays.clear();
        restorePolling();
        onChange.run();
    }

    boolean isPending() {
        return inspecting || pendingToggles > 0;
    }

    void refresh(UI ui) {
        if (isPending()) {
            return;
        }
        var currentInspection = inspectionGeneration.incrementAndGet();
        var ids = applications.stream().filter(this::isTelegram).map(IdentityApplication::getUniqueId).toList();
        displays.clear();
        for (var id : ids) {
            displays.put(id, Display.builder().phase(Phase.LOADING).operation(++operation).build());
        }
        if (ids.isEmpty()) {
            onChange.run();
            return;
        }
        inspecting = true;
        begin(ui);
        var publish = ui.accessLater((Result result) -> {
            var current = displays.get(result.applicationId());
            if (inspectionGeneration.get() == currentInspection && current != null
                    && current.operation() == result.display().operation()) {
                displays.put(result.applicationId(), result.display());
                onChange.run();
            }
        }, () -> { });
        var finish = ui.accessLater(() -> finishInspection(currentInspection), () -> { });
        // The worker does not access the UI-owned map or application models.
        var operations = ids.stream().map(id -> Query.builder().applicationId(id)
                .operation(displays.get(id).operation()).build()).toList();
        try {
            tasks.execute(() -> {
                try {
                    for (var query : operations) {
                        if (inspectionGeneration.get() != currentInspection) {
                            break;
                        }
                        Display display;
                        try {
                            display = Display.builder().phase(Phase.READY).operation(query.operation())
                                    .status(java.util.Objects.requireNonNull(applicationService.getTelegramWebhookStatus(query.applicationId()))).build();
                        } catch (Exception ignored) {
                            display = Display.builder().phase(Phase.UNKNOWN).operation(query.operation()).build();
                        }
                        publish.accept(Result.builder().applicationId(query.applicationId()).display(display).build());
                    }
                } finally {
                    finish.run();
                }
            });
        } catch (RejectedExecutionException ignored) {
            displays.replaceAll((id, display) -> display.toBuilder().phase(Phase.UNKNOWN).build());
            finishInspection(currentInspection);
            Notifications.error(localization.i18n("telegram.webhook.query.failed"));
        }
    }

    Button indicator(IdentityApplication application) {
        var button = new Button();
        button.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        button.setEnabled(false);
        button.getElement().setAttribute("data-webhook-application", application.getUniqueId().toString());
        if (!isTelegram(application)) {
            button.setText(localization.i18n("telegram.webhook.notApplicable"));
            return button;
        }
        var display = displays.get(application.getUniqueId());
        if (display == null || display.phase() == Phase.UNKNOWN) {
            button.setText(localization.i18n("telegram.webhook.unknown"));
            button.setTooltipText(localization.i18n("telegram.webhook.query.failed"));
        } else if (display.phase() == Phase.LOADING || display.phase() == Phase.UPDATING) {
            button.setText(localization.i18n(display.phase() == Phase.LOADING
                    ? "telegram.webhook.loading" : "telegram.webhook.updating"));
        } else {
            var status = display.status();
            var enabled = status.state() != TelegramWebhookState.NO;
            var key = switch (status.state()) {
                case YES -> "telegram.webhook.yes";
                case NO -> "telegram.webhook.no";
                case YES_BUT_URI_INCORRECT -> "telegram.webhook.incorrect";
            };
            button.setText(localization.i18n(key));
            button.getStyle().set("color", switch (status.state()) {
                case YES -> "var(--aura-green-text)";
                case NO -> "var(--vaadin-text-color-secondary, gray)";
                // The neutral text mix keeps warning text readable on hovered grid rows as well.
                case YES_BUT_URI_INCORRECT -> "color-mix(in srgb, var(--aura-orange-text) 80%, var(--vaadin-text-color))";
            });
            if (!status.toggleAllowed()) {
                button.setTooltipText(localization.i18n("telegram.webhook.readOnly"));
                button.setAriaLabel(localization.i18n("telegram.webhook.statusLabel", button.getText(), application.getName()));
                return button;
            }
            var action = localization.i18n(enabled ? "telegram.webhook.remove" : "telegram.webhook.register");
            button.setEnabled(true);
            button.setTooltipText(action);
            button.setAriaLabel(localization.i18n("telegram.webhook.actionLabel", button.getText(), application.getName(), action));
            var expectedOperation = display.operation();
            boolean[] confirming = {false};
            button.addClickListener(event -> button.getUI().ifPresent(ui -> {
                if (confirming[0]) return;
                Runnable change = () -> toggle(ui, application.getUniqueId(), status.applicationVersion(), expectedOperation, !enabled);
                if (enabled) {
                    confirming[0] = true;
                    Dialogs.confirm(localization, "ui.webhook.remove.title", "ui.webhook.remove.message",
                            "Remove", application.getName(), () -> { confirming[0] = false; change.run(); },
                            () -> confirming[0] = false);
                } else {
                    change.run();
                }
            }));
        }
        return button;
    }

    private void toggle(UI ui, UniqueId id, int expectedVersion, long expectedOperation, boolean enabled) {
        var display = displays.get(id);
        if (display == null || display.phase() != Phase.READY || !display.status().toggleAllowed()
                || display.operation() != expectedOperation) {
            return;
        }
        var currentGeneration = generation.get();
        var currentOperation = ++operation;
        displays.put(id, display.toBuilder().phase(Phase.UPDATING).operation(currentOperation).build());
        pendingToggles++;
        begin(ui);
        var complete = ui.accessLater((ToggleResult result) -> {
            if (generation.get() != currentGeneration) {
                return;
            }
            var current = displays.get(id);
            if (current != null && current.operation() == currentOperation) {
                displays.put(id, result.display());
                if (result.application() != null) {
                    applications = applications.stream()
                            .map(application -> application.getUniqueId().equals(id) ? result.application() : application)
                            .toList();
                    onApplicationsReloaded.accept(applications);
                }
            }
            if (result.display().phase() == Phase.READY) {
                Notifications.success(localization.i18n("telegram.webhook.changed"));
            } else {
                Notifications.error(localization.i18n("telegram.webhook.change.failed"));
            }
            pendingToggles--;
            finish();
        }, () -> { });
        try {
            tasks.execute(() -> {
                if (generation.get() != currentGeneration) {
                    return;
                }
                ToggleResult result;
                try {
                    var status = applicationService.setTelegramWebhookEnabled(id, expectedVersion, enabled);
                    var reloaded = status.applicationVersion() != expectedVersion ? applicationService.getById(id) : null;
                    result = ToggleResult.builder().application(reloaded)
                            .display(Display.builder().phase(Phase.READY).operation(currentOperation).status(status).build())
                            .build();
                } catch (Exception ignored) {
                    result = failedToggle(currentOperation);
                }
                complete.accept(result);
            });
        } catch (RejectedExecutionException ignored) {
            complete.accept(failedToggle(currentOperation));
        }
    }

    private ToggleResult failedToggle(long currentOperation) {
        return ToggleResult.builder()
                .display(Display.builder().phase(Phase.UNKNOWN).operation(currentOperation).build()).build();
    }

    private void begin(UI ui) {
        if (pollingUi == null) {
            pollingUi = ui;
            previousPollInterval = ui.getPollInterval();
            changedPollInterval = previousPollInterval < 0 || previousPollInterval > POLL_INTERVAL_MS;
            if (changedPollInterval) {
                ui.setPollInterval(POLL_INTERVAL_MS);
            }
        }
        onChange.run();
    }

    private void finishInspection(long currentInspection) {
        if (inspectionGeneration.get() != currentInspection) {
            return;
        }
        inspecting = false;
        finish();
    }

    private void finish() {
        if (!isPending()) {
            restorePolling();
        }
        onChange.run();
    }

    private void restorePolling() {
        if (pollingUi != null && changedPollInterval && pollingUi.getPollInterval() == POLL_INTERVAL_MS) {
            pollingUi.setPollInterval(previousPollInterval);
        }
        pollingUi = null;
        changedPollInterval = false;
    }

    private boolean isTelegram(IdentityApplication application) {
        return TelegramUriBuilder.isBotUri(application.getUri());
    }

    private enum Phase { LOADING, UPDATING, UNKNOWN, READY }

    @Builder(toBuilder = true)
    private record Display(Phase phase, long operation, TelegramWebhookStatus status) { }

    @Builder
    private record Query(UniqueId applicationId, long operation) { }

    @Builder
    private record Result(UniqueId applicationId, Display display) { }

    @Builder
    private record ToggleResult(Display display, IdentityApplication application) { }
}
