<p align="center">
  <img src="docs/app-lock-logo.svg" alt="App Lock logo" width="96" height="96">
</p>

<h1 align="center">App Lock</h1>

<p align="center">Lock selected apps on Android with a PIN or biometrics.</p>

<p align="center">
  <a href="#installation">Installation</a> ·
  <a href="#usage">Usage</a> ·
  <a href="#troubleshooting">Troubleshooting</a>
</p>

<p align="center">
  <img src="docs/screenshots/redmi.png" alt="App Lock on a Redmi phone, showing the lock screen, PIN keypad, settings, and keypad at 130% text size">
</p>

## Installation

You need JDK 17 and the Android SDK with Platform 35, Build Tools 35.0.0, and Platform Tools. Set [`ANDROID_HOME`](https://developer.android.com/tools/variables) to the SDK directory and add its `platform-tools` directory to your `PATH` so you can run `adb`.

```sh
git clone https://github.com/0alfajar/app-lock.git
cd app-lock
```

Connect an Android 11 or later device with USB debugging enabled and approve the connection on the device.

**Windows (PowerShell)**

```powershell
.\gradlew.bat assembleDebug
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
```

**macOS and Linux**

```sh
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Usage

App Lock runs locally on Android 11 and later. Selected apps lock again when you leave them or turn off the screen.

1. Open **App Lock** and create a four-digit PIN.
2. Follow the setup prompt to enable the App Lock service in Android's **Accessibility** settings.
3. Return to App Lock and turn on the switch next to each app you want to lock.
4. Open a selected app and enter your PIN. Go to the home screen, then reopen the same app to confirm it asks for your PIN again.

To try biometric unlock, open App Lock's settings and use the biometric test. Fingerprint and face unlock depend on which methods Android makes available to App Lock. You can also enable automatic biometric prompts. The PIN works without biometrics.

## Permissions and local storage

App Lock uses Android's Accessibility service to detect which app is in the foreground and show the lock screen. The service must stay enabled and connected for app locking to work. App selections and a salted PIN hash are stored on the device. Android handles biometric authentication. App Lock does not request internet access.

## Troubleshooting

**A selected app opens without a prompt.** Check the service status in App Lock. If the service is disconnected, use the reconnect action, then switch the App Lock service off and back on in Android's Accessibility settings.

**App locking stops after clearing recent apps on Xiaomi or Redmi.** On devices that support it, use Xiaomi's background app lock to keep App Lock running when you use **Clear all**. See [Xiaomi's setup instructions](https://www.mi.com/my/support/faq/details/KA-524985/).

## Project layout

App Lock is a single Android application module written in Kotlin with native Android APIs.

| Directory | Contents |
| --- | --- |
| [`ui`](app/src/main/java/id/applock/ui/) | App selection, settings, and PIN screens. |
| [`core`](app/src/main/java/id/applock/core/) | Preferences, PIN verification, biometrics, and unlock sessions. |
| [`gate`](app/src/main/java/id/applock/gate/) | Accessibility service and lock screen presentation. |
| [`res`](app/src/main/res/) | Themes, strings, icons, and service configuration. |
