/*
 * Dop de viltstift, de mascotte: alle houdingen en bewegingen op hele pixels, in twee maten.
 * "node tests/dop.js" schrijft assets/dop.bin opnieuw; de app kleurt de beeldjes zelf met de gekozen inkt.
 * "node tests/dop.js vel uit.png klein|groot beweging beelden schaal" maakt een blad om na te kijken.
 */
const TAU = Math.PI * 2, N = '#10142a';
const rgb = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16));
const meng = (a, b, t) => { const p = rgb(a), q = rgb(b); return '#' + p.map((v, i) => Math.round(v + (q[i] - v) * t).toString(16).padStart(2, '0')).join(''); };
const u32 = {};
const kleur = h => u32[h] ??= (() => { const [r, g, b] = rgb(h); return ((255 << 24) | (b << 16) | (g << 8) | r) >>> 0; })();
const C = {};
function verf(accent, nacht) {
  Object.assign(C, nacht
    ? { papier: '#000000', lijn: '#0b2a22', punt: '#1f6b52', kaart: '#0a1f19', ink: '#c9ffe9', ink2: '#74cfab', zacht: '#1f6b52', schaduw: '#0c3a2c', knip: '#c9ffe9' }
    : { papier: '#e9edf2', lijn: '#cdd7e4', punt: '#b4c2d6', kaart: '#fcfdfe', ink: '#151a35', ink2: '#434b72', zacht: '#a9b8cf', schaduw: '#8fa0bd', knip: '#fcfdfe' },
  { a: accent, d: meng(accent, N, .25), l: meng(accent, '#ffffff', .45), w: '#f3c78c', o: '#d79f63', s: '#c9d2df', t: '#8fa0bd', g: '#ff9fb0', h: '#e6788c', y: '#ffc62e', bal: meng(accent, '#ffffff', .34), balL: meng(accent, '#ffffff', .78), balD: meng(accent, '#ffffff', .1), wit: '#fcfdfe', groen: '#22c07a', blauw: '#4f8fe6', nacht });
}
verf('#4b8f21', false);

class Veld {
  constructor(w, h) { this.w = w; this.h = h; this.ox = 0; this.oy = 0; this.d = new Uint32Array(w * h); }
  leeg(c) { this.d.fill(c ? kleur(c) : 0); }
  p(x, y, c) { x = Math.round(x + this.ox); y = Math.round(y + this.oy); if (x >= 0 && y >= 0 && x < this.w && y < this.h) this.d[y * this.w + x] = kleur(c); }
  r(x, y, b, h, c) {
    const x0 = Math.max(0, Math.round(x + this.ox)), y0 = Math.max(0, Math.round(y + this.oy)), k = kleur(c);
    const x1 = Math.min(this.w, Math.round(x + this.ox) + Math.round(b)), y1 = Math.min(this.h, Math.round(y + this.oy) + Math.round(h));
    for (let j = y0; j < y1; j++) for (let i = x0; i < x1; i++) this.d[j * this.w + i] = k;
  }
  lijn(x0, y0, x1, y1, c, dik = 1) {
    const n = Math.max(1, Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0))));
    for (let i = 0; i <= n; i++) { const x = x0 + (x1 - x0) * i / n, y = y0 + (y1 - y0) * i / n; dik === 1 ? this.p(x, y, c) : this.r(x, y, dik, dik, c); }
  }
  bol(cx, cy, rx, ry, c) { for (let j = -Math.floor(ry); j <= ry; j++) { const b = rx * Math.sqrt(Math.max(0, 1 - (j / (ry + .3)) ** 2)); const n = Math.round(b); this.r(Math.round(cx) - n, cy + j, n * 2 + 1, 1, c); } }
  s(rijen, x, y, kl = {}) { rijen.forEach((r, j) => [...r].forEach((z, i) => { if (z !== '.') this.p(x + i, y + j, kl[z] || C[z] || N); })); }
}

const LAAG = new Veld(192, 112), UIT = new Veld(192, 112), OX = 96, OY = 92;
/** Tekent een figuur in een eigen laag, draait of klapt die op hele pixels, en trekt er dan een inktlijn omheen. */
function stempel(v, x, y, teken, { hoek = 0, sx = 1, sy = 1, om = -11, rand = true, knip = 1, lijn = null } = {}) {
  LAAG.leeg(); LAAG.ox = OX; LAAG.oy = OY; teken(LAAG);
  const a = LAAG.d, w = LAAG.w, h = LAAG.h, u = UIT.d, ink = kleur(lijn || C.ink);
  if (hoek || sx !== 1 || sy !== 1) {
    u.fill(0);
    if (Math.abs(sx) < .12) sx = .12;
    const co = Math.cos(hoek), si = Math.sin(hoek), py = OY + om;
    for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) {
      const dx = i - OX + .5, dy = j - py + .5, bx = Math.floor((dx * co + dy * si) / sx + OX), by = Math.floor((dy * co - dx * si) / sy + py);
      if (bx >= 0 && by >= 0 && bx < w && by < h) u[j * w + i] = a[by * w + bx];
    }
  } else u.set(a);
  x = Math.round(x + v.ox) - OX; y = Math.round(y + v.oy) - OY;
  const vol = k => k !== 0 && (lijn || k !== ink);
  for (let j = 1; j < h - 1; j++) for (let i = 1; i < w - 1; i++) {
    let k = u[j * w + i];
    if (!k && rand && (vol(u[j * w + i - 1]) || vol(u[j * w + i + 1]) || vol(u[(j - 1) * w + i]) || vol(u[(j + 1) * w + i]))) k = ink;
    if (!k) continue;
    const vx = x + i, vy = y + j;
    if (vx >= 0 && vy >= 0 && vx < v.w && vy < v.h && (knip === 1 || vy < v.oy + knip)) v.d[vy * v.w + vx] = k;
  }
}

