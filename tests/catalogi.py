"""Verify the pinned ES-DE folder names and optionally inspect public catalogue metadata only."""
from pathlib import Path
import argparse
import io
import re
import time
import urllib.parse
import urllib.request
import zipfile

ASSETS = Path(__file__).resolve().parents[1] / "assets"
ESDE = "956e8d9eadbf787a16942fcc7edff0c30d075918"
HEAD = "https://raw.githubusercontent.com/libretro/libretro-database/master/metadat/"


def request(url, limit):
    req = urllib.request.Request(url, headers={"User-Agent": "DuoDeck/2.6.1 catalog validation"})
    with urllib.request.urlopen(req, timeout=20) as resp:
        assert resp.url == url and resp.status == 200
        data = resp.read(limit + 1)
        assert len(data) <= limit
        return data


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--online", action="store_true")
    parser.add_argument("--all-indexes", action="store_true")
    args = parser.parse_args()
    platforms = {}
    for line in (ASSETS / "platforms.txt").read_text("utf-8").splitlines():
        code, name, ss, extensions, slug, aliases, folders = line.split("|")
        assert code not in platforms
        platforms[code] = folders.split(",") if folders else []
        assert all(re.fullmatch(r"[a-z0-9-]+", x) for x in platforms[code])
    for system, expected in {
        "DS": "nds",
        "PS1": "psx",
        "3DS": "n3ds",
        "WiiU": "wiiu",
        "GC": "gc",
        "A2600": "atari2600",
        "MD": "megadrive",
        "Vita": "psvita",
    }.items():
        assert platforms[system][0] == expected
    assert platforms["Switch2"] == [] and platforms["PS5"] == []
    mapped = sum(bool(v) for v in platforms.values())
    print("Systems", len(platforms), "ES-DE mapped", mapped)
    if args.online:
        data = request("https://codeload.github.com/retrogamecorps/ES-DE-Directories/zip/" + ESDE, 2_000_000)
        with zipfile.ZipFile(io.BytesIO(data)) as archive:
            folders = {x.split("/")[-2] for x in archive.namelist() if x.endswith("/systeminfo.txt")}
            assert all(set(v) <= folders for v in platforms.values())
            assert len(folders) == 183
            print("ES-DE folders checked", len(folders))
    loaded = set()
    rows = 0
    failed = []
    for line in (ASSETS / "indexes.txt").read_text("utf-8").splitlines():
        code, index, name = line.split("|")
        assert code in platforms and code not in loaded and index in {"no-intro", "redump"}
        assert re.fullmatch(r"[\w .()+-]+", name) and ".." not in name
        loaded.add(code)
        if args.all_indexes or args.online and code in ("DS", "3DS", "PS1", "GB", "GC"):
            url = HEAD + index + "/" + urllib.parse.quote(name + ".dat")
            try:
                raw = request(url, 8 * 1024 * 1024).decode("utf-8-sig")
                count = len(re.findall(r'^game\s*\(\s+name\s+"[^"]+"', raw, re.M))
                complete = raw.strip().startswith("clrmamepro (") and raw.strip().endswith(")")
                matching = len(re.findall(r"^game ?\(\s*\n\s*name +\".+\"", raw, re.M))
                if not count or count != matching or not complete or max(map(len, raw.splitlines())) > 8192:
                    failed.append(code)
                print(code, count)
                rows += count
            except Exception as e:
                failed.append(code)
                print("Unavailable", code, type(e).__name__)
            time.sleep(0.65)
    print("Indexes", len(loaded), "entries inspected", rows, "errors", failed)
    assert not failed


if __name__ == "__main__":
    main()
