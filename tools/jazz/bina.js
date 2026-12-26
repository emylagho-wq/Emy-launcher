// Jana model Honda Jazz: ../../app/src/main/assets/kereta/{jazz.bin,warna.png,bahan.png}
// Guna: node bina.js   (perlukan playwright untuk melukis tekstur)
const fs = require('fs'), path = require('path');
const OUT = path.join(__dirname, '../../app/src/main/assets/kereta');
const { sin, cos, PI, abs, max, min, sqrt, pow, floor } = Math;
const lic = (a, b, x) => { const t = max(0, min(1, (x - a) / (b - a))); return t * t * (3 - 2 * t); };

// ---------- Badan: kontur sisi [z, y, jejari bulat, eksponen] ----------
const K = [
  [1.84, 0.20, .14, 3.0], [1.965, 0.27, .30, 2.7], [2.02, 0.42, .42, 2.5], [2.028, 0.58, .46, 2.5], [2.0, 0.71, .46, 2.5],
  [1.92, 0.80, .34, 2.5], [1.72, 0.875, .18, 2.7], [1.40, 0.955, .15, 2.9], [1.10, 1.015, .15, 3.0], [0.98, 1.055, .20, 3.0],
  [0.78, 1.17, .34, 3.0], [0.50, 1.325, .34, 3.0], [0.24, 1.44, .28, 3.0], [-0.04, 1.503, .22, 3.0], [-0.42, 1.518, .20, 3.1],
  [-0.90, 1.497, .19, 3.1], [-1.35, 1.448, .18, 3.1], [-1.66, 1.402, .16, 3.0], [-1.735, 1.382, .16, 3.0], [-1.715, 1.335, .22, 3.0],
  [-1.76, 1.215, .30, 3.0], [-1.835, 1.04, .34, 3.0], [-1.885, 0.93, .36, 3.0], [-1.90, 0.80, .38, 3.0], [-1.93, 0.66, .40, 2.8],
  [-1.94, 0.45, .40, 2.7], [-1.88, 0.29, .30, 2.8], [-1.70, 0.21, .14, 3.0], [-0.9, 0.19, .10, 4], [0, 0.185, .10, 4], [0.9, 0.185, .10, 4],
];
const RD = 1.265, RB = -1.265, JJ = 0.305, ARK = 0.352;
function catmull(p0, p1, p2, p3, t) {
  const d = (a, b) => max(1e-4, pow((a[0] - b[0]) ** 2 + (a[1] - b[1]) ** 2, .25));
  const a = d(p0, p1), b = d(p1, p2), c = d(p2, p3);
  return p1.map((_, i) => {
    let m1 = b * ((p1[i] - p0[i]) / a - (p2[i] - p0[i]) / (a + b) + (p2[i] - p1[i]) / b);
    let m2 = b * ((p2[i] - p1[i]) / b - (p3[i] - p1[i]) / (b + c) + (p3[i] - p2[i]) / c);
    const t2 = t * t, t3 = t2 * t;
    return (2 * t3 - 3 * t2 + 1) * p1[i] + (t3 - 2 * t2 + t) * m1 + (-2 * t3 + 3 * t2) * p2[i] + (t3 - t2) * m2;
  });
}
function kontur(n) {
  const h = [], N = K.length;
  for (let i = 0; i < N; i++) for (let k = 0; k < 40; k++) h.push(catmull(K[(i + N - 1) % N], K[i], K[(i + 1) % N], K[(i + 2) % N], k / 40));
  h.push(h[0]);
  const L = [0];
  for (let i = 1; i < h.length; i++) L.push(L[i - 1] + Math.hypot(h[i][0] - h[i - 1][0], h[i][1] - h[i - 1][1]));
  const o = []; let j = 1;
  for (let i = 0; i <= n; i++) {
    const s = L[L.length - 1] * i / n; while (j < L.length - 1 && L[j] < s) j++;
    const t = (s - L[j - 1]) / (L[j] - L[j - 1]); o.push(h[j - 1].map((v, q) => v + (h[j][q] - v) * t));
  }
  return o;
}
const pinggang = z => 0.955 + (0.95 - z) * 0.072;
const swage = z => 0.715 + (1.0 - z) * 0.075;      // garis tajam di sisi pintu
function lebar(z, y) {
  let w = 0.846;
  const b = pinggang(z);
  const kab = 1; // atas pinggang: kabin mengecil
  if (y > b - .03) w -= .022 * lic(b - .03, b + .03, y) * kab + max(0, y - b) * .345;
  if (y < .42) w -= .05 * ((.42 - y) / .22) ** 2;
  const m = lic(1.15, .7, z) * lic(-1.75, -1.4, z);
  const s = swage(z);
  w -= .034 * m * lic(s + .004, s - .05, y) * lic(.36, s - .10, y) ;
  w += .010 * m * lic(s - .02, s + .01, y) * lic(b, s + .03, y);
  w += .016 * lic(.50, .37, y) * m;                  // skirt
  for (const wz of [RD, RB]) { const d = Math.hypot(z - wz, y - JJ); w += .016 * lic(.50, .37, d); }
  w -= .05 * lic(1.35, 2.0, z) * lic(.5, .9, y);
  w -= .055 * lic(-1.2, -1.95, z);
  return w;
}
const V = [], I = [];
const bucu = (p, n, m) => { V.push(...p, ...n, m); return V.length / 7 - 1; };
function kisi(P, na, nb, mat, songsang) {   // P[a][b] = [x,y,z]; normal dari jiran, dikimpal ikut kedudukan
  const N = P.map(r => r.map(() => [0, 0, 0]));
  const kunci = p => p.map(v => Math.round(v * 5000)).join();
  const peta = new Map();
  for (let i = 0; i < na; i++) for (let j = 0; j < nb; j++) for (const [a, b, c] of [[[i, j], [i + 1, j], [i, j + 1]], [[i, j + 1], [i + 1, j], [i + 1, j + 1]]]) {
    const A = P[a[0]][a[1]], B = P[b[0]][b[1]], C = P[c[0]][c[1]];
    const u = B.map((v, q) => v - A[q]), w = C.map((v, q) => v - A[q]);
    let n = [u[1] * w[2] - u[2] * w[1], u[2] * w[0] - u[0] * w[2], u[0] * w[1] - u[1] * w[0]];
    if (songsang) n = n.map(v => -v);
    for (const Q of [A, B, C]) { const k = kunci(Q); const e = peta.get(k) || [0, 0, 0]; peta.set(k, e.map((v, q) => v + n[q])); }
  }
  const id = P.map(r => r.map(p => { const n = [...peta.get(kunci(p)) || [0, 1, 0]]; if (abs(p[0]) < 1e-5 && mat === 0) n[0] = 0; const l = Math.hypot(...n) || 1; return bucu(p, n.map(v => v / l), mat); }));
  for (let i = 0; i < na; i++) for (let j = 0; j < nb; j++) { I.push(id[i][j], id[i + 1][j], id[i][j + 1], id[i][j + 1], id[i + 1][j], id[i + 1][j + 1]); }
}
{
  const nt = 250, nf = 20, ns = 26, C = kontur(nt), P = [];
  for (const [cz, cy, r0, n] of C) {
    const sz = max(-1.45, min(1.45, cz * .82)), sy = cy > .56 ? .552 : .568;
    const L = Math.hypot(sz - cz, sy - cy), dz = (sz - cz) / L, dy = (sy - cy) / L, r = min(r0, L * .9), baris = [];
    for (let k = 0; k <= nf + ns; k++) {
      let d, f = 1;
      if (k <= nf) { const a = k / nf * PI / 2; f = pow(sin(a), 2 / n); d = r * (1 - pow(max(0, cos(a)), 2 / n)); } else d = r + (L - r) * (k - nf) / ns;
      const z = cz + dz * d, y = cy + dy * d; const x = f * lebar(z, y);
      // lurah bonet: dua garis tajam dari cermin ke lampu
      const bonet = y > .74 ? .016 * lic(1.02, 1.12, z) * lic(1.95, 1.75, z) * lic(.34 + (1.9 - z) * .12, .44 + (1.9 - z) * .12, x) * lic(.80, .60, x) : 0;
      baris.push([x, y + bonet, z]);
    }
    P.push(baris);
  }
  kisi(P, nt, nf + ns, 0, true);
}
// Pelapik ruang roda
for (const wz of [RD, RB]) {
  const P = []; for (let i = 0; i <= 28; i++) { const a = PI * (i / 28 * 1.3 - .15); P.push([[.80, JJ + ARK * sin(a), wz + ARK * cos(a)], [.50, JJ + ARK * sin(a), wz + ARK * cos(a)], [.50, JJ, wz]]); }
  kisi(P, 28, 2, 1, true);
}
function elips(cx, cy, cz, rx, ry, rz, mat, f = (x, y, z) => [x, y, z]) {
  const P = []; for (let i = 0; i <= 18; i++) { const r = []; for (let j = 0; j <= 24; j++) { const a = PI * i / 18, b = 2 * PI * j / 24; r.push(f(cx + rx * sin(a) * cos(b), cy + ry * cos(a), cz + rz * sin(a) * sin(b))); } P.push(r); }
  kisi(P, 18, 24, mat, true);
}
// Tembak sinar ke badan (sebelum alat tambahan) untuk cari permukaan
const NB = I.length;
function tembak(o, d) {
  let baik = 0;
  for (let q = 0; q < NB; q += 3) {
    const [A, B, C] = [0, 1, 2].map(k => { const v = I[q + k] * 7; return [V[v], V[v + 1], V[v + 2]]; });
    const s = (a, b) => a.map((v, i) => v - b[i]), x = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]], t = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    const e1 = s(B, A), e2 = s(C, A), h = x(d, e2), a = t(e1, h); if (abs(a) < 1e-10) continue;
    const w = s(o, A), u = t(w, h) / a; if (u < -1e-4 || u > 1.0001) continue;
    const c = x(w, e1), v = t(d, c) / a; if (v < -1e-4 || u + v > 1.0001) continue;
    const j = t(e2, c) / a; if (j > baik) baik = j;
  }
  return baik;
}
// Keratan profil disapu sepanjang laluan: titik(i) => senarai [x,y,z]
const sapu = (n, mat, titik) => { const P = []; for (let i = 0; i <= n; i++) { const t = titik(i / n); t.push(t[0]); P.push(t); } kisi(P, n, P[0].length - 1, mat, false); for (const T of [P[0], P[n]]) { const c = T.reduce((a, p) => a.map((v, q) => v + p[q] / T.length), [0, 0, 0]); kisi([T, T.map(() => c)], 1, T.length - 1, mat, false); } };
// Bibir hadapan Mugen: bahagian tengah warna badan, bilah hitam di penjuru
const muka = (a, y, e) => { const d = [sin(a), 0, cos(a)], j = tembak([0, y, .9], d) + e; return [d[0] * j, y, .9 + d[2] * j]; };
sapu(24, 2, t => { const a = t * .56; return [[...muka(a, .30, -.01)], [...muka(a, .245, .022)], [...muka(a, .205, .030)], [...muka(a, .20, -.06)]]; });
sapu(20, 4, t => { const a = .40 + t * .44, k = lic(0, .35, t), y = .200 + .055 * t * t, e = .020 + .050 * k; return [muka(a, y + .045 + .03 * k, -.02), muka(a, y + .030, e - .022), muka(a, y + .006, e), muka(a, y - .008, e - .004), muka(a, y - .012, -.05)]; });
// Skirt sisi
sapu(30, 2, t => { const z = .90 - t * 1.80, h = .035 * lic(.10, 0, t) + .035 * lic(.90, 1, t), w = lebar(z, .30); return [[w - .02, .33 - h, z], [w + .022 - h * .4, .275 - h * .5, z], [w + .034 - h * .5, .205, z], [w + .010, .165, z], [w - .12, .165, z]]; });
// Skirt belakang
const buntut = (a, y, e) => { const d = [sin(a), 0, -cos(a)], j = tembak([0, y, -.9], d) + e; return [d[0] * j, y, -.9 + d[2] * j]; };
sapu(24, 2, t => { const a = .42 + t * .42; return [buntut(a, .345, -.01), buntut(a, .285, .024), buntut(a, .215, .020), buntut(a, .21, -.06)]; });
// Sayap bumbung
{
  const bumbung = (x, z) => .9 + tembak([x, .9, z], [0, 1, 0]);
  const sayap = [[-1.42, -.006], [-1.52, .012], [-1.70, .034], [-1.855, .050], [-1.865, .038], [-1.76, .012], [-1.60, -.030], [-1.46, -.030]];
  sapu(28, 2, t => { const x = t * .60, e = lic(.86, 1, t); return sayap.map(([z, y]) => [x, bumbung(x, max(z, -1.58)) + y * (1 - e * .75) - .02 * e, z + .07 * t * t + (z < -1.7 ? .05 * e : 0)]); });
}
// Visor tingkap: jalur hitam timbul di atas tingkap sisi
{
  const g = [[.14, 1.386], [.05, 1.404], [-.20, 1.428], [-.50, 1.436], [-.85, 1.424], [-1.15, 1.394], [-1.36, 1.345]];
  sapu(45, 4, t => { const u = t * (g.length - 1), i = min(g.length - 2, floor(u)), f = u - i, z = g[i][0] + (g[i + 1][0] - g[i][0]) * f, y = g[i][1] + (g[i + 1][1] - g[i][1]) * f; const L = y => tembak([0, y, z], [1, 0, 0]), w = L(y), v = L(y - .05); return [[w - .03, y + .006, z], [w + .005, y, z], [v + .004 + .009 * lic(0, .15, t), y - .050, z], [v - .004, y - .052, z]]; });
}
// Cermin sisi hitam berkilat: bersegi, belakang rata; antena rod; pemegang pintu
const segi = (p, c, r) => p.map((v, i) => { const u = (v - c[i]) / r[i]; return c[i] + r[i] * Math.sign(u) * pow(abs(u), .72); });
elips(.972, 1.045, .70, .112, .068, .080, 4, (x, y, z) => { const p = segi([x, y, z], [.972, 1.045, .70], [.112, .068, .080]); return [p[0], p[1] + (p[0] - .97) * .12, max(p[2], .665)]; });
elips(.87, .990, .73, .07, .020, .035, 1);
elips(0, 1.452, -1.36, .026, .016, .045, 4);
sapu(8, 4, t => [0, 1, 2, 3, 4, 5].map(k => { const a = k * PI / 3, r = .0065 - .003 * t; return [r * cos(a), 1.455 + .185 * t, -1.36 - .115 * t + r * sin(a)]; }));
for (const [z, y] of [[.02, .832], [-.93, .892]]) elips(lebar(z, y) + .008, y, z, .017, .015, .098, 2);
const badan = [V.splice(0), I.splice(0)];
// ---------- Roda ----------
{
  const pr = [[.195, -.10], [.275, -.103], [.297, -.088], [.305, -.06], [.305, .06], [.297, .088], [.275, .103], [.238, .108], [.236, .104], [.232, .092], [.226, .088], [.206, .050], [.12, .062], [.05, .070], [0, .072]];
  const P = []; for (let i = 0; i <= 72; i++) { const a = 2 * PI * i / 72; P.push(pr.map(([r, x]) => [x, r * cos(a), r * sin(a)])); }
  kisi(P, 72, pr.length - 1, 3, true);
}
const roda = [V.splice(0), I.splice(0)];
const buf = []; const i32 = v => { const b = Buffer.alloc(4); b.writeInt32LE(v); buf.push(b); };
i32(2);
for (const [v, i] of [badan, roda]) { if (v.length / 7 > 65535) throw 'terlalu besar'; i32(v.length / 7); i32(i.length); buf.push(Buffer.from(new Float32Array(v).buffer), Buffer.from(new Uint16Array(i).buffer)); console.log('bucu', v.length / 7, 'segi tiga', i.length / 3); }
fs.mkdirSync(OUT, { recursive: true }); fs.writeFileSync(path.join(OUT, 'jazz.bin'), Buffer.concat(buf));

// ---------- Tekstur ----------
(async () => {
  const { chromium } = require('playwright'); const b = await chromium.launch(); const p = await b.newPage();
  p.on('pageerror', e => console.log(String(e)));
  await p.addScriptTag({ path: path.join(__dirname, 'tekstur.js') });
  for (const [i, n] of ['warna', 'bahan'].entries()) { const d = await p.evaluate(i => lukis(i), i); fs.writeFileSync(path.join(OUT, n + '.png'), Buffer.from(d.split(',')[1], 'base64')); }
  await b.close();
})();
