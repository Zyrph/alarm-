# QuizWake — Smart Anti-Cheat Quiz Alarm (Android / Kotlin)

**QuizWake** is a customizable Android alarm app that stays ringing until you solve the required quiz. Built with Material 3 dark styling, Kotlin, exact `AlarmManager.setAlarmClock` scheduling, reboot persistence, and your custom app logo integrated across all Android launcher densities.

## Features Included
- **Custom Logo Integrated:** Included across `mipmap-mdpi` through `xxxhdpi`, adaptive icons, in-app header, ringing screen, and `store/ic_launcher_512.png`.
- **Quiz Sources & Formats:** Custom question decks with bulk CSV import (`question,answer`), built-in offline packs (Mental Math, Unit Conversions, Sequence Puzzles, General Trivia, Typing/Unscramble), Multiple Choice, Short Typed (with mild typo tolerance), and True/False.
- **Full Per-Alarm Customization:** Win conditions (Fixed count, Consecutive streak, 60s Timed Blitz), Wrong-answer penalties (+1 question, Reset streak, Max volume boost, 5s cooldown, Swap harder question), Snooze rules (Off, Max 1, Mini-quiz), Difficulty scaling, Audio ramp-up, Custom MP3 sound picker, Screen brightness lock, Vibration, and 4 alarm screen themes.
- **Anti-Cheat Enforcement:** Lock-screen takeover, wake lock, back-button lock, volume-down/mute override, app-switch progress reset, reboot rescheduling, and an emergency escape hatch (type custom phrase or hold 30s).
- **Smart Wake-Up Check & Stats:** Optional 5-minute follow-up check notification that re-rings if missed, streak tracker, solve speed & accuracy logs, adaptive difficulty weighting, and instant Quick Test mode.

## How to Build the APK

### Option 1: Automatic Cloud Build via GitHub Actions (No Local Tools Needed)
1. Create a new GitHub repository and upload/push the contents of this `QuizWake` folder.
2. Open the **Actions** tab in GitHub and run **Build QuizWake APK** (it also runs automatically on push to `main`).
3. When it finishes, download **QuizWake-debug-apk** (`app-debug.apk`) and install it on your Android phone.

### Option 2: Android Studio
1. Open the `QuizWake` folder in **Android Studio**.
2. Wait for Gradle Sync to finish (JDK 17, Android SDK 35).
3. Click **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
4. Find the APK at `app/build/outputs/apk/debug/app-debug.apk`.

## Required Android Permissions on First Install
- Allow **Notifications** and **Alarms & Reminders** (Exact Alarms).
- On phones with aggressive battery optimization, set QuizWake battery usage to **Unrestricted**.
