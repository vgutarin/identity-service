package vg.identity.frontend.vaadin.ui.fixtures;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.router.Route;

/** Test-only destinations isolate the UI navigation guard from Spring layout construction. */
@Route("ui-consistency-start")
public class NavigationTarget extends Div {
}
