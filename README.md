<div align="center">

# صلاتي · Salati

**An Android prayer times, Adhan, Adhkar, Qibla, and community app — paired with a dedicated management companion app.**

*تطبيق أندرويد لمواقيت الصلاة والأذان والأذكار والقبلة والمجتمع، مع تطبيق إدارة مستقل للمالك والمشرفين.*

![Version](https://img.shields.io/badge/version-V1.0.0(Beta)-0F766E?style=flat-square)
![Platform](https://img.shields.io/badge/platform-Android%20(API%2024--37)-3DDC84?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
![Firebase](https://img.shields.io/badge/Firebase-Firestore%20%7C%20Auth%20%7C%20Storage%20%7C%20Functions-FFCA28?style=flat-square&logo=firebase&logoColor=black)
![License](https://img.shields.io/badge/license-MIT-blue?style=flat-square)

</div>

---

## Overview

**Salati** is a multi-module Android project built with Kotlin, Jetpack Compose, Material 3, and Firebase. It consists of two apps sharing a common data, authentication, and design layer:

- **Salati (`:app`)** — The end-user Islamic companion app featuring accurate prayer times, Adhan alerts, ordered Adhkar, Qibla direction, a digital Sebha, community forum, and in-app support chat.
- **Salati Management (`:management`)** — A dedicated administration app for the owner and approved admins to manage support conversations, review/revoke admin access, moderate community posts, and adjust prayer and date settings.

---

## Features

### Salati (`:app`)
- **Prayer Times & Adhan Alerts**: Location-based prayer schedule with a foreground Adhan service and an alert overlay that automatically closes when Adhan finishes to preserve battery.
- **Adhkar**:
  - Complete **Morning** and **Evening** Adhkar (29 items each, ordered in the Hisn al-Muslim / Sheikh Mishary Rashid Alafasy sequence).
  - **After-Prayer** and **Sleep** Adhkar.
- **Qibla Compass**: Real-time Qibla direction using device sensors and location services.
- **Digital Sebha**: Clean interactive tasbih counter.
- **Community Forum**: Share and interact with community posts in real time.
- **In-App Support Chat**: Direct messaging channel with the management team.
- **Accounts & Persistent Profile**: Google Sign-In via Android Credential Manager with cloud-synced display names (no repeated name prompts after sign-in).
- **Settings**: App preferences and version details.

### Salati Management (`:management`)
- **Support Inbox**: Receive and reply to user support conversations in real time.
- **Admin & Role Management**: Review incoming admin access requests, approve/suspend/reject accounts, and completely remove admins (cleaning up profiles and requests).
- **Persistent Admin Profiles**: Cloud-synced full name and phone number per admin account.
- **Prayer & Hijri Date Controls**: Owner tools for prayer adjustments and date configuration.
- **Forum Moderation**: Monitor and manage community content.
- **System & Diagnostics Panel**: View version status and management controls.

---

## Project Structure

```text
.
├── app/                        # Salati user application (:app)
│   └── src/main/java/com/example/
│       ├── auth/               # Google Sign-In & Credential Manager
│       ├── data/               # Repositories, Adhkar data & local stores
│       ├── domain/             # Core models & business logic
│       ├── receiver/           # Broadcast receivers
│       ├── service/            # Adhan foreground service
│       └── ui/                 # Jetpack Compose screens & alert overlay
├── management/                 # Salati Management app (:management)
│   └── src/main/java/com/example/admin/
│                               # Admin inbox, owner panels & profile tools
├── functions/                  # Firebase Cloud Functions
├── firestore.rules             # Cloud Firestore security rules
├── firestore.test.js           # Firestore security rules emulator tests
├── storage.rules               # Firebase Storage security rules
├── storage.test.js             # Storage security rules emulator tests
├── gradle/libs.versions.toml   # Centralized dependency version catalog
└── .github/workflows/
    ├── build-apk.yml           # CI APK builder (debug / release)
    └── release.yml             # Signed APK & AAB GitHub Release workflow
```

---

## Tech Stack

| Category | Technology |
| --- | --- |
| Language | Kotlin `2.4.21` |
| UI | Jetpack Compose (BOM `2026.06.01`) & Material 3 |
| Architecture | MVVM with StateFlow, Coroutines & Navigation Compose |
| Build System | Gradle (Kotlin DSL) & Android Gradle Plugin `9.1.1` |
| SDK Levels | `minSdk 24` · `targetSdk 37` · `compileSdk 37` |
| Backend | Firebase BoM `35.1.0` (Firestore, Auth, Storage, Functions) |
| Authentication | Jetpack Credential Manager & Google Identity (`googleid`) |
| Location & Media | Play Services Location, Coil Compose |
| Local Storage | Jetpack DataStore Preferences |
| Testing | JUnit, Robolectric, Firebase Emulator Rules Tests |

---

## Getting Started

### Prerequisites
- **JDK 21** (Temurin recommended)
- **Android Studio** with Android SDK Platform **37**
- A **Firebase project** with Authentication (Google Sign-In), Cloud Firestore, Storage, and Functions configured
- **Node.js** (optional, for running Firebase security rules tests)

### Local Setup

1. **Clone the repository**
   ```bash
   git clone https://github.com/<your-username>/<your-repo>.git
   cd <your-repo>
   ```

2. **Add Firebase configuration**
   Place your Firebase config files in both modules (or provide them via CI secrets):
   - `app/google-services.json`
   - `management/google-services.json`

3. **Environment variables**
   Copy `.env.example` to `.env` if you use custom local build variables:
   ```bash
   cp .env.example .env
   ```

4. **Build debug APKs**
   ```bash
   ./gradlew :app:assembleDebug :management:assembleDebug
   ```

---

## Security Rules & Testing

Cloud Firestore and Storage access is protected by strict security rules with automated emulator test suites:

- `firestore.rules` & `firestore.test.js`
- `storage.rules` & `storage.test.js`

Run the rules tests locally with the Firebase Emulator Suite:

```bash
firebase emulators:exec --only firestore,storage "node --test firestore.test.js storage.test.js"
```

---

## Building & Publishing Releases (GitHub Actions)

This repository includes two workflows under `.github/workflows/`:

1. **`build-apk.yml`** — Builds debug or release APKs for Salati, Salati Management, or both on demand and on pushes to `main`/`master`.
2. **`release.yml` (`Salati Release`)** — Builds signed **APK** and **AAB** files for both apps, generates `SHA256SUMS.txt`, and publishes them directly to **GitHub Releases**.

### Required Repository Secrets

Configure these under **Settings → Secrets and variables → Actions**:

| Secret | Description |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64` | Base64-encoded release keystore (`my-upload-key.jks`, alias `upload`) |
| `STORE_PASSWORD` | Keystore password |
| `KEY_PASSWORD` | Key alias password |
| `GOOGLE_SERVICES_JSON` *(optional)* | Firebase config JSON if not stored in the repository |

### Create a Release

- Go to **Actions → Salati Release → Run workflow**
- Enter your release tag (e.g., `v1.0.0-beta`) and click **Run workflow**
- Tags containing `beta`, `alpha`, or `rc` are automatically marked as **Pre-release**
- You can also trigger a release by pushing a matching Git tag:
  ```bash
  git tag v1.0.0-beta
  git push origin v1.0.0-beta
  ```

---

## Contributing

Contributions, bug reports, and suggestions are welcome. Please open an issue first to discuss significant changes, and never commit keystores, passwords, or private credentials to the repository.

---

## License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.

Copyright (c) 2026 Salati
