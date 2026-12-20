# Ather

Mod manager for Android system tweaks. Browse, install, toggle and tune mods; originals are backed up and restored on disable.

## Build the APK
Option A (no local setup): push this folder to a GitHub repo, open Actions, run "Build Ather APK", download the artifact `Ather-debug-apk`.
Option B: open in Android Studio (Koala or newer, JDK 17) and run Build > Build APK(s). Or with Gradle 8.7 installed: `gradle assembleDebug`.
Output: app/build/outputs/apk/debug/app-debug.apk

## Permissions
1. In the app, Setup tab: open "Modify system settings" and allow it.
2. For global/secure mods: `adb shell pm grant com.ather.app android.permission.WRITE_SECURE_SETTINGS`

## Mod format
See app/src/main/assets/mods/*.json. Only settings on the allow-list in Mod.kt can be written.
