# PROJECT_SPEC v2: Attendance Tracker (Student Attendance Management System, Android)

Owner: Sambal Agarwal (AIML, Ramaiah University of Applied Sciences) | Code: Google Antigravity + Android Studio | Version 2.2 | 12 December 2026

## Changelog v2.1 -> v2.2

- **Date:** 12 December 2026 — Stage 1 (`A0-A7`, including `A7.1-A7.6`) is complete on device.
- **Decisions:** Added `V20-V47` (next decision number: `V48`); `V1-V19` unchanged (`V25` supersedes `V10`, `V46` supersedes `V27`).
- **Calendar hub & screens:** Added month Calendar screen with Canvas status symbols, day sheet, sheet-scoped Undo (`V47`), and holiday controls (`V42`); removed separate History and Pending screens (`V46`), replacing Today's multi-icon bar with a single Calendar icon + unanswered dot.
- **Answer window & lookback:** Active answer/edit window is Monday of last week through today (`V43`), backed by a 14-day `EnsureCheckIns` lookback (`V44`) and dynamic `NextClassEnd` look-ahead (`V45`).
- **Portal Update & Timetable:** Added Stats "Update" opening-balance reconciler (`V32`), swipeable Timetable day pager, typed time entry + optional picker (`V25`), and SAF CSV exports (`V29`).
- **Database & background:** Upgraded Room schema to v3 (`class_slots.createdAt` in v2, `check_ins.notificationSuppressed` in v3; no `userId` locally `V22`), single exact alarm + hourly `CatchUpWorker` (`V28`), `ReliableRemindersScreen`, and verified Stage 1 numbers (206 unit tests, 50 instrumented tests, 95% domain JaCoCo coverage).

This document replaces the Telegram-bot spec (v1). It keeps the attendance rules, math and most edge cases of v1 and re-plans everything else for a native Android app built as a real product that also satisfies the course assignment (AIC301A, Part 2).

## 0. Project facts (locked)

| Item | Value |
|---|---|
| App display name | Attendance Tracker |
| Package name (permanent) | com.sambal.attendancetracker |
| Minimum Android version | 8.0 (API 26) |
| Test device | Vivo V60 (real phone), plus the Android Studio emulator |
| Team | Solo (assignment allows groups of up to two; confirm solo is accepted) |
| Backend | Firebase, Spark (no-cost) plan |
| Assignment deadline | Extended by the course leader; target completion: Friday 18 December 2026 |

## 1. Purpose and working rules

- This is the single source of truth. If code and spec disagree, the spec wins unless Sambal approves a change.
- All code is written by Antigravity from one milestone prompt at a time. Each prompt ends with a short "what you should understand after this" note, because Sambal must be able to explain every design choice in a viva or interview.
- Any dependency outside the approved stack (section 5) needs approval first.
- Cost target: zero recurring cost. The only possible spend is the one-time Google Play fee, deferred to the very end (section 11).
- Memory is off in the chat tool, so each chat ends with a handover note listing decisions made, files created and the next step.
- Every change proposed by the agent is reviewed by Sambal before it is committed. Commit after each accepted milestone so any milestone can be rolled back.

## 2. Product summary and scope

| Area | Decision |
|---|---|
| Product | Android app that asks "did you attend?" after each class, keeps percentages current, and says how many classes can still be skipped or must be attended |
| Users | Version 1: Sambal, friends and classmates (target 100-200 concurrent users, minimum 100). Growth path documented, not built |
| Platform | Native Android, Kotlin, Jetpack Compose. iOS is out of scope |
| Time | IST only: one constant, Asia/Kolkata. Times stored as UTC instants, shown in 12-hour format |
| Language and tone | English, friendly, light emoji use, Material 3 design with dark mode |
| Architecture style | Local-first: the phone is the source of truth and works offline. Cloud sync is for login, backup and switching phones |
| Cost | Free tiers only (Firebase Spark plan, GitHub free) |

### Release plan

| Release | Features |
|---|---|
| v1 (launch) | Google sign-in; onboarding; timetable add/edit/delete; opening balances and Stats portal Update; check-in via notification and in-app; edit-in-place answers; undo; Calendar hub with Monday-of-last-week to today answer window; stats with skip/need and what-if calculator; weights 1 or 2 with partial attendance; holidays (Calendar day sheet and Settings); per-user target and period length; semesters (archive and start new); CSV export; delete data and account; cloud sync and restore; crash reporting |
| v1.1 | Holiday ranges; extra and makeup classes; cancel a single future class; reschedule flow; one reminder nudge for unanswered check-ins; home-screen widget; exact 2-decimal percentages; older-day backfill |
| Future | Shared timetables, class-rep tools, web dashboard, iOS, multi-timezone |

Out of scope for v1: shared or group timetables, web dashboard, multi-timezone, in-app chat, ads, payments.

### Two-stage delivery (because of the deadline)

| Stage | Milestones | Result |
|---|---|---|
| Stage 1: assignment build (complete 12 Dec 2026) | A0-A7 | Working local app on the phone: timetable, check-ins, Calendar hub, stats & portal Update, notifications & reliable reminders, holidays, semesters, CSV export, signed release APK |
| Stage 2: product build (after submission) | A8-A10 | Google sign-in, cloud sync, hardening, release and portfolio polish |

Stage 1 already satisfies every rubric item (frontend, backend logic, Room database, APK output). Stage 2 adds the cloud without wasting any Stage 1 work.

## 3. Attendance rules and math (carried over from v1, unchanged)

### Check-in statuses (counting unit = period)

| Status | Effect on A (attended) | Effect on T (total) | Notes |
|---|---|---|---|
| Attended | + weight | + weight | |
| Attended 1 of 2 (weight-2 classes only) | + 1 | + 2 | Remainder counts as absent |
| Absent | + 0 | + weight | |
| Bunked | + 0 | + weight | Same math as absent, tracked separately for a bunk-count stat |
| Cancelled or moved | no change | no change | Rescheduled is treated as cancelled in v1 |
| Holiday | no change | no change | |
| Unanswered | no change | no change | Answerable from Monday of last week through today (`V43`); older days become view-only with no count change |

