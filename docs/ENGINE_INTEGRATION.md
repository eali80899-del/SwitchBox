# Eden SX2A engine integration assessment

## Candidate source

- Repository: https://github.com/krawattenmanni/Eden-sx2a-dev
- Audited branch: `2ndAdjustmentVulkanV3-STOP_FORCE_PUSHING_CAMILLE`
- Audited commit: `0f216cfe66d4500dfc67b45051f603c7f9ea7898` (2026-11-01)
- Declared license: GPL-3.0-or-later
- The upstream README describes Eden as a C++ Nintendo Switch 1 emulator derived from yuzu and Sudachi.
- The upstream tree includes a native Android application under `src/android` and CMake-based native code.

## Current SwitchBox state

SwitchBox is currently a Kotlin/Jetpack Compose library shell. It can select game files and user-provided cover images, but it has no emulator runtime. The current app uses package `com.switchbox.app`.

## Integration approach

Do not copy only a random native library into the existing app. Eden's Android app and native build are a coordinated project with Gradle, CMake, NDK, JNI, graphics, input, and resource dependencies.

1. Initial audit is pinned to `0f216cfe66d4500dfc67b45051f603c7f9ea7898`; review the commit and its submodules/dependencies again before any source import. Do not build from a moving branch.
2. Preserve GPL-3.0-or-later notices and all applicable third-party notices. Before distributing a combined modified build, publish the corresponding complete source and build instructions as required by the applicable licenses.
3. Build the upstream Android app unchanged first, for `arm64-v8a`, using its documented Android build process. This establishes a known-good baseline.
4. Map the existing SwitchBox library's selected document URIs to the emulator's supported game-launch/document-provider interface. Keep user-selected storage access; do not add firmware, keys, or game files to the repository.
5. Only after the baseline works, decide whether to rebrand/adapt Eden's Android frontend or embed its native runtime behind a maintained integration layer. Avoid duplicating the emulator's settings, drivers, input, and lifecycle systems unnecessarily.
6. Build and test on a real ARM64 Android device. A successful Gradle build alone is not proof that games run.

## Automated baseline build

The workflow at `.github/workflows/eden-baseline.yml` is configured to run automatically whenever this integration branch receives a commit. The SDK setup installs `platform-tools` only; the obsolete SDK `tools` package is intentionally excluded. It checks out the pinned Eden source and attempts the documented Android build, then uploads an APK artifact if one is produced. A workflow run is not considered successful until GitHub Actions reports completion and the artifact is verified.

## Current status

Assessment and automated build setup only. No Eden source code or binaries have been copied into SwitchBox yet, and no game playback is claimed. The current SwitchBox APK remains a library prototype until a verified runtime integration is completed.

## Device target

Initial target: Android ARM64 (`arm64-v8a`). The user's Galaxy S25 Ultra is the intended test device, but compatibility and performance must be verified with lawful user-provided test data.
