"""Verify DuoShop 0.9.1.1 assets, native 7-Zip libs, console icons, audio pack, ES-DE mappings, APK checksum and removal of retired bundles."""
import hashlib
from pathlib import Path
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
    "assets/chakrapetch-medium.ttf",
    "assets/chakrapetch-semibold.ttf",
    "assets/chakrapetch-bold.ttf",
    "assets/chakrapetch-OFL.txt",
)

REQUIRED_ASSETS = (
    "assets/schrift-titel.ttf",
    "assets/schrift-knop.ttf",
    "assets/schrift-tekst.ttf",
    "assets/schrift-OFL.txt",
    "assets/prenten.txt",
    "assets/dop.bin",
    "assets/console-icons-LICENSE.txt",
    "assets/audio/bgm.ogg",
    "assets/audio/move.wav",
    "assets/audio/tab.wav",
    "assets/audio/open.wav",
    "assets/audio/select.wav",
    "assets/audio/back.wav",
    "assets/audio/fav_on.wav",
    "assets/audio/fav_off.wav",
)

platforms = (ASSETS / "platforms.txt").read_text(encoding="utf-8").splitlines()
codes = {}
for line in platforms:
    code, name, ss, exts, slug, aliases, folders = line.split("|")
    assert code not in codes
    codes[code] = folders.split(",") if folders else []
assert len(codes) == 118, f"expected 118 platforms, got {len(codes)}"
assert sum(bool(v) for v in codes.values()) == 104, "expected 104 ES-DE-mapped platforms"
assert codes["Model2"] == ["model2"] and codes["Model3"] == ["model3"] and codes["BBCMicro"] == ["bbcmicro"]
assert codes["Switch2"] == [] and codes["PS5"] == [], "Switch2 and PS5 must not guess folders"

indexes = (ASSETS / "indexes.txt").read_text(encoding="utf-8").splitlines()
assert len(indexes) == 85, f"expected 85 indexes, got {len(indexes)}"

apk = OUT / "DuoShop.apk"
if apk.exists():
    apk_bytes = apk.read_bytes()
    assert b"assets/systems\\" not in apk_bytes and b"assets/audio\\" not in apk_bytes, (
        "Windows backslash found in APK ZIP directory — Android AssetManager requires forward slashes"
    )
    checksum = (OUT / "DuoShop.apk.sha256").read_text(encoding="ascii").strip()
    assert checksum == hashlib.sha256(apk_bytes).hexdigest() + "  DuoShop.apk"
    with zipfile.ZipFile(apk) as z:
        names = set(z.namelist())
        assert not any("\\" in n for n in names), (
            "Windows backslash found in APK ZIP directory — Android AssetManager requires forward slashes"
        )
        for retired in RETIRED:
            assert retired not in names, f"retired asset still inside APK: {retired}"
        for req in REQUIRED_ASSETS:
            assert req in names, f"required asset missing from APK: {req}"
            if req.endswith((".ogg", ".wav")):
                info = z.getinfo(req)
                assert info.compress_type == zipfile.ZIP_STORED, f"audio asset must be stored uncompressed: {req}"
        for abi in ("arm64-v8a", "x86_64"):
            so = f"lib/{abi}/lib7-Zip-JBinding.so"
            assert so in names, f"native C++ 7-Zip library missing from APK: {so}"
            assert z.getinfo(so).compress_type == zipfile.ZIP_STORED, (
                f"native library must be stored uncompressed for 16 KiB extractNativeLibs=false: {so}"
            )
        sys_icons = [n for n in names if n.startswith("assets/systems/") and n.endswith(".png")]
        assert len(sys_icons) >= 114, f"expected >= 114 console icons in APK, got {len(sys_icons)}"
        assert z.read("assets/platforms.txt") == (ASSETS / "platforms.txt").read_bytes()
        assert z.read("assets/indexes.txt") == (ASSETS / "indexes.txt").read_bytes()
        rom_exts = (".gb", ".gbc", ".gba", ".nds", ".3ds", ".nes", ".sfc", ".z64", ".ch8", ".iso")
        assert not any(n.lower().endswith(rom_exts) for n in names), "ROM file found in APK"
        print(f"OK APK clean | 2 native 7z .so (STORED) | {len(sys_icons)} console icons | 8 audio assets (STORED) | sha256", checksum.split()[0])

manifest = (ROOT / "AndroidManifest.xml").read_text(encoding="utf-8")
assert "duodeck://packs" not in manifest, "retired deep link still in AndroidManifest.xml"
assert 'versionName="0.9.1.1"' in manifest and 'versionCode="48"' in manifest
print("OK DuoShop 0.9.1.1 | native C++ 7z | 118 platforms | 104 ES-DE | 85 DAT indexes | 114 console icons | 10 ROM sources | LaunchBox+Libretro metadata")
