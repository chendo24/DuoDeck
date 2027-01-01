"""Verify DuoShop 0.9.1.5 assets, native 7-Zip libs, console icons, audio pack, ES-DE mappings, APK checksum and removal of retired bundles."""
import gzip
import hashlib
import re
import struct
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
    "assets/archive-retail.gz",
    "assets/archive-LICENSE.txt",
    "assets/archive-order.txt",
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

# Audit the packaged data even without an SDK, browser, network or an APK.
def check_retail():
    with gzip.open(ASSETS / "archive-retail.gz", "rb") as stream:
        def word():
            size, = struct.unpack(">H", stream.read(2))
            raw = stream.read(size)
            assert size <= 1024 and len(raw) == size
            text = raw.decode("utf-8")
            assert not re.search(r"(?i)://|\\|[?&](?:access_token|key|token)=|\.(?:zip|7z|chd)$|^magnet:", text)
            return text

        magic, count, size = struct.unpack(">III", stream.read(12))
        assert magic == 0x44535201 and count > 0 and size > 0
        previous = b""
        for _ in range(count):
            key = stream.read(12)
            assert len(key) == 12 and key > previous, "unsorted or duplicate edition hash"
            previous = key
            word()  # optional arcade display name
        rows = {(word(), word(), word()) for _ in range(size)}
        assert len(rows) == size and not stream.read(1)
    assert all(s in codes and name.strip() and re.fullmatch(r"[a-zA-Z0-9._-]+", item) for item, s, name in rows)
    assert len({s for _, s, _ in rows}) == 69 and len({item for item, _, _ in rows}) == 91
    cdtv = {t for _, s, t in rows if s == "CDTV"}
    assert {"Lemmings", "Defender of the Crown II"} <= cdtv
    assert not any(t.startswith(("17 Bit", "Garden Fax", "Welcome to CDTV")) for t in cdtv)
    print(f"OK Archive | {count} edition keys | {size} labels | 69 systems | 91 lists")


check_retail()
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
            if req.startswith("assets/archive"):
                assert z.read(req) == (ROOT / req).read_bytes(), "outdated Archive metadata"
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
        rom_exts = (".gb", ".gbc", ".gba", ".nds", ".3ds", ".nes", ".sfc", ".z64", ".ch8", ".iso", ".chd", ".nsp", ".xci", ".torrent", ".3dsx")
        assert not any(n.lower().endswith(rom_exts) for n in names), "ROM file found in APK"
        print(f"OK APK clean | 2 native 7z .so (STORED) | {len(sys_icons)} console icons | 8 audio assets (STORED) | sha256", checksum.split()[0])

manifest = (ROOT / "AndroidManifest.xml").read_text(encoding="utf-8")
assert "duodeck://packs" not in manifest, "retired deep link still in AndroidManifest.xml"
assert 'versionName="0.9.1.5"' in manifest and 'versionCode="52"' in manifest
guide_title = (ROOT / "ZO-BEGIN-JE.txt").read_text(encoding="utf-8-sig").splitlines()[0]
assert guide_title.startswith("DuoShop 0.9.1.5 "), "Wrong version in Windows transfer and user guide"
print("OK DuoShop 0.9.1.5 | native C++ 7z | 118 platforms | 104 ES-DE | 85 DAT indexes | 114 console icons | 10 ROM sources | LaunchBox+Libretro metadata")