### Weights and period length

- Weights are 1 or 2 only. If a class is longer than 2 periods, the app asks the user to choose 1 or 2.
- Period length is a per-user setting (45, 50, 55, 60 or custom; default 50; allowed range 20-180). It only drives weight suggestions.
- Suggest weight 2 if the class duration is at least 1.5 times the period length.
- Weight is snapshotted into each check-in, so later edits never rewrite history.

### Formulas

A = attended periods, T = total counted periods, t = target as a fraction (1-99%, default 75%).

| Quantity | Formula |
|---|---|
| Percent | A / T x 100; show "no data yet" if T = 0 (Stats rings and cards display rounded whole percentages via `roundToInt()`) |
| Skip allowance (at or above target) | N = floor(A / t - T) |
| Classes needed (below target) | M = ceil((t x T - A) / (1 - t)); at 75% this equals 3T - 4A |
| Overall percent | Sum of A divided by sum of T across subjects (aggregate, not an average of percentages) |
| Opening balance | Entered in periods (attended / total, for example 18/22) and included in A and T; editable anytime from Stats -> Update (`V32`) |
| Display | Shown in periods; "(about N two-period classes)" only when all of a subject's slots share a weight. Green at or above target, red below |

Worked example: A = 18, T = 22, t = 0.75. Percent = 81.8%. Skip allowance = floor(18 / 0.75 - 22) = floor(2) = 2 classes. If A = 15 and T = 22 instead: percent = 68.2%, classes needed = ceil((0.75 x 22 - 15) / 0.25) = ceil(6) = 6.

New in v2: a **"what if" calculator** on the subject screen. The user picks "if I skip the next N classes" or "attend the next N classes" and sees the resulting percentage. It reuses the same formulas.

## 4. Screens and user experience

### Navigation

Bottom navigation with four tabs: **Today**, **Timetable**, **Stats**, **Settings**. A **Calendar** icon with a dot badge appears in the Today top bar when unanswered ended check-ins exist inside the active answer window (`V46`). Separate Pending and History screens were removed and unified into Calendar.

### Screens

| Screen | What it shows |
|---|---|
| Sign-in (Stage 2) | Google sign-in button, short privacy note, consent checkbox |
| Onboarding | Welcome, period length, target percent, basics complete, day-by-day timetable setup (Mon-Sun) with "No classes" and "Rest of week: no classes" shortcuts, summary confirmation, optional opening balances per subject (Save & next, Skip, Skip all), All set, and notification permission prompt; progress persisted in DataStore (`V24`) |
| Today | Today's classes with status icons (attended, attended 1 of 2, absent, bunked, cancelled, holiday, upcoming, awaiting answer), an informational holiday banner when today is a holiday, a notifications-off banner if disabled, answer cards for ended check-ins, an Undo snackbar, and a single top-bar Calendar icon with an unanswered dot (`V46`) |
| Calendar (replaces Pending and History) | Swipeable month grid (`HorizontalPager` + prev/next arrows) bounded to `max(semester start month, current month - 6)` .. `current month + 6` (`V41`); day cell colors (Holiday yellow diamond, Green check, Red cross, Blue half-circle for mixed/partial, Grey for future/no classes/unanswered) + unanswered dot drawn with Canvas (`V35`), legend, and descriptive accessibility labels; tapping any day opens a bottom sheet listing that day's classes (past days read from snapshotted check-ins joined with subjects, `V34`), in-sheet answering/editing inside the Monday-of-last-week..today answer window (`V43`), a sheet-scoped Undo snackbar (`V47`), and holiday mark/remove buttons governed by `canEditHoliday` (`V42`) |
| Timetable | Swipeable `HorizontalPager` across Mon-Sun day tabs plus a Full week filter toggle, a floating + button, tap a class to change time, change weight, or soft-delete |
| Add or edit class | Subject picker (existing subjects plus new; max 40 chars via `TextHygiene`, `V36`; duplicate names caught case-insensitively), optional opening counts, typed time inputs (`TimeInputParser` with AM/PM inference note) plus optional Material time picker buttons (`V25`), weight suggestion, live overlap warning |
| Stats | Top-bar **Update** button, overall percentage and per-subject expandable cards with progress ring (rounded whole %), green or red state, skip or need count, bunk count, and the what-if calculator |
| Stats -> Update | Lists active subjects of the current semester with current combined `attended/total`; tapping a subject opens an attended/total dialog that validates invariants (`openingFromPortal`) and updates only the opening balance (`V32`) |
| Settings | Period length, target percent, Reliable reminders (permissions status, Vivo/FuntouchOS battery & autostart guidance, delivery delay diagnostics from `notification_log`), Semester (current/archived, start new with optional timetable copy), Holidays (upcoming/past list, DatePicker add, `canEditHoliday` remove), Export data (two CSV exports via SAF `CreateDocument`), Delete my data (type `DELETE` to erase all local data and reset to onboarding), sign out / account deletion (Stage 2). Debug builds also include a deterministic college-portal demo loader |

### Key message copy (kept from v1, now used in notifications and cards)

| Message | Text |
|---|---|
| Check-in (1 period) | 📚 Maths just ended (9:00–9:50 AM). Did you attend? |
| Check-in (2 periods) | 🧪 Physics Lab just ended (2:00–3:40 PM, counts as 2 periods). Did you attend? |
| Late check-in | ⏰ Late check-in: Maths ended at 9:50 AM. Did you attend? |
| Confirmation | ✅ Recorded: Maths attended. Now 82% (18/22 periods). You can skip 2 more. |
| Stale answer | That check-in was already answered as ✅. Use Undo to change it. |
| Overlap | This overlaps with Chemistry on Monday (9:30–10:20 AM). Please pick a time that doesn't clash. |
| Holiday day | That day is marked as a holiday, so there's nothing to record. |
| Weight over 2 | I can handle classes of 1 or 2 periods. Which should this one be? |
| All set | 🎉 You're all set! I'll remind you when each class ends. |

