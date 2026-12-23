"""Verify DuoDeck 2.8.0 assets, ES-DE mappings, APK checksum and removal of retired bundles."""
import hashlib
from pathlib import Path
import re
import zipfile

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "dist"
ASSETS = ROOT / "assets"

RETIRED = (
    "assets/homebrew-plus.json",
    "assets/plus-selectie.json",
    "assets/magnets.txt",
    "assets/start.json",
    "assets/media.json",
    "assets/nunito.ttf",
    "assets/nunito-OFL.txt",
    "assets/lilitaone.ttf",
    "assets/lilitaone-OFL.txt",
    "assets/fredoka.ttf",
    "assets/fredoka-OFL.txt",
    "assets/pixelifysans.ttf",
    "assets/pixelifysans-OFL.txt",
    "assets/silkscreen.ttf",
    "assets/silkscreen-OFL.txt",
)

REQUIRED_FONTS = (
    "assets/chakrapetch-medium.ttf",
    "assets/chakrapetch-semibold.ttf",
    "assets/chakrapetch-bold.ttf",
    "assets/chakrapetch-OFL.txt",
)

platforms = (ASSETS / "platforms.txt").read_text(encoding="utf-8").splitlines()
codes = {}
for line in platforms:
    code, name, ss, exts, slug, aliases, folders = line.split("|")
    assert code not in codes
    codes[code] = folders.split(",") if folders else []
assert len(codes) == 115, f"expected 115 platforms, got {len(codes)}"
assert sum(bool(v) for v in codes.values()) == 101, "expected 101 ES-DE-mapped platforms"
assert codes["Switch2"] == [] and codes["PS5"] == [], "Switch2 and PS5 must not guess folders"

indexes = (ASSETS / "indexes.txt").read_text(encoding="utf-8").splitlines()
assert len(indexes) == 85, f"expected 85 indexes, got {len(indexes)}"

apk = OUT / "DuoDeck.apk"
if apk.exists():
    checksum = (OUT / "DuoDeck.apk.sha256").read_text(encoding="ascii").strip()
    assert checksum == hashlib.sha256(apk.read_bytes()).hexdigest() + "  DuoDeck.apk"
    with zipfile.ZipFile(apk) as z:
        names = set(z.namelist())
        for retired in RETIRED:
            assert retired not in names, f"retired asset still inside APK: {retired}"
        for font in REQUIRED_FONTS:
            assert font in names, f"required font asset missing from APK: {font}"
        assert z.read("assets/platforms.txt") == (ASSETS / "platforms.txt").read_bytes()
        assert z.read("assets/indexes.txt") == (ASSETS / "indexes.txt").read_bytes()
        rom_exts = (".gb", ".gbc", ".gba", ".nds", ".3ds", ".nes", ".sfc", ".z64", ".ch8", ".iso")
        assert not any(n.lower().endswith(rom_exts) for n in names), "ROM file found in APK"
        print("OK APK clean | sha256", checksum.split()[0])

manifest = (ROOT / "AndroidManifest.xml").read_text(encoding="utf-8")
assert "duodeck://packs" not in manifest, "retired deep link still in AndroidManifest.xml"
assert 'versionName="2.8.0"' in manifest and 'versionCode="17"' in manifest
print("OK DuoDeck 2.8.0 | 115 platforms | 101 ES-DE | 85 DAT indexes | zero retired bundles")
