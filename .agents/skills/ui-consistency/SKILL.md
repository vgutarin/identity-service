---
name: ui-consistency
description: Design, implement, or review identity-service UI against its shared consistency standard, including administration, authentication, recovery, consent, and Telegram views. Use for visual layout, navigation, forms/dialogs, actions, collections, feedback, accessibility, and localization; not backend-only work.
---

# UI consistency

Apply the repository's shared UI standard within the user's requested scope. This skill supports
Codex and Claude from one canonical directory, `.agents/skills/ui-consistency/`.

## Sources and mode selection

Read root [agent instructions](../../../AGENTS.md),
[documentation maintenance](../../../specs/README.md#documentation-authoring-and-maintenance), and
the relevant requirements in [UI consistency](../../../specs/current/ui/ui-consistency.md).
The standard defines required behavior, not a guarantee that every screen already complies.
It owns reusable patterns; domain contracts own entity-specific routes, tabs, actions, permissions,
and journey exceptions. Keep that detail out of the standard and link to its owner.
Inspect source/tests and the affected domain UI/logic/API contracts to establish implemented behavior.
Explicit user instructions take precedence; skill invocation does not authorize unrelated migration.

Choose the mode matching the task; read only its reference unless the work actually spans modes:

| Request | Reference | Outcome |
| --- | --- | --- |
| Define or change a UI approach/specification | [Design](references/design.md) | Applicable requirement IDs, decisions, domain variants, states, and acceptance criteria. |
| Build or change a UI | [Implementation](references/implementation.md) | Reused shared controls, scoped behavior changes, tests/browser evidence, and updated actual contracts. |
| Audit/review UI or a proposed change | [Review](references/review.md) | Concrete requirement-linked findings and verification gaps; no automatic fixes. |

For implementation requiring an unresolved design choice, use Design for that choice, then return to
Implementation. A request to review does not authorize modifying the reviewed UI.

## Vaadin guidance and compatibility

- Explicit user instructions and repository agent instructions govern the work. The shared standard
  owns reusable UX rules; domain contracts own journeys and documented exceptions. Vaadin documentation
  establishes supported framework behavior, and external Vaadin skills provide supporting techniques
  and design examples. They do not override project rules or authorize a redesign. Report an unresolved
  conflict rather than silently changing a shared rule or domain guarantee.
- Before adopting a Vaadin API, component variant, or CSS property, inspect `vaadin_version` in
  [gradle.properties](../../../gradle.properties) and the frontend module's dependency declarations.
  The current version is 25.2.2: query Vaadin MCP with `vaadin_version: "25.2"` and `ui_language: "java"`
  for Flow guidance. Do not use the floating `25` alias or latest-version examples as compatibility
  evidence. Check the installed patch as well: even 25.2 documentation can describe a later patch.
  Verify uncertain APIs/tokens against the installed dependencies or version-specific release/source
  evidence. A newer example or preview feature is not permission to upgrade or enable it.
- Use available Aura, form-layout, and frontend-design skills only for relevant guidance. Check their
  reference versions before applying examples, including generated token tables. Preserve the project's
  chosen theme, controls, headings, and interaction patterns when a generic example differs. Follow
  [theme customization](../../../specs/current/engineering/engineering-notes.md#theme-customization)
  for safe token overrides and stylesheet scope; keep UX requirements in the standard.

## Shared workflow boundaries

- Prefer the project's existing dependencies and small reusable helpers.
- Read domain contracts for journey behavior and exceptions before applying shared patterns. Preserve
  service authorization and operation-specific lifecycle guarantees.
- Link requirement IDs rather than copying the specification into plans, modes, or component manuals.
  Keep actual route/journey detail in [administration UI](../../../specs/current/ui/administration.md)
  or [authentication UI](../../../specs/current/ui/authentication.md), with domain rules in their owners.
- Keep task status and adoption evidence in the active work record referenced by
  [open decisions](../../../specs/current/open-decisions.md), never in the permanent UI standard.
- Follow [skill ownership and maintenance](../../../specs/current/engineering/engineering-notes.md#project-local-agent-guidance).
  Update this workflow only when routing/process/references change; maintain user-experience rules in
  the specification and reusable behavior in shared code.

## Completion

For code changes follow [TESTING.md](../../../TESTING.md) and read
[engineering notes](../../../specs/current/engineering/engineering-notes.md#build-and-module-layout)
before the first build/test. Changed logic needs isolated unit and integration coverage in the same
change. Browserless checks do not prove real browser event propagation, native link behavior, focus
rendering, responsiveness, or light/dark appearance.

Report applicable requirements, changed surfaces, verification actually performed, and material gaps.
Documentation/skill-only work needs link, structure, and semantic verification rather than application
tests. Neither a specification nor shared helper establishes compliance of all existing screens.
