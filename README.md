# Ather

Ather is a mod manager for Android system tweaks. Browse small tweaks, install them, switch them on and off, and tune them with sliders. Every change is backed up first, so turning a mod off restores your original value. No root needed.

## Features
- Bundled mod catalog: Snappy Animations, Text Size Tuner, Screen Stay, Touch Debug, Quiet Touch, Press Timing
- Per-mod slider options
- Import mods from an https link or pasted JSON, with a review screen showing exactly which settings will change
- Automatic rollback if Android refuses a write
- Only a fixed allow-list of settings can ever be written, including by imported mods

## Install
Download `app-debug.apk` from the Releases page, or build it yourself: Actions, "Build Ather APK", Run workflow, then download the `Ather-debug-apk` artifact.

## Setup
1. Open the Setup tab, tap "Open the permission screen" and allow **Modify system settings**.
2. For mods that use global or secure settings, run once from a computer with USB debugging on:
   `adb shell pm grant com.ather.app android.permission.WRITE_SECURE_SETTINGS`

## Limits
Ather changes Android system settings only. It cannot hook or modify other apps; that needs root and an Xposed-style framework. Some devices or manufacturer skins may refuse certain settings, in which case Ather rolls the change back and shows a message.

## Writing a mod
A mod is one JSON file (see `app/src/main/assets/mods/`):

```json
{
  "id": "text-size-tuner",
  "name": "Text Size Tuner",
  "author": "Ather",
  "version": "1.0",
  "description": "Finer font scaling than the stock slider.",
  "option": {
    "label": "Font scale", "min": 0.85, "max": 1.5, "default": 1.0,
    "unit": "x", "decimals": 2, "writeDecimals": 2
  },
  "actions": [
    { "ns": "system", "key": "font_scale", "value": "{value}", "fallback": "1.0" }
  ]
}
```

- `id`: lowercase letters, digits and dashes, 3 to 48 characters
- `option` (optional): one slider. `scale` multiplies the slider value before it is written, for example 1000 to turn seconds into milliseconds.
- `value`: a literal such as `"1"`, or `"{value}"` to use the slider
- `fallback`: written on disable if the original value did not exist
- `ns`: `system`, `global` or `secure`

Supported settings: `global:window_animation_scale`, `global:transition_animation_scale`, `global:animator_duration_scale`, `system:font_scale`, `system:screen_off_timeout`, `system:show_touches`, `system:pointer_location`, `system:haptic_feedback_enabled`, `system:sound_effects_enabled`, `secure:long_press_timeout`.

Pull requests with new mods are welcome. To support another setting, add it to the allow-list in `Mod.kt`.

## License
MIT
