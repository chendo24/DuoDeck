"""Build the offline edition filter and title-only starting index from public metadata.

Reference data: Libretro Database (CC BY-SA 4.0, see assets/archive-LICENSE.txt).
Uses only DAT and already reviewed, local JSON metadata. No ROM or image requests.
"""
import argparse
import gzip
import hashlib
import html
import json
from pathlib import Path
import re
import struct
import time
import unicodedata
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET

import importlib.util
_spec = importlib.util.spec_from_file_location("archive_order", Path(__file__).with_name("archiefvolgorde.py"))
_rules = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_rules)
restricted = _rules.restricted

ROOT = Path(__file__).resolve().parents[1]
PIN = "a5a2ece03e18ee4eab3bf176f24e86797524c7b4"
BASE = f"https://raw.githubusercontent.com/libretro/libretro-database/{PIN}/metadat/"
ARCADE = {"Model2", "Model3", "Naomi", "Naomi2", "Atomiswave", "FBNeo"}
SPECIAL = {
    "CPC": ("tosec", "Amstrad - CPC"),
    "ZX": ("tosec", "Sinclair - ZX Spectrum"),
    "PC98": ("tosec", "NEC - PC-98"),
    "X68000": ("tosec", "Sharp - X68000"),
    "Arc": ("mame", "MAME"),
    "FBNeo": ("fbneo-split", "FBNeo - Arcade Games"),
}
# Only edition tags and explicit non-game labels. "Demolition", "Prototype" and
# "World" may be real titles. Never infer licence from a region or file extension.
TAG = re.compile(
    r"(?i)[(\[][^()\[\]]*?\b(?:unl|unlicensed|unofficial|aftermarket|pirate|bootleg|hack|hacked|hacks|"
    r"proto(?:type)?s?|alpha|beta|demo(?:nstration)?s?|kiosk|trial|sample|preview|taikenban|not for resale|"
    r"debug|development|test(?:ing)?|service|program|bios|firmware|bad dump|overdump|promo|diagnostic|"
    r"trainer|homebrew|public domain|pd|shareware|freeware|sw|fw|translation|translated|patch|"
    r"un-worked|restoration|restauradas|unplayable|pirated|not working|fan translation|pirate cart|"
    r"programming|tool|utility|application|educational software|update|dlc|save data|video|music|"
    r"soundtrack|magazine|ebook|gamecube preview|wonderwitch|competition cart|unreleased)\b")
NO_GAME = re.compile(
    r"(?i)\b(?:action replay|game genie|gameshark|xploder|code breaker|"
    r"bios|firmware|diagnostics?|test (?:cart(?:ridge)?|program|disc|menu|software)|"
    r"service (?:cart(?:ridge)?|disc)|burn.in|test suite|multiboot|multicart|"
    r"kiosk|demo (?:disc|disk|volume|collection|version)|"
    r"development (?:kit|system|tool)|cheat (?:device|codes?)|"
    r"homebrew|bootleg|rom hack|translation patch|"
    r"sales cartridge|demonstration cartridge|aging (?:cartridge|program|ver)|kensa cartridge|"
    r"controller tester|monitor test|system test|test cassette|atari pam|color & switch test|"
    r"control deck tester|lcd tester|disk card checker|gb[- ]memory multi menu|eeprom . sram erase program|"
    r"atari 7800 development card|family basic|playbox basic|max basic|basic nyuumon|keyboard creations|"
    r"artist tool|develo (?:magazine|- starter kit)|music library|music composer|music composition|"
    r"time table of history|miracle piano teaching system|flips \d+ book pack|100 classic books?|"
    r"cooking guide|gardening guide|america.s test kitchen|personal trainer - (?:cooking|walking)|"
    r"1000 cooking recipes from elle|electronic cookbook|original recipe - shokusai roman|"
    r"kyoshou recipe shuu|kenkou ouen recipe 1000|oishinbo - ds recipe shuu|"
    r"junior classic books|100 classic book collection|ds bungaku zenshuu|"
    r"ds rakubiki jiten|card almanac|gyakuten saiban jiten|"
    r"korg ds-10\+? synthesizer|korg m01 music workstation|"
    r"^(?:video creator|pocket music)(?=$| \()|ique video & audio|"
    r"driving theory training|pass your driving (?:theory )?test|fuehrerschein coach|fuehrerschein-trainer|"
    r"^premier manager multi-edit system|mission disk [12]|leader board - tournament disk [0-9]|"
    r"venetian blinds demo|system disk|opening disk|data disk|guinness disc of records|"
    r"test master \(usa\) \(program\)|tool-64|paint brush|image system, the|"
    r"cartridge tester|controller test|preview ban|demo ii|public domain collection|"
    r"(?:card )?e-reader|campaign senyou cartridge|senyou joy carry cartridge|game boy camera|"
    r"pocket camera|infogenius|nintendo 64 modem|nintendo power menu program|touhyou system|"
    r"music recorder|gba jukebox|touch dictionary|encyclopedic dictionary|hutchinson encyclopedia|"
    r"basic programming|basic lessons|mini basic|graphic editor|terrain editor|world editor|"
    r"lightpen driver|update disk|scenery disk|car disk|soccer manager update|koma editor|"
    r"amateur teikyou cd-rom|special cd-rom vol|smsx sample|sekizui dx sample|"
    r"morse code tutor|music maker|^internet\b|^jukebox\b|"
    r"game boy advance video|nintendo ds browser|nintendo ds download station|"
    r"nintendo zone|nintendo ds guide|nintendo ds camera|nintendo ds digital tv|"
    r"e.reader card|wi.fi connection setting|wii system|system update|"
    r"karaoke|screen saver|sample (?:program|disc)|serial number|sound test|music player)\b")
