"""Verify the bundled Homebrew Plus metadata and export the import files. No network access."""
import hashlib
import json
from pathlib import Path
import re
import shutil
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "dist"
OUT.mkdir(exist_ok=True)
ASSETS = ROOT / "assets"
manifest = ASSETS / "homebrew-plus.json"
file22 = OUT / "homebrew-plus-22.json"
data = json.loads(manifest.read_text(encoding="utf-8"))
selection = json.loads((ASSETS / "plus-selectie.json").read_text(encoding="utf-8"))
sources = data["sources"]
assert data["version"] == 1 and len(sources) == 8
assert len({s["name"] for s in sources}) == 8
assert [s["type"] for s in sources] == 6 * ["inline"] + ["openemu", "chip8"]
makers = [g for s in sources[:6] for g in s["games"]]
all_games = makers + selection["openemu"] + selection["chip8"]
extensions = dict(DS="nds", GBA="gba", GB="gb", GBC="gbc", NES="nes", N64="z64")
extensions.update({"3DS": "3dsx", "CHIP-8": "ch8"})
projects = set()
for g in all_games:
    link = g["link"]
    assert g["license"] and g["author"] and g["description"] and g["size"] > 0
    assert link.endswith("." + extensions[g["system"]])
    assert not any(c in link for c in ("?", "#", "@", "\\", "..", "\n"))
    if g in makers:
        match = re.fullmatch(r"https://github\.com/([\w.-]+/[\w.-]+)/releases/download/[\w.+-]+/[\w.+-]+", link)
        assert match and "/" + g["version"] + "/" in link
        projects.add(match.group(1))
    elif g["system"] == "CHIP-8":
        assert link.startswith("https://raw.githubusercontent.com/JohnEarnest/chip8Archive/master/roms/")
        assert g["license"] == "CC0-1.0"
    else:
        assert link.startswith("https://raw.githubusercontent.com/OpenEmu/OpenEmu-Update/master/Homebrew/")
assert len(projects) == 30 and len(makers) == 42
assert len(all_games) == len({g["link"] for g in all_games}) == 103
assert len({g["title"] for g in all_games}) == 90
assert len({g["system"] for g in all_games}) == 8
assert len({(g["system"], re.sub(r"\W", "", g["title"].lower())) for g in all_games}) == 103
shutil.copyfile(manifest, OUT / manifest.name)
old = sources[:6] + [{"type": "inline", "name": "OpenEmu 2.2", "games": selection["openemu"]}]
file22.write_text(json.dumps({"version": 1, "sources": old}, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
assert sum(len(s["games"]) for s in old) == 48
apk = OUT / "DuoDeck.apk"
if apk.exists():
    with zipfile.ZipFile(apk) as z:
        for path in (manifest, ASSETS / "plus-selectie.json"):
            assert z.read("assets/" + path.name) == path.read_bytes()
        assert not any(n.lower().endswith(tuple("." + e for e in extensions.values())) for n in z.namelist())
wheel = ROOT / "install" / "segno-1.6.6-py3-none-any.whl"
assert hashlib.sha256(wheel.read_bytes()).hexdigest() == "28c7d081ed0cf935e0411293a465efd4d500704072cdb039778a2ab8736190c7"
sys.path.insert(0, str(wheel))
import segno
uri = "duodeck://packs/homebrew-plus"
assert '"' + uri + '"' in (ROOT / "src/nl/duodeck/Plus.java").read_text(encoding="utf-8")
segno.make_qr(uri, error="h").save(str(OUT / "homebrew-plus-qr.png"), scale=10, border=4)
print("OK Homebrew Plus v1 | 8 sources | 30 release projects | 42+6+55 = 103 | 90 names | legacy 48 | local QR")
