"""Audit the Play candidate itself, not just its source manifest."""
import argparse
import re
import struct
import subprocess
import xml.etree.ElementTree as ET
import zipfile

ANDROID = "{http://schemas.android.com/apk/res/android}"
RESTRICTED = {
    "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_VISUAL_USER_SELECTED",
    "MANAGE_EXTERNAL_STORAGE", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE",
    "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION",
    "READ_CONTACTS", "WRITE_CONTACTS", "QUERY_ALL_PACKAGES",
    "REQUEST_INSTALL_PACKAGES", "RECORD_AUDIO",
}

def check_elf(data, path):
    assert data.startswith(b"\x7fELF") and data[4] in (1, 2) and data[5] in (1, 2), path
    order = "<" if data[5] == 1 else ">"
    is_64 = data[4] == 2
    table = struct.unpack_from(order + ("Q" if is_64 else "I"), data, 32 if is_64 else 28)[0]
    stride, count = struct.unpack_from(order + "HH", data, 54 if is_64 else 42)
    assert stride >= (56 if is_64 else 32) and 0 < count < 65535
    loads = []
    relro = []
    for i in range(count):
        fields = struct.unpack_from(order + ("II6Q" if is_64 else "8I"), data, table + i * stride)
        offset, address = fields[2:4] if is_64 else fields[1:3]
        filesz, memsz = fields[5:7] if is_64 else fields[4:6]
        end = address + memsz
        if fields[0] == 1:  # PT_LOAD
            loads.append((address, address + filesz, end))
            align = fields[-1]
            assert align >= 16384 and (address - offset) % 16384 == 0, f"{path}: LOAD alignment {align}"
        elif fields[0] == 0x6474e552:  # PT_GNU_RELRO
            relro.append((address, address + filesz, end))
    assert loads, f"{path}: no PT_LOAD"
    # Play's older-NDK check also catches a RELRO that starts inside a LOAD
    # and whose end does not reach a 16 KB boundary, e.g. DataStore 1.2.0.
    for start, file_end, end in relro:
        containing = [base for base, limit, _ in loads if base <= start < limit and file_end <= limit]
        if containing and start not in containing:
            assert end % 16384 == 0, f"{path}: unsafe 16 KB RELRO boundary {end:#x}"

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("aab")
    parser.add_argument("bundletool")
    args = parser.parse_args()
    def bundle(command, *extra):
        return subprocess.check_output(
            ["java", "-jar", args.bundletool, *command.split(), "--bundle=" + args.aab, *extra],
            text=True,
        )
    bundle("validate")
    manifest = ET.fromstring(bundle("dump manifest", "--module=base"))
    assert manifest.get("package") == "fi.vladi.renovateit"
    sdk = manifest.find("uses-sdk")
    assert int(sdk.get(ANDROID + "targetSdkVersion")) >= 36
    permissions = {tag.get(ANDROID + "name") for tag in manifest if tag.tag.startswith("uses-permission")}
    unexpected = permissions & {"android.permission." + p for p in RESTRICTED}
    assert not unexpected, f"Unexpected Play-sensitive permissions: {sorted(unexpected)}"
    application = manifest.find("application")
    assert "com.android.vending.BILLING" in permissions, "Play Billing permission missing"
    firebase_components = [tag.get(ANDROID + "name", "") for tag in application
                           if tag.tag in {"activity", "service", "receiver", "provider"}
                           and tag.get(ANDROID + "name", "").startswith("com.google.firebase.")]
    assert not firebase_components, f"Unexpected Firebase components: {firebase_components}"
    assert application.get(ANDROID + "debuggable") != "true"
    assert application.get(ANDROID + "allowBackup") == "false"
    assert application.get(ANDROID + "usesCleartextTraffic") == "false"
    metadata = {tag.get(ANDROID + "name"): tag.get(ANDROID + "value") for tag in application.findall("meta-data")}
    assert metadata.get("com.google.android.gms.ads.APPLICATION_ID") == "ca-app-pub-5274592019802045~4784373952"
    assert metadata.get("com.google.android.gms.ads.DELAY_APP_MEASUREMENT_INIT") == "true"
    print(f"Package: {manifest.get('package')}; target API: {sdk.get(ANDROID + 'targetSdkVersion')}")
    print("Merged permissions:", ", ".join(sorted(permissions)))
    with zipfile.ZipFile(args.aab) as archive:
        forbidden_dex = (b"Lcom/google/firebase/auth/FirebaseAuth;",
                         b"Lcom/google/firebase/functions/FirebaseFunctions;",
                         b"Lcom/google/firebase/appcheck/FirebaseAppCheck;",
                         b"preparePremiumRegistration")
        for path in archive.namelist():
            if path.startswith("base/dex/") and path.endswith(".dex"):
                data = archive.read(path)
                assert not any(marker in data for marker in forbidden_dex), f"Legacy Firebase checkout in {path}"
        native = [n for n in archive.namelist() if re.match(r"[^/]+/lib/[^/]+/[^/]+\.so$", n)]
        if native:
            assert "PAGE_ALIGNMENT_16K" in bundle("dump config"), "Bundle does not request 16 KB ZIP alignment"
            abis = {n.split("/")[2] for n in native}
            for low, high in (("armeabi-v7a", "arm64-v8a"), ("x86", "x86_64")):
                assert low not in abis or high in abis, f"{low} has no {high} counterpart"
            assert "arm64-v8a" in abis, "No ARM64 native code"
            for path in native:
                if path.split("/")[2] in {"arm64-v8a", "x86_64"}:
                    check_elf(archive.read(path), path)
            print(f"Native files: {len(native)}; 64-bit ELF LOAD/RELRO and bundle alignment checked; ABIs: {sorted(abis)}")
        else:
            print("No native libraries in bundle")
    print("Structural bundle checks passed; no Play Console approval is inferred.")

if __name__ == "__main__":
    main()
