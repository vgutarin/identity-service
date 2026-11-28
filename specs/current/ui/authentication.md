# Authentication UI

Public Vaadin routes use bounded task panels with the brand, compact language selector, localized
headings, and single-column forms or outcomes in English and Ukrainian.
Authenticated browser users are redirected to the application shell.
[Shared UI standard](ui-consistency.md).

| Route | Purpose |
| --- | --- |
| `/login` | Username/password sign-in and password recovery link. |
| `/recover/password` | Request a password reset. |
| `/reset/password/:id?` | Set a password using a reset action key. |
| `/verify/email/:id?` | Confirm email, with consent or account setup if required. |
| `/login/telegram` | Authenticate from Telegram Mini App init data. |

## Login and recovery

Sign-in uses the native form and localizes required-field errors and the password reveal control. An invalid submission
focuses the first invalid field. Editing a field clears its error when valid.

Password recovery accepts blank, malformed, and valid addresses. A malformed address can show a
format hint. Every submission, including a service failure, ends at the same neutral status.
Focus moves to that status, with Login next in keyboard order.

A valid reset key opens a form requiring the new password twice. A missing, invalid, or expired key offers a new
recovery request. Failed submission retains the form and shows a safe persistent error. A successful
reset expires other registered browser sessions and attempts sign-in and redirect to `/`.

## Email verification and Telegram

Verification asks for missing consent before proceeding. Pending users then set a display name and
password. Existing users verify directly. Provisioning errors preserve the draft. Focus moves to
Display name when the form opens and to the persistent status after success. An optional Telegram
binding link follows that status.

Telegram login reads WebApp init data. It signs in, greets an unbound user, asks for consent or
credentials, or shows a retryable neutral failure. Consent requires an affirmative user action.
Focus goes to the consent checkbox, terminal greeting, or Retry as each state appears.

## Related contracts

- [Authentication and recovery](../logic/authentication-and-recovery.md).
- [Profile UI](profile.md) describes how signed-in users request a Telegram link.
- [Public journey tests](../../../identity-frontend-vaadin/src/test/java/vg/identity/frontend/vaadin/auth/)
  and [shared form tests](../../../identity-frontend-vaadin/src/test/java/vg/identity/frontend/vaadin/ui/).
