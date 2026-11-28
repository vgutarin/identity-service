# Engineering notes

## Build and module layout

Run Gradle from the repository root. The build uses Java 21 source compatibility.

| Module | Responsibility |
| --- | --- |
| `identity-api` | Public Java models and application API. |
| `identity-logic` | Domain services, JPA, Liquibase, and command processing. |
| `identity-rest-server` | Optional REST controllers and API-key security. |
| `identity-rest-client` | Typed HTTP client. |
| `identity-rest-app` | Standalone REST deployment. |
| `identity-frontend-vaadin` | Vaadin deployment. |
| `identity-integration-tests` | Embedded and HTTP conformance tests. |

```sh
./gradlew :identity-frontend-vaadin:test
./gradlew :identity-logic:test
./gradlew test
```

Logic and cross-module integration tests require Docker for MySQL 8 Testcontainers. Tests with
distinct Vaadin Spring mock sets use distinct H2 database names so their Liquibase setup is isolated.
Integration contexts sharing a queue database mock scheduled processing and invoke the worker
explicitly when testing its lifecycle. Standalone frontend test fixtures need the API, logic,
and REST-server jars on the runtime classpath.

Flow and the Vaadin platform use `25.2.2`. TimePicker and Aura wrapper annotations select npm
`25.2.3`. Check the installed artifacts for exact framework and client assets.

## Runtime entry points and persistence

