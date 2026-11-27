# Smart SMS

A Kotlin + Jetpack Compose default SMS messenger app with 8-language promotional filtering, on-device ML training, automatic discount voucher extraction, rich link previews, and system-level number blocking.

Developed by **[@peymanthepro](https://github.com/alienflick)** · **[Download APKs (v1.0.0)](https://github.com/alienflick/SmartSmsFilter/releases/tag/v1.0.0)**

## Screenshots

<p align="center">
  <img src="docs/screenshots/showcase_row1.png" alt="Smart SMS — Main Inbox, Chat &amp; Link Previews, Vouchers, Themes &amp; Fonts, and 8 Languages" width="100%" />
</p>

<p align="center">
  <img src="docs/screenshots/showcase_row2.png" alt="Smart SMS — Voucher Sort Options, Farsi RTL Settings, and About Screen" width="76%" />
</p>

<details>
<summary>View individual screenshots side by side</summary>

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/main_inbox.png" width="180" alt="Main Inbox" /><br /><sub><b>Main Inbox</b></sub></td>
    <td align="center"><img src="docs/screenshots/chat_links.png" width="180" alt="Chat &amp; Link Previews" /><br /><sub><b>Chat &amp; Link Previews</b></sub></td>
    <td align="center"><img src="docs/screenshots/vouchers.png" width="180" alt="Vouchers" /><br /><sub><b>Vouchers</b></sub></td>
    <td align="center"><img src="docs/screenshots/vouchers_sort.png" width="180" alt="Sort Vouchers" /><br /><sub><b>Voucher Sorting</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/themes_fonts.png" width="180" alt="Themes &amp; Persian Fonts" /><br /><sub><b>Themes &amp; Fonts</b></sub></td>
    <td align="center"><img src="docs/screenshots/languages.png" width="180" alt="8 Languages" /><br /><sub><b>8 Languages</b></sub></td>
    <td align="center"><img src="docs/screenshots/farsi_rtl.png" width="180" alt="Farsi RTL" /><br /><sub><b>Farsi RTL</b></sub></td>
    <td align="center"><img src="docs/screenshots/about.png" width="180" alt="About" /><br /><sub><b>About</b></sub></td>
  </tr>
</table>

</details>

## Features
- **Default SMS app (`RoleManager.ROLE_SMS`):** Sends and receives SMS directly through Android's telephony provider and shared SMS/MMS storage, with dual-SIM selector and per-message operator labels.
- **8-language Smart Filter & On-Device ML:** Classifies promotional messages across English, Farsi, Arabic, Turkish, Spanish, French, German, and Russian using `FilterEngine`, custom word/sender rules, and an interactive Naive Bayes trainer (`TrainPatternDialog` & `FilterStudioScreen`). Promotional threads go quietly to the **Promotions** bell without notification chimes.
- **Vouchers & Deals Extractor:** Detects discount codes, brand names, Toman/Rial/USD/EUR/TL/SAR offers, and Jalali/Gregorian/relative expiry dates with Green (Valid) / Red (Expired) badges, sorting by **Time left (closest)**, **Date (newest)**, or **Biggest offer**, and tap-to-scroll highlighting back to the source SMS.
- **Rich Link Previews:** Offline host/title cards with optional auto-load or tap-to-preview, OpenGraph hero/compact cards, and swipeable multi-link pagers.
- **Customization & Localization:** Material themes (including Dynamic & AMOLED), custom chat wallpapers, Persian SIL OFL fonts (`Vazirmatn`, `Sahel`, `Parastoo`, `Samim`), pinch-to-zoom text scaling, full RTL/LTR support, and OS locale tracking or manual language selection.
- **System Number Blocking:** Uses `BlockedNumberContract` so blocked numbers have incoming SMS dropped and calls blocked by Android.

## Windows Requirements
- JDK 17
- Android SDK Platform 36 and Build Tools (`36.0.0`)
- PowerShell

## Build & Test
Open PowerShell in this folder and run:

```powershell
gradle --no-daemon testDebugUnitTest assembleDebug assembleRelease
```

Release ABI + Universal APKs are generated under `app\build\outputs\apk\release\` and staged to `releases\`:
- `SmartSms-v1.0.0-universal.apk` — General (all architectures)
- `SmartSms-v1.0.0-arm64-v8a.apk` — ARMv8 / 64-bit ARM phones
- `SmartSms-v1.0.0-armeabi-v7a.apk` — ARMv7 / 32-bit ARM phones
- `SmartSms-v1.0.0-x86_64.apk` — 64-bit x86 / emulators
- `SmartSms-v1.0.0-x86.apk` — 32-bit x86 / emulators

> **Signing note:** Place your signing details in `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) before running `assembleRelease`; if omitted, `release` falls back to the debug keystore. Never commit `.jks` or `keystore.properties` files.

## Switching Back to Google Messages
All SMS messages stay in Android's shared system storage. To switch back at any time:
1. Open Android **Settings → Apps → Default apps → SMS app**.
2. Select **Google Messages**.
