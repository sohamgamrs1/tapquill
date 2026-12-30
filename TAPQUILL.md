# Tapquill — a HeliBoard fork

Tapquill is a fork of [HeliBoard](https://github.com/HeliBorg/HeliBoard) (GPL-3.0), rebranded and
refined with Tapquill's identity. HeliBoard is an open-source keyboard based on the AOSP
LatinIME keyboard; Tapquill keeps its engine (dictionaries, swipe typing, languages, emoji,
clipboard, themes) and changes the identity around it.

## What is changed from upstream HeliBoard

| Area | Change |
| --- | --- |
| App name | `HeliBoard` → `Tapquill` (all 60 `strings.xml` files) |
| Application id | `helium314.keyboard` → `com.tapquill.keyboard` |
| Version | `1.0.0-tapquill`, versionCode 1 |
| Launcher icon | the Tapquill feather icon (adaptive + legacy mipmaps, full-bleed) |
| APK name | `Tapquill_<version>-<buildType>.apk` |
| CI artifact | `Tapquill-debug` |

The upstream credit line ("HeliBoard Gesture Data Project Contributors") is left untouched on
purpose, because that data project belongs to HeliBoard.

## Licence

Tapquill is distributed under the same licence as HeliBoard: **GPL-3.0** (see `LICENSE`). The
original Apache-2.0 parts of AOSP LatinIME are kept as `LICENSE-Apache-2.0`, and the emoji data
under `LICENSE-CC-BY-SA-4.0`. Any build you publish must stay GPL-3.0 and keep these files.

## Build

```bash
./gradlew assembleDebug        # debug APK
./gradlew assembleRelease      # release APK (needs your own signing config)
```

GitHub Actions: **Actions → Build debug APK → Artifacts → Tapquill-debug**.

The build needs Android SDK 37 and the NDK (the keyboard has a native dictionary library);
GitHub's runners have both.

## What still says HeliBoard inside the app

- The upstream "About" links still point at the HeliBoard GitHub repository.
- The dictionary download list points at HeliBoard's dictionary repository.
- The theme names (LXX, Holo) are unchanged.

These are the next rebranding steps; the engine and settings are untouched.
