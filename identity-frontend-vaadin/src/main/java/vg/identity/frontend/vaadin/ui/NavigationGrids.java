package vg.identity.frontend.vaadin.ui;

import com.vaadin.flow.component.grid.Grid;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Whole-row navigation; the grid's native connector keeps embedded controls independent. */
public final class NavigationGrids {
    private NavigationGrids() { }

    public static <T> void configure(Grid<T> grid, Predicate<T> permitted, Consumer<T> open) {
        grid.setSelectionMode(Grid.SelectionMode.NONE);
        grid.addClassName("navigation-grid");
        grid.setPartNameGenerator(item -> permitted.test(item) ? "navigation-row" : null);
        grid.addItemClickListener(event -> {
            if (event.getButton() != 0 || event.isCtrlKey() || event.isMetaKey()
                    || event.isAltKey() || event.isShiftKey()) {
                return;
            }
            if (permitted.test(event.getItem())) open.accept(event.getItem());
        });
        grid.addAttachListener(event -> grid.getElement().executeJs(
                """
                if (!this.__navigationKeysBound) {
                    this.__navigationKeysBound = true;
                    this.addEventListener('item-click', e => {
                        if (window.getSelection()?.toString()) e.stopImmediatePropagation();
                    }, {capture: true});
                    this.addEventListener('keydown', e => {
                        if (e.key !== 'Enter' || e.repeat || e.ctrlKey || e.metaKey || e.altKey || e.shiftKey) return;
                        const path = e.composedPath();
                        const cell = path.find(node => node.localName === 'td');
                        if (!cell?.part.contains('navigation-row') || this.getEventContext(e).section !== 'body') return;
                        const controls = 'a[href], button, input, select, textarea, [contenteditable], '
                            + '[role="button"], [role="checkbox"], vaadin-button, vaadin-checkbox, vaadin-grid-tree-toggle';
                        if (path.slice(0, path.indexOf(cell)).some(node => node !== cell._focusButton
                                && node instanceof Element && node.matches(controls))) return;
                        e.preventDefault();
                        e.stopImmediatePropagation();
                        cell.click();
                    }, {capture: true});
                }
                """));
    }
}
