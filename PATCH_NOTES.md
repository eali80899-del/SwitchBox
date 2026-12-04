# SwitchBox integration fixes — handoff

## Changes
1. The merged-Eden workflow checks out the pinned Eden source explicitly at
   `0f216cfe66d4500dfc67b45051f603c7f9ea7898`.
2. The repository tracks Eden as a submodule; CI checks out the pinned upstream
   source explicitly to make the engine source used by this build unambiguous.
3. APK verification checks APK signatures cryptographically with Android
   `apksigner` when supplied by CI.
4. Binary Android XML parsing and launcher detection scope MAIN/LAUNCHER filters
   to each activity or activity-alias.
5. The workflow verifies the merged APK and uploads the ARM64 debug APK.

## Validation performed locally
- `python -m unittest discover -s tests -v`: 7 tests passed.
- Tests use synthetic APK ZIP inputs; they do not prove a real APK passes.
- The full Android build has not yet been executed from this handoff branch.

## Not verified
- No merged APK has been built as part of this handoff.
- A successful Android build does not prove a game boots; device testing remains
  required.
