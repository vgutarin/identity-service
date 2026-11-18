# Identity Application API

`IdentityApplicationApi` is implemented by the embedded service and typed HTTP client.
Enable HTTP routes with `identity.rest.api.enabled=true`. [REST settings](../engineering/configuration.md#rest-api-server).

## Surface

Application requests require exactly one `X-VG-Identity-API-Key` header. Missing or invalid keys return
a neutral `401` before controller execution. [The Telegram webhook](../engineering/engineering-notes.md#telegram-bot-webhooks)
uses its own secret header.

REST errors carry safe details in `application/problem+json`.

| Failure | Status | Detail and code |
| --- | --- | --- |
| Invalid request body | `400` | `Invalid request body` |
| Invalid argument or identifier | `400` | `Invalid request argument` |
| Message key conflict | `409` | `Idempotency key is already used for a different message`, `MESSAGE_IDEMPOTENCY_CONFLICT` |
| Unknown or nonmember message recipient | `422` | `Message delivery is unavailable`, `MESSAGE_DELIVERY_UNAVAILABLE` |

Java uses `UniqueId` and `URI`. HTTP serializes them as strings and timestamps as ISO-8601 instants.
Responses use Identity's OIDC-independent domain model and exclude secrets and configuration payloads.
The typed client tolerates unknown optional fields.

## Operations

### Application principal

`GET /api/v1/applications/me` returns `200` with `applicationUniqueId`, `workspaceUniqueId`,
`name`, and `uri` for the authenticated application.

### Telegram authentication

`POST /api/v1/applications/me/authentications/telegram` accepts `telegramInitData` and optional
`consentToKeepPersonalData` (default `false`). Invalid or unresolved input returns `204` without
persistence. Successful resolution returns `200` with the principal fields below.

| Field | Value |
| --- | --- |
| `userUniqueId` | Stable user ID, or null before consent. |
| `name` | Verified Telegram first/last name, falling back to username. |
| `permissions` | Calling application's permission claims. Empty before consent. |
| `consentGiven` | True exactly when the user ID is present. |

### Telegram-shared phone contact

Telegram delivers a Mini App's `requestContact()` result through the configured webhook.
The Mini App can retry lookup briefly while delivery completes.

| Operation | Outcome |
| --- | --- |
| `GET /api/v1/applications/me/users/{userUniqueId}/telegram-phone` | `200` with `{"phoneNumber":"+<E.164>"}` when disclosed to this app. Otherwise `204`. |
| `DELETE /api/v1/applications/me/users/{userUniqueId}/telegram-phone` | `204`. Clears this app's disclosure flag. |

Use the established Telegram user ID. Phone data is global and disclosure is per application. A new
share can replace the number visible to apps with disclosure. [Contact validation and replay limits](../logic/authentication-and-recovery.md#invariants-and-consistency).

### Application messages

Submit with `POST /api/v1/applications/me/users/{userUniqueId}/messages`.

```json
{
  "content": {"t": "Your order is ready"},
  "idempotencyKey": "a841d4c4-1bc4-4b2f-aecf-1a4dc2ddfd92"
}
```

`content.t` is required, nonblank text of at most 4096 Unicode code points. It is preserved verbatim.
Supply a UUID key in the body, either hyphenated hex or Base64 of 16 bytes. Route selection happens
asynchronously. Invalid input and unknown/nonmember recipients commit no submission.

Creation returns `202` and a replay returns `200`. Both include `Location` (including any servlet
prefix) pointing to `/api/v1/applications/me/messages/{messageUniqueId}`. The response contains
`messageUniqueId`, `userUniqueId`, `status`, `createdAt`, `updatedAt`, and `failureCode` when present.
It excludes content, route, credentials, and queue ID.

Reuse the same key for the same recipient and exact text. Changed content or recipient requires a
new key. `GET` on the message returns `200` or `404` for unknown or other-owned messages.
Lookup and replay remain available after recipient membership removal.
[Idempotency and delivery states](../logic/application-messaging.md#lifecycle-and-consistency).

The embedded service and typed client expose submission and lookup.

```java
IdentityMessageSubmission submitMessage(UniqueId userUniqueId, IdentityApplicationMessageRequest request);
Optional<IdentityApplicationMessage> findMessage(UniqueId messageUniqueId);
```

`IdentityApplicationMessageRequest` requires `MessageContent` and a UUID. Builders reject invalid
input with `IllegalArgumentException`. The client maps `202` to `replayed=false`, `200` to
`replayed=true`, and lookup `404` to empty. A missing submission body or unexpected success status
throws `RestClientException`. Embedded submission exposes
`IdentityMessageDeliveryUnavailableException` and `IdentityMessageIdempotencyConflictException`.
The REST client propagates Spring HTTP errors.

### Administration messaging (Java)

`IdentityApplicationMessageService` exposes submission, lookup, and paged history.

```java
IdentityMessageSubmission submitMessage(
    UniqueId applicationUniqueId, UniqueId userUniqueId, IdentityApplicationMessageRequest request);
Optional<IdentityApplicationMessage> findMessage(UniqueId applicationUniqueId, UniqueId messageUniqueId);
Page<IdentityApplicationMessage> findMessages(UniqueId applicationUniqueId, int page, int pageSize);
```

It shares the same idempotency scope and lookup outcomes. The Java-only history query returns metadata
across submission sources, sorted by newest creation time and then descending message ID. Pages are
zero-based and sized 1–100. [Authorization and transactions](../logic/application-messaging.md#commands-and-queries).

## Consent gate (data safety)

Without recorded or newly granted consent, Telegram resolution returns a provisional principal and
writes nothing. With consent, it resolves or creates a stable user. Existing identities without
recorded consent remain provisional until a consented call records it.

## Evidence

[Java interface](../../../identity-api/src/main/java/vg/identity/service/IdentityApplicationApi.java),
[REST controller](../../../identity-rest-server/src/main/java/vg/identity/rest/server/controller/IdentityApplicationController.java),
[conformance tests](../../../identity-integration-tests/src/test/java/vg/identity/service/ApplicationMessagingIntegrationTest.java), and
[audit operation](../engineering/engineering-notes.md#audit-and-diagnostic-logs).