### Notification design

- One notification per class, posted when the class ends, with **2 action buttons**: **✅ Attended** and **❌ Absent**; tapping the notification body opens **Today**. Bunked, partial (`Attended 1 of 2`), and cancelled are chosen in the app.
- Tapping an action updates the record without opening the app, then replaces the notification with a quiet confirmation (`setSilent(true)`, 10-minute timeout) and an **↩ Undo** action button.
- Notification channels: "Class check-ins" (`IMPORTANCE_HIGH` so class-end prompts alert visibly) and "Reminders" (`IMPORTANCE_LOW`), so users can tune them in system settings.

## 5. Architecture and tech stack

### Stack (approved)

| Item | Choice |
|---|---|
| Language & Java target | Kotlin `2.2.10` (`kotlin-compose`), Java `11` bytecode target |
| Build & tooling | AGP `9.5.3`, KSP `2.3.15`, Gradle version catalog (`gradle/libs.versions.toml`), R8 minification & resource shrinking for release |
| UI | Jetpack Compose (BOM `2026.02.01`), Material 3, Compose Navigation `2.10.2`, `HorizontalPager` (Foundation) |
| Architecture | MVVM with a clean-architecture split (`domain`, `data`, `presentation`), injected `java.time.Clock` (`V31`) |
| Dependency injection | Hilt `2.61` (with KSP) and `androidx.hilt:hilt-navigation-compose` `1.4.0` |
| Local database | Room `2.8.5` (SQLite, schema v3, exported to `app/schemas/`) with migrations |
| Async & lifecycle | Kotlin coroutines and Flow, Activity Compose `1.13.0`, Lifecycle `2.11.1`, Core KTX `1.19.1` |
| Background work | `AlarmManager` exact next-class-end scheduler (`NextAlarmScheduler`), WorkManager `2.12.0` (`CatchUpWorker`), plus `BootAndSystemReceiver` |
| Preferences | Jetpack DataStore (`datastore-preferences` `1.3.0`) |
| Cloud (Stage 2) | Firebase Authentication (Google sign-in), Cloud Firestore, Crashlytics, App Check |
| Quality & testing | ktlint `14.2.0`, detekt `2.0.0-alpha.7` (dev-only, `V20`), JaCoCo `0.8.16`, JUnit `4.13.2`, MockK `1.14.13`, Turbine `1.2.1`, Coroutines Test `1.10.2`, AndroidX Test (`ext:junit` `1.3.0`, `runner` `1.7.0`, Espresso `3.5.1`), Compose UI tests, Room testing, Firebase Emulator Suite (Stage 2) |
| Repo and CI | Public GitHub repository, GitHub Actions free tier |
| Not used | Any paid service, Cloud Functions (not on the free plan), Realtime Database, a custom server |

Stable versions are pinned in `gradle/libs.versions.toml` (`V21`). Alpha and beta versions need explicit approval (`V20` approved dev-only `detekt` 2.0.0-alpha.7).

### Layers and packages

Dependencies point inward. The domain layer is pure Kotlin: no Android, Room or Firebase imports.

```
app/src/main/java/com/sambal/attendancetracker/
  AttendanceTrackerApp.kt
  domain/        models, attendance math, calendar rules, csv writer, schedule rules, repository interfaces, use cases
  data/
    local/       Room entities, DAOs, database (v3), migrations, DataStore stores
    remote/      Firestore data source, mappers (Stage 2; .gitkeep placeholder in Stage 1)
    sync/        sync engine, queue, conflict rules (Stage 2; .gitkeep placeholder in Stage 1)
    repository/  implementations of all 8 domain repository interfaces
  presentation/  Compose screens, ViewModels, navigation, theme, components
  background/    NextAlarmScheduler, CatchUpWorker, notification builder/coordinator, receivers
  di/            Hilt modules
app/src/debug/   DemoPortalFixture, DemoPortalRecords, DemoDataSeeder (debug builds only)
app/src/release/ ReleaseDemoModule (no-op demo action in release builds)
```

### How the pieces talk

Screen (Compose) -> ViewModel -> Use case -> Repository interface -> Room (truth) and, in Stage 2, the Sync engine -> Firestore. Receivers and workers (`ClassEndReceiver`, `AnswerActionReceiver`, `BootAndSystemReceiver`, `CatchUpWorker`) call the same use cases as the screens through `CheckInNotificationCoordinator` and `CheckInActionProcessor`, so there is one set of rules.

## 6. Data model

Ids are client-generated UUIDs so records created offline never collide. Locally, Room tables carry **no `userId`** (one phone = one user, `V22`); Stage 2 cloud sync scopes documents under `users/{uid}` in Firestore. Active timetable entities (`semesters`, `subjects`, `class_slots`) use soft delete (`archivedAt`), while `holidays` are hard-deleted locally (`V23`). Local Room schema is at **version 3** across **9 tables**.