/* ---- gezicht ---- */
function ogen(b, x, y, m = 'open', kx = 0, ky = 0, g = 2) {
  for (const s of [-1, 1]) {
    const q = s < 0 ? x - g - 3 : x + g;
    if (m === 'dicht') b.r(q, y + 2, 3, 1, N);
    else if (m === 'blij') { b.p(q, y + 2, N); b.p(q + 1, y + 1, N); b.p(q + 2, y + 2, N); }
    else if (m === 'slaap') { b.p(q, y + 2, N); b.p(q + 1, y + 3, N); b.p(q + 2, y + 2, N); }
    else if (m === 'ster') { b.r(q, y + 1, 3, 1, C.y); b.r(q + 1, y, 1, 3, C.y); }
    else if (m === 'x') { b.p(q, y, N); b.p(q + 2, y, N); b.p(q + 1, y + 1, N); b.p(q, y + 2, N); b.p(q + 2, y + 2, N); }
    else {
      const top = m === 'groot' ? y - 1 : y, hg = m === 'groot' ? 5 : 4, px = kx < 0 ? q : kx > 0 ? q + 1 : s < 0 ? q + 1 : q;
      b.r(q, top, 3, hg, '#ffffff');
      if (m === 'groot') b.r(q + 1, y + 1 + ky, 1, 2, N); else b.r(px, y + 1 + ky, 2, 2, N);
      if (m === 'half') b.r(q, y, 3, 2, C.d);
    }
  }
}
function mond(b, x, y, m = 'lach') {
  if (m === 'lach') { b.p(x - 2, y, N); b.r(x - 1, y + 1, 2, 1, N); b.p(x + 1, y, N); }
  else if (m === 'open') { b.r(x - 2, y, 4, 2, N); b.r(x - 1, y + 2, 2, 1, N); b.r(x - 1, y + 1, 2, 1, C.g); }
  else if (m === 'o') b.r(x - 1, y, 2, 2, N);
  else if (m === 'recht') b.r(x - 1, y + 1, 2, 1, N);
}
const arm = (b, x, y, d) => { b.lijn(x, y, x + d[0], y + d[1], C.ink); b.r(x + d[0] - (d[0] < 0 ? 1 : 0), y + d[1] - 1, 2, 2, C.ink); };

function ster(v, x, y, g, c = C.y) { if (g < 1) return; v.r(x - g, y, g * 2 + 1, 1, c); v.r(x, y - g, 1, g * 2 + 1, c); }
function stof(v, x, y, t, kant = 0) {
  if (t < 0 || t > 5) return;
  for (const s of kant ? [kant] : [-1, 1]) { const g = t < 3 ? 2 : 1; v.r(x + s * (4 + t * 2), y - 2 - t * .6, g, g, C.zacht); v.r(x + s * (7 + t * 2.4), y - 1, g, g, C.zacht); }
}
/** Een sprong in 26 beelden: door de knieen, omhoog, uitrekken, landen. */
function boog(f, hoog = 20) {
  if (f < 4) return { y: 0, sq: [-1, -2, -3, -3][f], fase: 'buk' };
  if (f < 17) { const t = (f - 4) / 12; return { y: -4 * hoog * t * (1 - t), sq: t < .3 || t > .75 ? 2 : 0, fase: t < .5 ? 'op' : 'neer', t }; }
  if (f < 20) return { y: 0, sq: [-3, -2, -1][f - 17], fase: 'land', na: f - 17 };
  return { y: 0, sq: 0, fase: 'staan', na: f - 17 };
}

/* ================= 3 Dop: de stift ================= */
function dopLijf(b, q) {
  const sq = q.sq | 0, br = 14 + (sq <= -2 ? 2 : 0) - (sq >= 2 ? 2 : 0), x0 = -br / 2, h = 13 + sq, bodem = q.zit ? -2 : -4 - (q.kruk || 0), top = bodem - h, op = q.dop || 0;
  for (const [s, d] of [[-1, q.vl || [0, 0]], [1, q.vr || [0, 0]]]) {
    const hx = s * 3 - 1, fx = hx + d[0], fy = d[1];
    if (!q.zit) b.lijn(hx, bodem, fx, fy - 2, C.ink, 2);
    b.r(fx - 1, fy - 2, 5, 2, C.ink);
  }
  b.r(x0, top, br, h, C.wit); b.r(x0 + br - 3, top, 3, h, C.s); b.r(x0, bodem - 4, br, 2, C.a); b.r(x0 + br - 3, bodem - 4, 3, 2, C.d);
  if (op > 1) { b.r(-5, top - 2, 10, 2, C.s); b.r(2, top - 2, 3, 2, C.t); b.r(-3, top - 5, 6, 3, C.a); b.r(-2, top - 7, 5, 2, C.a); b.r(1, top - 5, 2, 3, C.d); b.r(0, top - 8, 2, 1, C.a); }
  if (!q.achter) { ogen(b, 0, top + 3, q.oog, q.kx, q.ky); mond(b, 0, top + 8, q.mond); if (q.blos) { b.r(-7, top + 8, 2, 1, C.g); b.r(5, top + 8, 2, 1, C.g); } }
  if (!q.zonderDop) dop(b, 0, top + 2 - op, br, q.scheef || 0);
  arm(b, x0 - 1, top + 7, q.al || [-2, 4]); arm(b, x0 + br, top + 7, q.ar || [2, 4]);
}
function dop(b, x, y, br, scheef = 0) {
  const x0 = x - br / 2 - 1 + scheef;
  b.r(x0, y - 7, br + 2, 7, C.a); b.r(x0 + 1, y - 9, br, 2, C.a); b.r(x0, y - 7, 2, 7, C.l); b.r(x0 + br - 2, y - 7, 4, 7, C.d); b.r(x0 + br - 2, y - 9, 3, 2, C.d);
  b.r(x0 + br, y - 5, 4, 2, C.d); b.r(x0 + br + 2, y - 5, 2, 8, C.a);
}

