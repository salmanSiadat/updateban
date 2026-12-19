#!/usr/bin/env python3
"""Check that English and Persian carry the same localized UI resources."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET
from collections import Counter

root = Path(__file__).resolve().parents[1] / "app" / "src" / "main"
formats = re.compile(r"(?<!%)%(?:\d+\$)?(?:\.\d+)?[a-zA-Z]")

def read_catalog(directory):
    catalog = {}
    for path in sorted((root / "res" / directory).glob("*.xml")):
        for unit in ET.parse(path).getroot():
            key = unit.tag, unit.get("name")
            if unit.tag not in ("string", "plurals") or not key[1]:
                continue
            assert key not in catalog, f"Duplicate: {key}"
            if unit.tag == "string":
                catalog[key] = {"value": "".join(unit.itertext())}
            else:
                catalog[key] = {node.get("quantity"): "".join(node.itertext()) for node in unit}
    return catalog

english = read_catalog("values")
persian = read_catalog("values-fa")
assert english.keys() == persian.keys(), (english.keys()-persian.keys(), persian.keys()-english.keys())
for key, variants in english.items():
    localized = persian[key]
    assert all(value.strip() for value in variants.values()), key
    assert all(value.strip() for value in localized.values()), key
    for quantity, text in localized.items():
        default_text = variants.get(quantity, variants.get("other"))
        assert default_text is not None, (key, quantity)
        assert Counter(formats.findall(default_text)) == Counter(formats.findall(text)), (key, quantity)
for file in (root / "java").rglob("*.java"):
    for kind, name in re.findall(r"(?<![.\w])R\.(string|plurals)\.([a-z0-9_]+)", file.read_text()):
        assert (kind, name) in english, (file, kind, name)
print(f"Verified both EN/FA catalogs: {len(english)} resources including placeholders and plural forms")
