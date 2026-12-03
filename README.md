# AquariumStatus

Native Android dashboard for the existing ESP8266/ESP12F aquarium controller.

## Current Android implementation

- Jetpack Compose dashboard: water temperature, controller time/date, Pump OUT, Pump IN, and Wi-Fi.
- Parser for the firmware's existing `ESP STATUS` and `WATER TEMPERATURE` messages.
- Telegram personal-account connection through TDLib.
- QR-code authorization flow; the app does not show a phone-number input.
- Encrypted TDLib database key and encrypted API credentials using Android Keystore.
- Conversation list, aquarium conversation selection, recent message-history import, and live incoming message updates.
- Manual message import remains available for testing.
- Telegram integration is read-only: the app does not send pump commands.

**Build verification:** GitHub Actions must complete successfully for the latest commit before this source update can be called a verified APK. QR authorization and message reading must also be tested with the owner's Telegram account on a real device.

## Connect Telegram

1. Install the latest APK built from this repository.
2. Create Telegram application credentials at [my.telegram.org](https://my.telegram.org) → **API development tools**.
   - App title: `AquariumStatus`
   - Short name: `aquariumstatus`
   - Platform: Android
3. Open AquariumStatus and enter the `api_id` and `api_hash` in the Telegram connection section.
4. Tap **Connect Telegram**.
5. The app requests a Telegram QR login. Approve it from a Telegram session that is already signed in. If the QR is shown on the same phone, tap **Open Telegram to approve** to try Telegram's `tg://login?token=...` link. Otherwise scan the displayed QR using Telegram's **Settings → Devices → Link Desktop Device** on another logged-in device.
6. After Telegram reports connected, choose the conversation where the ESP12F bot sends aquarium updates.

Telegram may ask for additional account verification depending on the account/session. QR login does not bypass Telegram account security. The app itself does not request or display a phone-number field.

## Important Telegram behavior

- TDLib is a Telegram client library; it signs in as the user's personal Telegram account and can read the chats that account can access.
- The ESP12F firmware and its existing bot token/chat destination are not changed by this Android project.
- The Bot API `getUpdates` endpoint is not used. It receives updates sent to a bot and is not a general bot-message history API; a second poller could interfere with the ESP's existing listener.
- The app reads text messages from the selected conversation and parses the existing controller format.

## Firmware behavior and message fields

The app does not modify firmware. It parses:

- `ESP STATUS`: `Time`, `Weekday`, `Month`, `Temperature`, `GPIO OUT`, `GPIO IN`, and `WiFi`.
- `WATER TEMPERATURE`: `Temperature` and `Time`.
- Other text messages are retained as events in the dashboard.

The supplied controller schedule remains Sunday and Thursday at 9:00 AM: OUT pump 7 minutes, 53-minute wait, then IN pump 7 minutes. Temperature notifications remain hourly. These timings are documented for reference only; the app does not control them.

## Security

- Do not commit Telegram `api_hash`, login codes, 2FA passwords, bot tokens, Wi-Fi passwords, or TDLib session data.
- API credentials are entered locally in the app and encrypted with an Android Keystore-backed key.
- TDLib's local database is encrypted with a random database key protected by Android Keystore.
- Login approvals happen in Telegram. Never share a login QR code or approval link with anyone.
- Android app backup is disabled to avoid backing up the local Telegram session database.

## Build on Windows / VS Code

Requirements:
- JDK 17
- Android SDK platform 36 and Android build-tools
- Gradle wrapper 8.11.1

From PowerShell in the repository folder:

```powershell
.gradlew.bat assembleDebug
```

APK output:

`app\build\outputs\apk\debug\app-debug.apk`

Install on a connected phone:

```powershell
C:\platform-tools\adb.exe install -r .\app\build\outputs\apk\debug\app-debug.apk
```

If Android SDK is not detected, create `local.properties` in the repository root with your actual SDK path. Do not commit `local.properties`.

## Telegram library

- [Official TDLib documentation](https://core.telegram.org/tdlib/)
- [Official TDLib QR authentication method](https://core.telegram.org/tdlib/docs/classtd_1_1td__api_1_1request__qr__code__authentication.html)
- [Prebuilt Android TDLib package and source](https://github.com/AkashPriyadarshii/tdlib-android)

The project uses the prebuilt Android TDLib core artifact from Maven Central to avoid requiring a local C++/NDK build on the user's Windows PC.

## Roadmap

1. [x] Native Android project and dashboard.
2. [x] Parser for current firmware status and temperature messages.
3. [x] Add TDLib Android dependency and QR login UI/client source.
4. [x] Load Telegram chat list and select the aquarium bot conversation.
5. [x] Read selected conversation history and live text messages.
6. [ ] Verify GitHub Actions build and fix any compile issues.
7. [ ] Test QR approval and real aquarium messages on Mivi One / Android 16.