BAD = re.compile(r"(?i)\[(?:[abfhoptu]\d*|cr|tr|m|t\+)(?:\s|])")
END = re.compile(r"\s+(?:\([^()]*\)\s*)+$")
COMPUTER = {"CPC", "ZX", "X68000", "PCECD", "NeoCD", "PC98"}


# Redump includes complete software runs, including garden guides, cover discs
# and hardware drivers. Require a reviewed CDTV game as well as a matching
# edition. Sources and exclusions are described in the release audit.
CDTV_GAMES = {
    "Battlestorm", "Case of the Cautious Condor, The", "Classic Board Games", "Curse of Ra, The",
    "Defender of the Crown", "Defender of the Crown II", "Fantastic Voyage", "Lemmings", "Log!cal",
    "Prehistorik", "Psycho Killer", "Raffles", "SimCity", "Snoopy - The Case of the Missing Blanket",
    "Team Yankee", "Trivial Pursuit - The CDTV Edition", "Turrican", "Turrican II - The Final Fight",
    "Wrath of the Demon", "Xenon 2 - Megablast",
}
OTHER_SOFTWARE = {
    "A2600": {"Kid Vid Voice Module"},
    "C64": {"Human Skeleton Tutorial", "States and Capitals Tutorial", "Utah Counties Tutorial"},
    "CD32": {"CD Micro French", "Communicator", "Fest- och snapskaraoke", "Sheer Delight",
             "Amiga Power Techno Nation - Game Massive - The Essential CD32 Collection Volume 1",
             "Assassins - Ultimate Games Compact Disc"},
    "GBA": {"iQue Reader"},
    "Odyssey2": {"Computer Programmer", "Computer Intro"},
}


def game_release(code, label):
    base = END.sub("", label).strip()
    if code == "CDTV":
        return base in CDTV_GAMES
    return base not in OTHER_SOFTWARE.get(code, ())


def available(name):
    return not (TAG.search(name) or NO_GAME.search(name) or BAD.search(name))


def norm(name):
    return "".join(ch for ch in unicodedata.normalize("NFD", name.lower()) if ch.isalnum())


def key(code, name):
    return hashlib.sha256((code + "\t" + norm(name)).encode()).digest()[:12]


def variant(code, full):
    """Only legacy short filenames use DAT title aliases. Pin each observed edition,
    including its tags. Ambiguous new variants wait for a reference update."""
    for tag in re.findall(r"\(([^()]*)\)", full[len(END.sub("", full)):]):
        if not re.fullmatch({
            "PCECD": r"JP|US",
            "NeoCD": r"Japan|World|[A-Z][a-z](?:,[A-Z][a-z])*",
            "PC98": r"Japan|Disk [1-9]",
            "X68000": r"Disk [A-I1-9]",
            "CPC": r"[a-zA-Z]{1,2}(?:,[a-zA-Z]{1,2})*|19\d\d|128K|K7|Spain Retail Version|Alligata Version",
            "ZX": r"19\d\d|16K|48K|128K|16K-48K|[a-zA-Z]{2}|Side [AB]|[A-Za-z0-9 .&'/-]{3,48}",
        }[code], tag):
            return False
    return True


