# PROJECT_SPEC v2: Attendance Tracker (Student Attendance Management System, Android)

Owner: Sambal Agarwal (AIML, Ramaiah University of Applied Sciences) | Code: Google Antigravity + Android Studio | Version 2.1 | 6 December 2026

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
| v1 (launch) | Google sign-in; onboarding; timetable add/edit/delete; opening balances; check-in via notification and in-app; edit-in-place answers; undo; pending (7 days); stats with skip/need; weights 1 or 2 with partial attendance; holidays (today, tomorrow, date picker); per-user target and period length; semesters (archive and start new); CSV export; delete account and data; cloud sync and restore; crash reporting |
| v1.1 | Holiday ranges; extra and makeup classes; cancel a single future class; reschedule flow; one reminder nudge for unanswered check-ins; home-screen widget |
| Future | Shared timetables, class-rep tools, web dashboard, iOS, multi-timezone |

Out of scope for v1: shared or group timetables, web dashboard, multi-timezone, in-app chat, ads, payments.

### Two-stage delivery (because of the deadline)

| Stage | Milestones | Result |
|---|---|---|
| Stage 1: assignment build (by Friday 18 Dec) | A0-A7 | Working local app on the phone: timetable, check-ins, stats, notifications, holidays, CSV export, signed APK, screenshots, 6-page report |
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
| Unanswered or expired | no change | no change | Stays pending 7 days, then expires |

### Weights and period length

- Weights are 1 or 2 only. If a class is longer than 2 periods, the app asks the user to choose 1 or 2.
- Period length is a per-user setting (45, 50, 55, 60 or custom; default 50; allowed range 20-180). It only drives weight suggestions.
- Suggest weight 2 if the class duration is at least 1.5 times the period length.
- Weight is snapshotted into each check-in, so later edits never rewrite history.

### Formulas

A = attended periods, T = total counted periods, t = target as a fraction (1-99%, default 75%).

| Quantity | Formula |
|---|---|
| Percent | A / T x 100; show "no data yet" if T = 0 |
| Skip allowance (at or above target) | N = floor(A / t - T) |
| Classes needed (below target) | M = ceil((t x T - A) / (1 - t)); at 75% this equals 3T - 4A |
| Overall percent | Sum of A divided by sum of T across subjects (aggregate, not an average of percentages) |
| Opening balance | Entered in periods (attended / total, for example 18/22) and included in A and T |
| Display | Shown in periods; "(about N two-period classes)" only when all of a subject's slots share a weight. Green at or above target, red below |

Worked example: A = 18, T = 22, t = 0.75. Percent = 81.8%. Skip allowance = floor(18 / 0.75 - 22) = floor(2) = 2 classes. If A = 15 and T = 22 instead: percent = 68.2%, classes needed = ceil((0.75 x 22 - 15) / 0.25) = ceil(6) = 6.

New in v2: a **"what if" calculator** on the subject screen. The user picks "if I skip the next N classes" or "attend the next N classes" and sees the resulting percentage. It reuses the same formulas.

## 4. Screens and user experience

### Navigation

Bottom navigation with four tabs: **Today**, **Timetable**, **Stats**, **Settings**. A **Pending** badge appears on Today when unanswered check-ins exist.

### Screens

| Screen | What it shows |
|---|---|
| Sign-in (Stage 2) | Google sign-in button, short privacy note, consent checkbox |
| Onboarding | Period length, target percent, then day-by-day timetable setup (Mon-Sun) with "No classes" and "Rest of week: no classes" shortcuts, summary confirmation, optional opening balances per subject (Skip, Skip all) |
| Today | Today's classes with status icons (attended, absent, bunked, cancelled, upcoming, awaiting answer), a holiday banner when applicable, an answer card for the class that just ended, and an Undo snackbar |
| Timetable | Day tabs Mon-Sun, a Full week view, a floating + button, tap a class to change time, change weight or delete |
| Add or edit class | Subject picker (existing subjects plus new, duplicate names caught case-insensitively), time pickers (no free-text parsing needed), weight suggestion, live overlap warning |
| Stats | Overall percentage and per-subject cards with progress ring, green or red state, skip or need count, bunk count, and the what-if calculator |
| Pending | Unanswered check-ins from the last 7 days with answer buttons |
| History | Past answers with edit (recorded as correction events) |
| Settings | Period length, target, semester management, holidays, CSV export, notification settings, sign out (Stage 2), delete data and account |