/** Zijn vilten punt, voor als de dop eraf is. */
function vilt(b, top) { b.r(-5, top - 2, 10, 2, C.s); b.r(2, top - 2, 3, 2, C.t); b.r(-3, top - 5, 6, 3, C.a); b.r(-2, top - 7, 5, 2, C.a); b.r(1, top - 5, 2, 3, C.d); b.r(0, top - 8, 2, 1, C.a); }
/* ---- dezelfde Dop in zestien pixels, voor naast de hoesjes ---- */
function kleinLijf(b, q) {
  const sq = Math.max(-2, Math.min(1, q.sq | 0)), h = 8 + sq, bodem = q.zit ? -1 : -2 - (q.kruk || 0), top = bodem - h, br = 9 + (sq <= -2 ? 2 : 0), x0 = -(br - 1) / 2, op = q.dop || 0;
  for (const [s, d] of [[-1, q.vl || [0, 0]], [1, q.vr || [0, 0]]]) {
    const hx = s * 2, fx = hx + d[0], fy = d[1];
    if (!q.zit) b.lijn(hx, bodem, fx, fy - 1, C.ink);
    b.r(q.kx > 0 ? fx : s < 0 ? fx - 1 : fx, fy - 1, 2, 1, C.ink);
  }
  b.r(x0, top, br, h, C.wit); b.r(x0 + br - 2, top, 2, h, C.s); b.r(x0, bodem - 2, br, 1, C.a); b.r(x0 + br - 2, bodem - 2, 2, 1, C.d);
  if (op > 1 || q.zonderDop) { b.r(-3, top - 1, 7, 1, C.s); b.r(-2, top - 3, 5, 2, C.a); b.r(1, top - 3, 2, 2, C.d); b.r(-1, top - 4, 3, 1, C.a); }
  if (!q.achter) {
    const k = Math.sign(q.kx || 0), y = top + 2 + (sq <= -2 ? -1 : 0), my = y + 2;
    if (q.oog === 'dicht' || q.oog === 'slaap') { b.r(-3 + k, y + 1, 2, 1, N); b.r(2 + k, y + 1, 2, 1, N); }
    else if (q.oog === 'blij') for (const m of [-2, 2]) { b.p(m - 1, y + 1, N); b.p(m, y, N); b.p(m + 1, y + 1, N); }
    else if (q.oog === 'x') for (const m of [-2, 2]) { b.p(m - 1, y - 1, N); b.p(m + 1, y - 1, N); b.p(m, y, N); b.p(m - 1, y + 1, N); b.p(m + 1, y + 1, N); }
    else { const g = q.oog === 'groot' ? 3 : 2, yy = y - (g - 2) + (q.ky > 0 ? 0 : 0); b.r(-2 + k, yy, 1, g, N); b.r(2 + k, yy, 1, g, N); }
    if (q.mond === 'open') { b.r(-1 + k, my, 3, 1, N); b.p(k, my + 1, N); } else if (q.mond === 'o') b.p(k, my, N); else if (q.mond === 'recht') b.r(k, my, 1, 1, N); else b.r(-0 + k, my, 1, 1, N);
    if (q.blos) { b.p(-4, my, C.g); b.p(4, my, C.g); }
  }
  if (!q.zonderDop) kleinDop(b, 0, top + 1 - op, br, q.scheef || 0);
  const hand = (x, y, d) => b.lijn(x, y, x + d[0], y + d[1], C.ink);
  hand(x0 - 1, top + 4, q.al || [-1, 1]); hand(x0 + br, top + 4, q.ar || [1, 1]);
}
function kleinDop(b, x, y, br, scheef = 0) {
  const x0 = Math.round(x) - (br - 1) / 2 - 1 + scheef;
  b.r(x0, y - 4, br + 2, 4, C.a); b.r(x0 + 1, y - 5, br, 1, C.a); b.r(x0, y - 4, 1, 4, C.l); b.r(x0 + br, y - 4, 2, 4, C.d); b.r(x0 + br - 1, y - 5, 2, 1, C.d);
  b.r(x0 + br + 2, y - 3, 1, 1, C.d); b.r(x0 + br + 3, y - 3, 1, 4, C.a);
}
/* alle maten waarin de grote en de kleine verschillen */
const GROOT = { lijf: dopLijf, dop, naam: 'groot', kopT: 17, bol: 12, op: 20, br: 14, hoed: 9, arm: 1, spring: 24, juich: 13, voet: [5, 4], poot: 3 };
const KLEIN = { lijf: kleinLijf, dop: kleinDop, naam: 'klein', kopT: 10, bol: 7, op: 11, br: 9, hoed: 5, arm: .5, spring: 11, juich: 7, voet: [3, 2], poot: 1 };
/** Het kunstje: een ballon van inkt uit zijn eigen punt, en zijn dop als parachute. */
function ballon(M, v, x, y, f, o = {}) {
  f %= 104;
  const A = (a, b) => [Math.round(a * M.arm), Math.round(b * M.arm)], P = (a, b) => [Math.round(a * (M.arm === 1 ? 1 : .6)), Math.round(b * (M.arm === 1 ? 1 : .6))];
  const lijf = (dx, dy, q, opt) => stempel(v, x + dx, y + dy, b => M.lijf(b, q), opt), punt = M.kopT + (M.arm === 1 ? 8 : 4);
  const zacht = t => { t = Math.max(0, Math.min(1, t)); return t * t * (3 - 2 * t); };
  if (f < 4) return lijf(0, 0, { sq: [-1, -2, -2, -3][f], oog: 'dicht', mond: 'o', al: A(-4, 2), ar: A(4, 2) });
  if (f < 62) {
    // drie keer flink blazen, en bij elke keer wordt hij groter
    const bl = Math.min(1, (f - 4) / 22), puf = f < 26 ? (f - 4) % 7 : 9, stap = f < 26 ? Math.floor((f - 4) / 7) + Math.min(1, puf / 4) : 3.2, r = Math.max(1, M.bol * Math.min(1, stap / 3.2));
    const op = f < 30 ? 0 : -M.op * zacht((f - 30) / 28), wieg = f < 30 ? 0 : Math.sin((f - 30) * .3) * 2.4 * M.arm, trap = Math.sin(f * .9);
    const q = f < 26 ? { sq: puf < 3 ? 1 : -1, oog: puf < 4 ? 'dicht' : 'open', ky: -1, mond: 'o', blos: puf < 4, al: A(-4, puf < 3 ? -2 : 2), ar: A(4, puf < 3 ? -2 : 2) }
      : f < 30 ? { oog: 'groot', mond: 'open', al: A(-5, -2), ar: A(5, -2) }
      : { sq: 1, oog: f > 40 && f < 56 ? 'blij' : 'groot', mond: 'open', blos: f > 40, ky: 1, vl: P(-1 + trap * 2, 2 + trap), vr: P(1 + trap * 2, 2 - trap), al: A(-5, f % 6 < 3 ? -5 : -3), ar: A(5, f % 6 < 3 ? -3 : -5) };
    const top = y + op - punt - (q.sq | 0) + 1, cx = x + wieg, wieb = f > 26 ? Math.round(Math.sin(f * .7)) * (M.arm === 1 ? 1 : 0) : 0;
    stempel(v, cx, top, b => {
      const rx = r + wieb * .5, ry = r - wieb * .5 + 1;
      b.bol(0, -ry, rx, ry, C.balD);
      if (r > 2.5) { b.bol(-Math.round(r * .12), -ry - r * .12, rx * .84, ry * .84, C.bal); b.r(-Math.round(r * .55), -ry - Math.round(r * .5), Math.max(1, Math.round(r * .2)), Math.max(1, Math.round(r * .42)), C.balL); b.r(-Math.round(r * .55) + Math.max(1, Math.round(r * .2)), -ry - Math.round(r * .62), Math.max(1, Math.round(r * .2)), Math.max(1, Math.round(r * .2)), C.balL); }
      b.r(-1, -1, M.arm === 1 ? 2 : 3, 2, C.balD);
    }, { om: 0 });
    lijf(wieg, op, { ...q, zonderDop: true, dop: 9 });
    // zijn dop staat als een hoedje op de ballon
    return stempel(v, cx, top - r * 2 + (M.arm === 1 ? 2 : 1), b => M.dop(b, 0, 1, M.br), { hoek: Math.sin(f * .3) * .12, om: 0 });
  }
  const hoog = -M.op;
  if (f < 66) {
    // plof
    const k = f - 62, top = y + hoog - punt - M.bol;
    lijf(0, hoog + k * k * .6, { oog: 'groot', mond: 'o', zonderDop: true, dop: 9, al: A(-5, -5), ar: A(5, -5), vl: P(-3, 1), vr: P(3, 1) });
    stempel(v, x, top - M.bol + k * 1.5, b => M.dop(b, 0, 1, M.br), { hoek: k * .25, om: 0 });
    for (let i = 0; i < 12; i++) { const a = i * TAU / 12, g = M.bol * (.9 + k * .45), gr = k < 2 && M.arm === 1 ? 2 : 1; v.r(x + Math.cos(a) * g, top + Math.sin(a) * g + k * k * .4, gr, gr, i % 3 ? C.bal : C.balD); }
    return;
  }
  if (f < 92) {
    // de dop vangt lucht en hij schommelt eraan omlaag
    const t = (f - 66) / 26, dy = (hoog + 6 * M.arm) * (1 - zacht(t)), hk = Math.sin(t * Math.PI * 3.5) * .3 * (1 - t * .5), dx = Math.sin(hk) * M.kopT * -.6, breed = f < 68 ? M.br + 2 : M.br + (M.arm === 1 ? 12 : 6);
    const pt = y + dy - M.kopT - (M.arm === 1 ? 13 : 7), px = x + Math.sin(hk) * M.kopT * .5;
    const hl = [x + dx - (M.br / 2 + 3 * M.arm), y + dy - M.kopT + 2], hr = [x + dx + (M.br / 2 + 3 * M.arm), y + dy - M.kopT + 2];
    v.lijn(px - breed / 2, pt, hl[0], hl[1], C.ink2); v.lijn(px + breed / 2, pt, hr[0], hr[1], C.ink2);
    lijf(dx, dy, { oog: 'blij', mond: 'open', blos: true, zonderDop: true, dop: 9, al: A(-3, -7), ar: A(3, -7), vl: P(-1 - hk * 6, 1), vr: P(1 - hk * 6, 1) }, { hoek: -hk * .5, om: M.arm === 1 ? -20 : -10 });
    return stempel(v, px, pt + 1, b => M.dop(b, 0, 1, breed), { hoek: hk * .8, om: 0 });
  }
  // geland: de dop ploft over zijn ogen, hij duwt hem recht
  const k = f - 92;
  if (k < 2) { lijf(0, 0, { sq: -3, oog: 'dicht', mond: 'o', zonderDop: true, dop: 9, al: A(-5, 1), ar: A(5, 1) }); if (M.arm === 1) stof(v, x, y, k); return stempel(v, x, y - punt - (M.arm === 1 ? 4 : 1) + k * 2, b => M.dop(b, 0, 1, M.br), { om: 0 }); }
  if (k < 6) return lijf(0, 0, { sq: k < 4 ? -2 : -1, dop: M.arm === 1 ? -5 : -2, oog: 'dicht', mond: 'recht', al: A(-3, 3), ar: A(3, 3) });
  lijf(0, 0, { sq: k < 8 ? 1 : 0, dop: k < 8 ? 2 : 0, oog: 'blij', mond: 'open', blos: true, al: A(-4, -6), ar: A(4, -6) });
  if (k < 11) for (const s of [-1, 1]) ster(v, x + s * (M.br / 2 + 7 * M.arm + 2), y - M.kopT - 8 * M.arm, k < 9 ? (M.arm === 1 ? 2 : 1) : 1);
}
const stift = { lijf: dopLijf, kunst: (v, x, y, f) => ballon(GROOT, v, x, y, f) };

