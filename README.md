# AccessRec

**AccessRec** is an Android developer utility that records everything Android's `AccessibilityService` can see on your screen — view IDs (`resource-id`), class names, text, content descriptions, bounds, center tap coordinates, and interactive flags — so UI automation developers don't have to manually reverse-engineer apps to find target selectors.

## Key Features

- **Flexible Capture Modes**:
  - **On Change (Default)**: Captures a new frame whenever the Accessibility hierarchy changes (debounced & deduplicated by SHA-256 fingerprint, with `+added ~changed -removed` node diff stats).
  - **Every Second**: Samples the Accessibility tree at a configurable interval (`0.5s`, `1s`, `2s`, `5s`).
  - **Hybrid**: Captures immediately on UI changes *and* ticks at the configured interval.
- **One-Tap Copy Per Frame**:
  - Every captured frame in a session can be copied directly in **Compact Tree**, **Pretty JSON**, or **UIAutomator XML** (`<hierarchy><node .../></hierarchy>`).
- **Interactive Frame Inspector**:
  - Filter nodes by text, `resource-id`, `content-desc`, or class name, or toggle **Targets** to show only actionable/labeled elements.
  - Tap any node to copy its `resource-id`, `text`, `content-desc`, `bounds`, `center (x, y)`, **XPath**, **UIAutomator `By.*` selector**, or **Node JSON**.
- **Frictionless Background Control**:
  - Ongoing notification with **Pause/Resume**, **Snap** (manual snapshot), and **Stop** actions.
  - Android **Quick Settings Tile** to start/stop recording from any app.
  - Export/Share full recording sessions as JSON.

## Building & Testing (GitHub Actions)

All builds, unit tests, lint checks, and APK artifacts are executed automatically via GitHub Actions in [`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml):

1. Open the [**Releases**](https://github.com/awokeBIPRO/AccessRec/releases) page on GitHub (published automatically on every build with incrementing version numbers).
2. Download **`AccessRec-v1.0.<build>-release.apk`** (or the debug APK) — both are consistently signed using the persistent keystore stored in GitHub Actions Secrets (`SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`) so updates install seamlessly over previous builds.
3. Build artifacts and test/lint reports are also available under the **Actions** tab.

## Setup on Device

1. Install the debug APK from GitHub Actions artifacts.
2. Open **AccessRec** and tap **Enable** on the Accessibility Service banner (or go to **Settings → Accessibility → Installed apps → AccessRec UI Recorder** and enable it).
3. Choose **On Change**, **Every Second**, or **Hybrid** mode and tap **Start Recording**.
4. Switch to any target app, interact with the screens you want to automate, then tap **Stop** from the notification or Quick Settings tile.
5. Open the session in **AccessRec** to search frames, inspect nodes, and copy frame output in Tree / JSON / XML format.
