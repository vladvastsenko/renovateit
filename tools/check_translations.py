from pathlib import Path
import xml.etree.ElementTree as ET
root = Path("app/src/main/res")
def keys(directory):
    nodes = [n for path in sorted(directory.glob("*.xml")) for n in ET.parse(path).getroot().findall("string")]
    names = [n.attrib["name"] for n in nodes]
    assert len(names) == len(set(names)), f"duplicate keys in {directory}"
    assert all(n.text and n.text.strip() for n in nodes), f"empty string in {directory}"
    return set(names)
base = keys(root / "values")
languages = "fi ru et sv nb da de fr es it pl lt lv".split()
for lang in languages:
    actual = keys(root / f"values-{lang}")
    assert actual == base, f"{lang}: missing {base - actual}, extra {actual - base}"
print(f"Verified {len(base)} strings in {len(languages) + 1} languages")
