"""Check the exact AAB contains the R8 mapping and genuinely renamed app classes.

This proves R8 ran; it does not calculate Google Play's coverage metrics.
"""
import re
import sys
import zipfile

with zipfile.ZipFile(sys.argv[1]) as bundle:
    dex_files = [
        item for item in bundle.infolist()
        if re.fullmatch(r"base/dex/classes\d*\.dex", item.filename)
    ]
    assert dex_files, "No base DEX in input AAB"
    mapping = bundle.read("BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map")
    assert b"# compiler: R8" in mapping, "Not an R8 mapping"
    class_entries = re.findall(
        rb"^(fi\.vladi\.renovateit\.[^\s]+) -> ([^\s]+):$",
        mapping, re.MULTILINE,
    )
    renamed = sum(original != renamed_to for original, renamed_to in class_entries)
    assert renamed > 0, "R8 did not rename any first-party classes"
    print(f"R8 renamed {renamed} first-party classes.")
    print(f"Base DEX: {sum(item.file_size for item in dex_files):,} bytes uncompressed.")
