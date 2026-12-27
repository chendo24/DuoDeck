"""Create request-order hints from reviewed public IA item JSON. Never contacts a server.

Run from the project with "python tests/archiefvolgorde.py PATH" after updating the registry.
PATH contains <identifier>.json responses of the public Metadata Read API. No item or member
name, size, URL or checksum is stored in the bitmaps. Missing hints do not change coverage.
"""
import base64
import json
from pathlib import Path
import re
import sys
import unicodedata


def words(name):
    value = unicodedata.normalize("NFD", name.rsplit("/", 1)[-1].rsplit(".", 1)[0].lower())
    value = "".join(c for c in value if c not in "'‘’" and c != chr(96) and not unicodedata.combining(c))
    for word in re.findall("[a-z0-9]{3,}", value):
        yield word
        yield word[:3]


def restricted(data):
    return any(str(data.get(field, "")).lower().strip() not in ("0", "false", "")
               for field in ("private", "is_dark", "access-restricted", "access-restricted-item", "noindex"))


def encode(names):
    tokens = {word for name in names for word in words(name)}
    length = max(32, min(32768, 1 << (len(tokens) * 2).bit_length()))
    bits = bytearray(length)
    for word in tokens:
        code = 0
        for c in word:
            code = (code * 31 + ord(c)) & 0xFFFFFFFF
        code = (code * 0x9E3779B9) & 0xFFFFFFFF
        for n in (code, code >> 16 | code << 16):
            ix = n & (length * 8 - 1)
            bits[ix // 8] |= 1 << (ix % 8)
    return base64.b64encode(bits).decode("ascii")


def main(directory):
    root = Path(__file__).resolve().parents[1]
    src = (root / "src/nl/duodeck/ArchiveSets.java").read_text(encoding="utf-8")
    ids = set()
    for line in src.splitlines():
        if line.strip().startswith('add("'):
            ids.update(re.findall('"([a-zA-Z0-9._-]+)"', line)[1:])
    lines = ["IA-order-1"]
    for item in sorted(ids):
        data = json.loads((directory / (item + ".json")).read_bytes())
        meta = data["metadata"]
        if meta["identifier"] != item or restricted(data) or restricted(meta):
            raise ValueError(f"Unverified or restricted list {item}")
        names = [entry["name"] for entry in data["files"]
                 if not restricted(entry) and entry.get("source") == "original" and entry.get("name")
                 and re.search(r"\.(zip|7z|gb|gbc|gba|sg|dim|iso|bin|a52|tap|tzx|z80|sna|chd|pak)$", entry["name"], re.I)]
        if not names:
            raise ValueError(f"No public candidates in {item}")
        lines.append(item + "\t" + encode(names))
    result = root / "assets/archive-order.txt"
    result.write_bytes(("\n".join(lines) + "\n").encode("ascii"))
    print(f"{len(ids)} lists, {result.stat().st_size} bytes")


if __name__ == "__main__":
    main(Path(sys.argv[1]))
