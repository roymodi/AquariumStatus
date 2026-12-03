# AquariumStatus

Android companion app for the existing ESP8266/ESP12F aquarium controller.

## Project goals

- Read the existing aquarium bot conversation using the user's Telegram personal-account session (MTProto).
- Do not require the Telegram Android app to be installed or opened.
- Do not modify the ESP12F firmware or its Telegram message format.
- Show aquarium temperature, controller time/date, Pump OUT state, Pump IN state, Wi-Fi state, and recent controller events.
- Keep the Android account session on-device and protect it with Android secure storage.

## Existing firmware message format

The app must recognize the messages already emitted by the firmware, including:

- `ESP STATUS` with `Time`, `Weekday`, `Month`, `Temperature`, `GPIO OUT`, `GPIO IN`, and `WiFi`.
- `WATER TEMPERATURE` with `Temperature` and `Time`.
- Controller events such as `ESP8266 started`, `WiFi connected`, NTP success/failure, water-change started/finished, and pump state changes.
- Existing command/help text: `pump out test`, `pump in test`, and `stop`.

## Existing controller behavior to preserve

The supplied firmware currently describes automatic water changes on Sunday and Thursday at 9:00 AM: Pump OUT for 7 minutes, a 53-minute wait, then Pump IN for 7 minutes. Temperature notifications are sent hourly. The Android app is a read-only status companion; it must not change this firmware behavior.

## Important Telegram architecture note

Telegram Bot API `getUpdates` is for incoming updates to the bot; it is not a chat-history API for messages sent by the bot. A second Bot API poller can also interfere with the ESP's existing `getUpdates` polling. Therefore this app must not use the bot token or poll the Bot API for history. It will use Telegram's client API (MTProto) with the user's own Telegram account to read the selected bot conversation.

## Security

- Never commit the bot token, Telegram `api_hash`, login code, 2FA password, Wi-Fi password, or an authenticated Telegram session.
- Obtain Telegram application credentials (`api_id` and `api_hash`) from the official Telegram developer portal and keep secrets out of Git.
- Login codes and 2FA passwords must be entered only by the account owner in the app. Never send them in chat.
- Store session material only in protected app-private storage; provide a logout / clear-session action.
- Do not log authentication data or message contents containing secrets.

## Initial development plan

1. Create a native Android project with a simple aquarium dashboard.
2. Add a Telegram MTProto client and secure account sign-in.
3. Let the user select the aquarium bot conversation.
4. Read recent messages and parse the known firmware formats.
5. Display the latest status and an event history; clearly show stale/unknown values rather than guessing.
6. Add reconnect, logout, and session-reset handling.
7. Build and test the APK on Android 16.

## Current status

Repository initialized with this project specification. Android application source and build configuration are not yet added.