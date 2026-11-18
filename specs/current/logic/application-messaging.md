# Application messaging

Applications submit durable messages for their members. A message owns a `UniqueId`, immutable
encrypted content, status and failure code, timestamps, and an application-scoped UUID idempotency
key. The queue stores only its message ID. Message history and keys have no automatic expiry and
do not block application or user deletion. Sender attribution is audit-only. Delivery routes
and credentials are held only for the attempt.
[Public request and response contract](../api/identity-application-api.md#application-messages).

## Commands and queries

| Entry | Application scope | Authorization |
| --- | --- | --- |
| `IdentityApplicationApiService` | Authenticated application or trusted embedded fallback. | Application API authorization. |
| `IdentityApplicationMessageService` | Explicit application ID. | Resolved actor ID plus `app.message.send` for submit/replay or `app.message.read` for lookup/history. |

Administration uses workspace inheritance and OWNER permissions. User and application actors use the
same checks. Member listing requires `app.read`. Revocation after acceptance does not cancel delivery.

A new submission requires recipient membership. Rejected recipients commit no message or command.
Accepted submissions atomically create a `QUEUED` message and one `SEND_APPLICATION_MESSAGE`
command in the caller's transaction. A new message can be accepted before a route is available.

Idempotency spans both entry services. An equal key, recipient, and exact content returns the
existing message unchanged, without a membership check or new command. Reusing the key for a
different recipient or content fails. Lookup and paged history return safe metadata for the
selected application across all submission sources, even after membership removal. Unknown or
other-owned messages return empty.

Administration acceptance and replay emit an audit event after commit.
[Audit fields](../engineering/engineering-notes.md#audit-and-diagnostic-logs).

## Lifecycle and consistency

| State | Meaning |
| --- | --- |
| `QUEUED` | Recorded and awaiting processing. |
| `SENDING` | The single attempt has started. |
| `SENT` | Telegram acknowledged the send with a positive message ID. |
| `FAILED` | Preparation failed or Telegram rejected the request. |
| `UNKNOWN` | Telegram acceptance is uncertain. |

1. Lock the message and proceed only from `QUEUED`. Duplicate commands for an already-started
   message return without sending.
2. Select the application's current bot with a nonblank token and the recipient's most recently
   updated eligible verified Telegram channel with a positive numeric chat ID. Require current
   membership and recorded consent. A stored bot ID, webhook, and phone disclosure are unnecessary.
3. Commit `SENDING` before calling Telegram outside the database transaction. Changes to
   configuration or membership cannot atomically cancel a prepared call.
4. Commit the message outcome from `SENDING`. The worker finalizes the command separately.
   Failures expose only safe diagnostics.

| Code | State | Cause |
| --- | --- | --- |
| `DELIVERY_UNAVAILABLE` | `FAILED` | Missing membership, consent, bot, or eligible channel. |
| `INTERNAL_ERROR` | `FAILED` | Malformed stored routing configuration. |
| `PROVIDER_REJECTED` | `FAILED` | Telegram returns `ok=false` or an HTTP client error. |
| `DELIVERY_UNKNOWN` | `UNKNOWN` | Transport/server error, unexpected send error, or invalid acknowledgement. |

`SENT` has no failure code. The system attempts delivery once without automatic retry, fallback,
or recovery. Uncaught processing failures leave the message at its last committed state.
Interruption or failed command finalization can leave a `RUNNING` command alongside a final
message outcome. Operators investigate manually. External send acknowledgement and outcome
persistence are separate, so a send may have occurred without a recorded outcome.

Submission serializes on the application row. The application/key unique constraint and a current
read resolve concurrent submissions and stale JPA snapshots. Replays preserve data and the
persistence context. The [queue lookback](../engineering/engineering-notes.md#command-queue-and-message-storage)
can leave late-committing messages queued indefinitely.

## Related contracts

- [Message storage and queue](../engineering/engineering-notes.md#command-queue-and-message-storage).
- [Decision history](../decisions/0002-durable-application-messages.md) and
  [outcome transactions](../decisions/0003-message-and-command-outcome-transactions.md).
- [Embedded and HTTP integration tests](../../../identity-integration-tests/src/test/java/vg/identity/service/ApplicationMessagingIntegrationTest.java).