def registry():
    src = (ROOT / "src/nl/duodeck/ArchiveSets.java").read_text("utf-8")
    for line in src.splitlines():
        if line.strip().startswith('add("'):
            yield re.findall('"([a-zA-Z0-9._-]+)"', line)


def read_dat(dat, code, info, fetch):
    kind, name = info
    dest = dat / ((code + "_T" if code in {"ZX", "PC98", "X68000"} else code) + ".dat")
    if fetch and not dest.exists():
        url = BASE + kind + "/" + urllib.parse.quote(name) + ".dat"
        for attempt in range(3):
            try:
                with urllib.request.urlopen(url, timeout=30) as reply:
                    data = reply.read(48 * 1024 * 1024)
                    assert reply.geturl() == url and 60 < len(data) < 48 * 1024 * 1024
                    assert data.lstrip().startswith(b"clrmamepro")
                    dest.write_bytes(data)
                    break
            except OSError:
                if attempt == 2:
                    raise
                time.sleep(2**attempt)
    return dest.read_text("utf-8-sig")


MAME_PIN = "0f01d0bd37176e5b88af28268755737c12d66188"
ACORN = {"Archimedes": ("archimedes",), "BBCMicro": ("bbcb_flop", "bbcb_flop_orig", "bbcm_flop")}


def acorn_name(name):
    name = re.split(r" [([]", name)[0]
    name = re.sub(r"(?i) v\d+\.\d+$", "", name)
    return norm(re.sub(r"(?i)^the |, the$", "", name))


def acorn_reference(dat, code, fetch):
    """Original disk releases in MAME's CC0 Acorn software lists. Ignore homebrew
    and modified or non-game entries, even if a public metadata title matches."""
    names = {}
    for stem in ACORN[code]:
        dest = dat / (stem + ".xml")
        if fetch and not dest.exists():
            url = f"https://raw.githubusercontent.com/mamedev/mame/{MAME_PIN}/hash/{stem}.xml"
            with urllib.request.urlopen(url, timeout=30) as reply:
                data = reply.read(8 * 1024 * 1024)
                assert reply.geturl() == url and 60 < len(data) < 8 * 1024 * 1024
                assert b"license:CC0-1.0" in data[:512]
                dest.write_bytes(data)
        root = ET.parse(dest).getroot()
        assert root.tag == "softwarelist" and root.get("name") == stem
        for software in root.findall("software"):
            name, pub = software.findtext("description"), software.findtext("publisher")
            if not name or not pub or pub.startswith(("?", "<")) or not available(name):
                continue
            if re.search(r"(?i)\b(archimedes world|public domain|unknown|homebrew|shareware|freeware)\b", pub):
                continue
            if re.search(r"(?i)\b(cracked|hacks?|passwords?|hacker|support disc|demo|disk editor|language programming|"
                         r"utility|utilities|cheats?|pen down|arcomnibus|coconizer|predictor|compiler|word processor|"
                         r"startwrite|peeko.computer|chemical structures|abc|words words words|sampler)\b", name):
                continue
            names.setdefault(acorn_name(name), set()).add(norm(pub))
    return names


def acorn_game(code, name, reference):
    publishers = reference.get(acorn_name(name), ())
    if not publishers or "[" in name:
        return False
    if code == "Archimedes":
        return bool(re.search(r" \((Europe|United Kingdom|France)\)"
                              r"( \((v[\d.]+|1600K|RPC Version|SA Version|Disk \d+(, Game Disk)?)\))*$", name))
    tag = re.search(r" \(19(?:\d\d|xx)\)\(([^()]+)\)(?:\(Side [0-1]\))?$", name)
    if not tag:
        return False
    pub = norm(tag[1])
    return len(pub) >= 3 and any(owner.startswith(pub) for owner in publishers)


def parse(code, data):
    refs = {}
    for block in re.split(r"(?m)^\s*game\s*\(\s*$", data)[1:]:
        found = re.search(r'(?m)^\s*name "(.+)"', block)
        if not found or not available(found[1]):
            continue
        label = found[1]
        if not game_release(code, label):
            continue
        if code in ARCADE:
            if re.search(r"(?i)(?:bootleg|pirate|hack|prototype|unlicensed|homebrew|multigame|bios)", block):
                continue
            for slug in re.findall(r'rom \( name "?([a-z0-9_]+)\.zip', block):
                refs[norm(slug)] = label
        elif code in COMPUTER:
            if code in {"CPC", "ZX", "X68000", "PC98"} and not re.search(r'publisher "(?!PD|Unknown|Freeware|Shareware)[^"?]+?"', block):
                continue
            label = re.sub(r"\s+[\[(]Disk \d+.*", "", label)
            refs[norm(END.sub("", label))] = ""
        else:
            refs[norm(label)] = ""
            # An earlier DAT for this region omitted the language.
            if code == "CreatiVision" and label.endswith(" (En)"):
                refs[norm(label[:-5])] = ""
            # Disk numbers are sometimes only in the DAT member label.
            for member in re.findall(r'rom \( name "(.+?)\.[^."]+" size', block):
                if available(member) and member.startswith(label + " (Disk "):
                    refs[norm(member)] = ""
    return refs