### Key message copy (kept from v1, now used in notifications and cards)

| Message | Text |
|---|---|
| Check-in (1 period) | 📚 Maths just ended (9:00-9:50 AM). Did you attend? |
| Check-in (2 periods) | 🧪 Physics Lab just ended (2:00-3:40 PM, counts as 2 periods). Did you attend? |
| Late check-in | ⏰ Late check-in: Maths ended at 9:50 AM. Did you attend? |
| Confirmation | ✅ Recorded: Maths attended. Now 82% (18/22 periods). You can skip 2 more. |
| Stale answer | That check-in was already answered as ✅. Use Undo to change it. |
| Overlap | This overlaps with Chemistry on Monday (9:30-10:20 AM). Please pick a time that doesn't clash. |
| Holiday day | That day is marked as a holiday, so there's nothing to record. |
| Weight over 2 | I can handle classes of 1 or 2 periods. Which should this one be? |
| All set | 🎉 You're all set! I'll remind you when each class ends. |

### Notification design

- One notification per class, posted when the class ends, with action buttons: **Attended**, **Absent**, **Open**. Bunked, partial and cancelled are chosen in the app (Android allows at most three action buttons).
- Tapping an action updates the record without opening the app, then replaces the notification with the confirmation text and an Undo action.
- Notification channels: "Class check-ins" (default importance) and "Reminders" (low importance), so users can tune them in system settings.

## 5. Architecture and tech stack

### Stack (approved)

| Item | Choice |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose, Material 3, Compose Navigation |
| Architecture | MVVM with a clean-architecture split (domain, data, presentation) |
| Dependency injection | Hilt (with KSP) |
| Local database | Room (SQLite) with migrations |
| Async | Kotlin coroutines and Flow |
| Background work | WorkManager, plus a boot receiver |
| Preferences | DataStore |
| Cloud (Stage 2) | Firebase Authentication (Google sign-in), Cloud Firestore, Crashlytics, App Check |
| Build | Gradle with a version catalog (gradle/libs.versions.toml), R8 minification for release |
| Quality | ktlint, detekt, JUnit 4, MockK, Turbine, Compose UI tests, Room in-memory tests, Firebase Emulator Suite |
| Repo and CI | Public GitHub repository, GitHub Actions free tier |
| Not used | Any paid service, Cloud Functions (not on the free plan), Realtime Database, a custom server |

Versions are the latest stable releases at setup time and are pinned in the version catalog. Alpha and beta versions need approval.

### Layers and packages

Dependencies point inward. The domain layer is pure Kotlin: no Android, Room or Firebase imports.

```
app/src/main/java/com/sambal/attendancetracker/
  domain/        models, attendance math, schedule rules, repository interfaces, use cases
  data/
    local/       Room entities, DAOs, database, migrations
    remote/      Firestore data source, mappers (Stage 2)
    sync/        sync engine, queue, conflict rules (Stage 2)
    repository/  implementations of domain interfaces
  presentation/  Compose screens, ViewModels, navigation, theme
  background/    WorkManager workers, notification builder, receivers, boot receiver
  di/            Hilt modules
```

### How the pieces talk

Screen (Compose) -> ViewModel -> Use case -> Repository interface -> Room (truth) and, in Stage 2, the Sync engine -> Firestore. Workers and notification receivers call the same use cases as the screens, so there is one set of rules.

## 6. Data model

All tables carry a user id. Ids are client-generated UUIDs so records created offline never collide. Every synced record has `updatedAt` (UTC) and `version`, and deletion is a soft delete (`archivedAt`).

