# Open decisions

## Documentation governance

Decide whether to require UI/API documentation within three links of the root README in the
constitution. [Constitution governance](../../.specify/memory/constitution.md#governance).

## REST client submission retries

Decide whether the typed client retries automatically. Any submission retry must reuse the request's
idempotency key and preserve the single-attempt delivery policy.

## Align embedded and REST client submission exceptions

The embedded API exposes domain exceptions. The REST client exposes Spring HTTP errors. Decide
whether the client translates `409 MESSAGE_IDEMPOTENCY_CONFLICT` and `422 MESSAGE_DELIVERY_UNAVAILABLE`
to their public exceptions. Preserve generic HTTP errors for other responses and keep translated
exceptions free of raw response bodies. Verify both translations and fallback in client and conformance
tests. [Current API](api/identity-application-api.md#application-messages).

## Messaging queue and concurrency

Add MySQL coverage proving competing transactions cannot both claim the same command, including
the optimistic-lock loser. [Queue contract](engineering/engineering-notes.md#command-queue-and-message-storage).

## Telegram phone disclosure replay

Define how to accept ordinary repeat delivery and new shares while rejecting old contact updates
replayed after revocation. Verify new shares, replay after revoke, and rollback.
[Current contact handling](logic/authentication-and-recovery.md#invariants-and-consistency) and
[disclosure ADR](decisions/0001-telegram-shared-phone-disclosure.md).

## Live Telegram profile linking

Verify the handoff with a disposable account and a configured Telegram Mini App bot. Open the link
from [My profile](ui/profile.md#link-telegram), finish linking in Telegram, and confirm that profile Refresh shows Linked.

## App-wide visual redesign

Complete the physical touch and screen reader checks in the
[design sign-off checklist](../../UI_DESIGN_SIGN_OFF.md).
