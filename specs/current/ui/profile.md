# Profile UI

Signed-in users open **My profile** at `/profile` from the main drawer. The read-only page shows the
active account's display name and username above separate Email and Telegram cards using the shared panel style. The cards stack
at narrow widths. Email addresses carry individual verification labels.

The Telegram card shows connection status and, for each linked account, its Telegram user ID and
any saved name, username, shared phone number, and verification date. Unavailable values are omitted.

## Link Telegram

**Link Telegram** is available when the account has a verified email and a password, the configured
bot is available, and Telegram is unlinked. The page explains why linking is unavailable.

The confirmation dialog focuses the password field and clears it after every attempt. A successful
confirmation shows **Open Telegram**, **Copy link**, and the expiry in the Telegram card. Refresh reads the current
connection status and clears the displayed link. A failed profile read clears account details and
leaves Refresh available.

The [authentication UI](authentication.md#email-verification-and-telegram) owns the Mini App handoff.
See [binding rules](../logic/authentication-and-recovery.md#telegram), the [shared UI standard](ui-consistency.md),
and [profile UI tests](../../../identity-frontend-vaadin/src/test/java/vg/identity/frontend/vaadin/auth/AccountProfileViewTest.java).