| Table | Columns and constraints |
|---|---|
| settings | userId, periodMinutes (default 50, check 20-180), targetPercent (default 75, check 1-99), setupState (in_progress or active), setupNextWeekday, updatedAt |
| semesters | id, name, startedOn, endedOn nullable, isCurrent; only one current semester |
| subjects | id, semesterId, name (max 40), nameKey (lowercase, trimmed), archivedAt, updatedAt; unique (semesterId, nameKey) among active rows |
| opening_balances | subjectId, attendedPeriods, totalPeriods; check 0 <= attended <= total |
| class_slots | id, subjectId, weekday (0 = Mon to 6 = Sun), startTime, endTime (end after start), weight (1 or 2), archivedAt, updatedAt |
| check_ins | id, subjectId, slotId nullable, localDate, startTime, endTime and weight (snapshots), dueAt (UTC), status (scheduled, notified, missed, skipped), answer (attended, partial, absent, bunked, cancelled, holiday, or null), attendedPeriods (0 to weight), isLate, answeredAt, updatedAt, version; unique (slotId, localDate) |
| attendance_events | id, checkInId, eventType (answered, changed, undone, holiday_applied, system_expired), oldAnswer, newAnswer, oldAttended, newAttended, source (user or system), createdAt; append-only, stays on the device |
| holidays | id, holidayDate, createdAt; unique per date |
| notification_log | id, checkInId, scheduledFor (UTC), deliveredAt (UTC), used for measuring notification delay (section 8) |
| sync_state (Stage 2) | collection, lastPullCursor, lastPushAt |

### Derived rules

- Awaiting answer = answer is null, status is notified or missed, and dueAt is within the last 7 days.
- Counted periods = weight for attended, partial, absent and bunked; otherwise 0.
- A = opening attended + sum of attendedPeriods; T = opening total + sum of weights.
- Overlap rule: within one weekday, active slots may not overlap; touching ranges (9:00-9:50 then 9:50-10:40) are allowed. Enforced in the domain and again inside a database transaction.

### Migrations

Room schema export is on and committed. Never edit an applied migration; add a new one with a migration test. Destructive migration is never allowed in release builds.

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
| Materializer (periodic WorkManager job, about hourly) | Creates check-in rows for the next 48 hours, converts IST to UTC, skips holidays | Background processes and scheduling |
| Per-class one-time work with an initial delay | Posts the "did you attend?" notification when the class ends | Timers and deferred execution |
| Notification action receivers (BroadcastReceiver) | Record Attended or Absent without opening the app | Inter-process communication and intents |
| Boot receiver | Reschedules work after the phone restarts | Interrupt-like system events and persistence |
| App-open catch-up | Sends overdue check-ins as late (up to 24 hours); older ones go silently to Pending | Recovery after downtime |
| Runtime permission for notifications (Android 13 and above) | Asks politely, explains why, works without it | Permission model and sandboxing |
| CSV export through the system file picker | User chooses where the file is saved | File system and I/O |
| Local database file inside the app sandbox | Inspect with adb shell to show the process and the SQLite file | Linux process isolation and file permissions |

### Notification timing: measure first, then adjust

Android may deliver background work late (Doze mode, battery saver, and manufacturer restrictions; Vivo is known to be strict). The plan, in order:

1. **Build plain.** Schedule each notification at the class end time. Log the scheduled time and the actual delivered time in `notification_log`.
2. **Reduce delay at the source.** Add a one-time help screen explaining how to exclude the app from battery optimization on Vivo and similar phones. Test on the Vivo V60 for several days.
3. **Adaptive offset (only if needed).** If delays remain large, the app computes its own average delay from `notification_log` and schedules slightly earlier by a *capped fraction* of it (for example at most 3 minutes, and never before the class end time minus the cap). The offset is per phone, computed on the device, and never applied if delays are inconsistent. A fixed guess is rejected because delay varies by day and by phone.
4. **Exact alarms (optional).** For directly shared APKs, the "Alarms & reminders" permission could give exact timing. This permission is restricted on Google Play, so it is reconsidered at the Play Store stage.

