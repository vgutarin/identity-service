# Specifications

Start with the [current contracts](current/README.md).

## Documentation authoring and maintenance

| Location under `current/` | Owns |
| --- | --- |
| `ui/` | Implemented journeys and the shared UI standard. |
| `logic/` | Domain rules, authorization, lifecycle, and consistency. |
| `api/` | Public contracts, validation, errors, and compatibility. |
| `engineering/` | Configuration, runtime behavior, and operating procedures. |
| `decisions/` | Architectural choices, rationale, and decision history. |
| `open-decisions.md` | Unresolved decisions and verification work. |
| `templates/` | Document scaffolds. |

1. Update the affected contract with changes to behavior, configuration, interfaces, or data flow.
2. Describe implemented behavior in present tense. Keep history and alternatives in ADRs.
   Keep unresolved work in [open decisions](current/open-decisions.md). Remove temporary plans
   and checklists when their work closes.
3. Give each rule one owner and link to it elsewhere. Keep domain behavior out of the shared
   [UI standard](current/ui/ui-consistency.md), which defines required patterns and acceptance criteria.
4. Group by capability. Use the [UI](current/templates/ui-contract.md) or
   [logic](current/templates/logic-domain.md) template and omit inapplicable sections.
5. Check contracts against code and tests, including access, failure, and transaction outcomes.
   Verify links and anchors. Follow [testing requirements](../AGENTS.md#definition-of-done-mandatory)
   for behavior changes.

### Architecture decision records (ADRs)

Record significant architectural tradeoffs in `current/decisions/NNNN-title.md` using the
[ADR template](current/templates/adr.md). Use the next ID. Record status, dates, decision makers,
context, alternatives, choice, consequences, and links to the current contract and evidence.

| Status | Meaning |
| --- | --- |
| Proposed | Awaiting explicit approval or rejection. |
| Accepted | Approved by the project decision maker. |
| Rejected | Declined with a decision date and reason. |
| Superseded | Replaced by an accepted ADR with reciprocal links. |

Keep the original context and decision after resolution. Record a changed choice in a new ADR.
Acceptance and implementation are separate. Verify the dates, ownership, evidence, and
supersession links, and keep pending implementation in open decisions.
