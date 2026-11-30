# Tailor Book (Beta)

*Designed by **OJOGBE COMMS SERVICES**.*

**An offline measurement and order book for a seamstress or tailor.** It replaces the paper notebook.
Built for the **Infinix Hot 9** (Android 10, 2–4 GB RAM), but it runs on any phone with Android 8.0 or newer.

> **Works 100% offline.** There is no internet permission, no cloud, no login and no ads. Every record stays on the phone unless *you* export or share it.

---

## 1. What the app does

| Screen | What you can do |
|---|---|
| **First-run setup** | Business name, your name and phone, default unit (inches or cm) |
| **Home** | Tiles for *Due this week*, *Overdue*, *Unpaid balance* (total ₦) and *Ready for pickup*. Tap a tile to filter. Instant search by name or phone. Big **New customer** button |
| **New entry wizard** | 1 Customer → 2 Measurements → 3 Fabric & order → 4 Summary. **Every field is auto-saved as a draft**, so a call, a power cut or a dead battery loses nothing |
| **Measurements** | Female list (19 measurements) and male list (13), inches ⇄ cm toggle with no rounding drift, number keypad only, a warning for unusual values (never blocks saving), custom measurements (the app remembers their names), notes |
| **Fabric & order** | Fabric type chips (Ankara, Lace, Aso-Oke, Adire …), style suggestions, colour, yards, fabric and style photos, order and delivery date (+1/+2/+3 week shortcuts), total, deposit, live balance, status |
| **Summary** | Read-only review with **Edit** per section. **Save** writes everything in one database transaction (all or nothing) |
| **Receipt** | A5 **PDF** or **PNG image** drawn on the phone, then handed to the share sheet (WhatsApp, Bluetooth, Print, Files) |
| **Customer profile** | Latest measurements plus older dated sets, order history, **New order with these measurements**, update measurements, edit or archive the customer |
| **Order detail** | One-tap status (Pending → In progress → Ready → Delivered), add payments, payment history, "PAID" badge, share receipt |
| **Settings** | Business info and logo, unit, theme (light/dark), daily reminder time, **Back up now / Restore**, **weekly automatic backup**, PIN and fingerprint lock, storage used |
| **Contact (new)** | One-tap **Call** and **WhatsApp** on each customer. **"Tell customer it's ready"** opens WhatsApp with a ready-made message, including any balance owed |
| **Edit order (new)** | Change style, delivery date, price or notes after saving. Payments are kept |
| **Business summary (new)** | Per month: money received, orders taken and their value, orders delivered, new customers, popular styles and fabrics, total still owed. Shareable as text |
| **Reminders** | One local notification per day (default 08:00) for orders due within 2 days or overdue |

---

## 2. Offline guarantees and how they are enforced

| Guarantee | Where |
|---|---|
| No `INTERNET` permission | `AndroidManifest.xml` doesn't declare it, and also has `tools:node="remove"` so no library can add it. The Gradle task **`verifyNoInternetPermission`** runs after every manifest merge and **fails the build** if it ever appears. |
| No cloud SDKs | The only dependencies are AndroidX, Kotlin, Hilt and Room (see §4). No Firebase, Play Services, analytics, crash reporting or ads. |
| No downloaded assets | Icons are vector drawables compiled into the APK. Text uses the phone's built-in system font (nothing is downloaded). Images are decoded locally. |
| Protection against power cuts | Room with **Write-Ahead Logging**, every multi-table save inside `withTransaction`, photos written to a temp file then renamed, drafts saved 400 ms after each change and on every `onPause`. |
| No Google cloud backup | `allowBackup="false"` and `data_extraction_rules.xml` exclude everything. |
| Local backup | A single `.zip` (database + photos + `manifest.properties` with a SHA-256 for every file), saved through the system file picker to phone storage, an SD card or a USB OTG drive. Restore checks every checksum **before** changing anything and makes a safety copy first. |
| Offline sharing | The receipt is generated with Android's built-in `PdfDocument`. The app only hands the file to the share sheet. WhatsApp needs its own data to send; Bluetooth and Print do not. |

*Note on `ACCESS_NETWORK_STATE`:* WorkManager adds this permission. It only lets the system tell WorkManager whether a network exists. It **cannot** send or receive data, and none of our tasks use network constraints. It's left in because removing it can crash WorkManager on some versions. INTERNET, the permission that actually allows data transfer, is blocked.