Other notes:

- The "late" copy and catch-up logic cover delays that remain.
- The app must be tested on at least one real phone, not only the emulator.
- Delivery is at-least-once with idempotent answers, so a duplicate notification is harmless.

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

- Backups: `allowBackup` is false so private data is not copied to unknown places.
- Logging: no personal data, subject names or tokens in logs; Crashlytics scrubbing of custom keys.
- Permissions: only POST_NOTIFICATIONS, INTERNET, RECEIVE_BOOT_COMPLETED. Nothing else without a decision entry.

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
| Unit (domain) | Attendance math, weights, partial rule, weight suggestion, overlap and touching ranges, text hygiene, opening balances | JUnit, parameterized tests |
| Unit (presentation) | ViewModel state and events | MockK, Turbine |
| Database | DAOs, constraints, soft delete, migrations | Room in-memory database, migration tests |
| Background | Materializer window, IST to UTC, holiday skipping, late catch-up, idempotent actions | WorkManager test utilities, fake clock |
| Security rules (Stage 2) | User B cannot read or write user A's data; field validation | Firebase Emulator Suite |
| UI | Onboarding, add class, answer flow, undo | Compose UI tests |

### Must-have tests

- Answer, change and undo return A and T to their original values.
- Overlap blocked, touching allowed.
- Duplicate and stale taps change nothing.
- Sync push applied twice leaves the same state (Stage 2).
- Rules test: another user's data is unreadable and unwritable (Stage 2).
- Delete account leaves no data locally or in the cloud.
- Every edge case in section 13 maps to at least one named test.

Coverage targets: domain 90% or more, overall 70% or more.

### CI (GitHub Actions)

On every push and pull request: ktlintCheck, detekt, unit tests, assemble debug APK, Room schema check. On a version tag: build the release APK and attach it to a GitHub Release. The signing keystore is stored as an encrypted secret and never committed.

## 13. Edge cases (adapted from v1)

| ID | Behavior |
|---|---|
| E1 | Unanswered check-in stays pending and answerable for 7 days, then expires with no count change |
| E2 | Overlaps blocked across all slots of a day |
| E3 | Holiday declared after a prompt was sent: pending prompts for that date resolve as Holiday and notifications are cleared |
| E4 | Phone off or app killed: on next open, due check-ins from the last 24 hours become late prompts; older ones go to Pending |
| E5 | Editing a slot applies from its next occurrence; past records keep their snapshot |
| E6 | Deleting a subject or slot is a soft delete |
| E7 | Changing an answer: Undo (repeatable within 7 days) or edit in History, recorded as correction events |
| E9 | Sign-out or revoked access: local data stays until the user deletes it; sync resumes on sign-in (Stage 2) |
| E10 | Duplicate and stale taps are idempotent |
| E11 | No retroactive prompt for classes that had already ended when they were added |
| E12 | End time at or before start time is rejected |
| E13 | The same subject may appear in several slots per day |
| E14 | Answering a holiday day is rejected |
| E16 | Invalid input shows an inline error with an example; subject name max 40 characters |
| E17 | Signing in again never wipes local data; first sign-in on a new phone restores from the cloud (Stage 2) |
| E18 | Partial attendance: the remainder counts as absent |
| E19 | Editing a weight affects future classes only |
| E20 | Opening balances are entered in periods |
| E21 | Undo of a partial reverts the whole record and re-opens the check-in |
| E22 | Removing a holiday sends already-ended classes to Pending without notifying |
| E23 | Duplicate subject name leads to "Use that one?" |
| E24 | Interrupted onboarding keeps the days already saved and resumes where it stopped |
| E25 | Notification permission denied: app works fully in-app, with a gentle prompt in Settings |
| E26 | Phone timezone differs from IST: the app still uses IST for scheduling and shows a small notice |
| E27 | Cloud quota exceeded: app keeps working offline and retries after the reset (Stage 2) |
| E28 | Same account on two phones: records merge by the conflict rules in section 7 (Stage 2) |
| E29 | Phone restart: boot receiver reschedules all pending work |
| E30 | Battery optimization delays notifications: the late copy and catch-up apply, and the help screen explains how to fix it |

