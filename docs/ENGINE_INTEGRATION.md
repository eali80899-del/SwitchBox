# SwitchBox + Eden engine integration

## Pinned upstream source

- Upstream: https://github.com/krawattenmanni/Eden-sx2a-dev
- Pinned revision: `0f216cfe66d4500dfc67b45051f603c7f9ea7898`
- Integrated as the `eden` Git submodule; `.gitmodules` records the upstream URL.
- Upstream license: GPL-3.0-or-later, with inherited yuzu/Citra notices in portions of the source.

The submodule pin is intentional: builds must not silently track a moving upstream branch.

## What is now wired

1. The full Eden source tree is referenced in this repository as a pinned Git submodule.
2. `integration/eden-patches/SwitchBoxHomeActivity.kt` provides a SwitchBox-branded Android launcher screen inside Eden's own Android application.
3. `scripts/prepare-eden-switchbox.py` applies the launcher patch to the checked-out Eden source at build time. It changes the mainline app ID to `com.switchbox.app`, changes the app label to SwitchBox, and registers the SwitchBox home activity as the launcher.
4. The SwitchBox home screen opens a user-selected document using Eden's internal `EmulationActivity` with the URI grant and MIME type expected by Eden's manifest.
5. The `build-merged-eden` GitHub Actions job builds Eden's actual Android application and native CMake/JNI engine for `arm64-v8a`, then uploads a merged debug APK artifact if the build succeeds.

This is a genuine in-app engine integration path: the APK is built from Eden's Android application and native runtime, with the SwitchBox launcher patched into it. It is not the earlier external-app handoff approach.

## Current limitations

- The first integrated launcher is deliberately small: it selects a game file and starts Eden's emulation activity. The richer SwitchBox library UI (saved game tiles, cover art, settings) still needs to be ported into Eden's app shell.
- A successful CI build proves compilation and packaging only. It does not prove that a particular game boots or performs well on a physical device.
- Initial build target is ARM64 only.
- No game files, firmware, title keys, or proprietary content are included. Users must provide content they are authorized to use.
- No Release is created automatically. The workflow uploads a debug artifact for testing only.

## Build and verification

The workflow `.github/workflows/android.yml` has two separate jobs:
- `build-library-preview`: builds the original lightweight SwitchBox library prototype.
- `build-merged-eden`: checks out the pinned Eden submodule, applies the integration patch, builds `:app:assembleMainlineDebug` from `eden/src/android`, and uploads `SwitchBox-Eden-merged-arm64-debug`.

The merged APK is considered available only after GitHub Actions reports the job as successful and the artifact exists. It still requires installation and real-device testing.

## License and source obligations

Eden is GPL-3.0-or-later. Keep all upstream copyright and license notices intact. If distributing a combined modified APK, provide the corresponding complete source, integration patches, build instructions, and applicable third-party notices in accordance with the licenses. Do not remove or replace upstream attribution.

## Next milestones

1. Confirm the merged Android build completes.
2. Install the debug APK on an ARM64 Android device and test file selection, URI access, and emulator startup.
3. Port the full SwitchBox game library and cover-art UI into the Eden application shell.
4. Test a lawfully obtained homebrew or other authorized test title before making broader compatibility claims.