---

## 3. Architecture

**MVVM + Repository**, single activity, Jetpack Compose, Hilt.

```
UI (Compose screens)  ──▶  ViewModels (StateFlow)  ──▶  TailorRepository / SettingsRepository
                                                            │                │
                                                     Room (SQLite, WAL)   DataStore
                                                            │
                                     ImageStore (filesDir/photos)  ·  BackupManager (SAF zip)
Workers (WorkManager): DailyReminderWorker · AutoBackupWorker      ReceiptGenerator (PdfDocument)
```

### Project structure
```
TailorBook/
├── build.gradle.kts · settings.gradle.kts · gradle.properties
├── gradle/libs.versions.toml            ← every library version in one place
├── keystore.properties.example
└── app/
    ├── build.gradle.kts                 ← includes the offline guard task
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml      ← no INTERNET permission
        │   ├── java/com/tailorbook/app/
        │   │   ├── MainActivity.kt      ← theme, app-lock overlay, FLAG_SECURE
        │   │   ├── TailorBookApp.kt     ← Hilt + WorkManager setup
        │   │   ├── di/AppModule.kt
        │   │   ├── domain/              ← pure Kotlin, unit-tested
        │   │   │   ├── Validation.kt        (Nigerian phone, ranges, order rules)
        │   │   │   ├── UnitConverter.kt     (in ⇄ cm, display rounding)
        │   │   │   ├── Money.kt             (kobo arithmetic, ₦ formatting, balance)
        │   │   │   ├── MeasurementTemplates.kt
        │   │   │   ├── OrderStatus.kt       (status, fabric list, dates)
        │   │   │   └── PinHasher.kt
        │   │   ├── data/
        │   │   │   ├── db/ Entities.kt · Daos.kt · AppDatabase.kt
        │   │   │   ├── backup/ BackupZip.kt (pure, tested) · BackupManager.kt
        │   │   │   ├── TailorRepository.kt · SettingsRepository.kt · ImageStore.kt
        │   │   ├── receipt/ ReceiptGenerator.kt · ReceiptService.kt · ShareUtil.kt
        │   │   ├── work/Workers.kt      ← reminders, weekly backup, notifications
        │   │   └── ui/
        │   │       ├── theme/Theme.kt · Labels.kt · components/Components.kt
        │   │       ├── setup/ home/ entry/ customer/ order/ settings/ lock/
        │   │       └── navigation/AppNavHost.kt
        │   └── res/ values/strings.xml (all text) · xml/ · drawable/ · mipmap-anydpi-v26/
        └── test/java/com/tailorbook/app/
            BalanceTest · UnitConverterTest · ValidationTest · BackupZipTest · DraftRecoveryTest
```

### Data model (Room)

```mermaid
erDiagram
    CUSTOMER ||--o{ MEASUREMENT_SET : has
    MEASUREMENT_SET ||--|{ MEASUREMENT_VALUE : contains
    CUSTOMER ||--o{ ORDER : places
    MEASUREMENT_SET |o--o{ ORDER : "used by"
    ORDER ||--|| FABRIC_DETAIL : has
    ORDER ||--o{ PAYMENT : receives

    CUSTOMER { long id PK  string name  string phone "+234…"  string whatsapp  string gender  string address  string photoPath  long createdAt  bool archived }
    MEASUREMENT_SET { long id PK  long customerId FK  string template  string notes  long createdAt }
    MEASUREMENT_VALUE { long id PK  long setId FK  string key "bust or custom:label"  string label  double valueInches  int sortOrder }
    ORDER { long id PK  long customerId FK  long measurementSetId FK  string style  long orderDate "epochDay"  long deliveryDate  long totalKobo  string status  string notes }
    FABRIC_DETAIL { long id PK  long orderId FK  string fabricType  string fabricOther  string colour  double yards  string fabricPhotoPath  string stylePhotoPath }
    PAYMENT { long id PK  long orderId FK  long amountKobo  long paidAt  string note }
```
Plus `drafts(key, json, updatedAt)` for the auto-saved form.

Design decisions:
- **Measurements are dated snapshots.** Updating them creates a new set, so an old order and its receipt never change silently.
- **Money is stored in kobo (`Long`).** There are no floating-point rounding errors. Balance = total − sum of payments, and the deposit is the first payment.
- **Lengths are stored once, in inches.** The cm view converts the exact value, so toggling units never changes the stored number.