function mens(wie, v, x, y, anim, f, o) {
  const T = wie.lijf, is3 = wie === stift, zet = (q, dx = 0, dy = 0, opt) => { if (!o.kaal) schaduw(v, x + dx, y, 14 + dy * .2); stempel(v, x + dx, y + dy, b => T(b, q), opt); };
  if (anim === 'ren') {
    const a = f % 6 * TAU / 6, voet = d => [Math.round(Math.cos(a + d) * 5), Math.min(0, -Math.round(Math.sin(a + d) * 4))], op = [0, -1, -2, 0, -1, -2][f % 6];
    if (!o.kaal) stof(v, x - 4, y, f % 6, -1);
    return zet({ vl: voet(0), vr: voet(Math.PI), al: [Math.round(-Math.cos(a) * 4) - 1, 2], ar: [Math.round(Math.cos(a) * 4) + 1, 2], oog: f % 40 > 37 ? 'dicht' : 'open', kx: 1, punt: -2 + (op ? 1 : 0), dop: op < -1 ? 1 : 0, mond: 'open' }, 0, op, { hoek: .1, om: 0 });
  }
  if (anim === 'spring') {
    const k = f % 30, s = boog(Math.min(k, 25), 24), hoog = s.fase === 'op' || s.fase === 'neer';
    if (s.na !== undefined && !o.kaal) stof(v, x, y, s.na);
    return zet({ sq: s.sq, vl: hoog ? [-3, -3] : [-1, 0], vr: hoog ? [3, -1] : [1, 0], al: hoog ? [-4, -5] : [-4, 2], ar: hoog ? [4, -5] : [4, 2], oog: s.fase === 'op' ? 'blij' : hoog ? 'groot' : 'open', mond: hoog ? 'open' : 'lach', punt: s.fase === 'op' ? -2 : s.fase === 'neer' ? 2 : 0, dop: s.fase === 'neer' ? 4 : s.fase === 'land' ? 0 : 0 }, 0, s.y);
  }
  if (anim === 'juich') {
    const k = f % 40, h = k % 20, hoogte = h < 12 ? -Math.sin(h / 12 * Math.PI) * 13 : 0, draai = k >= 20 && h < 12 ? [1, .8, .4, -.4, -.8, -1, -1, -.8, -.4, .4, .8, 1][h] : 1, op = h % 4 < 2;
    zet({ sq: h > 11 && h < 14 ? -2 : 0, al: [-4, op ? -7 : -5], ar: [4, op ? -5 : -7], vl: hoogte ? [-3, -2] : 0, vr: hoogte ? [3, -2] : 0, oog: 'blij', mond: 'open', blos: true, achter: draai < 0, dop: h > 8 && h < 12 ? 3 : 0 }, 0, hoogte, { sx: draai });
    if (!o.kaal) { confetti(v, x - 16, y - 4, k - 4); confetti(v, x + 16, y - 4, k - 24); }
    return;
  }
  if (anim === 'slaap') return zet({ zit: true, sq: Math.sin(f * .16) > 0 ? -1 : -2, vl: [-3, 0], vr: [3, 0], al: [-2, 4], ar: [2, 4], oog: 'slaap', mond: 'recht' });
  if (anim === 'kunst') { if (!o.kaal) schaduw(v, x, y, 14); return wie.kunst(v, x, y, f); }
  // rust: ademen, knipperen, rondkijken en af en toe wuiven
  const k = f % 96, wuif = k > 60 && k < 80;
  zet({ sq: k % 16 < 8 ? 0 : -1, oog: k === 22 || k === 23 || k === 52 ? 'dicht' : wuif ? 'blij' : 'open', kx: o.kx ?? (k > 28 && k < 38 ? 1 : k > 40 && k < 50 ? -1 : 0), ky: o.ky || 0, punt: k % 16 < 8 ? 0 : 1, ar: wuif ? [k % 4 < 2 ? 5 : 2, -8] : [2, 4], mond: wuif ? 'open' : 'lach', dop: k > 84 && k < 88 ? 2 : 0 });
}
/* ---- wat hij doet terwijl een download bezig is ---- */
/** Een blokje om op te zitten; hij wordt er zelf voor getekend, met zijn benen ervoor. */
function kruk(v, x, y, b, h) { stempel(v, x, y, q => { q.r(-b, -h, b * 2, h, C.d); q.r(-b, -h, b * 2, 2, C.a); }); }
/** Benen die om de beurt naar voren zwaaien; f loopt rond in zestien. */
const bungel = (f, g) => { const z = Math.sin(f * TAU / 16); return [-1, 1].map(s => [Math.round((s * .5 - s * z) * g), -1 - Math.round(Math.max(0, -s * z) * g * .7)]); };
/** Warmlopen: op de plaats rennen, uitrekken, twee hupjes. */
function warm(f) {
  if (f < 12) {
    const k = f % 6, til = [-2, -4, -2][k % 3], l = k < 3;
    return { q: { vl: [0, l ? til : 0], vr: [0, l ? 0 : til], al: [-3, l ? -1 : 3], ar: [3, l ? 3 : -1], oog: 'open', mond: 'open' }, dy: [0, -1, -1][k % 3], hoek: 0 };
  }
  if (f < 24) {
    const i = f - 12, vol = i > 1 && i < 10, a = vol ? [3, -12] : [6, -3];
    return { q: { sq: vol ? 2 : 0, al: [-a[0], a[1]], ar: a, oog: vol ? 'dicht' : 'open', mond: vol ? 'o' : 'lach', vl: [-1, 0], vr: [1, 0] }, dy: 0, hoek: vol ? (i < 6 ? -.17 : .17) : 0 };
  }
  const j = (f - 24) % 6, y = [0, -4, -7, -4, 0, 0][j], los = y < 0;
  return { q: { sq: [-3, 2, 1, 0, -3, -1][j], vl: los ? [-2, -2] : [-1, 0], vr: los ? [2, -2] : [1, 0], al: los ? [-4, -6] : [-4, 2], ar: los ? [4, -6] : [4, 2], oog: los ? 'blij' : 'open', mond: los ? 'open' : 'lach', blos: f > 29 }, dy: y, hoek: 0 };
}
/** Rennen zoals in ren, met de armen zoals het werk het vraagt. */
function loop(f, arm) {
  const a = f % 6 * TAU / 6, voet = d => [Math.round(Math.cos(a + d) * 5), Math.min(0, -Math.round(Math.sin(a + d) * 4))], op = [0, -1, -2, 0, -1, -2][f % 6];
  return { q: { vl: voet(0), vr: voet(Math.PI), kx: 1, dop: op < -1 ? 1 : 0, ...arm(a) }, dy: op };
}
const HOOG = { al: [-3, -17], ar: [3, -17] };
const LOS = { vl: [-3, -3], vr: [3, -1] };

