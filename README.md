# Attendance Tracker

After each class ends the app asks "did you attend?", keeps the percentage for each subject, and shows how many classes you can still skip or must attend to stay at your target.

## Screenshots

<p>
  <img src="screenshots/01-today.jpg" width="200" alt="Today screen" />
  <img src="screenshots/02-calendar.jpg" width="200" alt="Calendar screen" />
  <img src="screenshots/03-day-sheet.jpg" width="200" alt="Calendar day sheet" />
  <img src="screenshots/04-stats.jpg" width="200" alt="Stats screen" />
</p>
<p>
  <img src="screenshots/05-what-if.jpg" width="200" alt="What-if calculator" />
  <img src="screenshots/06-timetable.jpg" width="200" alt="Timetable screen" />
  <img src="screenshots/07-portal-update.jpg" width="200" alt="Update from college portal" />
  <img src="screenshots/08-locked-day.jpg" width="200" alt="Locked past day in calendar" />
</p>

## Features

- **Class-end notifications:** Prompts when each class ends with **Attended** / **Absent** buttons and a quiet **Undo** confirmation.
- **Month calendar:** Colour-coded day cells with Canvas-drawn symbols and an unanswered dot.
- **Answer window & locked history:** Answer or edit from Monday of last week through today; older days are view-only.
- **Holidays:** Mark or remove holidays from the Calendar day sheet or Settings (past days are locked; today locks once answered).
- **Five answers:** **Attended**, **Attended 1 of 2** (for 2-period classes), **Absent**, **Bunked**, and **Cancelled**.
- **Stats & targets:** Per-subject and overall attendance with progress rings and skip/need counts.
- **What-if calculator:** Preview how skipping or attending the next N classes changes your percentage.
- **Update from college portal:** Enter your portal's attended/total counts to adjust opening balances without touching app check-ins.
- **Semesters:** Archive a finished semester and start a new one, optionally copying the timetable.
- **CSV export:** Save attendance records and subject summaries via the Android file picker.
- **Delete my data:** Type `DELETE` in Settings to wipe all local data and reset the app.
- **Theme & accessibility:** Material 3 light/dark modes and descriptive accessibility labels.

## Privacy and cost

- **Local-first & zero cost:** All data stays on your phone in a local database. There is no server, no account required, no `INTERNET` permission, and zero recurring cost.
- **Manifest permissions:**
  - `POST_NOTIFICATIONS` — show class-end check-in prompts.
  - `SCHEDULE_EXACT_ALARM` — trigger alarms when a class ends (falls back to inexact alarms if turned off).
  - `RECEIVE_BOOT_COMPLETED` — reschedule reminders after a phone restart.

## How the maths works

Let `A` = attended periods, `T` = total counted periods, and `t` = target fraction (default `0.75` for 75%).

- **Percent:** `A / T × 100`. Example: `18 / 22 = 81.82%` (shown rounded as `82%` on Stats rings).
- **Skip allowance (at or above target):** `floor(A / t - T)`. Example: `A = 18`, `T = 22`, `t = 0.75` → `floor(18 / 0.75 - 22) = 2` classes you can skip.
- **Classes needed (below target):** `ceil((t × T - A) / (1 - t))`. Example: `A = 15`, `T = 22`, `t = 0.75` → `ceil((16.5 - 15) / 0.25) = 6` classes you must attend.
- **Overall percentage:** `sum(A) / sum(T)` across active subjects (never an average of per-subject percentages).

These rules are verified by a brute-force unit test across targets `1%–99%` and counts `0–60`, and checked for exact agreement against the author's college portal totals (`159/201`, `79.10%`).

## Tech stack

- **Architecture:** MVVM + clean architecture (`domain`, `data`, `presentation`, `background`, `di`), with a pure-Kotlin `domain` layer enforced by `DomainArchitectureTest`.
- **Libraries & tools:** Kotlin `2.2.10`, Jetpack Compose (BOM `2026.02.01`), Material 3, Navigation Compose `2.10.2`, Hilt `2.61`, Room `2.8.5` (schema v3), DataStore `1.3.0`, WorkManager `2.12.0`, and `AlarmManager`.

## Quality

- **Tests:** 206 unit tests (`app/src/test`) and 50 instrumented tests (`app/src/androidTest`).
- **Coverage & checks:** 95% domain instruction coverage (90% JaCoCo gate), `ktlint` `14.2.0`, `detekt` `2.0.0-alpha.7` (dev-only), and GitHub Actions CI (`.github/workflows/ci.yml`).

## Build and run

- **Requirements:** Android Studio with JDK 25 (matches CI; bytecode target Java 11, `minSdk 26`, `compileSdk 37` / `targetSdk 37`).
- **Debug build:** Run the `app` configuration in Android Studio or `.\gradlew assembleDebug`.
- **Unit tests:** `.\gradlew test`
- **Instrumented tests (device/emulator connected):** `.\gradlew connectedDebugAndroidTest`
- **Demo data:** **Settings → Load demo data** is available in **debug builds only** (`app/src/debug`) and is not included in release builds.

## Known limitations

- No extra or makeup classes yet (only scheduled timetable slots are tracked).
- Android only, single device, IST (`Asia/Kolkata`) only, and no cloud sync yet.
- Aggressive vendor battery managers (for example Vivo FuntouchOS) can delay reminders; **Settings → Reliable reminders** includes battery setup steps and a delivery delay log.

## Roadmap

- Extra/makeup classes, cancel a single future class, holiday date ranges, and a home-screen widget.
- Stage 2 cloud sync and restore with Firebase (`A8–A10`).

Built by Sambal Agarwal.
