package vg.identity.frontend.vaadin.ui;

import com.vaadin.flow.component.treegrid.TreeGrid;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** Retain expansion by domain identity when refreshed models replace previous instances. */
public final class TreeExpansion<T> {
    private final TreeGrid<T> grid;
    private final Function<T, String> key;
    private final Set<String> expanded = new HashSet<>();

    public TreeExpansion(TreeGrid<T> grid, Function<T, String> key) {
        this.grid = grid;
        this.key = key;
        grid.addExpandListener(event -> event.getItems().forEach(item -> expanded.add(key.apply(item))));
        grid.addCollapseListener(event -> event.getItems().forEach(item -> expanded.remove(key.apply(item))));
    }

    public void restore(List<T> roots, Function<T, List<T>> children) {
        for (var item : roots) {
            if (expanded.contains(key.apply(item))) {
                grid.expand(item);
                restore(children.apply(item), children);
            }
        }
    }
}
