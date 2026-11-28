# App-wide UI design sign-off

The rollout uses the approved profile-led design and the
[shared UI standard](specs/current/ui/ui-consistency.md).

## Route inventory

Chrome opened every route and administrative tab at 1240 and 320 CSS px using English and
Ukrainian across light and dark appearance. Dialogs and alternate journey states are covered by
the Gradle suite and the browser samples below.

| Route | Surface |
| --- | --- |
| `/admin/workspaces/:workspaceId` | Workspace summary, Applications, Roles, Users |
| `/login` | Sign-in and native validation |
| `/admin/workspaces` | Workspace collection and creation |
| `/admin/applications/:applicationId` | Application summary, Members, Messages, Claims, API keys |
| `/admin/role-templates` | Templates, tree, editor |
| `/admin/user-permissions` | Permission tree, picker, and inspector |
| `/admin/users` | User guidance |
| `/admin/users-channels` | Channel guidance |
| `/about` and `/` | About and its route alias |
| `/profile` | Account and Telegram cards, password dialog, and link result |
| `/recover/password` | Recovery request and neutral result |
| `/reset/password/:id?` | Reset form, unavailable link, and outcome |
| `/verify/email/:id?` | Verification, consent, credentials, and result |
| `/login/telegram` | Mini App authentication, fallback, consent, and result |

## Rollout checks

- [x] Apply the shared layouts to all routes and tabs and publish the before-and-after comparisons.
- [x] Verify 200% Chrome zoom across public tasks, collections, details, and profile. At 320 CSS px,
  check contained grid scrolling, sampled text contrast, recovery focus, long draft dismissal,
  delete cancellation, row navigation, active-tab Refresh, and API key dialog geometry.
- [x] Run the full Gradle suite. All 1,340 tests pass, including anonymous theme loading, permission
  and refresh recovery, empty and pending states, validation, outcomes, and one-time links.
- [x] In 320 CSS px touch emulation, verify the header stays at the top while scrolling and the
  drawer, theme, and language controls remain usable.
- [ ] On a physical touch device, check drawer and tab navigation, grid scrolling, and modal dismissal.
- [ ] With a screen reader, check headings, table and dialog announcements, and status transitions.
- [ ] Verify the live [Telegram handoff](specs/current/open-decisions.md#live-telegram-profile-linking)
  with a disposable account and configured Mini App bot.
