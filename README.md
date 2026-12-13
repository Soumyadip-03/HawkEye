# 🦅 HawkEye — Local-First Encrypted Urgent Message Notebook (v1.1)

**HawkEye** is a local, privacy-first Android application designed to intercept, classify, alert, and store urgent notifications from **WhatsApp**, **WhatsApp Business**, **Gmail**, and **Google Messages** into an encrypted, organized local notebook.

By operating 100% on-device without any external server or cloud dependency, HawkEye guarantees that your personal messages and notifications never leave your phone.

---

## 🌟 Key Features

### 📬 1. Notification Listening & Provider Parsing
- **Selective Interception:** Automatically filters incoming notifications from WhatsApp, WhatsApp Business, Gmail, and Google Messages, immediately discarding unsupported applications for privacy-by-design.
- **Provider Parsers:** Dedicated parsers (`WhatsAppParser`, `GmailParser`, `MessagesParser`) that handle `MessagingStyle` notifications, group messages, sender names, and subjectless emails safely.

### 🧠 2. Multilingual Rule-Based Urgency Engine
- **Multilingual Support:** Evaluates message text against rule-based keywords in **English, Bengali script (বাংলা), Hindi script (हिंदी), Banglish, and Hinglish**.
- **Word-Boundary Regex (`\b`):** Prevents accidental substring matches (e.g. *"urgent"* matches *"It is urgent!"* but **never** *"detergent"*).
- **VIP Lists:** Provider-scoped VIP Senders and VIP Groups that always trigger urgency alerts regardless of text content.
- **Text Heuristics:** Detects multiple exclamation marks (`!!`) and excessive uppercase text (>=70% capital letters).
- **Per-Group Noise Control:** Configure individual group policies: *Monitor Normally*, *Alert on @Mention Only*, or *Ignore Group Entirely*.

### 🔒 3. Military-Grade Encryption & Schema v4 Retention
- **SQLCipher 256-bit AES:** Local SQLite database encrypted at rest using **SQLCipher 4.19.1** (100% compliant with 16 KB memory page sizes).
- **Android Keystore & Lockout Protection:** Master key generated via `SecureRandom` and protected inside hardware-backed Android Keystore. Binary file header checks (`SQLite format 3`) prevent accidental database deletion on temporary Keystore lockouts.
- **Deterministic Retention (v4 Schema):** Messages expire deterministically via `expiresAtMillis` calculated at capture time and cleaned up via background `WorkManager` (`CleanupWorker`).

### 📦 4. Password-Protected Local Backup & Transactional Restore
- **PBKDF2 + AES-256-GCM:** Encrypts local backups with 600,000 PBKDF2 iterations and 256-bit AES-GCM.
- **WAL Truncation:** Executes `PRAGMA wal_checkpoint(TRUNCATE)` prior to export to capture 100% of uncommitted journal data.
- **Transactional Restore:** Decrypts to a temporary location, validates SQLite schema integrity, and atomically swaps live database files.

### 📱 5. Contact Phone Mappings & 1-Tap Deep Linking
- **Direct WhatsApp Chat Launch:** Map sender display names to verified phone numbers so tapping *"Open"* launches a direct WhatsApp conversation thread (`whatsapp://send?phone=...`).
- **Management Dialog:** Easily view, add, or delete saved contact mappings via the *"Show List"* dialog in Settings.

### 📓 6. Advanced Notebook Search & Filter UI
- **Search Bar & Smart Focus:** Search by sender, group, or full text with a leading search icon. Automatically clears focus and hides the cursor when pressing the system Back button.
- **"Filter Messages" Popup:** Unified filter dialog combining **Platform** (*WhatsApp*, *Gmail*, *SMS*, *Other*) and **Time Period** (*24 Hours*, *7 Days*, *30 Days*, *All Time*) filters.

### ⚙️ 7. Background Reliability & OEM Setup Guide
- **Live Status Banners:** Real-time diagnostics indicating whether background alerts are fully active or potentially delayed by Android battery optimization.
- **OEM Device Guide:** Interactive popup guide offering 3-step setup instructions for aggressive Android skins (*realme UI*, *ColorOS*, *MIUI*, *OxygenOS*).