/** De bewegingen van de kleine Dop. */
function mini(v, x, y, anim, f, o = {}) {
  const zet = (q, dx = 0, dy = 0, opt) => stempel(v, x + dx, y + dy, b => kleinLijf(b, q), opt);
  if (anim === 'zit') { const [l, r] = bungel(f % 16, 1); kruk(v, x, y, 4, 4); return zet({ kruk: 3, vl: l, vr: r, al: [-1, 3], ar: [1, 3], oog: f === 22 || f === 23 ? 'dicht' : 'open' }); }
  if (anim === 'warm') { const w = warm(f % 36), k = a => a && [Math.round(a[0] * .5), Math.round(a[1] * .5)]; return zet({ ...w.q, vl: k(w.q.vl), vr: k(w.q.vr), al: k(w.q.al), ar: k(w.q.ar) }, 0, Math.round(w.dy * .5)); }
  if (anim === 'draag' || anim === 'zoek') {
    const k = f % 6, a = k * TAU / 6, voet = d => [Math.round(Math.cos(a + d) * 3), Math.min(0, -Math.round(Math.sin(a + d) * 2.2))], op = [0, -1, -1, 0, -1, -1][k];
    return zet({ vl: voet(0), vr: voet(Math.PI), kx: 1, ...(anim === 'draag' ? { al: [-1, -8], ar: [1, -8] } : { al: [-2, 1], ar: [3, 0] }) }, 0, op);
  }
  if (anim === 'draaglucht') return zet({ al: [-1, -8], ar: [1, -8], vl: [-1, -1], vr: [2, 0], mond: 'open' });
  if (anim === 'draagland') return zet({ sq: -2, al: [-1, -8], ar: [1, -8], vl: [-1, 0], vr: [1, 0], mond: 'recht' });
  if (anim === 'zoeklucht') return zet({ al: [-2, -2], ar: [3, -1], vl: [-1, -1], vr: [2, 0], mond: 'o' });
  if (anim === 'ren') {
    const k = f % 6, a = k * TAU / 6, voet = d => [Math.round(Math.cos(a + d) * 3), Math.min(0, -Math.round(Math.sin(a + d) * 2.2))], op = [0, -1, -1, 0, -1, -1][k];
    return zet({ vl: voet(0), vr: voet(Math.PI), al: [-1 - (Math.cos(a) > 0 ? 1 : 0), Math.cos(a) > 0 ? 0 : 1], ar: [1 + (Math.cos(a) > 0 ? 0 : 1), Math.cos(a) > 0 ? 1 : 0], kx: 1, dop: k === 2 || k === 5 ? 1 : 0, mond: 'open' }, 0, op);
  }
  if (anim === 'spring') {
    const s = boog(Math.min(f % 26, 25), 9), hoog = s.fase === 'op' || s.fase === 'neer';
    return zet({ sq: s.sq, vl: hoog ? [-1, -1] : [0, 0], vr: hoog ? [2, 0] : [0, 0], al: hoog ? [-2, -3] : [-2, 1], ar: hoog ? [2, -3] : [2, 1], oog: s.fase === 'op' ? 'blij' : 'open', mond: hoog ? 'open' : 'lach', dop: s.fase === 'neer' ? 2 : 0 }, 0, s.y);
  }
  if (anim === 'juich') {
    const h = f % 14, hoogte = h < 10 ? -Math.round(Math.sin(h / 10 * Math.PI) * 6) : 0, op = f % 4 < 2;
    return zet({ sq: h > 9 && h < 12 ? -2 : 0, al: [-2, op ? -4 : -3], ar: [2, op ? -3 : -4], vl: hoogte ? [-1, -1] : 0, vr: hoogte ? [1, -1] : 0, oog: 'blij', mond: 'open', blos: true, dop: h > 6 && h < 10 ? 2 : 0 }, 0, hoogte);
  }
  if (anim === 'land') return zet({ sq: -2, al: [-2, 0], ar: [2, 0], oog: 'dicht', mond: 'recht', vl: [-1, 0], vr: [1, 0] });
  if (anim === 'lucht') return zet({ al: [-2, -3], ar: [2, -3], vl: [-1, -1], vr: [2, 0], mond: 'open', oog: 'open', dop: 1 });
  if (anim === 'slaap') { const adem = Math.sin((f % 36) / 36 * TAU) > 0 ? 0 : -1; return zet({ zit: true, sq: adem, vl: [-1, 0], vr: [1, 0], al: [-1, 2], ar: [1, 2], oog: 'slaap', mond: 'recht', scheef: 0 }); }
  if (anim === 'klim') { const k = f % 4; return zet({ achter: false, kx: 1, al: k < 2 ? [-1, 1] : [-1, 0], ar: k < 2 ? [2, -4] : [2, -1], vl: k < 2 ? [1, -1] : [0, 0], vr: k < 2 ? [1, 0] : [2, -2], oog: 'open', ky: 0, mond: 'lach' }, 0, k % 2 ? -1 : 0); }
  if (anim === 'zwaai') { return zet({ oog: 'blij', mond: 'open', ar: [f % 4 < 2 ? 2 : 1, -4], al: [-1, 1] }); }
  if (anim === 'dicht') return zet({ oog: 'dicht' });
  if (anim === 'val') return zet({ zit: true, vl: [-1, 0], vr: [1, 0], al: [-2, 1], ar: [2, 1], oog: 'x', mond: 'recht', scheef: 1 });
  if (anim === 'kunst') return ballon(KLEIN, v, x, y, f);
  const k = f % 48; // rust: ademen, knipperen, rondkijken
  return zet({ sq: k % 16 < 8 ? 0 : -1, oog: k === 11 || k === 26 ? 'dicht' : 'open', kx: k > 30 && k < 37 ? 1 : k > 38 && k < 45 ? -1 : 0 });
}


