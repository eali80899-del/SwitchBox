#!/usr/bin/env python3
"""Verify the merged SwitchBox + Eden Android APK.

Checks the packaged ARM64 engine, DEX, binary manifest, package/launcher,
release-only debug libraries, and (when available) the cryptographic APK
signature using Android's apksigner.
"""
import argparse
import shutil
import struct
import subprocess
import sys
import zipfile

ANDROID_URI = "http://schemas.android.com/apk/res/android"
ANDROID = "{" + ANDROID_URI + "}"
NO_INDEX = 0xFFFFFFFF
EXPECTED_ABI = "arm64-v8a"
ENGINE_LIB = f"lib/{EXPECTED_ABI}/libyuzu-android.so"
HOME_ACTIVITY = "org.yuzu.yuzu_emu.ui.main.SwitchBoxHomeActivity"
VALIDATION_LAYER = f"lib/{EXPECTED_ABI}/libVkLayer_khronos_validation.so"


def _length8(data, pos):
    first = data[pos]
    if first & 0x80:
        return ((first & 0x7F) << 8) | data[pos + 1], pos + 2
    return first, pos + 1


def _length16(data, pos):
    first = struct.unpack_from("<H", data, pos)[0]
    if first & 0x8000:
        second = struct.unpack_from("<H", data, pos + 2)[0]
        return ((first & 0x7FFF) << 16) | second, pos + 4
    return first, pos + 2


def parse_axml(data):
    """Parse Android binary XML into (tag, attrs, depth) start-element tuples."""
    if len(data) < 8 or struct.unpack_from("<H", data, 0)[0] != 0x0003:
        raise ValueError("not binary Android XML")
    xml_header_size, xml_size = struct.unpack_from("<HI", data, 2)
    if xml_header_size < 8 or xml_size > len(data) or xml_size < xml_header_size:
        raise ValueError("invalid XML chunk bounds")
    strings, elements, depth = [], [], 0
    pos = xml_header_size
    while pos < xml_size:
        if pos + 8 > xml_size:
            raise ValueError("truncated chunk header")
        chunk_type, header_size, chunk_size = struct.unpack_from("<HHI", data, pos)
        if header_size < 8 or chunk_size < header_size or pos + chunk_size > xml_size:
            raise ValueError("invalid chunk bounds")
        if chunk_type == 0x0001:
            if header_size < 28:
                raise ValueError("invalid string-pool header")
            count, _styles, flags, strings_start, _styles_start = struct.unpack_from("<IIIII", data, pos + 8)
            offsets_start = pos + header_size
            if offsets_start + count * 4 > pos + chunk_size:
                raise ValueError("string-pool offsets exceed chunk")
            offsets = struct.unpack_from(f"<{count}I", data, offsets_start)
            strings_base = pos + strings_start
            for offset in offsets:
                p = strings_base + offset
                if p >= pos + chunk_size:
                    raise ValueError("string offset exceeds chunk")
                if flags & 0x100:
                    _utf16_len, p = _length8(data, p)
                    byte_len, p = _length8(data, p)
                    if p + byte_len > pos + chunk_size:
                        raise ValueError("UTF-8 string exceeds chunk")
                    strings.append(data[p:p + byte_len].decode("utf-8", "replace"))
                else:
                    char_len, p = _length16(data, p)
                    byte_len = char_len * 2
                    if p + byte_len > pos + chunk_size:
                        raise ValueError("UTF-16 string exceeds chunk")
                    strings.append(data[p:p + byte_len].decode("utf-16le", "replace"))
        elif chunk_type == 0x0102:
            if header_size < 16 or chunk_size < 36:
                raise ValueError("invalid start-element chunk")
            ns_idx, name_idx = struct.unpack_from("<II", data, pos + 16)
            attr_start, attr_size, attr_count = struct.unpack_from("<HHH", data, pos + 24)
            if attr_size < 20:
                raise ValueError("invalid attribute size")
            attrs_base = pos + 16 + attr_start
            if attrs_base + attr_count * attr_size > pos + chunk_size:
                raise ValueError("attributes exceed start-element chunk")
            if name_idx >= len(strings):
                raise ValueError("element name index out of range")
            attrs = {}
            for i in range(attr_count):
                a = attrs_base + i * attr_size
                attr_ns, attr_name, raw, value_size, _res0, value_type, value_data = struct.unpack_from("<IIIHBBI", data, a)
                if attr_name >= len(strings):
                    raise ValueError("attribute name index out of range")
                key = strings[attr_name]
                if attr_ns != NO_INDEX and attr_ns < len(strings):
                    uri = strings[attr_ns]
                    if uri == ANDROID_URI:
                        key = ANDROID + key
                    elif uri:
                        key = "{" + uri + "}" + key
                if raw != NO_INDEX:
                    if raw >= len(strings):
                        raise ValueError("raw attribute value index out of range")
                    value = strings[raw]
                elif value_type == 0x03:
                    if value_data >= len(strings):
                        raise ValueError("typed string index out of range")
                    value = strings[value_data]
                elif value_type == 0x12:
                    value = "true" if value_data else "false"
                elif value_type == 0x01:
                    value = f"@0x{value_data:08x}"
                else:
                    value = str(value_data)
                attrs[key] = value
            elements.append((strings[name_idx], attrs, depth))
            depth += 1
        elif chunk_type == 0x0103:
            depth -= 1
            if depth < 0:
                raise ValueError("unbalanced end-element chunk")
        pos += chunk_size
    if depth != 0:
        raise ValueError("unbalanced XML elements")
    return elements


