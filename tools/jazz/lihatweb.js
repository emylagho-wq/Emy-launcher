async function mula({ f, bin, w, b, v: senarai }) {
  const W = 1000, H = 560, kol = 2, out = document.createElement('canvas'); out.width = W * kol; out.height = H * Math.ceil(senarai.length / kol); const o = out.getContext('2d');
  const cv = document.createElement('canvas'); cv.width = W; cv.height = H; const g = cv.getContext('webgl', { antialias: true, preserveDrawingBuffer: true });
  const prog = (a, c) => { const p = g.createProgram(); for (const [t, s] of [[g.VERTEX_SHADER, a], [g.FRAGMENT_SHADER, c]]) { const x = g.createShader(t); g.shaderSource(x, s); g.compileShader(x); if (!g.getShaderParameter(x, g.COMPILE_STATUS)) console.log(g.getShaderInfoLog(x)); g.attachShader(p, x); } g.linkProgram(p); if (!g.getProgramParameter(p, g.LINK_STATUS)) console.log(g.getProgramInfoLog(p)); return p; };
  const pO = prog(f['objek.vert'], f['umum.glsl'] + f['objek.frag']), pF = prog(f['lantai.vert'], f['umum.glsl'] + f['lantai.frag']), pL = prog(f['latar.vert'], f['umum.glsl'] + f['latar.frag']);
  const raw = Uint8Array.from(atob(bin), c => c.charCodeAt(0)), dv = new DataView(raw.buffer); let q = 4; const M = [];
  for (let i = 0; i < dv.getInt32(0, true); i++) { const nv = dv.getInt32(q, true), ni = dv.getInt32(q + 4, true); q += 8; const vb = g.createBuffer(), ib = g.createBuffer(); g.bindBuffer(g.ARRAY_BUFFER, vb); g.bufferData(g.ARRAY_BUFFER, raw.slice(q, q += nv * 28), g.STATIC_DRAW); g.bindBuffer(g.ELEMENT_ARRAY_BUFFER, ib); g.bufferData(g.ELEMENT_ARRAY_BUFFER, raw.slice(q, q += ni * 2), g.STATIC_DRAW); M.push([vb, ib, ni]); }
  const tex = async (d, unit) => { const im = new Image(); im.src = 'data:image/png;base64,' + d; await im.decode(); g.activeTexture(g.TEXTURE0 + unit); g.bindTexture(g.TEXTURE_2D, g.createTexture()); g.texImage2D(g.TEXTURE_2D, 0, g.RGBA, g.RGBA, g.UNSIGNED_BYTE, im); g.generateMipmap(g.TEXTURE_2D); g.texParameteri(g.TEXTURE_2D, g.TEXTURE_MIN_FILTER, g.LINEAR_MIPMAP_LINEAR); };
  await tex(w, 0); await tex(b, 1);
  const mul = (a, b) => { const r = new Float32Array(16); for (let i = 0; i < 4; i++) for (let j = 0; j < 4; j++) { let s = 0; for (let k = 0; k < 4; k++) s += a[k * 4 + j] * b[i * 4 + k]; r[i * 4 + j] = s; } return r; };
  const inv = m => { const a = []; for (let r = 0; r < 4; r++) { a.push([]); for (let c = 0; c < 8; c++) a[r].push(c < 4 ? m[c * 4 + r] : c - 4 === r ? 1 : 0); } for (let i = 0; i < 4; i++) { let k = i; for (let r = i; r < 4; r++) if (Math.abs(a[r][i]) > Math.abs(a[k][i])) k = r;[a[i], a[k]] = [a[k], a[i]]; const d = a[i][i]; a[i] = a[i].map(x => x / d); for (let r = 0; r < 4; r++) if (r !== i) { const e = a[r][i]; a[r] = a[r].map((x, c) => x - e * a[i][c]); } } const r = new Float32Array(16); for (let i = 0; i < 4; i++) for (let j = 0; j < 4; j++) r[j * 4 + i] = a[i][4 + j]; return r; };
  const quad = (d) => { const x = g.createBuffer(); g.bindBuffer(g.ARRAY_BUFFER, x); g.bufferData(g.ARRAY_BUFFER, new Float32Array(d), g.STATIC_DRAW); return x; };
  const qF = quad([-300, -300, 300, -300, -300, 300, 300, 300]), qL = quad([-1, -1, 1, -1, -1, 1, 1, 1]);
  senarai.forEach((s, i) => {
    const y = s.yaw * Math.PI / 180, pt = s.pitch * Math.PI / 180, t = [0, s.ty ?? .7, 0], e = [t[0] + s.jarak * Math.sin(y) * Math.cos(pt), t[1] + s.jarak * Math.sin(pt), t[2] + s.jarak * Math.cos(y) * Math.cos(pt)];
    const nm = a => { const l = Math.hypot(...a); return a.map(x => x / l); }, cr = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]], dt = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    const F = nm(e.map((x, k) => x - t[k])), R = nm(cr([0, 1, 0], F)), U = cr(F, R), V = [R[0], U[0], F[0], 0, R[1], U[1], F[1], 0, R[2], U[2], F[2], 0, -dt(R, e), -dt(U, e), -dt(F, e), 1];
    const fl = 1 / Math.tan((s.fov ?? 26) * Math.PI / 360), n = .5, fr = 600, P = [fl * H / W, 0, 0, 0, 0, fl, 0, 0, -(s.ox ?? 0), -(s.oy ?? 0), (fr + n) / (n - fr), -1, 0, 0, 2 * fr * n / (n - fr), 0], VP = mul(P, V);
    const U3 = (p, k, a) => g.uniform3fv(g.getUniformLocation(p, k), a), U1 = (p, k, a) => g.uniform1f(g.getUniformLocation(p, k), a), um = p => { U3(p, 'uEye', e); U1(p, 'uSenja', s.senja ?? 0); U3(p, 'uAksen', s.aksen ?? [.05, .25, 1]); U1(p, 'uLampu', s.lampu ?? 0); U1(p, 'uBrek', s.brek ?? 0); U3(p, 'uAtas', [.055, .075, .095]); U3(p, 'uBawah', [.105, .145, .235]); g.uniformMatrix4fv(g.getUniformLocation(p, 'uVP'), false, VP); };
    const at = (p, k, n, st, of) => { const l = g.getAttribLocation(p, k); if (l < 0) return; g.enableVertexAttribArray(l); g.vertexAttribPointer(l, n, g.FLOAT, false, st, of); };
    g.viewport(0, 0, W, H); g.clearColor(0, 0, 0, 1); g.clear(g.COLOR_BUFFER_BIT | g.DEPTH_BUFFER_BIT); g.disable(g.DEPTH_TEST);
    g.useProgram(pL); um(pL); g.uniformMatrix4fv(g.getUniformLocation(pL, 'uInv'), false, inv(VP)); g.bindBuffer(g.ARRAY_BUFFER, qL); at(pL, 'aP', 2, 0, 0); g.drawArrays(g.TRIANGLE_STRIP, 0, 4);
    g.useProgram(pF); um(pF); U1(pF, 'uParkir', s.parkir ?? 0); U1(pF, 'uJalur', s.jalur ?? 0); U1(pF, 'uOff', 3); g.uniform2f(g.getUniformLocation(pF, 'uSkrin'), W, H); g.bindBuffer(g.ARRAY_BUFFER, qF); at(pF, 'aP', 2, 0, 0); g.drawArrays(g.TRIANGLE_STRIP, 0, 4);
    g.enable(g.DEPTH_TEST); g.useProgram(pO); um(pO); g.uniform1i(g.getUniformLocation(pO, 'uBahan'), 1); U3(pO, 'uCat', s.cat ?? [.80, .82, .86]);
    const luk = (m, T, c) => { g.bindBuffer(g.ARRAY_BUFFER, M[m][0]); at(pO, 'aP', 3, 28, 0); at(pO, 'aN', 3, 28, 12); at(pO, 'aB', 1, 28, 24); g.bindBuffer(g.ELEMENT_ARRAY_BUFFER, M[m][1]); U1(pO, 'uCermin', c); g.uniformMatrix4fv(g.getUniformLocation(pO, 'uM'), false, T); g.drawElements(g.TRIANGLES, M[m][2], g.UNSIGNED_SHORT, 0); };
    for (const c of [1, -1]) { luk(0, [c, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1], c); for (const z of [1.265, -1.265]) luk(1, [c, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, c * .725, .305, z, 1], c); }
    o.drawImage(cv, i % kol * W, Math.floor(i / kol) * H);
  });
  return out.toDataURL('image/png');
}
