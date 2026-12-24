"""Compares two folders of pictures made with tests/foto.sh (Beeldproef), pixel by pixel.

python tests/beeldverschil.py before after

A pixel that took the colour of the one beside it is a rounding of the graphics chip. More than a few that
did not come from beside them mean that a page really looks different, or that its photos were still loading.
"""
import gzip
import os
import struct
import sys
from concurrent.futures import ProcessPoolExecutor

BUREN = [(-1, 0), (1, 0), (0, -1), (0, 1), (-1, -1), (1, 1), (-1, 1), (1, -1), (0, 0)]


def lees(pad):
    b = gzip.open(pad).read()
    w, h = struct.unpack("<II", b[:8])
    return w, h, b[len(b) - w * h * 4:]


def kijk(paar):
    (w, h, x), (w2, h2, y) = lees(paar[0]), lees(paar[1])
    if (w, h) != (w2, h2):
        return -1, -1
    anders = vreemd = 0
    if x != y:
        for j in range(h):
            if x[j * w * 4:(j + 1) * w * 4] == y[j * w * 4:(j + 1) * w * 4]:
                continue
            for i in range(w):
                k = (j * w + i) * 4
                q = y[k:k + 3]
                if x[k:k + 3] == q:
                    continue
                anders += 1
                for dx, dy in BUREN:
                    if 0 <= i + dx < w and 0 <= j + dy < h:
                        z = ((j + dy) * w + i + dx) * 4
                        if max(abs(x[z] - q[0]), abs(x[z + 1] - q[1]), abs(x[z + 2] - q[2])) <= 2:
                            break
                else:
                    vreemd += 1
    return anders, vreemd


def main():
    voor, na = sys.argv[1:3]
    namen = sorted(f for f in os.listdir(na) if os.path.isfile(os.path.join(na, f)) and os.path.exists(os.path.join(voor, f)))
    gelijk = fout = 0
    with ProcessPoolExecutor(8) as p:
        for f, (anders, vreemd) in zip(namen, p.map(kijk, [(os.path.join(voor, f), os.path.join(na, f)) for f in namen])):
            gelijk += anders == 0
            fout += vreemd < 0 or vreemd > 250
            if anders:
                print(f"{'!' if vreemd < 0 or vreemd > 250 else ' '} {f}: {anders} pixels differ, {vreemd} of them not from beside")
    print(f"{gelijk} of {len(namen)} exactly the same, {fout} to look at")
    return 1 if fout or not namen else 0


if __name__ == "__main__":
    sys.exit(main())
