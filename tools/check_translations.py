from pathlib import Path
import re
import collections
import xml.etree.ElementTree as ET
root = Path("app/src/main/res")
def strings(directory):
    nodes = [n for path in sorted(directory.glob("*.xml")) for n in ET.parse(path).getroot().findall("string")]
    names = [n.attrib["name"] for n in nodes]
    assert len(names) == len(set(names)), f"duplicate keys in {directory}"
    assert all(n.text and n.text.strip() for n in nodes), f"empty string in {directory}"
    return {n.attrib["name"]: n.text for n in nodes}
def placeholders(s):
    return collections.Counter(re.findall(r"%[0-9]+\$[sdf]",s))
base = strings(root / "values")
languages = "en fi ru et sv nb da de fr es it pl lt lv nl pt cs sk hu ro bg hr sl el uk".split()
config = ET.parse(root / "xml" / "locales_config.xml").getroot()
configured = [n.attrib["{http://schemas.android.com/apk/res/android}name"] for n in config.findall("locale")]
assert configured == languages, "Android locale config differs from supported languages"
shared = Path("core/math/src/main/kotlin/fi/vladi/renovateit/math/SupportedLanguages.kt").read_text(encoding="utf-8")
assert re.findall(r'"([a-z]{2})"\s+to\s+"', shared) == languages, "shared locale registry differs"

for lang in languages:
    actual = strings(root / ("values" if lang == "en" else f"values-{lang}"))
    assert actual.keys() == base.keys(), f"{lang}: missing {base.keys() - actual.keys()}, extra {actual.keys() - base.keys()}"
    for key in base:
        assert placeholders(actual[key]) == placeholders(base[key]), f"{lang}: format arguments differ in {key}"
    assert (root / "drawable" / f"flag_{lang}.xml").exists(), f"missing flag {lang}"
print(f"Verified {len(base)} strings, format arguments and vector flags in {len(languages)} languages")
