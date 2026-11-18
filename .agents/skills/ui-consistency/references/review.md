# Review mode

Use for a requested design/code/UI audit. Inspect and report; do not automatically modify the subject.
Read applicable reusable requirements in the
[UI standard](../../../../specs/current/ui/ui-consistency.md), the affected contracts, implementation,
and tests. Scope findings to the requested surfaces/change.

Check the relevant families: visual/layout consistency, navigation/context, scoped actions/permissions,
forms/dialogs/drafts, collection variant/refresh, feedback, accessibility, and localization. Check
domain contracts before declaring an intentional authentication, consent, secret, message, or webhook
behavior inconsistent. Treat an existing screen's noncompliance as a gap, not proof that a normative
rule is wrong or already implemented. Flag entity-specific routes, tabs, permissions, or journey steps
in the shared standard as ownership gaps; those belong in domain contracts.

For each actionable finding provide:

- Requirement ID and affected surface/source location.
- Concrete trigger, observed behavior, required behavior, and user impact.
- Evidence from code, tests, or actual browser observation, with those categories distinguished.
- The smallest useful correction and missing verification, where relevant.

Prioritize functional/access/data-loss failures ahead of visual polish. Verify that hidden commands
still have execution-time authorization and that cancel/rollback paths cannot write. Review draft and
async lifecycles in addition to a static screenshot. Mocked service tests do not establish method
security; Browserless tests do not establish pointer propagation, native links, visible focus, or
responsive appearance.

If browser access or a platform-specific environment is unavailable, report that verification gap
without inventing an observed failure or claiming a complete audit. For review-only work, leave code,
specifications, and task status unchanged unless the user also requests those edits.

Finish with actionable requirement-linked findings and material verification gaps. If there are no
findings, say so and identify the coverage limits. Do not manufacture issues or mark runtime adoption
complete merely because the documentation and skill agree.
