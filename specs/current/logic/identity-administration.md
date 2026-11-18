# Identity administration

A workspace groups applications, roles, and memberships. Roles bundle permissions granted to a
user or application principal. API keys authenticate individual applications.
[Administration UI](../ui/administration.md).

## Model and identity

- Users and applications share the `identity_principal` ID space and expose `UniqueId`. Usernames
  are trimmed, lowercased, and exclude `:`. Application principal names are absolute URIs.
- Email and Telegram channel identifiers are encrypted, blind-indexed, and carry verification status.
  Consent belongs to the user.
- Application claims are scoped strings. The API exposes the `permissions` scope as application data.
  Platform authorization uses its own grants.
- Application-user metadata stores encrypted ordinal flags in `f`. `TELEGRAM_PHONE_DISCLOSURE=0`.
  Invalid metadata fails hydration.

## Commands and queries

Workspace creation seeds roles from global role templates. Adding a known user attaches their email
channel. Unknown users remain pending until confirmation provisions their account. Unverified
emails receive a confirmation action. An existing email or verified Telegram channel can also be
attached directly.

`AuthorityChecker` evaluates grants by resource with workspace inheritance. OWNER grants all
platform permissions. The system roles are OWNER and VERIFIED_USER.

API key issuance requires `app.update`, returns `<uuid>.<secret>` once, and retains the secret hash.
Authentication checks expiry, revocation, and an active application using constant-time secret
comparison. The returned principal has no key material or granted authorities. Later reads return
only key metadata. [Application API](../api/identity-application-api.md).

### Application-user claims

Grant, revoke, and read require `app.claim.create`, `app.claim.delete`, and `app.read` respectively.
Scope and claim are trimmed, lowercased, and nonblank. The normalized scope has at most 64
characters. Grants are unique per application/user/scope/claim. Scope and claim values are held in
a workspace-local encrypted, blind-indexed dictionary. Granting claims does not grant membership.

`findUsersWithClaims` requires `app.read`. It returns distinct user IDs and usernames for users with
grants in the selected application, sorted case-insensitively by username and then by canonical ID.
Global `user.read` includes nonmembers. Otherwise the list requires membership in that application.
Single-user lookup and mutation have their own permission checks. Claims are administered through
Java services.

### Telegram bot lifecycle and webhook administration

Bot configuration stores an encrypted token and the ID validated by `getMe`. Configured bot writes
enqueue a SET command in their transaction. The worker reads current configuration at execution.
[Webhook operation](../engineering/engineering-notes.md#telegram-bot-webhooks).

| Operation | Permission | Behavior |
| --- | --- | --- |
| `getTelegramWebhookStatus` | `app.read` | Empty URL returns `NO`, exact expected URL `YES`, other nonempty URL `YES_BUT_URI_INCORRECT`. |
| `setTelegramWebhookEnabled` | `app.update` | Reject a stale version before credential access or mutation. Apply the explicit desired state, then re-query Telegram. |

Inspection returns eligibility and application version. A missing expected URL or invalid provider
response fails inspection. URL agreement does not verify the secret or delivery. Toggle eligibility
requires webhook configuration and update access. Removing requires a positive validated bot ID.

Bot edits load metadata, version, and decrypted configuration with `app.read`. Submitting an
unchanged token still applies the normal version and validation checks.

Enabling from `NO` with no bot ID first validates and commits the ID, incrementing the application
version. Remote registration and confirmation run outside that transaction. A remote failure
leaves the ID committed and can leave the external state changed. Inspect before retrying explicitly.
Manual removal preserves pending Telegram updates and treats `401` as a failure.

Same-bot token rotation leaves the webhook in place. Changing bots deletes the old webhook before
saving. Old-token `401` is non-blocking, other failures abort. Replacement or deletion skips
cleanup without a stored bot ID. External cleanup cannot roll back with the application write.
Manual removal leaves database configuration and version unchanged. Bot saves, queued commands, or
startup registration can restore the webhook.

## Related contracts

- [Application messaging authorization](application-messaging.md#commands-and-queries).
- [Claim listing tests](../../../identity-logic/src/test/java/vg/identity/service/IdentityApplicationClaimUsersIntegrationTest.java).
- [Webhook lifecycle tests](../../../identity-logic/src/test/java/vg/identity/service/TelegramWebhookLifecycleIntegrationTest.java)
  and [administration tests](../../../identity-logic/src/test/java/vg/identity/service/TelegramWebhookAdministrationIntegrationTest.java).
