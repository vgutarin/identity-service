# UI consistency

This is the shared UI standard. The [administration](administration.md) and
[authentication](authentication.md) contracts describe implemented journeys and exceptions.
Requirement IDs are stable.

## Presentation and platform constraints

### Visual foundations

| ID | Rule | Acceptance |
| --- | --- | --- |
| UI-001 | Use Vaadin 25.2, Aura tokens, shared styles, and existing component variants. Scope local overrides. | Equivalent controls match across routes. Local styles stay local and appearance switching stays readable. |
| UI-002 | Use one semantic page heading, subordinate section headings, and lower-emphasis metadata. Distinguish brand, page, and entity labels. | Heading navigation follows page structure. Entity details are distinguishable without color. |
| UI-003 | Share padding, spacing, toolbar placement, and bounded public forms. Short forms default to one column with labels above. Related fields can share a row, and side labels move above when space is tight. Group longer forms into sections. Use compact, standard, or wide dialogs. Show detail timestamps as inline label/value pairs below domain fields. | Layouts align. Narrow forms reflow without changing reading or keyboard order. Timestamp pairs wrap together. |
| UI-004 | Support light and dark, touch, zoom, and narrow widths. Keep navigation and required actions reachable. Limit horizontal scrolling to data that needs two dimensions. Meet 4.5:1 contrast for normal text and 3:1 for large text, meaningful control boundaries, states, and focus. | Test usable forms at 200% zoom and reflow at 320 CSS px. Measure contrast in both languages and appearances, including hover, invalid, and overlay states. |

Use the blue Aura palette with softly rounded surfaces and a clear hierarchy between page headings,
section headings, values, and metadata. Apply one of the shared layouts:

| Layout | Presentation |
| --- | --- |
| Administrative collection | Use the available width. Keep collection controls above the data and scroll wide grids within their own region. |
| Detail | Group the entity name and read-only fields in a summary surface. Put tabs and the active collection below it. |
| Public task | Place a single-column form or outcome in a bounded panel. Keep the localized task heading distinct from the brand. |

