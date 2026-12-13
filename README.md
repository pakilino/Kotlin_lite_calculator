# Kotlin Lite Calculator

A very small Android calculator written in Kotlin using native Android views (no Compose and no third-party runtime libraries).

## Buttons

- Row 1: AC, DEL, %, square root
- Row 2: 7, 8, 9, division
- Row 3: 4, 5, 6, multiplication
- Row 4: 1, 2, 3, subtraction
- Row 5: 0, decimal point, equals, addition

## Build

GitHub Actions builds an installable debug APK whenever code is pushed to `main`, and also supports manual runs from the Actions tab.

APK output: `app/build/outputs/apk/debug/app-debug.apk`

Minimum Android version: Android 6.0 (API 23).
