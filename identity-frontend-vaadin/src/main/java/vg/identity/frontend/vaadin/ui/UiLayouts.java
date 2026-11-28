package vg.identity.frontend.vaadin.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import vg.identity.frontend.vaadin.service.LocalizationService;

public final class UiLayouts {
    private UiLayouts() { }

    public static void page(VerticalLayout view) {
        view.setWidthFull();
        view.setMinHeight("100%");
        view.setPadding(false);
        view.setSpacing(false);
        view.addClassName("ui-page");
    }

    public static Div panel(Component... components) {
        var panel = new Div(components);
        panel.addClassNames("ui-panel", "aura-surface-solid");
        return panel;
    }

    public static Div detailSummary(VaadinIcon symbol, H2 name, Component... metadata) {
        var title = new Div(decorativeIcon(symbol), name);
        title.addClassName("ui-summary-title");
        name.addClassName("entity-title");
        var summary = panel(title);
        summary.addClassName("ui-detail-summary");
        summary.add(metadata);
        summary.setVisible(false);
        return summary;
    }

    public static void collection(VerticalLayout panel, Grid<?> grid) {
        panel.setWidthFull();
        panel.setPadding(false);
        panel.setSpacing(false);
        panel.addClassNames("ui-collection", "ui-panel", "aura-surface-solid");
        collectionGrid(grid);
    }

    public static Div collectionPanel(Grid<?> grid, Component... controls) {
        collectionGrid(grid);
        var panel = panel(controls);
        panel.addClassName("ui-collection");
        panel.add(grid);
        return panel;
    }

    private static void collectionGrid(Grid<?> grid) {
        grid.setWidthFull();
        grid.addClassName("ui-collection-grid");
    }

    public static Div publicTask(VerticalLayout view, LocalizationService localization, Component... components) {
        view.addClassName("public-view");
        view.setWidthFull();
        view.setMinHeight("100dvh");
        view.setPadding(false);
        view.setSpacing(false);
        view.setAlignItems(FlexComponent.Alignment.CENTER);
        view.setJustifyContentMode(FlexComponent.JustifyContentMode.CENTER);
        var header = new Div(new UiBrand(localization.i18n("project.name")), LocalePicker.compact(localization));
        header.addClassName("ui-task-header");
        var panel = panel(header);
        panel.addClassName("ui-public-task");
        panel.add(components);
        view.add(panel);
        return panel;
    }

    public static void guidance(VerticalLayout view, VaadinIcon symbol, String text) {
        page(view);
        var panel = panel(decorativeIcon(symbol), new Paragraph(text));
        panel.addClassName("ui-guidance");
        view.add(panel);
    }

    public static Span status(String text, boolean positive) {
        var status = new Span(text);
        status.addClassName("ui-status");
        if (positive) status.addClassName("ui-status-positive");
        return status;
    }

    private static Component decorativeIcon(VaadinIcon symbol) {
        var icon = symbol.create();
        icon.getElement().setAttribute("aria-hidden", "true");
        return icon;
    }
}
