// Pratonton di Chromium guna aset dan shader yang sama dengan app: node lihat.js keluar.png '<json paparan>'
const fs = require('fs'), path = require('path'), { chromium } = require('playwright');
const D = path.join(__dirname, '../../app/src/main/assets/kereta/');
(async () => {
  const f = Object.fromEntries(['objek.vert', 'objek.frag', 'umum.glsl', 'lantai.vert', 'lantai.frag', 'latar.vert', 'latar.frag'].map(n => [n, fs.readFileSync(D + n, 'utf8')]));
  const S = {}; for (const m of fs.readFileSync(path.join(__dirname, '../../app/src/main/java/com/aku/launcher/Suasana.kt'), 'utf8').matchAll(/^    ([A-Z]+)\("\w+", (true|false),([\d\s.,-]+)\)/gm)) S[m[1]] = { malam: m[2] === 'true', w: m[3].split(',').map(Number) };
  const b64 = n => fs.readFileSync(D + n).toString('base64');
  const b = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] }); const p = await b.newPage();
  p.on('console', m => console.log(m.text())); p.on('pageerror', e => console.log(String(e)));
  await p.addScriptTag({ path: path.join(__dirname, 'lihatweb.js') });
  const u = await p.evaluate(a => mula(a), { f, bin: b64('jazz.bin'), S, gambar: Object.fromEntries([...Object.keys(S).map(k => [k, D + k.toLowerCase() + '.jpg']), ...(process.argv[4] ? [['sendiri', process.argv[4]]] : [])].map(([k, n]) => [k, 'data:image/jpeg;base64,' + fs.readFileSync(n).toString('base64')])), v: JSON.parse(process.argv[3]) });
  fs.writeFileSync(process.argv[2], Buffer.from(u.split(',')[1], 'base64')); await b.close();
})();
