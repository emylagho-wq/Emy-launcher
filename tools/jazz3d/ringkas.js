// Ringankan jazz.bin untuk GPU player: buang segi tiga yang bezanya bawah had (meter), dan susun ikut cache bucu.
// npm i meshoptimizer; node ringkas.js masuk.bin keluar.bin [had=0.0015]
const fs = require('fs');
(async () => {
  const { MeshoptSimplifier: R, MeshoptEncoder: E } = await import(require.resolve('meshoptimizer', { paths: [process.cwd()] })); await R.ready; await E.ready;
  const b = fs.readFileSync(process.argv[2]), had = +(process.argv[4] ?? 0.0015), out = [b.subarray(0, 4)]; let p = 4;
  for (let i = 0; i < b.readInt32LE(0); i++) {
    const nv = b.readInt32LE(p), ni = b.readInt32LE(p + 4); p += 8;
    const v = Buffer.from(b.subarray(p, p += nv * 24)), ix = Uint32Array.from({ length: ni }, (_, k) => b.readUInt16LE(p + k * 2)); p += ni * 2;
    const P = new Float32Array(nv * 3), A = new Float32Array(nv * 11);
    for (let k = 0; k < nv; k++) {
      for (let c = 0; c < 3; c++) { P[k * 3 + c] = v.readFloatLE(k * 24 + c * 4); A[k * 11 + c] = v.readInt8(k * 24 + 12 + c) / 127; }
      for (let c = 0; c < 8; c++) A[k * 11 + 3 + c] = v[k * 24 + 16 + c] / 255;
    }
    const w = [.35, .35, .35, 1, 1, 1, .25, 1, .5, 1, .5];
    let [t, ralat] = R.simplifyWithAttributes(ix, P, 3, A, 11, w, null, 0, had, ['LockBorder', 'ErrorAbsolute']);
    t = Uint32Array.from(t);
    const [peta, n] = E.reorderMesh(t, true, false), nv2 = Buffer.alloc(n * 24);
    for (let k = 0; k < nv; k++) if (peta[k] !== 0xffffffff) v.copy(nv2, peta[k] * 24, k * 24, k * 24 + 24);
    const kepala = Buffer.alloc(8), bi = Buffer.alloc(t.length * 2); kepala.writeInt32LE(n, 0); kepala.writeInt32LE(t.length, 4);
    t.forEach((x, k) => bi.writeUInt16LE(x, k * 2)); out.push(kepala, nv2, bi);
    console.log(i, 'segi tiga', ni / 3, '->', t.length / 3, 'bucu', nv, '->', n, 'ralat', ralat.toFixed(5));
  }
  fs.writeFileSync(process.argv[3], Buffer.concat(out));
})();
