# AS App Lock

<div align="center">

**Cross-Platform Privacy & App Locker for Android and Windows 10/11**

Deep Purple (`#7C3AED`) • Electric Blue (`#3B82F6`) • Dark Navy (`#0B1026`)

![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20Windows%2010%2F11-7C3AED)
![Android](https://img.shields.io/badge/Android-Kotlin%20%2B%20Jetpack%20Compose-3B82F6)
![Windows](https://img.shields.io/badge/Windows-C%23%20%2B%20.NET%2010%20WPF-2563EB)
![License](https://img.shields.io/badge/License-MIT-10B981)

</div>

---

## Overview

**AS App Lock** protects your private applications on both **Android (8.0–15+)** and **Windows 10 / 11** using supported platform APIs, strong local cryptography, and zero cloud uploads.

Android and Windows projects live cleanly in the same repository while sharing consistent branding, UX patterns, and security standards:

```text
AS-App-Lock/
├── app/                          # Android app (Kotlin, Jetpack Compose, Material 3, Room)
├── gradle/                       # Gradle Version Catalog & wrapper config
├── windows/
│   ├── AsAppLock.sln             # Windows desktop solution
│   ├── AsAppLock.Windows/        # WPF app (C#/.NET 10, DPAPI, Credential Manager, Windows Hello)
│   └── AsAppLock.Windows.Tests/  # xUnit tests for crypto, DPAPI persistence & session management
├── docs/
│   └── preview.html              # Standalone interactive browser UI preview
├── LICENSE                       # MIT License
└── README.md
```

---

## Features

### Android (`app/`)
- **Onboarding & Setup**: Welcome screen with transparent permission explanations, 4- or 6-digit PIN setup, biometric opt-in, and one-time `XXXX-XXXX` Recovery Key.
- **Dashboard & All Apps**: Honest security status indicator (never claims **Protected** unless monitoring is active), master toggle, total/locked counters, quick access, search, filters, and multi-select batch lock/unlock.
- **Real-Time Locking**: `AccessibilityService` (`canRetrieveWindowContent="false"`) primary detector + optional `UsageStatsManager` fallback foreground service (`specialUse` FGS compliant on Android 14+).
- **Secure Auth Screen (`LockActivity`)**: `FLAG_SECURE` screen-capture protection, customizable themes, shake feedback, `BiometricPrompt`, progressive lockout, and Forgot PIN recovery.
- **Extras**: Optional CameraX intruder selfie (local storage only), auto-lock newly installed apps, optional notification preview redaction (`NotificationListenerService`), Dark/Light/System theme.
- **Storage**: `PBKDF2WithHmacSHA256` (120,000 iterations, random 16-byte salt) + Android Keystore `AES256_GCM` `EncryptedSharedPreferences` + Room DB + `allowBackup="false"`.

### Windows 10 & 11 (`windows/`)
- **6 Sidebar Views**: **Dashboard**, **My Apps**, **Protected Apps**, **Security**, **Settings**, and **Activity History**.
- **App Discovery with Native Icons**: Scans installed desktop apps from the Windows Registry and extracts crisp shell icons via `SHGetFileInfo`.
- **Real-Time Foreground Protection**: Uses `SetWinEventHook(EVENT_SYSTEM_FOREGROUND)` (no keyboard hooks, no window text reading) to minimize protected windows and present the topmost `LockWindow` overlay until authenticated.
- **Authentication Options**: 4- or 6-digit **PIN**, optional **Master Password**, **Windows Hello** (`UserConsentVerifier` WinRT API), and one-time **Recovery Key**.
- **Secure Local Storage**:
  - Salted `PBKDF2-SHA256` (120,000 iterations) credential hashes stored in **Windows Credential Manager** (`CredWriteW` / `CredReadW`).
  - Settings, protected app list, and persistent **Activity History** encrypted at rest with **Windows DPAPI** (`CryptProtectData` / `CryptUnprotectData`, `CurrentUser` scope).
- **Desktop Integration**: System Tray icon with context menu (**Open**, **Pause/Resume**, **Lock Dashboard Now**, **Exit**), balloon intruder alerts, optional **Launch at Windows Startup** (`HKCU\...\Run`), and `Win+L` session-lock relocking.
- **Customization**: Live **Dark Navy / Light Mode** toggle and 4 customizable Lock Screen themes (**Cosmic Purple**, **Electric Blue**, **Midnight Minimal**, **Frosted Aurora**).

---

## Security Architecture

```mermaid
flowchart LR
    A["Protected App Launched"] --> B["Foreground Detector"]
    B -->|"Android: AccessibilityService / UsageStats"| C["SessionManager Check"]
    B -->|"Windows: SetWinEventHook"| C
    C -->|"Session Expired / Unauth"| D["Secure Lock Screen"]
    D --> E["PBKDF2-SHA256 + Constant-Time Check"]
    D --> F["BiometricPrompt / Windows Hello"]
    E -->|"Verified"| G["Grant Session & Return to App"]
    F -->|"Verified"| G
```

---

## Build & Installation

### Android
**Requirements**: JDK 17, Android SDK 35

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Install on connected device (USB debugging enabled)
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.asapplock/.MainActivity
```

Output: `app/build/outputs/apk/debug/app-debug.apk`

> **Android 13+ note:** For sideloaded installs, if Accessibility is greyed out, open **App Info → ⋮ → Allow restricted settings**.

### Windows 10 & 11
**Requirements**: Windows 10 (1809+) or Windows 11, .NET 10 SDK (or newer)

```powershell
# Run unit tests
dotnet test windows/AsAppLock.Windows.Tests/AsAppLock.Windows.Tests.csproj -c Release

# Build Release executable
dotnet build windows/AsAppLock.Windows/AsAppLock.Windows.csproj -c Release

# Publish standalone executable
dotnet publish windows/AsAppLock.Windows/AsAppLock.Windows.csproj -c Release -r win-x64 --self-contained false
```

Output: `windows/AsAppLock.Windows/bin/Release/net10.0-windows10.0.19041.0/AsAppLock.Windows.exe`

---

## Interactive Browser Preview

Open [`docs/preview.html`](docs/preview.html) in any browser to click through the full interactive Windows dashboard layout and lock screen preview (demo PIN: **`1234`**).

---

## Privacy Commitment

- Zero cloud servers, analytics SDKs, or telemetry.
- Plaintext PINs, passwords, and recovery keys are never stored or logged.
- Monitoring inspects only foreground package/process names — never screen text, keystrokes, or document contents.

---

## License

Released under the [MIT License](LICENSE).
