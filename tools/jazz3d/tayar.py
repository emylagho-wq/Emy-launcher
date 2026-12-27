# Tayar sebenar untuk jaring roda dalam jazz.bin: dinding menggelembung, rusuk tengah, alur air dan blok bahu.
# Jalankan selepas ringkas.js: python3 tayar.py masuk.bin keluar.bin  (perlu numpy). Selamat diulang.
import struct, sys
import numpy as np
from math import pi
D = np.dtype([('p', '<f4', 3), ('n', 'i1', 4), ('w', 'u1', 4), ('b', 'u1', 4)])
d = open(sys.argv[1], 'rb').read(); q = 4; J = []
for _ in range(struct.unpack('<i', d[:4])[0]):
    nv, ni = struct.unpack('<ii', d[q:q + 8]); q += 8
    J.append([np.frombuffer(d[q:q + nv * 24], D).copy(), np.frombuffer(d[q + nv * 24:q + nv * 24 + ni * 2], '<u2').reshape(-1, 3).astype(int)]); q += nv * 24 + ni * 2
V, T = J[1]; r = np.hypot(V['p'][:, 1], V['p'][:, 2])
# buang tayar lama: getah (gelap, tak berlogam) di luar rim
lama = (r > .2215) & (V['b'][:, 3] == 0) & ~((V['p'][:, 0] > .080) & (r < .2300))
T = T[~lama[T].all(1)]; g, T2 = np.unique(T, return_inverse=True); V = V[g]; T = T2.reshape(-1, 3)
# bayang yang dibakar mengikut sudut akan berputar bersama roda: ratakan mengikut jejari dan kedalaman
r = np.hypot(V['p'][:, 1], V['p'][:, 2]); k = np.round(r / .008).astype(int) * 1000 + np.round((V['p'][:, 0] + .2) / .008).astype(int)
_, i = np.unique(k, return_inverse=True); V['w'][:, 3] = np.round(np.bincount(i, V['w'][:, 3]) / np.bincount(i))[i]

P, N, W, F, n = [], [], [], [], 0
GETAH, DINDING, ALUR = .021, .026, .0035
def tambah(p, nn, warna, ao, f):
    global n
    p = np.asarray(p, float); nn = np.asarray(nn, float); P.append(p); N.append(nn / np.linalg.norm(nn, axis=1)[:, None]); W.append(np.c_[np.full(len(p), warna), np.broadcast_to(ao, len(p))]); F.append(np.asarray(f) + n); n += len(p)
def pusing(prof, m, warna, ao=1.):
    """prof: [(jejari, x)] dari dalam ke luar; normal licin"""
    prof = np.array(prof); t = np.gradient(prof, axis=0); a = np.arange(m) * 2 * pi / m; c, s = np.cos(a), np.sin(a); K = len(prof)
    p = np.stack([np.repeat(prof[:, 1:2], m, 1), prof[:, :1] * c, prof[:, :1] * s], 2); nr, nx = t[:, 1:2], -t[:, :1]
    nn = np.stack([np.repeat(nx, m, 1), nr * c, nr * s], 2); f = []
    for i in range(K - 1):
        for j in range(m): x, y = i * m + j, i * m + (j + 1) % m; f += [(x, y, x + m), (y, y + m, x + m)]
    tambah(p.reshape(-1, 3), nn.reshape(-1, 3), warna, np.repeat(np.broadcast_to(ao, K), m), f)
M = 64
# dinding luar (dengan gelang pelindung rim dan jalur timbul) dan dinding dalam
luar = [(.228, .088), (.233, .0955), (.238, .0985), (.241, .0975), (.250, .1010), (.262, .1035), (.268, .1048), (.272, .1034), (.282, .1005), (.291, .0945), (.2975, .0860)]
pusing([(a, b) for a, b in luar], M, DINDING, [.45, .7, 1, .8, 1, 1, 1, .85, 1, .95, .8])
pusing([(a, -b) for a, b in luar[::-2]], M, GETAH, .6)
pusing([(.2975, -.0860), (.2985, -.0600), (.2990, 0), (.2985, .0600), (.2975, .0860)], M, ALUR, .5)          # dasar alur
for a, b in ((-.0560, -.0300), (-.0235, -.0030), (.0030, .0235), (.0300, .0560)):                               # rusuk tengah
    h = lambda x: .3055 - .9 * x * x * .55
    pusing([(.2990, a), (h(a) - .0006, a + .0004), (h(a), a + .002), (h(b), b - .002), (h(b) - .0006, b - .0004), (.2990, b)], M, GETAH, [.3, .8, 1, 1, .8, .3])
# blok bahu: 64 sekeliling, condong sedikit, turun ke dinding
for sisi in (-1, 1):
    for i in range(M):
        a0 = (i + .10) * 2 * pi / M; a1 = (i + .86) * 2 * pi / M; prof = [(.3038, .0600), (.3022, .0760), (.2985, .0880), (.2900, .0968)]; p, nn = [], []
        for R, x in prof:
            for a in (a0, a1): b = a + (x - .06) * 1.2; p.append((sisi * x, R * np.cos(b), R * np.sin(b))); s = (x - .06) / .037; nn.append((sisi * s * 1.2, np.cos(b), np.sin(b)))
        f = [(2 * j + u, 2 * j + v, 2 * j + w) for j in range(3) for u, v, w in ((0, 1, 2), (1, 3, 2))]; tambah(p, nn, GETAH, [1, 1, 1, 1, 1, 1, .8, .8], f)
        for e, tanda in ((0, -1), (1, 1)):      # sisi blok
            q4 = [p[2 * j + e] for j in range(3)]; dalam = [(x, y * .2965 / np.hypot(y, z), z * .2965 / np.hypot(y, z)) for x, y, z in q4]; a = a0 if e == 0 else a1
            tambah(q4 + dalam, [(0, -np.sin(a) * tanda, np.cos(a) * tanda)] * 6, GETAH, [.8] * 3 + [.2] * 3, [(0, 1, 3), (1, 4, 3), (1, 2, 4), (2, 5, 4)])
P, N, W, F = map(np.vstack, (P, N, W, F)); B = np.zeros(len(P), D); B['p'] = P; B['n'][:, :3] = np.round(N * 127)
B['w'][:, :3] = np.round(np.sqrt(W[:, :1]) * 255); B['w'][:, 3] = np.round(W[:, 1] * 255); B['b'][:, 1] = 77           # kilat 0.30
J[1] = [np.r_[V, B], np.r_[T, F + len(V)]]; assert len(J[1][0]) < 65536
open(sys.argv[2], 'wb').write(b''.join([struct.pack('<i', len(J))] + [x for v, t in J for x in (struct.pack('<ii', len(v), t.size), v.tobytes(), t.astype('<u2').tobytes())]))
print('roda: bucu', len(J[1][0]), 'segi tiga', len(J[1][1]), '(tayar', len(F), ')')
