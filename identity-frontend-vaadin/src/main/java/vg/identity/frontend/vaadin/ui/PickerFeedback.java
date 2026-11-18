package vg.identity.frontend.vaadin.ui;

import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Span;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/** Inline outcomes for the app's in-memory, label-filtered pickers; selection stays with Vaadin. */
public final class PickerFeedback<T> {
    private final ComboBox<T> picker;
    private final String emptyMessage;
    private final String noMatchesMessage;
    private final Span status = new Span();
    private List<T> items = List.of();

    public PickerFeedback(ComboBox<T> picker, String emptyMessage, String noMatchesMessage) {
        this.picker = picker;
        this.emptyMessage = emptyMessage;
        this.noMatchesMessage = noMatchesMessage;
        status.getElement().setAttribute("role", "status");
        status.addClassName("picker-feedback");
        picker.getElement().addPropertyChangeListener("filter", "filter-changed", event -> update());
        picker.getElement().addPropertyChangeListener("opened", "opened-changed", event -> update());
        picker.addValueChangeListener(event -> update());
    }

    public void setItems(Collection<T> available) {
        items = List.copyOf(available);
        picker.setItems(items);
        update();
    }

    private void update() {
        var filter = picker.getElement().getProperty("filter", "").toLowerCase(Locale.ROOT);
        var message = "";
        if (picker.isEnabled()) {
            if (items.isEmpty()) {
                message = emptyMessage;
            } else if (picker.isOpened() && !filter.isEmpty() && items.stream().noneMatch(item ->
                    picker.getItemLabelGenerator().apply(item).toLowerCase(Locale.ROOT).contains(filter))) {
                message = noMatchesMessage;
            }
        }
        status.setText(message);
        picker.setHelperComponent(message.isEmpty() ? null : status);
    }
}