| Table | Columns and constraints |
|---|---|
| settings | `id` (PK = 1), `periodMinutes` (default 50), `targetPercent` (default 75), `setupState`, `setupNextWeekday`, `updatedAt`, `version` |
| semesters | `id` (PK), `name`, `startedOn`, `endedOn` (nullable), `isCurrent`, `updatedAt`, `version`, `archivedAt` (nullable); indexed on `isCurrent`, `archivedAt` |
| subjects | `id` (PK), `semesterId` (FK -> `semesters.id`), `name`, `nameKey`, `archivedAt` (nullable), `updatedAt`, `version`; indexed on `semesterId`, `(semesterId, nameKey)` |
| opening_balances | `subjectId` (PK & FK -> `subjects.id`, `CASCADE`), `attendedPeriods`, `totalPeriods`, `updatedAt`, `version` |
| class_slots | `id` (PK), `subjectId` (FK -> `subjects.id`), `weekday` (0 = Mon to 6 = Sun), `startTime`, `endTime`, `weight` (1 or 2), `archivedAt` (nullable), `createdAt` (added in v2), `updatedAt`, `version`; indexed on `subjectId`, `(weekday, startTime)` |
| check_ins | `id` (PK), `subjectId` (FK -> `subjects.id`), `slotId` (nullable FK -> `class_slots.id`, `SET_NULL`), `localDate`, `startTime`, `endTime`, `weight`, `dueAt` (UTC), `status`, `answer` (nullable), `attendedPeriods`, `isLate`, `notificationSuppressed` (added in v3), `answeredAt` (nullable), `updatedAt`, `version`; unique index `(slotId, localDate)`, indexes on `subjectId`, `localDate`, `dueAt` |
| attendance_events | `id` (PK), `checkInId` (FK -> `check_ins.id`), `eventType`, `oldAnswer` (nullable), `newAnswer` (nullable), `oldAttended` (nullable), `newAttended` (nullable), `source`, `createdAt`; append-only, indexed on `checkInId`, `createdAt` |
| holidays | `id` (PK), `holidayDate` (unique index), `createdAt`, `updatedAt`, `version` |
| notification_log | `id` (PK), `checkInId` (FK -> `check_ins.id`), `scheduledFor` (UTC), `deliveredAt` (UTC); indexed on `checkInId` |
| sync_state (Stage 2) | Not in Stage 1 Room v3 (`collection`, `lastPullCursor`, `lastPushAt` planned for Stage 2) |

### Derived rules

- Awaiting answer = `answer` is `null`, `status` is `NOTIFIED` or `MISSED`, `dueAt <= now`, `localDate` is not a holiday and falls inside `answerWindow(today)` (**Monday of last week through today IST**, `V43`).
- Counted periods = `weight` for `ATTENDED`, `PARTIAL`, `ABSENT`, and `BUNKED`; `0` for `CANCELLED`, `HOLIDAY`, or `null`.
- A = opening attended + sum of `attendedPeriods`; T = opening total + sum of counted `weight`.
- Overlap rule: within one weekday, active slots may not overlap; touching ranges (9:00-9:50 then 9:50-10:40) are allowed. Enforced in the domain (`TimeRange`) and inside a database transaction (`SlotRepositoryImpl`).

### Migrations

Room schema export is on (`exportSchema = true`, stored in `app/schemas/`). Applied migrations:
- `MIGRATION_1_2` (v1 -> v2): adds `class_slots.createdAt INTEGER NOT NULL DEFAULT 0` and backfills `SET createdAt = updatedAt` (`V26`).
- `MIGRATION_2_3` (v2 -> v3): adds `check_ins.notificationSuppressed INTEGER NOT NULL DEFAULT 0` so removing a holiday re-opens ended check-ins silently without posting notifications (`E22`).

Never edit an applied migration; add a new one with a migration test in `AttendanceDatabaseTest`. `fallbackToDestructiveMigration` is not configured.

## 7. Cloud sync design (Stage 2)

**Principle:** Room is the source of truth. The cloud holds a copy for backup, restore and multiple devices. Firestore's own offline cache is not used as a second source of truth.

### Firestore layout

```
users/{uid}                      profile and settings document
users/{uid}/subjects/{id}
users/{uid}/slots/{id}
users/{uid}/checkins/{id}
users/{uid}/holidays/{id}
users/{uid}/semesters/{id}
```

Attendance events stay local in v1 to protect the free write quota. After a restore on a new phone, undo history starts fresh; the current state is complete.

### Sync rules

- **Push:** local changes go into an outbox and are sent in batched writes. Pushes are debounced (a few minutes after the last change) and run through WorkManager when the network is available.
- **Pull:** fetch only documents changed since the stored cursor. A full pull happens once, at first sign-in on a device.
- **Conflicts:** per record, the higher `version` wins; ties are broken by the later `updatedAt`. For check-ins the later `answeredAt` wins. Deletes are tombstones, so they sync too.
- **Idempotency:** the same push applied twice has the same result, and the unique (slotId, localDate) rule prevents duplicate check-ins.
- **Jitter:** periodic syncs get a random delay so a whole class does not sync at the same second.
- **Quota guard:** on a quota or rate-limit error the app keeps working locally, backs off, and retries after the daily reset. It never loses data and never blocks the UI.

## 8. Background work and the OS concepts it uses

This section is also the main link to the Operating Systems course.

| Mechanism | Purpose | OS concept |
|---|---|---|
| Single exact next-class-end alarm (`NextAlarmScheduler`) | Schedules one wakeup alarm (`RTC_WAKEUP`, `ALARM_REQUEST_CODE = 1001`) for the earliest upcoming non-holiday class end using `NextClassEnd` (`max(365, farthest holiday + 7)` days look-ahead, `V45`), falling back to `setAndAllowWhileIdle` if exact permission is off (`V28`) | Alarms, timers, and deferred execution |
| Hourly WorkManager catch-up (`CatchUpWorker`, 60-min `KEEP`) + `EnsureCheckIns` | Materializes ended check-in rows over the last 14 days (`V44`, skipping holidays, `< semester.startedOn`, and `< slot.createdAt`), posts late prompts for un-logged check-ins due within 24h, and reschedules the next alarm | Background processes and periodic scheduling |
| Notification action receivers (`ClassEndReceiver`, `AnswerActionReceiver`) | Trigger due check-in notifications and record `Attended`, `Absent`, or `Undo` without opening the app | Inter-process communication and `PendingIntent` broadcasts |
| System & boot receiver (`BootAndSystemReceiver`) | Reschedules work/alarms on `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`, and `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` | System broadcast interrupts and persistence |
| App-open & resume catch-up | `AttendanceTrackerApp.onCreate()` and screen resume/30s ticker materialize ended classes and send overdue check-ins within 24h as late; older ones within the answer window surface quietly via the Calendar dot | Recovery after downtime |
| Runtime permission for notifications (Android 13+) | Asks politely after onboarding, explains why, works fully without it, and provides a Settings reminder banner | Permission model and sandboxing |
| CSV export through Storage Access Framework (`CreateDocument`) | User picks the save location; `CsvWriter` writes RFC 4180 CSV with UTF-8 BOM and formula-injection neutralization (`V29`) | File system, SAF, and content-resolver I/O |
| Local SQLite database (`attendance.db`) inside app sandbox | Inspectable with `adb shell` in debug builds to demonstrate process isolation and SQLite storage | Linux process isolation and file permissions |

