# Kotlin Lite Calculator

A lightweight Android calculator written in Kotlin using native Android views, with no third-party runtime libraries.

## Build

GitHub Actions runs the calculator regression tests and builds an installable release APK when code is pushed to `main`, and also supports manual runs from the Actions tab.

APK output: `app/build/outputs/apk/release/app-release.apk`

Minimum Android version: Android 6.0 (API 23).

## Versioning and updates

The APK version code is derived from the GitHub Actions run number (with 70 as the local-build fallback), and the version name follows `1.0.<run-number>`.

For updates to install over an existing copy, every release must use the same signing key. The workflow supports a persistent release keystore through these GitHub Actions repository secrets:

- `CALCULATOR_KEYSTORE_BASE64`: base64-encoded JKS or PKCS12 keystore
- `CALCULATOR_KEYSTORE_PASSWORD`: keystore password
- `CALCULATOR_KEY_ALIAS`: signing key alias
- `CALCULATOR_KEY_PASSWORD`: signing key password

Until those secrets are configured, CI falls back to Android's debug signing key. That fallback is suitable for testing a fresh install, but GitHub-hosted runners may generate different debug keys, so updates over an earlier APK are not guaranteed.
