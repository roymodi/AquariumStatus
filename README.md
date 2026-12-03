# AquariumStatus

Native Android companion dashboard for the existing ESP8266/ESP12F aquarium controller.

## Current implementation

The first Android source milestone is in `app/`:

- Jetpack Compose dashboard for water temperature, controller time/date, Pump OUT, Pump IN, and Wi-Fi.
- Parser for the firmware's exact `ESP STATUS` and `WATER TEMPERATURE` message formats.
- Recent event list for imported controller messages.
- Manual message-import mode so the parser and dashboard can be tested before Telegram integration.
- Android project uses Java 17, Kotlin 2.0.21, AGP 8.10.1, Gradle 8.11.1, and compile SDK 36.

**Important:** this milestone does not yet log in to Telegram or automatically read chat history. The manual import field is a test bridge, not the final connection. The app must not be described as Telegram-connected until the TDLib Android native library is built, packaged, and tested.

## Telegram architecture

The app is intended to use the user's Telegram personal account through Telegram's official TDLib client library (MTProto). It must not use the ESP's bot token or run another Bot API `getUpdates` poller: that endpoint is for incoming bot updates, not bot-message chat history, and another poller can interfere with the ESP listener.

TDLib's official Android example builds native libraries for Android ABIs. The native build and Android authentication/chat-selection integration are a separate next milestone. Official references:

- [TDLib documentation](https://core.telegram.org/tdlib/docs/)
- [TDLib Android build example](https://github.com/tdlib/td/tree/master/example/android)
- [Telegram messages.getHistory](https://core.telegram.org/method/messages.getHistory)

## Build on Windows / VS Code

Requirements:
- JDK 17
- Android SDK with platform 36 and build-tools installed
- Android SDK configured in `local.properties` (Android Gradle Plugin can also use `ANDROID_HOME`)

From PowerShell, in the project folder:

```powershell
# Generate wrapper files in a temporary empty folder using your existing Gradle 8.5.
$wrapperTemp = "$env:TEMP\aquarium-wrapper"
New-Item -ItemType Directory -Force $wrapperTemp | Out-Null
Push-Location $wrapperTemp
& "D:\vscode\Android\WeatherWidget\gradle-bin\gradle-8.5\bin\gradle.bat" wrapper --gradle-version 8.11.1
Pop-Location

# Copy wrapper scripts and JAR into the AquariumStatus project.
Copy-Item "$wrapperTemp\gradlew" ".\gradlew"
Copy-Item "$wrapperTemp\gradlew.bat" ".\gradlew.bat"
New-Item -ItemType Directory -Force ".\gradle\wrapper" | Out-Null
Copy-Item "$wrapperTemp\gradle\wrapper\gradle-wrapper.jar" ".\gradle\wrapper\gradle-wrapper.jar"

# Build the debug APK (the wrapper downloads Gradle 8.11.1).
.\gradlew.bat assembleDebug
```

APK output after a successful build:

`app\build\outputs\apk\debug\app-debug.apk`

Install on the connected phone:

```powershell
C:\platform-tools\adb.exe install -r .\app\build\outputs\apk\debug\app-debug.apk
```

If your Android SDK is not detected, create `local.properties` in the repository root with your actual SDK path, for example:

```properties
sdk.dir=C\:\\Users\\YOUR_WINDOWS_USER\\AppData\\Local\\Android\\Sdk
```

Do not commit `local.properties`.

## Firmware behavior and message fields

The app does not modify firmware. It parses:

- `ESP STATUS`: `Time`, `Weekday`, `Month`, `Temperature`, `GPIO OUT`, `GPIO IN`, and `WiFi`.
- `WATER TEMPERATURE`: `Temperature` and `Time`.
- Other messages are retained as events in the dashboard.

The supplied controller schedule remains Sunday and Thursday at 9:00 AM: OUT pump 7 minutes, 53-minute wait, then IN pump 7 minutes. Temperature notifications remain hourly.

## Security requirements for the Telegram milestone

- Never commit the bot token, `api_hash`, login code, 2FA password, Wi-Fi password, or Telegram session files.
- Obtain `api_id` and `api_hash` from [my.telegram.org](https://my.telegram.org); keep them in local configuration, not Git.
- Enter login codes and 2FA passwords only inside the app.
- Store TDLib session data in app-private storage, encrypt its database with a locally generated key, and implement logout/session clearing.
- Keep the first Telegram milestone read-only.

## Roadmap

1. [x] Native Android project and dashboard.
2. [x] Parser for current firmware status and temperature messages.
3. [ ] Build/package TDLib native Android libraries for supported ABIs.
4. [ ] Telegram personal-account sign-in (OTP and optional 2FA entered on-device).
5. [ ] Select the existing aquarium bot conversation.
6. [ ] Load recent history and receive new messages; persist events locally.
7. [ ] Reconnect, logout, secure session reset, and stale-data indication.
8. [ ] Build and test APK on Android 16 / Mivi One.
