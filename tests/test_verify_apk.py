"""Unit tests for scripts/verify_apk.py (synthetic inputs; the real APK is checked in CI)."""
import importlib.util
import tempfile
import unittest
import zipfile
from pathlib import Path

spec = importlib.util.spec_from_file_location(
    "verify_apk", Path(__file__).resolve().parents[1] / "scripts/verify_apk.py")
va = importlib.util.module_from_spec(spec)
spec.loader.exec_module(va)


class VerifyApkTests(unittest.TestCase):
    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp())

    def make_apk(self, members):
        path = self.tmp / "t.apk"
        with zipfile.ZipFile(path, "w") as z:
            for name, data in members.items():
                z.writestr(name, data)
        return path

    def test_not_a_zip_fails(self):
        bad = self.tmp / "bad.apk"
        bad.write_text("not a zip")
        failures, _ = va.verify(str(bad), None, False, False)
        self.assertTrue(failures)

    def test_missing_engine_library_fails(self):
        apk = self.make_apk({"AndroidManifest.xml": b"", "classes.dex": b"", "APK Sig Block 42": b""})
        failures, _ = va.verify(str(apk), None, False, False)
        self.assertTrue(any("libyuzu" in f for f in failures))

    def test_wrong_abi_fails(self):
        apk = self.make_apk({
            "AndroidManifest.xml": b"", "classes.dex": b"",
            f"lib/arm64-v8a/{va.ENGINE_LIB.split('/')[-1]}": b"",
            "lib/armeabi-v7a/libx.so": b"", "APK Sig Block 42": b"",
        })
        failures, _ = va.verify(str(apk), None, False, False)
        self.assertTrue(any("ABIs are" in f for f in failures))

    def test_release_with_validation_layer_fails(self):
        members = {"AndroidManifest.xml": b"", "classes.dex": b"", va.ENGINE_LIB: b"",
                   va.VALIDATION_LAYER: b"", "APK Sig Block 42": b""}
        apk = self.make_apk(members)
        failures, _ = va.verify(str(apk), None, True, False)
        self.assertTrue(any("release" in f for f in failures))
        failures_debug, _ = va.verify(str(apk), None, False, False)
        self.assertFalse(any("release" in f for f in failures_debug))

    def test_launcher_filters_are_scoped_to_component_and_filter(self):
        main = "android.intent.action.MAIN"
        launcher = "android.intent.category.LAUNCHER"
        default = "android.intent.category.DEFAULT"
        elements = [
            ("activity", {va.ANDROID + "name": "org.x.NotLauncher"}, 2),
            ("intent-filter", {}, 3),
            ("action", {va.ANDROID + "name": main}, 4),
            ("category", {va.ANDROID + "name": default}, 4),
            ("intent-filter", {}, 3),
            ("action", {va.ANDROID + "name": "org.x.OTHER"}, 4),
            ("category", {va.ANDROID + "name": launcher}, 4),
            ("activity-alias", {va.ANDROID + "name": va.HOME_ACTIVITY}, 2),
            ("intent-filter", {}, 3),
            ("action", {va.ANDROID + "name": main}, 4),
            ("category", {va.ANDROID + "name": launcher}, 4),
        ]
        self.assertEqual(va.launcher_activities(elements), [va.HOME_ACTIVITY])

    def test_apksigner_is_used_for_signature_verification(self):
        apk = self.make_apk({"classes.dex": b"dex"})
        signer = self.tmp / "apksigner"
        signer.write_text("#!/bin/sh\nexit 0\n")
        signer.chmod(0o755)
        failures, warnings = va._verify_signature(str(apk), {"classes.dex"}, str(signer))
        self.assertEqual(failures, [])
        self.assertEqual(warnings, [])

    def test_launcher_must_be_single_and_combined(self):
        main, launcher = "android.intent.action.MAIN", "android.intent.category.LAUNCHER"
        elements = [
            ("activity", {va.ANDROID + "name": va.HOME_ACTIVITY}, 0),
            ("intent-filter", {}, 1),
            ("action", {va.ANDROID + "name": main}, 2),
            ("category", {va.ANDROID + "name": launcher}, 2),
            ("activity", {va.ANDROID + "name": "org.x.Other"}, 0),
            ("intent-filter", {}, 1),
            ("action", {va.ANDROID + "name": main}, 2),
        ]
        self.assertEqual(va.launcher_activities(elements), [va.HOME_ACTIVITY])
        elements_dup = elements + [
            ("activity", {va.ANDROID + "name": "org.x.Dup"}, 0),
            ("intent-filter", {}, 1),
            ("action", {va.ANDROID + "name": main}, 2),
            ("category", {va.ANDROID + "name": launcher}, 2),
        ]
        self.assertEqual(va.launcher_activities(elements_dup), [va.HOME_ACTIVITY, "org.x.Dup"])


if __name__ == "__main__":
    unittest.main()