/** De grote Dop: de losse houdingen, en de rest uit de gedeelde bewegingen. */
function groot(v, x, y, anim, f) {
  const zet = (q, dy = 0) => stempel(v, x, y + dy, b => dopLijf(b, q));
  if (anim === 'dicht') return zet({ oog: 'dicht' });
  if (anim === 'lucht') return zet({ al: [-4, -5], ar: [4, -5], vl: [-3, -3], vr: [3, -1], oog: 'groot', mond: 'open', dop: 2 });
  if (anim === 'land') return zet({ sq: -3, al: [-4, 1], ar: [4, 1], vl: [-2, 0], vr: [2, 0], oog: 'dicht', mond: 'recht' });
  if (anim === 'klim') { const k = f % 4; return zet({ kx: 1, al: k < 2 ? [-2, 3] : [-2, 1], ar: k < 2 ? [4, -9] : [4, -3], vl: k < 2 ? [2, -3] : [0, 0], vr: k < 2 ? [2, 0] : [3, -4], oog: 'open', mond: 'lach' }, k % 2 ? -2 : 0); }
  if (anim === 'val') return zet({ zit: true, sq: -1, vl: [-4, 0], vr: [4, 0], al: [-4, 3], ar: [4, 3], oog: 'x', mond: 'recht', scheef: 3 });
  if (anim === 'zwaai') return zet({ oog: 'blij', mond: 'open', ar: [f % 4 < 2 ? 5 : 2, -8] });
  if (anim === 'zit') {
    const [l, r] = bungel(f % 16, 4);
    kruk(v, x, y, 8, 9);
    return zet({ kruk: 7, vl: l, vr: r, al: [-3, 5], ar: [3, 5], oog: f === 22 || f === 23 ? 'dicht' : 'open', ky: f % 16 < 8 ? 1 : 0, mond: 'lach' });
  }
  if (anim === 'warm') { const w = warm(f % 36); return stempel(v, x, y + w.dy, b => dopLijf(b, w.q), { hoek: w.hoek, om: 0 }); }
  if (anim === 'draag') { const w = loop(f, () => ({ ...HOOG, oog: 'open', mond: 'lach' })); return stempel(v, x, y + w.dy, b => dopLijf(b, w.q), { hoek: .1, om: 0 }); }
  if (anim === 'zoek') { const w = loop(f, a => ({ al: [Math.round(-Math.cos(a) * 4) - 1, 2], ar: [6, 0], oog: 'groot', ky: 1, mond: 'o' })); return stempel(v, x, y + w.dy, b => dopLijf(b, w.q), { hoek: .1, om: 0 }); }
  if (anim === 'draaglucht') return zet({ ...HOOG, ...LOS, oog: 'groot', mond: 'open', dop: 1 });
  if (anim === 'draagland') return zet({ ...HOOG, sq: -3, vl: [-2, 0], vr: [2, 0], oog: 'dicht', mond: 'recht' });
  if (anim === 'zoeklucht') return zet({ ...LOS, al: [-4, -4], ar: [6, -2], oog: 'groot', mond: 'o', dop: 2 });
  return mens(stift, v, x, y, anim, f, { kaal: true });
}
const REEKS = {
  groot: { rust: 96, dicht: 1, ren: 6, lucht: 1, land: 1, juich: 40, slaap: 40, val: 1, klim: 4, zwaai: 4, kunst: 104, zit: 32, warm: 36, draag: 6, draaglucht: 1, draagland: 1, zoek: 6, zoeklucht: 1 },
  klein: { rust: 48, dicht: 1, ren: 6, lucht: 1, land: 1, juich: 14, slaap: 36, val: 1, klim: 4, zwaai: 4, kunst: 104, zit: 32, warm: 36, draag: 6, draaglucht: 1, draagland: 1, zoek: 6, zoeklucht: 1 },
};
const speel = (v, maat, x, y, anim, f) => (maat === 'groot' ? groot : mini)(v, x, y, anim, f);