(E8 and E15 were retired in v1 and stay retired.)

## 14. Milestones A0-A10

Each milestone is a vertical slice that ends with something that runs and is tested. Each becomes one Antigravity prompt, written only after the previous milestone is accepted.

| # | Milestone | Key deliverables | Acceptance criteria |
|---|---|---|---|
| A0 | Foundation | Version catalog, Hilt, test libraries, ktlint and detekt, package structure, manifest hardening, .gitignore, smoke test, CI workflow, AGENTS.md and this spec in the repo | Hello screen still runs on the Vivo; ktlintCheck, detekt, unit tests and assembleDebug pass; no secret in the repo |
| A1 | Domain core | Attendance math, weights, partial rule, weight suggestion, overlap rules, text hygiene, what-if calculator logic | Unit tests cover T = 0, exactly at target, partial; domain has no Android imports; coverage 90% or more |
| A2 | Local database | Room entities, DAOs, migrations, repositories | Constraints, soft delete and uniqueness proven by tests; schema exported |
| A3 | App shell and onboarding | Theme, bottom navigation, settings, period and target setup, resumable onboarding | Onboarding survives app kill (E24); dark mode works |
| A4 | Timetable | Day tabs, add or edit class, subject reuse, overlap check, opening balances, soft delete | Overlaps blocked, touching allowed; edits affect future classes only (E5, E19) |
| A5 | Check-ins and stats | Answer card, undo, Pending, History, stats screen, what-if calculator, events | Answer, change and undo restore A and T (E21); math matches A1 exactly |
| A6 | Notifications and background | Materializer, per-class notifications with action buttons, permission flow, boot receiver, late catch-up, notification_log, battery help screen | Class-end notification works with the app closed on the Vivo; actions record answers; E4, E11, E29 tested; delay measured |
| A7 | Holidays, semesters, export, release APK | Holiday handling (E3, E22), semester archive and new, CSV export, local delete, signed release APK | Holiday resolves pending prompts and clears notifications; CSV opens correctly. **Demo-able local MVP; Stage 1 complete** |
| A8 | Login and cloud sync | Google sign-in, Firestore sync engine, rules, restore on new phone, delete account | Rules tests pass; sync is idempotent; restore works on a fresh install; quota guard works |
| A9 | Hardening | App Check setup, Crashlytics, log review, security checklist, load simulation, adaptive notification offset if needed, real-phone battery testing | Security checklist signed off; load simulation under 50% of free limits |
| A10 | Release and portfolio | GitHub Release, README with screenshots, ARCHITECTURE and DECISIONS docs, privacy policy page | Fresh-install test on a clean phone; every edge case maps to a named test |

**Why this order:** A1 first because the rules are where bugs hurt most and need no infrastructure. A5 before A6 so notifications are added to an answering flow that already works. Sync (A8) comes after the local app is solid, so the app is useful even if cloud setup slips.

### Schedule for Stage 1 (target: Friday 18 December 2026)

| Day | Milestone |
|---|---|
| Sun 6 Dec | A0 |
| Mon 7 - Tue 8 Dec | A1, A2 |
| Wed 9 - Thu 10 Dec | A3, A4 |
| Fri 11 - Sat 12 Dec | A5 |
| Sun 13 - Mon 14 Dec | A6 (test on the Vivo) |
| Tue 15 - Wed 16 Dec | A7 and signed APK |
| Thu 17 - Fri 18 Dec | Screenshots, 6-page report, submit |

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

## 17. Open items and next steps

- **Confirm:** with the course leader that a solo submission is accepted.
- **Later:** re-verify all free-tier limits before launch; research Play Store alternatives; review the privacy policy.
- **Stage 2 prerequisite:** the debug SHA-1 fingerprint is needed for Google sign-in; get it from the Gradle signingReport task when A8 starts.
- **Next:** A0 prompt to Antigravity (project setup is done and the app runs on the Vivo).