### Notification timing: measure first, then adjust

Android may deliver background work late (Doze mode, battery saver, and manufacturer restrictions; Vivo FuntouchOS is strict). What is implemented in Stage 1:

1. **Exact next-alarm scheduling + delay logging (`V28`).** `NextAlarmScheduler` uses `setExactAndAllowWhileIdle` when `SCHEDULE_EXACT_ALARM` is allowed (falling back to `setAndAllowWhileIdle`), and `CheckInNotificationCoordinator` records `scheduledFor` and `deliveredAt` in `notification_log`.
2. **Reduce delay at the source (`ReliableRemindersScreen`).** A dedicated Settings screen shows Notification and Exact-timing status, links to App info and Battery optimization settings, explains Vivo FuntouchOS settings (Unrestricted battery, Allow background activity, Autostart, and force-stop warning), and displays live `notification_log` average/max delay diagnostics.
3. **Adaptive offset (deferred to A9 if needed).** Capped adaptive scheduling based on `notification_log` remains unbuilt until multi-day Vivo diagnostics show whether it is necessary (`V18`).
4. **Play Store review (`V14`).** `SCHEDULE_EXACT_ALARM` is declared in Stage 1 for reliable class-end alarms; Play Store compliance for exact alarms will be reviewed before Google Play publishing.

## 9. Security and privacy

### Threat model

| Threat | Defense |
|---|---|
| Another user reads or edits someone's data | Firestore Security Rules scoped to the signed-in uid; ownership checks in the app; rules unit-tested in the emulator |
| Leaked keys or secrets in a public repo | No server secrets exist. `google-services.json` contains only public client identifiers; the release keystore and passwords stay out of the repo; GitHub secret scanning and push protection on |
| Abuse of the Firebase project (scripted writes) | App Check enabled once the app is distributed through a supported channel; document size and field validation in rules; per-collection caps |
| Stolen or lost phone | Tokens handled by the Firebase SDK; no passwords stored; optional app lock with biometrics (v1.1) |
| Reverse engineering | R8 minification and obfuscation in release builds; no business secrets in the APK |
| Network interception | HTTPS only; cleartext traffic disabled in the manifest |
| Data lingering after deletion | In-app Delete account removes all cloud documents and the Auth user, then clears local data |
| Malicious input | Length caps (names 40 characters), control characters stripped, Unicode normalized, Room parameterized queries only |

### Firestore Security Rules (starting point, Stage 2)

```
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /users/{uid} {
      allow read, write: if request.auth != null && request.auth.uid == uid;
      match /{collection}/{doc} {
        allow read, write: if request.auth != null && request.auth.uid == uid;
      }
    }
  }
}
```

Milestone A8 tightens this with per-field validation (types, lengths, allowed answer values, weight 1 or 2, target 1-99) and emulator tests proving user B cannot touch user A's data.

### On-device controls

