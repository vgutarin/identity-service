package vg.identity.frontend.vaadin.ui;

import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import java.time.Instant;
import vg.identity.frontend.vaadin.service.LocalizationService;

/** Compact, localized detail metadata shared by workspace and application pages. */
public final class EntityTimestamps extends HorizontalLayout {
    private final transient LocalizationService localization;
    private final Span created = new Span();
    private final Span updated = new Span();

    public EntityTimestamps(LocalizationService localization) {
        this.localization = localization;
        addClassNames("entity-metadata", "entity-timestamps");
        setWidthFull();
        setWrap(true);
        add(created, updated);
        clear();
    }

    public void setTimestamps(Instant createdAt, Instant updatedAt) {
        created.setText(localization.i18n("Created") + ": " + localization.formatDateTime(createdAt));
        updated.setText(localization.i18n("Updated") + ": " + localization.formatDateTime(updatedAt));
        setVisible(true);
    }

    public void clear() {
        created.setText("");
        updated.setText("");
        setVisible(false);
    }
}