def launcher_activities(elements):
    """Return components with a single intent-filter containing MAIN+LAUNCHER."""
    result = []
    component_name, component_depth, filter_depth = None, -1, -1
    actions, categories = set(), set()
    for tag, attrs, depth in elements:
        if tag in ("activity", "activity-alias"):
            component_name = attrs.get(ANDROID + "name")
            component_depth, filter_depth = depth, -1
            actions, categories = set(), set()
            continue
        if component_name is None:
            continue
        if depth <= component_depth:
            component_name, filter_depth = None, -1
            actions, categories = set(), set()
            continue
        if tag == "intent-filter" and depth == component_depth + 1:
            filter_depth = depth
            actions, categories = set(), set()
        elif depth <= filter_depth:
            filter_depth = -1
            actions, categories = set(), set()
        elif filter_depth >= 0 and depth == filter_depth + 1:
            if tag == "action":
                actions.add(attrs.get(ANDROID + "name"))
            elif tag == "category":
                categories.add(attrs.get(ANDROID + "name"))
            if ("android.intent.action.MAIN" in actions
                    and "android.intent.category.LAUNCHER" in categories
                    and component_name not in result):
                result.append(component_name)
    return result


def _verify_signature(apk_path, names, apksigner):
    has_v1 = any(n.startswith("META-INF/") and n.endswith((".RSA", ".DSA", ".EC")) for n in names)
    with open(apk_path, "rb") as f:
        f.seek(0, 2)
        size = f.tell()
        f.seek(max(0, size - 1024 * 1024))
        has_v2plus = b"APK Sig Block 42" in f.read()
    signer = apksigner or shutil.which("apksigner")
    if signer:
        try:
            result = subprocess.run([signer, "verify", "--verbose", apk_path],
                                    capture_output=True, text=True, check=False)
        except OSError as exc:
            return [f"could not execute apksigner ({exc.__class__.__name__})"], []
        if result.returncode:
            detail = (result.stderr or result.stdout or "signature verification failed").strip()
            return ["APK signature verification failed: " + detail[-500:]], []
        return [], []
    if has_v1 or has_v2plus:
        return [], ["signature block detected, but cryptographic verification was skipped (apksigner unavailable)"]
    return ["no APK signature found (neither v1 nor v2/v3 block)"], []


def verify(apk_path, package, release, strict, apksigner=None):
    failures, warnings = [], []
    try:
        zf = zipfile.ZipFile(apk_path)
    except (OSError, zipfile.BadZipFile) as exc:
        return [f"cannot open APK as ZIP ({exc.__class__.__name__})"], []
    with zf:
        bad_member = zf.testzip()
        if bad_member:
            failures.append(f"corrupt ZIP member: {bad_member}")
        names = set(zf.namelist())
        for required in ("AndroidManifest.xml", "classes.dex", ENGINE_LIB):
            if required not in names:
                failures.append(f"missing {required}")
        if ENGINE_LIB in names and zf.getinfo(ENGINE_LIB).file_size == 0:
            failures.append(f"engine library is empty: {ENGINE_LIB}")
        abis = {n.split("/")[1] for n in names if n.startswith("lib/") and n.endswith(".so") and n.count("/") >= 2}
        if abis != {EXPECTED_ABI}:
            failures.append(f"native library ABIs are {sorted(abis)}, expected only {EXPECTED_ABI}")
        sig_failures, sig_warnings = _verify_signature(apk_path, names, apksigner)
        failures.extend(sig_failures)
        warnings.extend(sig_warnings)
        if release and VALIDATION_LAYER in names:
            failures.append("Vulkan validation layer is packaged in a release build")
        elif VALIDATION_LAYER in names:
            warnings.append("Vulkan validation layer is packaged (fine for debug, must not ship in release)")
        if "AndroidManifest.xml" in names:
            try:
                elements = parse_axml(zf.read("AndroidManifest.xml"))
            except (AssertionError, IndexError, ValueError, struct.error, UnicodeError) as exc:
                elements = None
                failures.append(f"AndroidManifest.xml is not valid binary XML ({exc.__class__.__name__})")
            if elements is not None:
                manifest = elements[0][1] if elements else {}
                if package and manifest.get("package") != package:
                    failures.append(f"package is {manifest.get('package')!r}, expected {package!r}")
                launchers = launcher_activities(elements)
                if launchers != [HOME_ACTIVITY]:
                    failures.append(f"launcher activities are {launchers}, expected only [{HOME_ACTIVITY}]")
    if strict:
        failures.extend(warnings)
        warnings = []
    return failures, warnings


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("apk")
    parser.add_argument("--package", default=None)
    parser.add_argument("--apksigner", default=None, help="path to Android SDK apksigner")
    parser.add_argument("--release", action="store_true")
    parser.add_argument("--strict", action="store_true", help="treat warnings as failures")
    args = parser.parse_args()
    failures, warnings = verify(args.apk, args.package, args.release, args.strict, args.apksigner)
    for warning in warnings:
        print("WARN:", warning)
    for failure in failures:
        print("FAIL:", failure)
    if not failures:
        print("PASS:", args.apk)
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
