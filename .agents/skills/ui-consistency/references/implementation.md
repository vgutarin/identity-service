# Implementation mode

Use for requested UI code changes, following applicable requirements in the
[UI standard](../../../../specs/current/ui/ui-consistency.md) and the affected domain contracts.

1. Inspect the affected source, tests, shared controls/styles, and actual service authorization before
   editing. Select relevant requirements and permitted variants. If a material product decision is
   unresolved, use Design for that decision; do not silently change domain behavior to simplify UI reuse.
2. Reuse shared components and styling. Extract narrowly owned helpers when repeated behavior warrants
   it; avoid a generic CRUD framework. Keep per-resource eligibility, data queries, route construction,
   and domain lifecycle in the view/service owners.
3. Exercise operation boundaries explicitly: native navigation versus commands, confirmed destructive
   commands versus immediate permission checkbox edits, draft versus committed state, and persisted
   refresh versus remote inspection. Follow the relevant requirement IDs instead of reinterpreting
   control appearance as operation semantics.
4. Add isolated unit tests and integration coverage with changed logic. Include execution-time denial,
   cancellation, pending duplicates, failure recovery, and programmatic updates that must not write.
   Use real secured-service integration coverage where method security matters; mocked UI services
   establish wiring only. Read [testing conventions](../../../../TESTING.md) and
   [engineering facts](../../../../specs/current/engineering/engineering-notes.md#build-and-module-layout).
5. Run the narrowest relevant tests before the module suite. Broaden as repository instructions require
   for cross-module/security/persistence changes. Verify affected browser behavior on real routes using
   existing tooling; include relevant keyboard/focus/link/event checks, both locales/appearances, and
   narrow layout. Keep missing environment-dependent checks explicitly open.
6. Update current domain contracts alongside implemented behavior; update technical notes only for
   changed mechanisms. The standard owns shared rules, not per-task status. Record remaining adoption
   gaps/evidence in the active task record without checking off unverified work.

Keep special secret, consent, authentication, message-idempotency, and webhook outcomes governed by
their contracts. Do not add dependencies, change access policy, or migrate unrelated screens merely
because this skill was loaded.

Report the outcome, affected requirements/surfaces, checks performed, and residual limitations. Do not
claim app-wide compliance from one completed screen or a green test that mocks the relevant behavior.