- SDK levels: `minSdk = 26`, `targetSdk = 37`, `compileSdk = 37`.
- Backups & network: `allowBackup="false"` and `usesCleartextTraffic="false"` in `AndroidManifest.xml`.
- Components: 3 broadcast receivers (`ClassEndReceiver` and `AnswerActionReceiver` `exported="false"`; `BootAndSystemReceiver` `exported="true"`), `0` `<service>` declarations.
- Logging: no personal data, subject names or tokens in logs; Crashlytics scrubbing of custom keys in Stage 2.
- Permissions (Stage 1 manifest): `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, and `SCHEDULE_EXACT_ALARM`. (`INTERNET` is not declared in Stage 1 and will be added in Stage 2 when Firebase is integrated.) Nothing else without a decision entry.

### Privacy

- Stored: Firebase user id, Google account email (held by Firebase Authentication), settings, subjects, timetable, attendance records.
- Not stored: phone number, contacts, location, device identifiers beyond what Crashlytics collects.
- A privacy policy page (hosted on GitHub Pages or the Firebase Hosting free tier) and a consent screen are required before any public release. India's Digital Personal Data Protection Act, 2023 applies to a public app; the policy should be reviewed before wide release.
- Delete account states honestly what is removed and what is not (for example, Crashlytics reports age out on their own schedule).

## 10. Scalability and quota budget

Target: at least 100, ideally 200, concurrent users on the free plan.

Because each phone schedules its own notifications, the cloud does no per-class work. Load is only sign-in and sync.

### Budget (Firestore Spark limits at time of writing: 50,000 reads and 20,000 writes per day, 1 GiB stored; re-verify before launch)

| Item | Estimate for 200 active users |
|---|---|
| Daily writes | about 10 per user (answers, edits, settings) = about 2,000, roughly 10% of the limit |
| Daily reads | incremental pulls about 10-20 per user = about 4,000, plus one-time first-sign-in pulls of about 300 reads each |
| Storage | a few hundred KB per user, well under 1 GiB |
| Headroom | the design stays within the free limits to roughly 1,000 users |

### Scale-up path (documented, not built)

Upgrade to the pay-as-you-go plan with no rewrite, add Cloud Functions for server-side validation and push notifications, and add a read-only web dashboard.

### Proof, not hope

A load-simulation script drives 200 simulated users against the Firebase Emulator and reports reads and writes per user per day. Pass condition: projected daily usage under 50% of each free limit.

## 11. Cost plan

| Item | Cost |
|---|---|
| Android Studio, Kotlin, Compose, Room, WorkManager | free |
| Firebase Authentication, Firestore, Crashlytics (Spark plan, no payment method) | free within quotas |
| GitHub repository and Actions | free (public repo) |
| Distribution to testers: signed APK on GitHub Releases or Firebase App Distribution | free |
| Google Play listing | one-time registration fee, **deferred to the very end** |

Play Store alternatives to research at the end: direct APK distribution, Firebase App Distribution, and alternative app stores. Android is tightening rules around installing apps from outside the Play Store, so check the current requirements before relying on sideloading.

If Play is used later: a personal account created after 13 November 2023 needs a closed test with at least 12 testers opted in for 14 continuous days before production access. Recruit testers early.

## 12. Testing, quality and CI

| Layer | Covers | Tools |
|---|---|---|
| Unit (domain) | Attendance math, weights, partial rule, weight suggestion, portal opening solver, overlap and touching ranges, time parsing, text hygiene, CSV writer, calendar rules | JUnit 4, parameterized tests |
| Unit (presentation) | ViewModel state and events | MockK, Turbine, Coroutines Test |
| Database | DAOs, constraints, soft delete, `MIGRATION_1_2` and `MIGRATION_2_3` | Room in-memory database, migration tests |
| Background | 14-day `EnsureCheckIns`, IST to UTC, holiday skipping, late catch-up, idempotent actions, alarm scheduling | Fake clock (`V31`), coordinator/processor & scheduler tests |
| Security rules (Stage 2) | User B cannot read or write user A's data; field validation | Firebase Emulator Suite |
| UI | Onboarding, timetable pager & add/edit class, Today, Calendar hub, Stats & portal Update, Holidays, Semesters, Export, Delete data | Compose UI tests (`V33`), Espresso |

### Must-have tests and verified Stage 1 numbers (12 Dec 2026)

- Answer, change and undo return A and T to their original values.
- Overlap blocked, touching allowed.
- Duplicate and stale taps change nothing.
- Sync push applied twice leaves the same state (Stage 2).
- Rules test: another user's data is unreadable and unwritable (Stage 2).
- Delete data/account leaves no data locally (and in the cloud in Stage 2).
- Every edge case in section 13 maps to at least one named test.

Verified Stage 1 baseline:
- **Unit tests (`app/src/test`, 40 files):** **206 passed**.
- **Instrumented tests (`app/src/androidTest`, 8 files):** **50 passed** (verified on real Vivo phone).
- **Domain coverage (`jacocoDomainCoverageReport`):** **95% instructions** (`7,223 / 7,583`), **92% branches** (`572 / 621`), **96.57% lines** (`1,294 / 1,340`); verification gate >= 90%.
- **Overall target:** >= 70%; **Release APK:** `app-release.apk` (~2.50 MB) with R8 minification & resource shrinking.

### CI (GitHub Actions)

On every push and pull request: `ktlintCheck`, `detekt`, unit tests, `jacocoDomainCoverageVerification`, assemble debug APK, Room schema check. On a version tag: build the release APK and attach it to a GitHub Release. The signing keystore is stored as an encrypted secret and never committed.

## 13. Edge cases (adapted from v1)

| ID | Behavior |
|---|---|
| E1 | Unanswered check-in stays answerable inside the active window (Monday of last week through today, `V43`), after which it becomes view-only in the Calendar with no count change |
| E2 | Overlaps blocked across all slots of a day |
| E3 | Holiday declared after a prompt was sent: pending prompts for that date resolve as Holiday and notifications are cleared |
| E4 | Phone off or app killed: on next open, due check-ins from the last 24 hours become late prompts; older ones within the answer window surface in Calendar |
| E5 | Editing a slot applies from its next occurrence; past records keep their snapshot (`V30` same-day check-in move is proposed, not built) |
| E6 | Deleting a subject, slot, or semester is a soft delete (`archivedAt`); holidays are hard-deleted locally (`V23`) |
| E7 | Changing an answer: Undo (repeatable within 7 days of answering, including via the Calendar day sheet snackbar `V47`) or edit in-place in Today or the Calendar day sheet (within the active answer window), recorded as correction events |
| E9 | Sign-out or revoked access: local data stays until the user deletes it; sync resumes on sign-in (Stage 2) |
| E10 | Duplicate and stale taps are idempotent |
| E11 | No retroactive prompt for classes that had already ended when they were added (`slot.createdAt` enforced by `EnsureCheckIns`, `V26`, `V44`) |
| E12 | End time at or before start time is rejected |
| E13 | The same subject may appear in several slots per day |
| E14 | Answering a holiday day is rejected |
| E16 | Invalid input shows an inline error with an example; subject name max 40 characters (`V36`) |
| E17 | Signing in again never wipes local data; first sign-in on a new phone restores from the cloud (Stage 2) |
| E18 | Partial attendance: the remainder counts as absent |
| E19 | Editing a weight affects future classes only |
| E20 | Opening balances are entered in periods and can be reconciled from college portal totals via Stats -> Update (`V32`) |
| E21 | Undo of a partial reverts the whole record and re-opens the check-in |
| E22 | Removing a holiday sends already-ended classes silently to the Calendar without notifying (`notificationSuppressed` in schema v3) |
| E23 | Duplicate subject name leads to "Use that one?" |
| E24 | Interrupted onboarding keeps the days already saved and resumes where it stopped via DataStore (`V24`) |
| E25 | Notification permission denied: app works fully in-app, with a gentle banner on Today and prompt in Settings |
| E26 | Phone timezone differs from IST: the app still uses IST for scheduling and shows a small notice |
| E27 | Cloud quota exceeded: app keeps working offline and retries after the reset (Stage 2) |
| E28 | Same account on two phones: records merge by the conflict rules in section 7 (Stage 2) |
| E29 | Phone restart: `BootAndSystemReceiver` reschedules catch-up work and the next exact alarm |
| E30 | Battery optimization delays notifications: the late copy and catch-up apply, and `ReliableRemindersScreen` explains how to fix it and shows delay diagnostics |

(E8 and E15 were retired in v1 and stay retired.)

## 14. Milestones A0-A10

Each milestone is a vertical slice that ends with something that runs and is tested. **Stage 1 (`A0-A7`, including refinements `A7.1-A7.6`) is complete as of 12 December 2026.**

| # | Milestone | Key deliverables | Status & Acceptance criteria |
|---|---|---|---|
| A0 | Foundation | Version catalog, Hilt, test libraries, ktlint and detekt, package structure, manifest hardening, .gitignore, smoke test, CI workflow, AGENTS.md and this spec | **Done.** Hello screen runs on Vivo; checks pass; no secret in repo |
| A1 | Domain core | Attendance math, weights, partial rule, weight suggestion, overlap rules, text hygiene, what-if calculator logic | **Done.** Domain pure Kotlin; unit tests cover edge math; coverage >= 90% |
| A2 | Local database | Room entities, DAOs, migrations (`1->2`, `2->3`), repositories | **Done.** Constraints, soft delete, uniqueness, and migrations proven by tests; schema exported |
| A3 | App shell and onboarding | Theme, bottom navigation, settings, period and target setup, resumable onboarding via DataStore | **Done.** Onboarding survives app kill (`E24`); light/dark mode works |
| A4 | Timetable | Swipeable day pager, Full week toggle, add/edit class with typed times + picker, subject reuse, overlap check, opening balances, soft delete | **Done.** Overlaps blocked, touching allowed; edits affect future classes only (`E5`, `E19`) |
| A5 | Check-ins and stats | Answer card, undo, stats screen with progress rings, what-if calculator, events, Stats portal Update | **Done.** Answer, change and undo restore A and T (`E21`); math matches A1 |
| A6 | Notifications and background | Single exact next-alarm scheduler, hourly `CatchUpWorker`, `ClassEndReceiver`, `AnswerActionReceiver`, `BootAndSystemReceiver`, `notification_log`, `ReliableRemindersScreen` | **Done.** Class-end notification works with app closed on Vivo; actions record answers; delay measured |
| A7 | Holidays, Calendar hub, semesters, export, release APK | Calendar hub replacing Pending & History (`A7.5-A7.6`), holiday rules (`E3`, `E22`, `V42`), semester archive/new, SAF CSV export (`V29`), local delete, demo portal fixture, signed release APK | **Done (12 Dec 2026).** **Demo-able local MVP; Stage 1 complete** |
| A8 | Login and cloud sync | Google sign-in, Firestore sync engine, security rules, restore on new phone, delete account | **Planned (Stage 2)** |
| A9 | Hardening | App Check setup, Crashlytics, log review, security checklist, load simulation, adaptive notification offset if needed, real-phone battery testing | **Planned (Stage 2)** |
| A10 | Release and portfolio | GitHub Release, README with screenshots, ARCHITECTURE and DECISIONS docs, privacy policy page | **Planned (Stage 2)** |

**Why this order:** A1 first because the rules are where bugs hurt most and need no infrastructure. A5 before A6 so notifications are added to an answering flow that already works. Sync (A8) comes after the local app is solid, so the app is useful even if cloud setup slips.

### Schedule for Stage 1 (completed 12 Dec 2026; target submission Fri 18 Dec 2026)

| Window | Milestone |
|---|---|
| 6-12 Dec | A0-A7 (including A7.1-A7.6 calendar hub, portal Update, demo fixture, and verified test suite) |
| 13-18 Dec | Final screenshots, 6-page assignment report, and submission |

If time runs short, cut A7 extras (semesters, CSV export) first. Never cut A5 or A6.

## 15. Assignment mapping (AIC301A, Part 2, 15 marks)

The report is limited to 6 pages. Group size is up to two; this project is solo, so confirm acceptance with the course leader.

| Rubric item | Marks | Where it is covered |
|---|---|---|
| Problem statement | 2 | Section 2; why attendance tracking matters and the 75% rule |
| Frontend implementation | 2 | Section 4; Compose screens and screenshots |
| Backend development | 3 | Sections 5 and 8; use cases, ViewModels, workers, notifications (Stage 2 adds the sync engine) |
| Database integration | 3 | Section 6; Room tables and ER diagram (Stage 2 adds Firestore) |
| Deployment and output | 5 | Section 11 and A7; signed APK, device screenshots, short demo video |

Course-outcome links: CO3 (system calls, shell commands and Android APIs) is covered by section 8, plus adb shell commands in the report; CO4 (analyze requirements and build a simple UI app) by sections 3 and 4.

### 6-page report outline

1. Title block, problem statement and objectives (half page)
2. Requirements and feature list (half page)
3. Architecture diagram and technology choices (1 page)
4. Frontend: key screens with screenshots (1.5 pages)
5. Backend and OS concepts: background work, notifications, permissions, file I/O, battery optimization findings (1 page)
6. Database: ER diagram and Room tables (1 page)
7. Deployment, testing and results (half page)
8. Conclusion, future work (cloud sync), references

## 16. Decision log (v2)

| ID | Decision |
|---|---|
| V1 | Rules, math, statuses and weights carried over unchanged from the Telegram spec |
| V2 | Native Android with Kotlin and Jetpack Compose; minimum Android 8.0 |
| V3 | Local-first architecture; Room is the source of truth |
| V4 | Firebase Spark plan (Auth, Firestore, Crashlytics, App Check) chosen over a self-hosted server to stay at zero recurring cost |
| V5 | No Cloud Functions, no Realtime Database, no custom server |
| V6 | Notifications scheduled on the device with WorkManager; the cloud sends nothing per class |
| V7 | Attendance events stay on the device in v1 to protect the write quota |
| V8 | Conflict rule: higher version wins, then later updatedAt; deletes are tombstones |
| V9 | Google sign-in only; the app stores no passwords |
| V10 | Time pickers replace free-text time parsing; IST remains a single constant |
| V11 | Semesters, partial attendance and the events table are kept (restored from v1) |
| V12 | CSV export moved into v1 scope as an OS file-I/O feature |
| V13 | Milestones A0-A10; demo-able local MVP after A7 |
| V14 | Google Play publishing deferred to the very end; alternatives researched then |
| V15 | Dropped from v1: Docker, Postgres, Sentry, rate limiting, advisory locks, conversation-state storage, backup scripts |
| V16 | App name Attendance Tracker; package com.sambal.attendancetracker is permanent |
| V17 | Solo project; two-stage delivery (A0-A7 for the assignment, A8-A10 for the product) |
| V18 | Notification timing: measure delay first, fix at source (battery settings), then optional capped adaptive offset; no fixed guessed shift |
| V19 | Test device: Vivo V60 plus emulator |
| V20 | detekt 2.0.0-alpha.7 approved as dev-only static analysis; production dependencies remain stable |
| V21 | Old template library versions bumped to current stable releases in `gradle/libs.versions.toml` |
| V22 | No `userId` locally in Room tables (one phone = one user; Stage 2 cloud sync scopes by uid in Firestore) |
| V23 | Holidays are hard-deleted locally (`deleteByDate`); Stage 2 sync will need a tombstone if deletions must sync |
| V24 | DataStore (`OnboardingPreferencesStore`, `NotificationPreferencesStore`) stores onboarding progress and notification prompt state |
| V25 | Typed time entry (`TimeInputParser` with AM/PM inference note) replaces picker-only entry, superseding V10; optional Material time picker buttons remain |
| V26 | `class_slots.createdAt` added in schema v2 (`MIGRATION_1_2`) so check-ins never materialize before a slot existed |
| V27 | History and Pending screens placed in the Today top bar initially (later merged into Calendar and removed; see V46) |
| V28 | Exact alarms (`NextAlarmScheduler`) with single next-alarm design; WorkManager (`CatchUpWorker`) acts only as hourly catch-up |
| V29 | CSV export (`CsvWriter`) via SAF `CreateDocument` with RFC 4180 quoting, UTF-8 BOM, and formula-injection neutralization |
| V30 | PROPOSED, NOT BUILT: an unanswered same-day check-in follows an edited class time (A7.3 deferred) |
| V31 | All `now` and `today` values come from an injected `java.time.Clock` |
| V32 | Stats "Update" edits the opening balance only (`openingFromPortal`), leaving tracked app check-ins intact |
| V33 | Test-only optional parameters on `AttendanceAppRoot` and tab/shell composables allow deterministic Compose UI tests |
| V34 | Calendar reads past days from snapshotted `check_ins` joined with `subjects` so later slot edits/deletes never rewrite history |
| V35 | Calendar day-status symbols and unanswered dots are drawn with Compose `Canvas` (no extended-icons dependency) |
| V36 | Subject names are capped at 40 characters via `TextHygiene` with no separate subject-code field |
| V37 | Odd college-portal totals in `DemoPortalFixture` are reconciled via opening balances |
| V38 | One CN slot (`2026-12-02` `wed-cn`) is left Cancelled in `DemoPortalFixture` and counted in opening balance to avoid a negative opening |
| V39 | Sports Thursdays in `DemoPortalFixture` are marked Absent (8 non-holiday Thursdays = 0/16 tracked) and the rest (0/5) held in opening balance |
| V40 | "Not Submitted" (`PortalStatus.NS`) college-portal rows leave the check-in unanswered (`null`) |
| V41 | Calendar month range spans `max(semester start month, current month - 6)` to `current month + 6` |
| V42 | Holiday editing rules (`canEditHoliday`): past days locked, today locked once answered, future days always editable |
| V43 | Active answer/edit window runs from Monday of last week through today (IST) |
| V44 | `EnsureCheckIns` looks back 14 days, skipping holidays, dates before `semester.startedOn`, and occurrences ending before `slot.createdAt` |
| V45 | `NextClassEnd` uses a dynamic look-ahead of `max(365, farthest holiday offset + 7)` days, skipping holidays and pre-semester dates |
| V46 | Single Calendar icon with an unanswered dot on the Today top bar; separate Pending and History screens removed (supersedes V27) |
| V47 | Undo for calendar answers appears inside the day bottom sheet (`sheetSnackbarHostState`) so it stays visible above the sheet |

Next decision number: V48

## 17. Known limitations

- **14-day lookback (`V44`):** Past days older than 14 days that were never opened have no materialized check-ins and appear grey in the Calendar.
- **Rounded whole percentages:** Stats rings and confirmation cards display `roundToInt()` whole percentages rather than decimal places.
- **No extra/makeup classes:** Only classes scheduled in the weekly timetable are tracked in Stage 1.
- **Proposed time-edit move not built (`V30`):** Editing a class slot's time applies to future occurrences and does not move an already-created unanswered same-day check-in.
- **OEM battery managers:** Aggressive vendor battery managers (e.g., Vivo FuntouchOS) can delay background reminders until battery restrictions are disabled; force-stopping the app cancels alarms until reopened.
- **Platform & scope:** Android only, IST (`Asia/Kolkata`) only, and local-only (no cloud sync until Stage 2).

## 18. Roadmap

- **Near-term / v1.1:** Housekeeping, extra and makeup classes, cancel a single future class, holiday date ranges, reschedule flow, one reminder nudge for unanswered check-ins, home-screen widget, exact 2-decimal percentages, and recording/backfilling older days beyond 14 days.
- **Stage 2 (`A8-A10`):** Google sign-in + Firestore cloud sync and restore (`A8`), App Check, Crashlytics, security hardening, load simulation, and real-phone battery evaluation (`A9`), GitHub Release, README/architecture docs, and privacy policy page (`A10`).
- **Distribution:** Google Play Store publishing remains deferred until the very end (`V14`).

## 19. Open items and next steps

- **Confirm:** with the course leader that a solo submission is accepted.
- **Assignment deliverables (by 18 Dec 2026):** Capture final screenshots on the Vivo device and write the 6-page AIC301A report.
- **Later (Stage 2):** Re-verify Firebase Spark limits before launch, add the debug SHA-1 fingerprint for Google sign-in when `A8` begins, draft and host the privacy policy, and evaluate Play Store vs direct distribution (`V14`).
