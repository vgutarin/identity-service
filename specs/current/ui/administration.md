# Administration UI

The Vaadin administration routes require OWNER. Services enforce the permissions in the
[administration domain](../logic/identity-administration.md). Shared controls follow the
[UI standard](ui-consistency.md).

## Routes

| Route | Purpose |
| --- | --- |
| `/`, `/about` | Application shell and About. |
| `/admin/workspaces` | List and create workspaces. |
| `/admin/workspaces/:workspaceId` | Workspace details with Applications, Roles, and Users tabs. |
| `/admin/applications/:applicationId` | Application details with Members, Messages, Claims, and API keys tabs. |
| `/admin/role-templates` | Manage role templates. |
| `/admin/user-permissions` | Inspect and edit user permissions. |
| `/admin/users`, `/admin/users-channels` | Direct users to the workspace Users tab. |

## Shell and navigation

The shell provides a localized page heading, a tinted drawer named Menu, a compact Eng/Ukr selector,
an appearance menu, and Logout. The header stays at the top on touch and desktop screens. The
username hides on phone widths. Workspaces stays active on
workspace and application details. The language selector reloads the same route and tab, honoring
open drafts. Appearance defaults to System, which follows the device. Light or Dark applies
immediately and persists for the Vaadin session without reloading the page.

Workspace and application grids use whole-row navigation. Details show Created and Updated together
below their domain fields. Each detail header owns Refresh, Edit, and Delete. Creating either entity
opens its details. Edits preserve the active tab. Header Refresh reloads metadata, eligibility, and
only the active tab. Losing tab access selects the first available tab and updates `tab` without
changing other query values.

Collection read failures clear stale rows and retain a scoped error and Refresh. An empty result
appears only after a successful read.

Administrative collections and tab grids use shared panels. Controls sit above the grid, and wide
grids scroll within their own region at narrow widths. About, Users, and Channels use a compact
guidance panel.

## Workspaces

The workspace parent link returns to Workspaces. The summary shows the name, plain-text description,
and timestamps. The Applications tab groups its controls and grid in a collection surface.
The Users tab lists complete channel identifiers
and distinguishes verified channels from those awaiting verification. Add user validates the email
inline and focuses the field when invalid. A submitted invitation uses the
[email confirmation flow](authentication.md).

Roles and Role templates preserve expanded branches by ID and wrap descriptions. Names are
required on creation and read-only on editing, where initial focus goes to Description. The user
permission tree also preserves expanded branches on Refresh. Permission checkboxes apply
immediately and restore the last confirmed value on failure.

### Webhook controls

The workspace Applications tab inspects webhooks on entry and through **Refresh webhooks**.
Inspection runs in the background and displays results per application.

| State | Outcome |
| --- | --- |
| Not applicable | The application is not a Telegram bot. |
| Loading / Updating | The row operation is pending. |
| Unknown | Inspection or a change failed. The toggle is unavailable. |
| No | Enable when permitted. |
| Yes / Yes, incorrect URL | Remove when permitted, after a named confirmation. |

Accessible names include the localized status and application name, plus the action when
available. The removal prompt explains that setup can restore delivery. A local Refresh
reconciles cached statuses and preserves a confirmed pending toggle in the same workspace.
Only results relevant to the current application version and tab are displayed.
[Webhook permissions and lifecycle](../logic/identity-administration.md#telegram-bot-lifecycle-and-webhook-administration).

## Application details

The summary panel shows the application's name, ID, URI, and timestamps. The parent link uses the
workspace name and opens its Applications tab. If the name cannot load, the link uses the
localized workspace type. If access to the parent is denied, it returns to Workspaces.

A missing or invalid application shows an unavailable message. Denied access clears protected
data and actions. A failed metadata read clears stale content and keeps Refresh available. Retry
restores the active tab and page where available.

| Tab | `tab` value | Read permission | Content |
| --- | --- | --- | --- |
| Members | `members` (default) | `app.read` | Name, user ID, first and last authentication. |
| Messages | `messages` | `app.message.read` | Message and recipient IDs, state, failure reason, and dates. Newest first, 50 per page. |
| Claims | `claims` | `app.read` | Users with claims for this application. |
| API keys | `api-keys` | `app.read` | Key label, expiry, status, and permitted actions. |

### Bot editing

Edit requires `app.update` and `app.read`. It loads the current name and masked token. Saving
without a replacement retains the token. A blank token fails validation. Failed or denied
credential reads keep the dialog closed. A successful save confirms persistence and, when
configured, queued webhook setup. [Bot lifecycle](../logic/identity-administration.md#telegram-bot-lifecycle-and-webhook-administration).

### API keys

Generate and Revoke require `app.update`. The Actions column is available with that permission,
including on empty lists. Only eligible rows show Revoke. Generation requires a future UTC expiry.
The date and time fields have separate accessible names and open their pickers through the toggles
or keyboard. Invalid expiry shows an inline error.

Issuance reloads the list and opens a read-only result containing the secret once. A failed copy
keeps the value available for manual copying. Revoke confirms the key and reloads its status.
Failures show a scoped error with recovery through header Refresh.

### Sending messages

Members exposes Send Message with `app.message.send` and Manage claims with `app.read`.
The shared Actions column remains visible when the user has either permitted command, even
without rows. A denied Send action is hidden and shows persistent feedback beside the grid.

Send opens a dialog with the recipient, their ID, and a required multiline message. Submission
requires SEND independently of message history access. Success closes the dialog and confirms
queue acceptance. Failure preserves the draft. An explicit retry of unchanged text reuses its
idempotency key. Editing the text uses a new key. [Message content](../api/identity-application-api.md#application-messages).

### Managing claims

Claims lists each user once, sorted by label and canonical ID. Add user opens a searchable picker
that includes users without claims. With `user.read`, the table and picker can include nonmembers.
Otherwise they are limited to application members. Picker selection survives a reload while the
user remains eligible and directory access is unchanged.

The member-row action and the Claims tab open the same user inspector. Scope and claim pairs are
sorted by scope then by claim. Grant requires `app.claim.create` and defaults to scope `permissions`.
Revoke requires `app.claim.delete` and confirmation. Its column remains visible when permitted,
including when the list is empty. Invalid grants show inline errors and focus the first invalid
field. Loss of read access clears protected claims and controls.

The inspector loads on opening and reloads after changes without closing. The parent Claims
table adds the first grant and removes the last one. A failed read can be retried by closing and
reopening, with the usual dirty-draft protection. [Claim rules](../logic/identity-administration.md#application-user-claims).

## Evidence

- [Administration UI tests](../../../identity-frontend-vaadin/src/test/java/vg/identity/frontend/vaadin/admin/),
  including application details, workspace refresh, claims, and webhook indicators.
- [Shared control tests](../../../identity-frontend-vaadin/src/test/java/vg/identity/frontend/vaadin/ui/).