### Colours and type
| Role | Hex | Why |
|---|---|---|
| Primary | `#0B6E4F` deep green | Calm and readable in bright light. White text on it has 6.4:1 contrast |
| Secondary | `#8A4B2A` terracotta | Warm accent for money |
| Tertiary / badge | `#F2A541` gold | "Ready" highlight |
| Error | `#B3261E` | Overdue and unpaid |
| Background | `#FBFAF7` warm off-white | Less glare than pure white |

Body text is 16–17 sp, every touch target is at least 48 dp, main buttons are 56 dp high at the bottom of the screen (one-hand reach), and animation is limited to 150 ms fades.

---

## 4. Library versions (all stable, none needs the network at runtime)

| Library | Version |
|---|---|
| Android Gradle Plugin | 8.7.3 (Gradle 8.9) |
| Kotlin / KSP | 2.0.21 / 2.0.21-1.0.28 |
| Compose BOM (Material 3) | 2024.12.01 |
| Activity Compose | 1.9.3 |
| Lifecycle | 2.8.7 |
| Navigation Compose | 2.8.5 |
| Hilt / AndroidX Hilt | 2.53.1 / 1.2.0 |
| Room | 2.6.1 |
| DataStore Preferences | 1.1.1 |
| WorkManager | 2.10.0 |
| Biometric | 1.1.0 |
| DocumentFile / ExifInterface | 1.0.1 / 1.3.7 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 26 |

These versions are known to work together. Android Studio may offer newer ones. Upgrading is fine, but upgrade **one at a time** and rebuild after each.

---

## 5. Build and install guide (no Play Store needed)

### Easiest: download the ready APK
Every push to `main` is built automatically on GitHub (see `.github/workflows/build-apk.yml`). The newest signed APK is on the repository's **Releases → latest** page as `TailorBook.apk`, and a copy is kept on the `apk` branch. Version names look like `1.0.12-beta`, and the number always goes up, so each new APK installs over the old one and keeps the data.

The permanent signing key (`tailorbook-release.jks` + `keystore.properties`) is stored in the repository so every build can update the installed app. **Keep the repository private**, and never delete or replace the key.

### A. Build on a computer (one-time internet needed only to download Android Studio and libraries)
1. Install **Android Studio** (latest stable) from developer.android.com.
2. **File → Open** → choose the `TailorBook` folder. Let Gradle sync. The first sync downloads the libraries, which needs internet once. The app itself never uses internet.
3. If Android Studio asks to create the Gradle wrapper or upgrade AGP, accept the wrapper and **decline** big upgrades for now.
4. Run the tests: **Gradle panel → app → Tasks → verification → test** (or `./gradlew test`).
5. Plug in the phone (see C) and press ▶ **Run** to try a debug build.

### B. Make a signed release APK
1. **Build → Generate Signed App Bundle / APK → APK → Create new keystore**. Save it somewhere safe and **back it up**. You need the same key for every future update, or the phone will refuse to update and you would have to uninstall (losing data unless backed up).
2. Or from the command line: copy `keystore.properties.example` to `keystore.properties`, fill it in, then run `./gradlew assembleRelease`.
3. The APK appears at `app/build/outputs/apk/release/app-release.apk`. Expect roughly 6–10 MB.
4. Check the offline guard: the build log shows `Offline check passed: no INTERNET permission`.

### C. Install on the Infinix Hot 9
**Option 1, USB cable**
1. On the phone: **Settings → About phone → tap "Build number" 7 times** to enable Developer options.
2. **Settings → System → Developer options → USB debugging: ON.**
3. Connect the cable, accept the "Allow USB debugging" prompt, then press ▶ Run in Android Studio, or run `adb install app-release.apk`.

**Option 2, Bluetooth / Xender / SHAREit (no computer at the shop)**
1. Send `app-release.apk` to the phone by Bluetooth, Xender or SHAREit.
2. Open it from **Files → Downloads** (or the Xender "Received" folder).
3. When asked, allow **Install unknown apps** for that app (Files/Xender), then tap **Install**.
4. Turn the setting back off afterwards for safety.

### D. First-day setup on the phone (important on XOS)
1. Open Tailor Book and complete setup.
2. When the app shows **"Keep reminders working"**, tap *Open settings* → **Battery → No restrictions / Allow background activity**. In **Phone Master → App protection / Auto-start**, allow Tailor Book. Without this, XOS may block reminders and weekly backups.
3. **Settings → Back up now** → save to the SD card. Turn on **Automatic weekly backup** and pick a folder on the SD card.

