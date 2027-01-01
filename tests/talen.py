"""Check the app's local UI dictionaries (standard library only). Add --apk after building."""
import argparse
import re
import unicodedata
import zipfile
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LANG = ROOT / "assets/lang"
T = (ROOT / "src/nl/duodeck/T.java").read_text(encoding="utf-8")
CODES = "nl en cs da de es fi fr hu id it pl pt-BR sv tr vi ru uk th ko zh-Hans ja".split()
DOCK = set("#Home #Systemen #Bibliotheek #Favorieten #Downloads #Instellingen".split())
EXPECTED = {
    "Mijn mappen herkennen": "Find my folders",
    "Laat DuoShop mappen maken": "Let DuoShop create folders",
    "Kies alleen een plek voor ROMs.": "Just choose a location for ROMs.",
    "ROM-map wijzigen": "Change ROM folder", "Bronnen beheren": "Manage sources",
    "ROM-map instellen": "Set up ROM folder",
    "Nieuwe ROM-map maken": "Create new ROM folder",
    "Bestaande ROM-map kiezen": "Choose existing ROM folder",
    "Systeem toewijzen": "Assign system",
    "Downloadroute": "Download method", "Alleen via TorBox": "TorBox only",
    "Kies bron": "Choose source", "Favorieten controleren": "Check favorites",
    "Downloadkwaliteit": "Download quality", "Algemene spelhoes": "General cover art",
    "Automatisch verversen": "Auto-refresh", "Zoekindex": "Search index",
    "Instellingen": "Settings", "Taal": "Language", "Taal van DuoShop": "DuoShop language",
    "Bibliotheek": "Library", "Terug": "Back", "Verwijderen": "Delete",
    "Bij een download maakt DuoShop ontbrekende systeemmappen aan.": "DuoShop creates missing system folders on the first download.",
    "Bestaande systeemmappen worden opnieuw gebruikt.": "Existing system folders are reused.",
    "Annuleren": "Cancel", "Updates & DLC": "Updates & DLC", "Downloaden": "Downloading",
    "Spel bekijken in winkel": "View game in store", "Spel verwijderen?": "Delete game?",
}
# The UI can inflect a name or unit. It must not turn a file type into e.g. a postal code,
# change a size limit or invent a link. English is the editorial reference for numbers.
TOKENS = """
    Dop DuoShop-backup.json DuoShop.apk DuoShop Direct_Turbo Turbo_HTTPS TorBox BlueRoms
    ROMSFUN HexRom Internet_Archive Edge_Emulation ConsoleROMs Myrient Retrostic WebDAV
    GitHub RomsPure Nintendo PlayStation GameCube Android Xbox Google Sega Atari Sony
    MAME 7Z ZIP ROMs ROM HTTPS HTTP NZB SHA-256 ES-DE DLC API XML APK JSON 3DS NTSC
    Wi-Fi URL GiB MiB PS2 MDK GBA NES PSP L1 R1 L2 R2 L3 R3 CHD WAV OGG MP3 N64 CDN MB
    Content-Range Cocoon
""".split()
TOKENS = [s.replace("_", " ") for s in TOKENS]
BRAND = re.compile(r"(?<![A-Za-z0-9])(?:" + "|".join(map(re.escape, dict.fromkeys(TOKENS)))
                   + r")(?![A-Za-z0-9])")
BAD = re.compile(r"[\x00-\x1f\x7f\ufeff\ufffd\u200b\u200d\u202a-\u202e\u2066-\u2069<>]"
                 r"|https?://|www\.|\.(?:com|org)\b|&(?:\w+|#\d+);|%(?:\d+\$)?[sdf]|\{\d+\}|\bPDF\b", re.I)
NUM = re.compile(r"[0-9]+")
REPEAT = re.compile(r"(.{4,}?)\1\1|(.{2})\1\1\1\1")
MIN_KEYS = 2025


def strings(field):
    return re.findall(r'"([^"]+)"', re.search(r"\b" + field + r"\s*=\s*\{(.*?)\};", T, re.S)[1])


def labels(code):
    path = LANG / (code + ".tsv")
    d = {}
    for i, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        assert line.count("\t") == 1, (code, i, "expected 2 fields")
        key, value = line.split("\t")
        assert key not in d, (code, i, "duplicate", key)
        for text in (key, value):
            assert text and text == text.strip() and not BAD.search(text), (code, i, text)
            assert unicodedata.normalize("NFC", text) == text, (code, i, "NFC", text)
        d[key] = value
    assert {k for k in d if k.startswith("#")} == DOCK, (code, "dock")
    assert set(strings("LABELS")) <= d.keys(), (code, "language names")
    return d


def check(english, code, d):
    assert d.keys() == english.keys(), (code, sorted(d.keys() ^ english.keys())[:5])
    issues = []
    for key, text in d.items():
        en = english[key]
        missing = [b for b in BRAND.findall(en) if (b if b != "ROMs" else "ROM") not in text]
        if missing or Counter(NUM.findall(text)) != Counter(NUM.findall(en)):
            issues.append((en, text, missing))
        if REPEAT.search(text):
            issues.append((en, text, "repetition"))
    assert not issues, (code, len(issues), issues[:3])
    if code != "en":
        assert sum(d[k] != english[k] for k in d) > 0.94 * len(d), (code, "missing translations")
    assert len({d[k] for k in ("Verwijderen", "Annuleren", "Terug", "Opslaan")}) == 4, code


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", action="store_true", help="compare assets with dist/DuoShop.apk")
    options = parser.parse_args()
    assert strings("CODES") == CODES
    assert len(set(strings("NAMES"))) == len(set(strings("LABELS"))) == len(CODES)
    assert {p.stem for p in LANG.glob("*.tsv")} == set(CODES[1:])
    english = labels("en")
    assert len(english) >= MIN_KEYS
    assert EXPECTED.items() <= english.items(), [(k, english.get(k)) for k, v in EXPECTED.items() if english.get(k) != v]
    for code in CODES[1:]:
        check(english, code, labels(code))
    if options.apk:
        with zipfile.ZipFile(ROOT / "dist/DuoShop.apk") as apk:
            names = [name for name in apk.namelist() if name.startswith("assets/lang/")]
            assert sorted(names) == sorted("assets/lang/" + tag + ".tsv" for tag in CODES[1:])
            for path in names:
                assert apk.read(path) == (ROOT / path).read_bytes(), path
    print(f"OK {len(CODES)} languages including original Dutch, {len(english)} labels per dictionary, "
          f"{len(english) * (len(CODES) - 1)} checked" + (" + APK" if options.apk else ""))


if __name__ == "__main__":
    main()