Apply the definitions and exceptions for [text contrast](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html),
[non-text contrast](https://www.w3.org/WAI/WCAG22/Understanding/non-text-contrast.html), and
[reflow](https://www.w3.org/WAI/WCAG22/Understanding/reflow.html).
[Theme guidance](../engineering/engineering-notes.md#theme-customization).

## Routes and navigation

| ID | Rule | Acceptance |
| --- | --- | --- |
| UI-005 | The shell provides localized titles, eligible navigation, locale selection, and account actions. Standalone and embedded views expose the controls for their own journey. | Direct entry shows the correct title and eligible active destination. |
| UI-006 | Use a left-aligned route link labeled `← parent label` for logical parent navigation. Top-level pages use the shell. Dialogs use Close or Cancel. | Direct entry, keyboard activation, and native link actions reach the logical parent. |
| UI-007 | Preserve the relevant parent section. Fetch its name with permission. Fall back to a localized type if the name is unavailable, or to a permitted ancestor if access is denied. | Back returns to the right context without disclosing a protected name or substituting an ID. |
| UI-008 | Tabs retain route state and load only permitted active content. Preserve selection on Refresh, falling back to the first permitted tab or an access state. Allow short tab groups to wrap. | Direct links and permission changes keep tab, content, and URL in sync. Hidden tabs make no requests. The selected tab stays visible at narrow widths. |

## Interactions and outcomes

### Actions and permissions

| Scope | Placement and order |
| --- | --- |
| Collection | Filters/search left. Refresh, then primary Create/Add right. |
| Detail | Parent link left. Refresh, secondary domain actions, Edit, then Delete right. |
| Detail tab | Use header Refresh. Place creation beside its collection. |
| Action-only row | Named commands in the rightmost Actions column. Destructive command last. |
| Edit/create dialog | Cancel, then Save or the specific submission command. |
| Inspector with inline editing | Actions above the data. Use parent Refresh when available. Close in the footer. |

| ID | Rule | Acceptance |
| --- | --- | --- |
| UI-009 | Use one primary action per group. Detail commands use matching secondary buttons. Delete uses a visible danger boundary with the same geometry. Compact row controls may be tertiary. Put entity commands in details and collection commands beside the collection. | Buttons align in both appearances and at narrow widths. Delete is visibly bounded and last. Rows without details retain explicit commands. |
| UI-010 | Refresh reads, Save commits, Cancel abandons a draft, and Close dismisses an inspector. Use the shared Refresh icon and localized label. Name remote reads and domain commands by their scope or action. | Refresh makes no write. Local reads and remote operations have distinct labels. |
| UI-011 | Match service permissions and scope, including reads that populate forms. Recheck on load, refresh, opening, and execution. Hide denied tabs and actions. Keep authorized action columns even with zero eligible rows. | Only eligible rows show commands. A column disappears when none of its commands are authorized, and the service rejects denied calls. |
| UI-012 | Disable actions while pending or awaiting input, with an understandable reason. Prevent per-operation duplicates and leave unrelated actions available. | Repeated activation submits once. Required input enables the command. Completed operations expose their result. |
| UI-013 | Refresh the affected scope after a write. Edit keeps the tab. Creation opens details when present. Detail deletion returns to the parent, while row deletion and action-only creation stay in the collection. | Committed values appear in context and deleting the last row leaves a valid page. |

### Forms and dialogs

| ID | Rule | Acceptance |
| --- | --- | --- |
| UI-014 | Edit a separate draft. Keep input on failure and offer explicit reload/discard on a version conflict. | Opening, cancelling, and Refresh do not write or silently replace the draft. |
| UI-015 | Keep associated labels, required markers, and useful hints. Validate on submit, then revalidate invalid fields as input or dependencies change. Document domain-specific live validation. | Invalid submission focuses the first invalid field and writes nothing. Correcting all errors clears the summary. Responsive fields retain their label and feedback associations. |
| UI-016 | Cancel and Escape close clean forms. Dirty administrative forms ask Keep editing or Discard, defaulting to Keep editing. Guard in-app navigation and prevent outside-click dismissal. | Leaving or dismissing cannot silently discard a draft. Discard makes no write. |
| UI-017 | Focus the first relevant form field, an inspector heading or useful control, and Cancel on confirmations. Trap modal focus and restore the invoker or a surviving control/heading. | Keyboard focus remains useful through nested dialogs, including when a command disappears. |

### Collections, selection, and refresh

| Variant | Interaction |
| --- | --- |
| Navigation | Open details from the whole row. |
| Actions/inspection | Use explicit commands. Ordinary cells are inert. |
| Selection | Choose items for a separate action without navigating or writing. |

| ID | Rule | Acceptance |
| --- | --- | --- |
| UI-018 | Reserve retained selection for selection grids. Give navigable rows whole-row hover, pointer, and visible keyboard focus. Fit predictable metadata to localized headers and values, and let descriptive columns grow. | Only navigable rows advertise opening. Widening the table expands descriptive columns while timestamp columns fit content. |
| UI-019 | Names are plain text. Ordinary clicks anywhere in the row and body-cell Enter open details once. Embedded controls operate independently. Ignore text selection, modifiers, repeated Enter, and header/footer activation. Recheck access on opening. | Name, data, and blank-space clicks reach the same destination. Embedded controls and denied rows never open details. |
| UI-020 | Expansion only reveals children. Label selection and immediate permission checkboxes distinctly. Restore selection by stable identity while eligible. | Expanding makes no write. Refresh retains eligible selections and clears ineligible ones. |
| UI-021 | Give each data scope a Refresh owner. A detail header refreshes metadata, eligibility, and active content. Standalone collections own Refresh. Reload-on-open inspectors may use Close/reopen for read recovery. Name remote inspection separately. | Detail tabs have no duplicate Refresh, and inactive tabs are not queried. Inspector reopening reloads its data with draft protection. |
| UI-022 | Preserve valid tabs, filters, sorting, page, expansion, selection, focus, and drafts. Clamp missing pages and recover focus to a surviving target. | Refresh and writes retain a usable context and reevaluate eligibility. |

### Destructive commands and immediate checkbox edits

| ID | Rule | Acceptance |
| --- | --- | --- |
| UI-031 | Explicit Delete, Revoke, and Remove confirm the target and supported consequences. Check eligibility and use Cancel plus the specific verb. Escape cancels. | Confirm submits once. Cancel, Escape, and outside clicks perform no mutation. |
| UI-032 | Permission checkboxes set/unset immediately. Authorize both directions, disable while saving, and restore the last confirmed value on failure. | One user change makes one write. Binding, Refresh, and restoration make none. |

## States and failures

| ID | Rule | Acceptance |
| --- | --- | --- |
| UI-023 | Use text to distinguish pending, empty, validation, unavailable, denied, failed, and successful states. Distinguish empty picker sources from filters with no match. | A failed read shows an error. Clearing a no-match filter restores eligible choices without a write. |
| UI-024 | Show field errors inline and request failures beside their scope, with permitted recovery. Clear stale results. Use domain reconciliation for uncertain writes. | Errors remain visible. Retrying preserves context and never causes an automatic duplicate write. |
| UI-025 | Use brief success notifications for completed administrative mutations and persistent status for journey completion. Describe actual progress. | Queue acceptance and delivery have distinct feedback. Journey completion outlasts transient notices. |
| UI-026 | Clear protected content and close or hide protected controls on access loss. Sanitize display and diagnostics. | Access loss and errors expose no stale protected data, credentials, or raw responses. |

## Accessibility and localization

| ID | Rule | Acceptance |
| --- | --- | --- |
| UI-027 | Support keyboard and touch with semantic links/buttons and logical focus. Keep or recover focus after actions. Use one visible keyboard indicator without forcing it on pointer activation. Keep appropriate field focus and communicate states without relying on hover, color, or icons. | Keyboard and touch can complete the journey. Focus remains visible after keyboard activation and meets UI-004 without duplicate outlines. |
| UI-028 | Use localized accessible names and status/alert semantics. Name the target when repeated controls are otherwise ambiguous. Give icon-only row actions tooltips. | Assistive technology exposes commands, targets, and operation states. |
| UI-029 | Localize all user-facing text in English and Ukrainian, including feedback, tooltip, and accessible names. Preserve domain names, canonical IDs, URIs, and query values. | Both languages show meaningful text without missing keys. Identifiers and destinations stay intact. |
| UI-030 | Use shared locale-aware value formatting and parsing with the applicable timezone. Wrap or truncate long text accessibly. | Locale changes keep the route/tab and value meaning. Long values leave actions reachable. |

## Journey-sensitive patterns

| ID | Rule | Acceptance |
| --- | --- | --- |
| UI-033 | Preserve the domain's neutral outcomes and disclosure limits in privacy-sensitive forms. | Success, failure, and recovery reveal only permitted information. |
| UI-034 | Consent requires an affirmative user action. Follow the journey's consent progression. | Initialization and programmatic changes cannot give consent. |
| UI-035 | Show when a required host capability or trusted context is missing. Offer a supported recovery action when available. | Protected steps wait for prerequisites. Missing host capability is explicit. |
| UI-036 | Show one-time secrets in a read-only result with safe copying and lifetime guidance. Later collections show permitted metadata. | The result survives failed copying and stays available until dismissed. Secrets are absent from later views and diagnostics. |
| UI-037 | Retry writes explicitly, preserving draft, authorization, and documented request identity. Refresh affected data after success and keep continuing inspectors open. | Failed writes do not repeat automatically. Explicit retries follow domain duplicate handling. |
| UI-038 | Name remote inspection separately and expose progress and result. Reject stale results while preserving operation lifecycle. | Local Refresh starts no remote inspection. Late results cannot overwrite a different resource, version, or view. |

## Evidence

Check applicable IDs against code, unit/integration tests, and browser observations. Use browser
checks for native events, rendered focus, and responsive layout.
[Testing conventions](../../../TESTING.md) and [UI verification](../engineering/engineering-notes.md#ui-verification).
