"""Maak het lokale, offline bronoverzicht uit de geschoonde metingen. Geen netwerk of accounts."""
import base64
import csv
import html
import json
from pathlib import Path
import re


HERE = Path(__file__).resolve().parent
PROJECT = HERE.parent
VERSION = "0.9.1.3"
REPORTS = PROJECT / "dist"
LABELS = {
    "blueroms": "BlueRoms", "romsfun": "ROMSFUN", "hexrom": "HexRom",
    "edgeemu": "Edge Emulation", "consoleroms": "ConsoleROMs", "retrostic": "Retrostic",
    "ps2chd": "PS2 CHD", "mdk": "MDK Arcade", "romspure": "RomsPure", "internetarchive": "Internet Archive",
}
COLLECTIONS = {"no-intro": "No-Intro", "redump": "Redump"}


def require(ok, message):
    if not ok:
        raise ValueError(message)


def archive_counts():
    """Only numeric coverage, never raw metadata or filenames."""
    archive = {}
    raw = (HERE / f"archief-{VERSION}.txt").read_text(encoding="utf-8-sig")
    for line in raw.splitlines():
        if line.startswith("#") or not line:
            continue
        row = re.fullmatch(r"LIST ([\w+-]+) titles=(\d+) first=(\d+) rows=(\d+) covers=(\d+) "
                           r"wrong=0 loaded=(\d+) failed=0 files=(\d+) pages=(\d+)", line)
        require(row, "Onvolledige archiefmeting")
        code = row[1]
        titles, first, rows, covers, items, files, pages = map(int, row.groups()[1:])
        require(code not in archive and 0 < titles <= files and first == min(60, titles)
                and first <= rows <= files and covers <= rows and items > 0
                and pages == (titles + 59) // 60, f"Onvolledige paginering voor {code}")
        archive[code] = dict(titles=titles, pages=pages, files=files, items=items, covers=covers, rows=rows)
    require(len(archive) == 69 and sum(a["items"] for a in archive.values()) == 93,
            "Niet alle Internet Archive-lijsten gemeten")
    return archive


def parse():
    archive = archive_counts()
    measurements = (HERE / f"meting-{VERSION}.txt").read_text(encoding="utf-8-sig").splitlines()
    registry, samples, indexes = {}, {}, {}
    for i, line in enumerate(measurements, 1):
        if line.startswith("#") or not line:
            continue
        system = re.fullmatch(r"SYSTEM ([\w+-]+) folder=(true|false) providers=([a-z0-9,]*)", line)
        page = re.fullmatch(r"SAMPLE (\w+) ([\w+-]+) page1 rows=(\d+) new=(\d+) covers=(\d+) "
                            r"rejectedCovers=0 offers=(\d+) matches=(\d+) wrong=0", line)
        dat = re.fullmatch(r"INDEX ([\w+-]+) (no-intro|redump) count=(\d+) bytes=(\d+)", line)
        if system:
            code, folder, keys = system.groups()
            providers = keys.split(",") if keys else []
            require(code not in registry and len(providers) == len(set(providers))
                    and set(providers) <= set(LABELS), f"Onbekend of dubbel systeem op regel {i}")
            registry[code] = (folder == "true", providers)
        elif page:
            provider, code, rows, new, covers, offers, matches = page.groups()
            require((provider, code) not in samples and rows == offers == matches
                    and 0 < int(new) <= int(rows) and 0 <= int(covers) <= int(rows),
                    f"Onvolledige of dubbele meting op regel {i}")
            samples[provider, code] = [int(rows), int(covers)]
        elif dat:
            code, kind, count, size = dat.groups()
            require(code not in indexes and int(count) and int(size), f"Onvolledige titellijst op regel {i}")
            indexes[code] = (COLLECTIONS[kind], int(count))
        else:
            raise ValueError(f"Ongeldige meting op regel {i}")

    platforms = (PROJECT / "assets/platforms.txt").read_text(encoding="utf-8-sig").splitlines()
    names = {line.split("|")[0]: line.split("|") for line in platforms if line and not line.startswith("#")}
    metadata = (PROJECT / "src/nl/duodeck/LaunchBoxMeta.java").read_text(encoding="utf-8-sig")
    gamesdb = set(re.findall(r'map\("([^"]+)",', metadata))
    require(len(names) == len(registry) == 118 and set(registry) == set(names)
            and len(gamesdb) == 97 and gamesdb <= set(names), "De platformlijst is gewijzigd")
    require(len(indexes) == 85 and set(indexes) <= set(names)
            and sum(x[1] for x in indexes.values()) == 139521, "DAT-totalen verschillen")
    expected = {(p, k) for k, (_, sources) in registry.items() for p in sources}
    require(expected == set(samples) and len(samples) == 341
            and set(archive) == {code for key, code in samples if key == "internetarchive"}
            and all(samples["internetarchive", code] == [a["rows"], a["covers"]] for code, a in archive.items()),
            "Ontbrekende broncontrole")
    data = []
    for code, (has_folder, keys) in sorted(registry.items(), key=lambda pair: names[pair[0]][1].lower()):
        name = names[code][1]
        folder = ", ".join(names[code][-1].split(","))
        require(bool(folder) == has_folder, f"ES-DE-map verschilt voor {code}")
        titles, total = indexes.get(code, ("", ""))
        status = ("Geen ES-DE-map" if not folder else "Meerdere bronnen" if len(keys) > 1
                  else "Eén bron" if keys else "Alleen titellijst" if titles else "Eigen bestanden")
        data.append(dict(code=code, name=name, folder=folder, status=status, metadata=code in gamesdb,
                         dat=titles, total=total, providers={p: samples[p, code] for p in keys},
                         archive=archive.get(code)))
    return data


def write_csv(name, header, rows):
    path = REPORTS / f"{name}-{VERSION}.csv"
    for row in rows:
        require(not any(str(v).lstrip().startswith(("=", "+", "-", "@")) or "\r" in str(v) or "\n" in str(v)
                        for v in row), "Ongeldige cel")
    with path.open("w", encoding="utf-8-sig", newline="") as out:
        writer = csv.writer(out, delimiter=";")
        writer.writerow(header)
        writer.writerows(rows)


def main():
    data = parse()
    REPORTS.mkdir(exist_ok=True)
    systems, matrix, counts = [], [], []
    for item in data:
        common = [item["code"], item["name"], item["folder"]]
        providers = item["providers"]
        info = item["archive"]
        if info:
            counts.append([*common, info["items"], info["titles"], info["files"], info["pages"]])
        systems.append([*common, item["status"], len(providers), ", ".join(LABELS[p] for p in providers),
                        item["dat"], item["total"], "ja" if item["metadata"] else ""])
        for p in providers or [""]:
            result = ("Eerste pagina gelezen" if p else "Geen ingebouwde bron" if item["folder"]
                      else "Geen gekoppelde ES-DE-map")
            matrix.append([*common, len(providers), LABELS.get(p, ""), result, *providers.get(p, ("", ""))])
    write_csv("Systemen", ["Systeemcode", "Systeem", "ES-DE-mappen", "Dekking", "Aantal bronnen",
                           "Bronnen met leesbare eerste pagina", "DAT-lijst", "DAT-vermeldingen",
                           "Platformherkenning LaunchBox (instelling)"], systems)
    write_csv("Bronnenmatrix", ["Systeemcode", "Systeem", "ES-DE-mappen", "Aantal bronnen", "Catalogus",
                               "Controle op Android 16 (28-12-2026)", "Vermeldingen op pagina 1",
                               "Geaccepteerde afbeeldingsadressen"], matrix)
    write_csv("Internet-Archive", ["Systeemcode", "Systeem", "ES-DE-mappen", "Gelezen lijsten",
                                   "Speltitels", "Bestandsvermeldingen", "Pagina's"], counts)
    page = (HERE / "bronscan.html").read_text(encoding="utf-8")
    totals = {
        "COVERED": sum(bool(item["providers"]) for item in data),
        "PAIRS": sum(len(item["providers"]) for item in data),
        "ONE": sum(len(item["providers"]) == 1 for item in data),
        "NONE": sum(not item["providers"] for item in data),
        "ROWS": sum(row[-2] or 0 for row in matrix),
        "ART": sum(row[-1] or 0 for row in matrix),
        "ARCHIVE": len(counts),
        "GAMES": sum(row[-3] for row in counts),
        "FILES": sum(row[-2] for row in counts),
        "PAGES": sum(row[-1] for row in counts),
    }
    require(totals["COVERED"] == 102 and totals["NONE"] == 16, "Afwijkende systeemdekking")
    for key, n in totals.items():
        page = page.replace("__" + key + "__", format(n, ",d").replace(",", "."))
    payload = json.dumps(dict(systems=data, labels=LABELS), ensure_ascii=True, separators=(",", ":"))
    require(page.count("/*RESULTS*/") == 1, "Onbruikbaar sjabloon")
    path = REPORTS / f"Bronscan-{VERSION}.html"
    page = page.replace("/*RESULTS*/", payload.replace("<", r"\u003c")).replace("__VERSION__", VERSION)
    font = (PROJECT / "assets/schrift-titel.ttf").read_bytes()
    licence = (PROJECT / "assets/schrift-OFL.txt").read_text(encoding="utf-8-sig")
    page = page.replace("__FONT__", base64.b64encode(font).decode("ascii"))
    page = page.replace("__LICENCE__", html.escape(licence))
    path.write_text(page, encoding="utf-8")
    print(f"OK {len(systems)} systemen, {sum(x[3] > 0 for x in matrix)} koppelingen. {path.name}")


if __name__ == "__main__":
    main()
