- messaging
  - can we sent also our internal messages? Not app only? SEND_APPLICATION_MESSAGE ???
  - what about more complicated then just text structures? (http links, html)
    - do we need some validations? Like do not allow js...
  - we need some rate limit for apps. Let`s say 1K messages per hour. Must be configurable using UI and displaying the current usage.
- messaging
  - we need some rate limit for apps. Let`s say 1K messages per hour. Must be configurable using UI and displaying the current usage.
- ??? CurrentUserService >>> CurrentPrincipalService


PrincipalStatus is not actually handled

- APi-keys
  - still are marked as Активний when ttl is elapsed (may be we shall mark it whe ttl left is less then month)
  - we can delete it after it is revoked (may be with some delay)
- prohibit to create user without consent
- rework user to workspace binding
  - create new action CONFIRM_EMAIL_AND_CREATE_USER and carry `displayName` to be used for principal. Allow user to edit it on creation stage
- introduce UserMetadata (displayName, locale) object.
  - consider to made it auto encrypted/decrypted
  - attach it to user
  - make it overwritable Principal|
- work on views !!!!
- delete /me endpoint and related code 
- we may want to check 'princinal is verified and has type=application' instead of applicationRepository.existsById(apiKey.getPrincipal().getUniqueId())
- shall we use url instead of id? vg.identity.embedded.application-unique-id  delete  `TelegramBot getTelegramBot(UniqueId applicationUniqueId)`
- rework user with email creation similar to Telegram. Means do not create user until email is verified. Just create channel + action. And create user when channel is verified



- Rename (UI - Підтвердження каналу...)
- channel.verification.consent.checkbox=Я погоджуюся з умовами використання  >>> Я даю згоду на обробку моїх персональних даних відповідно до <Політики конфіденційності> та розумію свої права.
- if there is no Telegram channel attached - suggest to create one
  - Short instruction "After you push the button - Telegram Bot will be opened. Within bot press /start and it is it"
  - On user pushed button - prepare Telegram channel attachment flow and redirect user to bot.
- add Application user relation (extend application view to show users)
- extend workspace view to show users (members + app users)
- add roles assignment with workspace and application for user
- add create user view without email (supposed to be used by OWNER only)
