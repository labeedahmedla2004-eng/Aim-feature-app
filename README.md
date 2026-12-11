# Vanguard Aim — Offline AI Aim-Training Companion

Vanguard Aim is a 100% offline Android aim-training companion built with Kotlin, Jetpack Compose, Material Design 3, Room, and DataStore. It provides customizable precision drills, an on-device neural coaching engine, local performance analytics, an optional `WindowManager` floating training HUD, and scheduled local practice/streak notifications—with **zero internet access** and **zero interaction with other apps or games**.

---

## Key Features

### 1. Customizable Practice Drills
- **Target Tracking (`TRACKING`)**: Smoothly track moving strafing targets across a 60Hz Compose `Canvas` arena to train velocity matching and micro-glide stability.
- **Reaction Flicks (`REACTION`)**: Rapidly acquire newly spawned targets to measure reaction time (ms), hits/min pace, and overshoot tendency.
- **Sensitivity Calibration (`SENSITIVITY`)**: Alternating lateral/diagonal target flicks measure over-flick vs. under-flick bias and recommend concrete sensitivity adjustments, with local DPI/eDPI/FOV profile storage.
- **Recoil Control Lab (`RECOIL`)**: Interactive spray compensation drill simulating upward and horizontal weapon drift across Tactical Assault Rifle, High-RPM SMG, and LMG archetypes, paired with burst-window tips.
- **Custom Parameters**: Tune difficulty (`Recruit`, `Operative`, `Vanguard`), duration (`15s`–`60s`), target size (`0.70x`–`1.35x`), and movement/kick speed (`0.70x`–`1.40x`).

### 2. Optional Aim-Lock Snap Assist (Training Aid)
- **Disabled by default** (`snapAssistOptIn = false`) and requires explicit user opt-in.
- Strictly confined to Vanguard Aim's own practice canvas—never touches, reads, or modifies external apps.
- Clearly badged with an amber `TRAINING AID: IN-APP SNAP ASSIST` indicator and dashed magnetic boundary ring to reinforce target-acquisition muscle memory.

### 3. On-Device AI Coaching Engine
- Implemented in `OnDeviceAimCoach` (`app/src/main/java/com/example/ai/OnDeviceAimCoach.kt`) with zero network calls.
- Extracts a 6-dimensional normalized feature vector from local drill history (accuracy, inverse reaction speed, tracking smoothness, overshoot ratio, cadence, and consistency variance).
- Runs a 2-layer neural network (`6 -> 8 ReLU -> 5 Softmax`) paired with trend regression to classify the player's aim archetype (*Precision Surgeon*, *Hyper-Flicker*, *Smooth Tracker*, *Over-Swinger*, *Baseline Builder*), compute a Form Readiness Index (`0–100`), suggest sensitivity deltas, and recommend the next tailored drill.

### 4. Performance Analytics
- Stored locally in Room SQLite (`VanguardDatabase`) via `DrillSessionEntity` and `CalibrationProfileEntity`.
- Displays KPIs (average accuracy, mean/best reaction time, hits/min pace) and an interactive Compose `Canvas` progression trend chart across Accuracy %, Reaction ms, and Smoothness %.

### 5. Harmless Floating Training HUD (`WindowManager`)
- Implemented in `FloatingOverlayService` (`TYPE_APPLICATION_OVERLAY` + `specialUse` foreground service).
- Displays only harmless, user-configured training cues: warmup timer, recent local session stats, rotating crosshair placement reminders, and practice cues.
- Draggable, collapsible, dismissible, and never inspects or interacts with other apps.

### 6. Offline Daily Reminders & Streak Alerts
- Implemented via `OfflineReminderScheduler`, `ReminderReceiver`, and `BootCompletedReceiver` using Android `AlarmManager` and `NotificationCompat`.
- Sends local daily practice reminders and evening streak-at-risk alerts entirely offline (with runtime `POST_NOTIFICATIONS` support on Android 13+).

### 6. Interactive Crosshair Customizer (`Reticle` Tab)
- Design, preview, save, and apply custom tactical reticles across all drills (`Classic Cross`, `Tactical T-Bar`, `Ring + Dot`, `Chevron`, `Precision Dot`).
- Dynamic HSV color sliders + quick swatches, opacity, line thickness (`1.0–6.0 dp`), center gap (`0.0–18.0 dp`), arm/ring size (`4.0–24.0 dp`), center precision dot, and high-contrast dark outline.
- Interactive range preview with drag-to-test placement, Dark/Bright/Grid backdrop testing, simulated recoil bloom, and local Room preset persistence (`CrosshairPresetEntity`).

---

## Privacy & Isolation Architecture

- **No `INTERNET` permission** is declared in `AndroidManifest.xml`.
- **No external servers or analytics SDKs** are used; all telemetry remains on-device in Room and DataStore.
- **No Accessibility Service or MediaProjection hooks** are used; external games are never inspected or modified.

---

## Usage Guide

1. **Train Tab**: Pick a drill module, adjust difficulty/duration/size/speed (and optionally enable Snap Assist Training Aid), then tap **Start**.
2. **Coach Tab**: Inspect your on-device AI archetype, sensitivity advice, saved DPI/sens profiles, recoil playbook, and launch AI-recommended drills.
3. **Analytics Tab**: Review KPI tiles, toggle progression trend metrics, and inspect or delete local session logs.
4. **HUD & Docs Tab**: Grant overlay permission to toggle the floating HUD, configure offline daily/streak notification reminders, customize your reticle style/color, and read the built-in Field Guide.