def write_string(out, value):
    data = value.encode("utf-8")
    assert len(data) < 1024
    out.write(struct.pack(">H", len(data)) + data)


def make(dat, meta, out, fetch):
    indexes = {s: (k, n) for s, k, n in (line.split("|") for line in
               (ROOT / "assets/indexes.txt").read_text("utf-8").splitlines())}
    indexes.update(SPECIAL)
    allow, cards, used = {}, set(), {}
    dat.mkdir(parents=True, exist_ok=True)
    for code, *items in registry():
        source = "Arc" if code in ARCADE - {"FBNeo"} else code
        if code in ACORN:
            acorn = acorn_reference(dat, code, fetch)
            refs = {}
        else:
            if source not in indexes:
                raise ValueError(f"No reference for {code}")
            if source not in used:
                used[source] = read_dat(dat, source, indexes[source], fetch)
            refs = parse(code, used[source])
        matched = set()
        aliases = set()
        for item in items:
            data = json.loads((meta / (item + ".json")).read_bytes())
            assert data["metadata"]["identifier"] == item and not restricted(data) and not restricted(data["metadata"])
            first = len(cards)
            for entry in data["files"]:
                if restricted(entry) or entry.get("source") != "original":
                    continue
                path = entry.get("name", "")
                if not re.search(r"\.(zip|7z|chd|dim|tap|tzx|sna|z80|iso)$", path, re.I):
                    continue
                if any(x in path for x in ("..", "?", "#", "\\", ":", "://", "@")) or not available(path):
                    continue
                if item == "sega-naomi-naomi2" and not path.startswith("Sega Naomi/" if code == "Naomi" else "Sammy Atomiswave/"):
                    continue
                full = html.unescape(path.rsplit("/", 1)[-1].rsplit(".", 1)[0])
                title = END.sub("", full).strip()
                k = norm(title if code in COMPUTER else full)
                if code in ACORN:
                    if not acorn_game(code, full, acorn):
                        continue
                    refs[k] = ""
                if not k or k not in refs or code in COMPUTER and not variant(code, full):
                    continue
                # Personal or unrelated data never becomes a seed label.
                display = END.sub("", refs[k] or title).strip()
                if not (0 < len(display) <= 100) or re.search(r"[:][/]|[\\@=]|[\x00-\x1f]|[a-f0-9]{32}", display, re.I):
                    continue
                matched.add(k)
                aliases.add(norm(full))
                cards.add((item, code, display))
            print(code, item, len(cards) - first)
        if code in ARCADE:
            # Compact platform-specific identifier -> display title. A short set ID
            # from a different arcade platform must not acquire this source's label.
            refs = {k: v for k, v in refs.items() if k in matched}
        if code in COMPUTER:
            refs = {alias: "" for alias in aliases}
        if not matched:
            raise ValueError(f"No matching reference for {code}")
        for k, alias in refs.items():
            allow[key(code, k)] = alias
    print(len(allow), "edition keys,", len(cards), "seed records")
    if out:
        with out.open("wb") as file, gzip.GzipFile(filename="", fileobj=file, mode="wb", mtime=0) as f:
            f.write(struct.pack(">III", 0x44535201, len(allow), len(cards)))
            for digest, alias in sorted(allow.items()):
                f.write(digest)
                write_string(f, alias)
            for record in sorted(cards):
                for value in record:
                    write_string(f, value)


if __name__ == "__main__":
    args = argparse.ArgumentParser()
    args.add_argument("dat", type=Path)
    args.add_argument("meta", type=Path)
    args.add_argument("--fetch", action="store_true", help="download missing Libretro DAT and MAME XML reference metadata")
    args.add_argument("--write", action="store_true", help="regenerate the packaged baseline")
    options = args.parse_args()
    make(options.dat, options.meta, ROOT / "assets/archive-retail.gz" if options.write else None, options.fetch)
