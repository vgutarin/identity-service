# Design mode

Use for app-wide standards, a new screen/journey, or a change to an interaction. Do not turn a scoped
request into an unsolicited redesign of every screen.

1. Read the relevant pattern families in the
   [UI standard](../../../../specs/current/ui/ui-consistency.md). Inspect the affected domain contract,
   route/view, shared controls/styles, secured service prerequisites, and existing tests.
2. Describe the user's goal, actors, entry/return paths, action/data scope, and current implementation.
   Identify applicable requirement IDs and actual exceptions. Resolve discoverable facts from source;
   ask only for product choices that materially change the design.
3. Decide page/dialog/collection variants, action placement, data refresh scope, editing/submission
   lifecycle, and relevant loading/empty/error/access/success states. Include domain variants rather
   than treating public forms or asynchronous operations as generic administrative CRUD.
4. Specify observable acceptance cases linked to IDs: successful operation, cancellation, permission
   loss, failed writes, duplicate activation, keyboard/focus, localization, and narrow/light/dark
   presentation where affected. Identify isolated/integration/browser verification, without claiming
   tests exist or ran unless inspected/executed.
5. Choose existing shared components first; propose a small reusable extension only when it has a
   concrete responsibility. Keep service authorization and lifecycle semantics in their owners.

For a shared-rule change, update the permanent standard, retaining existing IDs. Keep entity-specific
routes, tabs, commands, permissions, and journey exceptions in domain contracts; do not add particular
screen behavior to shared acceptance criteria. Keep migration tasks/evidence outside the standard.
Follow [documentation maintenance](../../../../specs/README.md#documentation-authoring-and-maintenance)
and the [UI template](../../../../specs/current/templates/ui-contract.md) when authoring UI contracts.

Deliver the decisions, requirement mapping, affected contracts/shared controls, acceptance cases, and
remaining implementation/verification work. Distinguish the design from verified runtime behavior.