---

## 6. Testing

### Unit tests (`app/src/test`)
| Test | What it proves |
|---|---|
| `BalanceTest` | Balance = total − payments, never negative. ₦ parsing and formatting. Deposit ≤ total. Delivery date ≥ order date |
| `UnitConverterTest` | in ⇄ cm maths, quarter-inch rounding, **no drift** when toggling units, input parsing (`34,5`) |
| `ValidationTest` | Accepts every Nigerian mobile format and rejects bad ones. Name rule. Range warnings. PIN hashing |
| `BackupZipTest` | Backup → restore keeps **every byte**. Rejects tampered, truncated, newer-schema and path-traversal (zip-slip) files |
| `DraftRecoveryTest` | A half-filled form survives a JSON round trip exactly. A corrupt draft is ignored rather than crashing. Draft photos are protected from cleanup |

### Airplane-mode checklist (on the Hot 9)
Turn on **Airplane mode**, turn **Wi-Fi off**, and remove the SIM if you can. Then check each item:
- [ ] App opens in under 2 s from cold (swipe it away from recents first)
- [ ] Complete setup; business name shows on Home
- [ ] Add a customer with photo (camera **and** gallery)
- [ ] Enter female measurements in inches, toggle to cm and back: values unchanged
- [ ] Add a custom measurement; on the next customer its name appears as a suggestion
- [ ] Enter fabric, photos, dates, total ₦25,000, deposit ₦10,000 → balance shows ₦15,000
- [ ] Deposit greater than total is blocked with a message
- [ ] Save → "Saved ✓" → **Share PDF** → choose **Bluetooth** or **Files** → the PDF opens correctly
- [ ] **Share as image** → PNG opens in Gallery/Files
- [ ] Search by part of a name and by `0803…`
- [ ] Tiles: Due this week, Overdue (set a past delivery date), Unpaid, Ready all filter correctly
- [ ] Order detail: add payment → balance drops; mark delivered → "Did the customer pay?" works
- [ ] Settings → Back up now → save to SD card; file size shown
- [ ] Restore that file → counts shown → app restarts with all data and photos
- [ ] Turn on PIN lock → leave the app for longer than the timeout → PIN screen; fingerprint works
- [ ] Set reminder time 2 minutes from now (with an order due tomorrow) → notification arrives
- [ ] `adb shell dumpsys package com.tailorbook.app | grep permission` shows **no** `android.permission.INTERNET`

### Sudden power-off and data-recovery test (Hot 9)
1. Start a **new customer**, fill name, phone and 5 measurements, and stop on the measurement step.
2. Wait 1 second, then **hold the power button and force restart** (or let the battery die).
3. Reopen the app → **"Unfinished entry for [name]. Continue?"** → Continue → all typed values are there, on the same step.
4. Finish and Save. Repeat, but force restart **while tapping Save**. After restart, the customer is either **fully saved** (customer + measurements + order) or **not saved at all** with the draft offered again. It is never half-saved.
5. Create a backup, then force restart **during** the backup. After restart the old backup file is still valid, and a new backup completes normally.
6. Restore a backup, then pull power **during** the restore. Reopen: if the data looks wrong, restore again from the SD card, or from the automatic safety copy (`before-restore.zip` in app storage).

---

## 7. Known limits
- **Forgotten PIN:** the PIN can't be reset from inside the app (there is no account to reset it from). Clear the app's data and restore a backup. The app warns about this when you set a PIN.
- **Reminders on XOS** depend on the battery settings in §5D.
- **"Lock: Immediately"** also locks when you return from the camera or share sheet. Use 2 min if that's annoying.
- **Logo** is shown on receipts. Keep it simple and square.

## 8. Future enhancements (all offline-compatible)
- Phone-to-phone transfer of a backup over **Wi-Fi Direct / Bluetooth** (Nearby-style, no internet)
- **Monthly income report** (orders, payments received, money still owed) as a PDF
- **Multi-staff profiles** on one device, each with their own PIN
- Yoruba, Igbo, Hausa and Pidgin translations (`values-yo`, `values-ig`, `values-ha`, `values-pcm`)
- A custom font: put `.ttf` files in `res/font` and set it in `ui/theme/Theme.kt`