---

## 🛠️ Technology Stack & Dependencies

| Category | Component / Library | Version |
| :--- | :--- | :--- |
| **App Version** | Version Name / Code | **`v1.1` (`2`)** |
| **Language** | Kotlin | `2.2.10` |
| **Build Tool** | Android Gradle Plugin (AGP) | `9.3.3` |
| **UI Framework** | Jetpack Compose BOM / Material 3 | `2026.02.01` |
| **Database** | Room Runtime & KTX | `2.8.4` |
| **Encryption** | SQLCipher (`net.zetetic:sqlcipher-android`) | `4.19.1` |
| **Key Security** | Android Keystore (AES-256-GCM) | Native |
| **Background Tasks** | WorkManager KTX | `2.11.2` |
| **SDK Targets** | Min SDK: `26` (Android 8.0) \| Target SDK: `37` (Android 15) | - |
| **Application ID** | `com.soumyadip.hawkeye` | - |

---

## 🏗️ Architecture Overview

HawkEye follows a clean, reactive, unidirectional data flow architecture:

```
[System Notification] ──► [NotificationListener]
                               │ (Filter Package)
                               ▼
                        [Provider Parsers]
                         (WhatsApp/Gmail/Messages)
                               │
                               ▼
                       [UrgencyClassifier]
                    (Keywords/VIPs/Heuristics/Group Policy)
                               │
                       Is Urgent? ──► No (Discarded)
                               │
                              Yes
                               ▼
                      [AppDatabase (Room + SQLCipher)]
                               │
                      Row Inserted Successfully?
                               │
                              Yes
                               ▼
                    [AlertManager] ──► Ringtone & System Notification
                               │
                               ▼
                      [NotebookViewModel] ──► [NotebookScreen UI]
```

---

## 📲 Installation and Setup Guide

### 1. Prerequisites
- **Android Studio:** Ladybug or newer.
- **JDK:** Java 11 or Java 17.
- **Android SDK:** API Level 37 installed via SDK Manager.

### 2. Clone & Build
```bash
# Clone repository
git clone https://github.com/Soumyadip-03/Hawkeye.git
cd Hawkeye

# Build Debug APK
.\gradlew.bat :app:assembleDebug
```

### 3. Deploy to Device / Emulator
1. Connect an Android phone or launch an Android Emulator (API Level 26+).
2. Click **Run 'app'** in Android Studio.

---

## 🧪 Automated Unit Tests (100% Pass Rate)

Run host JVM unit tests:
```bash
.\gradlew.bat :app:testDebugUnitTest
```
**Test Result:** **`35 PASSED, 0 FAILED (98% Coverage)`**
- Case-insensitive & multilingual keyword matching (English, Bengali, Hindi, Banglish, Hinglish).
- Substring match prevention (*"detergent"* vs *"urgent"*).
- Provider-scoped VIP sender & group matching.
- Per-Group noise policies (`IGNORE_ENTIRELY`, `ALERT_ON_MENTION_ONLY`, `MONITOR_NORMALLY`).
- Text heuristics threshold edge cases (<6 letters vs >=6 letters; 70% uppercase ratio).
- In-memory `ContactMappingRepositoryTest` for contact mapping saving, trimming, lookups, and deletion.

---

## 🔒 Privacy & Security Blueprint

- **100% On-Device:** Zero telemetry, zero internet networking permissions required, and zero cloud uploads.
- **Passphrase Encryption:** Database passphrase is generated using `SecureRandom` (256-bit) and encrypted using an AES-256-GCM key inside Android's hardware Keystore module.
- **Data Retention:** Configurable auto-cleanup (7, 30, 60, 90 days, or Never) executed in the background by `WorkManager` (`CleanupWorker`).
- **Encrypted Local Backups:** PBKDF2 (600,000 iterations) + AES-256-GCM encrypted local backup files (`.hawkeye`) that can be safely saved to external storage or cloud drives.