/* Kleurnummers in het bestand; 0 is doorzichtig. Dezelfde volgorde staat in Dop.java. */
const verfpot = () => [C.ink, N, C.a, C.d, C.l, C.wit, C.s, C.t, C.g, C.y, C.zacht, C.ink2, C.bal, C.balL, C.balD];
function schrijf(pad) {
  const nr = new Map(verfpot().map((c, i) => [kleur(c), i + 1])); nr.set(kleur('#ffffff'), 6);
  const B = 128, H = 128, X = 64, Y = 112, beelden = [], ken = new Map(), kop = [];
  for (const maat of ['groot', 'klein']) {
    kop.push(Object.keys(REEKS[maat]).length);
    for (const [naam, n] of Object.entries(REEKS[maat])) {
      const rij = [];
      for (let f = 0; f < n; f++) {
        const v = new Veld(B, H); speel(v, maat, X, Y, naam, f);
        let l = B, t = H, r = -1, o = -1;
        v.d.forEach((k, i) => { if (k) { const x = i % B, y = i / B | 0; l = Math.min(l, x); r = Math.max(r, x); t = Math.min(t, y); o = Math.max(o, y); } });
        if (l === 0 || t === 0 || r === B - 1 || o === H - 1) throw new Error(naam + ' ' + f + ' past niet');
        const uit = [r - l + 1, o - t + 1, X - l, Y - t];
        let vorig = -1, lang = 0;
        const klaar = () => { if (lang) uit.push(vorig << 4 | lang - 1); lang = 0; };
        for (let y = t; y <= o; y++) for (let x = l; x <= r; x++) {
          const k = v.d[y * B + x], i = k ? nr.get(k) : 0;
          if (i === undefined) throw new Error('kleur ' + k.toString(16) + ' in ' + naam + ' ' + f);
          if (i !== vorig || lang === 16) { klaar(); vorig = i; }
          lang++;
        }
        klaar();
        const id = uit.join(); if (!ken.has(id)) { ken.set(id, beelden.length); beelden.push(uit); } rij.push(ken.get(id));
      }
      kop.push(naam.length, ...Buffer.from(naam), n); for (const i of rij) kop.push(i >> 8, i & 255);
    }
  }
  const data = [...kop, beelden.length >> 8, beelden.length & 255]; for (const b of beelden) data.push(b.length >> 8, b.length & 255, ...b);
  require('fs').writeFileSync(pad, Buffer.from(data));
  return beelden.length + ' beeldjes, ' + data.length + ' bytes';
}
function png(pad, v, k) {
  const z = require('zlib'), W = v.w * k, H = v.h * k, raw = Buffer.alloc((W * 3 + 1) * H), d = new Uint8Array(v.d.buffer);
  for (let y = 0; y < H; y++) { let o = y * (W * 3 + 1) + 1; for (let x = 0; x < W; x++) { const i = ((y / k | 0) * v.w + (x / k | 0)) * 4; raw[o++] = d[i]; raw[o++] = d[i + 1]; raw[o++] = d[i + 2]; } }
  const stuk = (t, b) => { const q = Buffer.concat([Buffer.from(t), b]), l = Buffer.alloc(4), c = Buffer.alloc(4); l.writeUInt32BE(b.length); c.writeUInt32BE(z.crc32(q)); return Buffer.concat([l, q, c]); };
  const h = Buffer.alloc(13); h.writeUInt32BE(W); h.writeUInt32BE(H, 4); h[8] = 8; h[9] = 2;
  require('fs').writeFileSync(pad, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), stuk('IHDR', h), stuk('IDAT', z.deflateSync(raw)), stuk('IEND', Buffer.alloc(0))]));
}
if (require.main === module) {
  const [, , wat, uit, maat, namen, beelden, schaal] = process.argv;
  if (wat === 'vel') {
    verf('#ff6242', false);
    const A = namen.split(','), F = beelden.split(',').map(Number), B = maat === 'groot' ? 60 : 34, H = maat === 'groot' ? 84 : 46, v = new Veld(B * F.length, H * A.length);
    v.leeg(C.papier);
    A.forEach((a, r) => F.forEach((f, i) => { v.r(i * B, r * H + H - 4, B, 1, C.ink); speel(v, maat, i * B + B / 2, r * H + H - 4, a, f % REEKS[maat][a]); }));
    png(uit, v, +schaal || 2);
  } else console.log(schrijf(require('path').join(__dirname, '../assets/dop.bin')));
}
module.exports = { Veld, speel, verf, C, REEKS, png };