The entry points are `vg.identity.app.IdentityApplication` (REST) and
`vg.identity.frontend.vaadin.FrontendApplication` (Vaadin). Liquibase loads the schema from
`identity-logic/src/main/resources/db/liquibase/`. [REST activation](configuration.md#rest-api-server).
The `/api/**` security chain runs before browser security when enabled. Controller advice is scoped
to REST controllers.

Encrypted values use AES-256/GCM and a versioned keyring. Equality lookups use a separate
HMAC-SHA256 blind-index key. Passwords use Argon2. API and action tokens store SHA-256 secret hashes.
Retain decryption keys while their ciphertext exists. [Configuration](configuration.md#core-services).

`CurrentPrincipalService` resolves an authenticated `UserDetails` and its ID from `Identifiable` or
username lookup. `requirePrincipalUniqueId()` requires a resolved ID. `AuthorityChecker` evaluates
permissions, and `CurrentIdentityApplicationService` selects the acting application.

### Authentication runtime

Password recovery rate limiting and the Vaadin session registry are per instance. Per-email cooldown
is database-backed. Password reset expires only other registered browser sessions on the local
instance. Deliver browser action links over HTTPS.

The action-token index on `(principal_unique_id, action_type)` keeps MySQL binding-link replacement
scans off the same account's email-confirmation tokens. Liquibase applies the index on MySQL and H2.

Email templates are under `identity-logic/src/main/resources/templates/email/`. They use localized
subjects and a `webUrl` placeholder. Confirmation has a Telegram variant using `telegramUrl`.
Vaadin can generate absolute links from `identity.service.public-url`. Mail delivery uses the
optional `JavaMailSender`. [Action-token configuration](configuration.md#action-tokens).

## Scheduled work and audit routing

### Command queue and message storage

The worker polls at a configurable fixed delay. It selects the oldest visible `QUEUED` command with
`id > cursor`. If none exists, it tries `id > cursor - 100`. The claimed ID becomes the in-memory cursor
after the claim flushes. The fallback reaches gaps of 1–99 and only runs when no newer work is
eligible. Sustained newer work can leave older commands queued indefinitely. A process restart
resets the cursor. Operators investigate stuck work manually.

Claims use optimistic version checks. The worker commits `RUNNING` and its final `COMPLETED` or
`FAILED` state separately from processing. Already-started work has no automatic retry.
[Queue tests](../../../identity-logic/src/test/java/vg/identity/service/IdentityCommandServiceTest.java).

| Command type | Ordinal | Payload |
| --- | ---: | --- |
| `SEND_EMAIL` | 0 | `EmailMessage` |
| `SET_TELEGRAM_WEBHOOK` | 1 | `applicationUniqueId` |
| `SEND_APPLICATION_MESSAGE` | 2 | `messageUniqueId` |

Queue status ordinals are `QUEUED=0`, `RUNNING=1`, `COMPLETED=2`, `FAILED=3`. Payload JSON has no Java
type discriminator. Application message content is immutable encrypted JSON in `MEDIUMBLOB`.
Message status and nullable failure code use `SMALLINT` ordinals. Public JSON uses enum names.

| Enum | Stored values in ordinal order from 0 |
| --- | --- |
| Message status | `QUEUED`, `SENDING`, `SENT`, `FAILED`, `UNKNOWN` |
| Failure code | `DELIVERY_UNAVAILABLE`, `PROVIDER_REJECTED`, `INTERNAL_ERROR`, `DELIVERY_UNKNOWN` |

`IdentityMessageSubmissionRepository.insertOrGet` joins the caller's transaction. It flushes pending
JPA writes, uses a MySQL upsert on the application/key constraint, and reads the winning row through
a locking scalar query. Replays preserve all columns and leave the persistence context intact.
[Persistence tests](../../../identity-logic/src/test/java/vg/identity/repository/IdentityMessageRepositoryIntegrationTest.java).
[Message lifecycle](../logic/application-messaging.md#lifecycle-and-consistency).

### Audit and diagnostic logs

Route `vg.identity.security.audit` to the deployment's durable, tamper-resistant sink. Render internal
`UniqueId` values canonically. Queue and provider IDs stay numeric.

| Event source | Logged data |
| --- | --- |
| Telegram authentication | Immediate authentication and provisioning events with user ID. |
| Administration message submission | After-commit `message.user.submit` with actor, application, recipient, and message IDs and `CREATED` or `REPLAYED`. |
| REST API authentication | Immediate sanitized failures and aggregated successes by application, method, and path. |

REST authentication failures record the reason, method, path, remote address, and available key UUID.
Success counters use a bounded map with an overflow bucket. [Audit settings](configuration.md#rest-api-server).

Message diagnostics use safe reason codes and internal IDs. DEBUG adds replay, route selection, and
outcome diagnostics. Transactional logs do not prove commit. Phone normalization diagnostics record
reason and input shape only. Logs exclude raw credentials, API keys, init data, contact values,
message text, and remote exception details.
Password recovery logs rate-limit refusals, reset issuance, and token consumption without logging links.
Telegram binding logs the application and user IDs after the attachment commits.

## Telegram bot webhooks

With webhook support and a public URL configured, bot saves queue registration for
`/api/v1/telegram/webhooks/{applicationUniqueId}`. The public URL includes any externally visible
servlet prefix. Use the canonical application ID in the path. The receiver requires REST to be enabled.

Telegram sends `X-Telegram-Bot-Api-Secret-Token`. Its value is unpadded URL-safe Base64 of
`HMAC-SHA256(masterSecret, "{applicationUniqueId}:{telegramBotId}")`. The webhook uses this header
in place of the API-key header and validates against the current stored bot ID. Decodable updates
with invalid IDs, invalid secrets, or ineligible content receive `204`. Unreadable JSON receives a
sanitized `400`. Phone sharing needs an externally reachable HTTPS webhook.
[Context-path tests](../../../identity-integration-tests/src/test/java/vg/identity/rest/TelegramWebhookContextPathIntegrationTest.java).

SET commands use current bot credentials and configuration. They skip deleted or non-Telegram
applications and bots without a stored ID. Missing registration configuration fails applicable
commands. A failed setup requires a new command or bot save.
[Bot replacement and removal](../logic/identity-administration.md#telegram-bot-lifecycle-and-webhook-administration).

### Background administration inspection and toggle

The frontend webhook executor has two workers and a backlog of 100. Submissions propagate the
caller's security context and reject when the queue is full. Remote calls run outside the UI lock.
A persisted-data reload invalidates inspections independently of pending writes. Workspace changes
and deactivation invalidate both callbacks. Already-started remote writes can still finish.

Pending work uses one-second UI polling, retaining a faster interval if configured and restoring
the prior interval afterward. Polling delivers callbacks without querying Telegram.
[Administration UI](../ui/administration.md#webhook-controls).

### Emergency webhook-secret rotation

1. Set `identity.telegram.webhook.previous-secret` to the old master secret and configure the new
   active secret. [Validation](configuration.md#telegram).
2. Enable `identity.telegram.webhook.reregister-on-startup` for the rollout. Startup registers all
   stored bots with the active derived secret and backfills missing validated bot IDs.
3. After successful registration, disable the startup option. Remove the previous secret after the
   grace period.

The previous master secret covers bot-bound tokens. Webhooks using application-only tokens need
explicit registration. [Lifecycle tests](../../../identity-logic/src/test/java/vg/identity/service/TelegramWebhookLifecycleIntegrationTest.java).

## Project-local agent guidance

Use the canonical [UI consistency skill](../../../.agents/skills/ui-consistency/SKILL.md).
Codex discovers it in `.agents/skills`. Claude's `.claude/skills/ui-consistency` links to the same
directory. Design, Implementation, and Review use the same [UI standard](../ui/ui-consistency.md)
and domain contracts. Update the standard for reusable UI rules and the skill for workflow changes.

### Shared UI implementation

- Shared dialogs, draft protection, feedback, navigation rows, actions, and tree expansion live in
  the frontend `ui` package.
- Register draft guards on attachment as well as opening. Dialog focus is set after the Vaadin
  overlay opens. Test focus and invoker restoration in a browser.
- Client-only checkbox change events guard writes. Clearing pending state and restoring focus
  are separate from restoring the checked value.
- Recalculate Grid automatic widths after changes to rows or rendered actions when content can grow.
- Configure component i18n for native validation messages that Binder consumes.

### Theme customization

Use supported Aura/Base properties and component variants for the installed version. Use documented
inputs for theme overrides and computed properties as values. `styles.css` imports
`public/css/ui-theme.css` relative to the stylesheet URL so it loads before sign-in and under a
servlet context path. The theme file owns the Aura configuration and shared design tokens.
Vaadin can inline the import in a production build.
Keep shared layouts and component overrides in `styles.css`. Scope view-specific selectors
explicitly. `@StyleSheet` loads CSS without isolating it.

`UiLayouts` applies the shared panel, collection, detail summary, public task, and status styles
to Flow components. Views provide their headings, data, and actions.

### UI verification

Check affected behavior in both languages and appearances. Test native events, keyboard and pointer
focus, and narrow layouts in a browser. Use a screen reader for spoken output and a touch device for
gestures. Use a test deployment and disposable accounts for signed Telegram data, delivered action
links, and session invalidation. Keep credentials and live links out of evidence.
