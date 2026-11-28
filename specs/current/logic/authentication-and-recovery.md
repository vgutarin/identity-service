# Authentication and recovery

An action token is a single-use, expiring secret for email confirmation, Telegram binding, or
password reset. Consumption checks the hash, type, and expiry under a lock. Invalid and used
tokens fail without exposing account or token state. [Token settings](../engineering/configuration.md#action-tokens).

## Email and passwords

Email confirmation collects missing personal-data consent and provisions credentials for pending
users. It verifies the email channel, consumes the token, and can offer a Telegram binding link.
Invited users set their initial password through confirmation. Consent is recorded on successful
identity establishment or confirmation.

Password recovery returns a neutral outcome. It sends reset mail only for verified email
channels attached to a user, subject to per-client rate limiting and per-email cooldown.
Reset changes the password and consumes the token after validation. Passwords require at least
10 characters, with lowercase, uppercase, and a digit. A rejected password leaves the token usable.
[Session and rate-limit scope](../engineering/engineering-notes.md#authentication-runtime).

## Telegram

Telegram login checks the WebApp `initData` signature and age with the configured bot. Bound users
authenticate and unbound users receive a greeting. Email confirmation or binding through Telegram
can require consent and provisioning. Binding rejects conflicts with another user.
[Application authentication consent](../api/identity-application-api.md#consent-gate-data-safety).

Profile reads and binding-link requests resolve the active authenticated human account. Profile
reads project the attached Telegram channels' identifiers and verification dates and use saved
names, usernames, and shared phone numbers when channel metadata matches the Telegram identifier.
Issuance requires a verified email, the current password, a configured bot, and no attached Telegram channel.
Password confirmation is limited to five attempts per account per ten minutes per service instance.
Each new binding link invalidates earlier binding links for that account. Self-service links expire
within ten minutes and use the stored account version to reject links after a password change.

Binding-link issuance and redemption serialize on the account. Redemption verifies signed Telegram
proof, locks and rechecks the token, and rejects conflicting or already-linked accounts. Self-service
redemption rechecks account eligibility. Channel attachment and token consumption commit together.

## Invariants and consistency

Phone sharing accepts a private-chat self-contact when sender and contact IDs match and resolve
to an established, consented Telegram user. It normalizes to E.164, updates the encrypted global
Telegram channel phone, and sets disclosure for that bot's application membership. The number is
contact data and does not establish independent phone verification.

Invalid, provisional, unconsented, and third-party contacts make no change. Webhook authentication
uses the application and validated bot ID. A bot replacement invalidates the old secret. Same-bot
rotation retains it. Bots without stored IDs cannot authenticate updates.

A repeated valid contact replaces the same value and flag. Update IDs are not stored, so a replay
after revocation can re-enable disclosure. [Open replay decision](../open-decisions.md#telegram-phone-disclosure-replay).

## Evidence

- [Action processing tests](../../../identity-logic/src/test/java/vg/identity/service/IdentityActionTokenProcessorServiceIntegrationTest.java).
- [Telegram phone tests](../../../identity-logic/src/test/java/vg/identity/service/TelegramPhoneWebhookServiceIntegrationTest.java).
