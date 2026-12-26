"""Alat jaring: potong segi tiga ikut kontur jarak bertanda (SDF) supaya tepi tingkap, lampu dan panel tajam."""
import numpy as np

def bulatkan(pts, n=7, cermin=False):
    """Poligon [(a,b,jejari)] -> titik padat dengan bucu bulat. cermin: tambah pantulan a -> -a."""
    p = [(q[0], q[1], q[2] if len(q) > 2 else 0) for q in pts]
    if cermin: p = p + [(-a, b, r) for a, b, r in reversed(p) if a > 1e-6]
    o, m = [], len(p)
    for i in range(m):
        A, B, C = (np.array(p[(i + k) % m][:2], float) for k in (-1, 0, 1)); r = p[i][2]
        if not r: o.append(B); continue
        u, w = A - B, C - B; lu, lw = np.linalg.norm(u), np.linalg.norm(w)
        k = min(r, lu * .48, lw * .48); a, c = B + u / lu * k, B + w / lw * k
        for t in np.linspace(0, 1, n): o.append((1 - t) ** 2 * a + 2 * t * (1 - t) * B + t * t * c)
    return np.array(o)

def jarak_garis(Q, L, tutup):
    d = np.full(len(Q), 9.0); m = len(L)
    for i in range(m if tutup else m - 1):
        a, b = L[i], L[(i + 1) % m]; e = b - a; w = Q - a
        t = np.clip(w @ e / max(e @ e, 1e-12), 0, 1); d = np.minimum(d, np.hypot(*(w - t[:, None] * e).T))
    return d

def sdf(Q, L):
    d = jarak_garis(Q, L, True); dalam = np.zeros(len(Q), bool); m = len(L)
    for i in range(m):
        a, b = L[i], L[(i + 1) % m]; k = (a[1] > Q[:, 1]) != (b[1] > Q[:, 1])
        with np.errstate(divide='ignore', invalid='ignore'): x = (b[0] - a[0]) * (Q[:, 1] - a[1]) / (b[1] - a[1]) + a[0]
        dalam ^= k & (Q[:, 0] < x)
    return np.where(dalam, -d, d)

def tepi(T):
    e = np.sort(np.concatenate([T[:, [0, 1]], T[:, [1, 2]], T[:, [2, 0]]]), 1)
    u, inv = np.unique(e, axis=0, return_inverse=True)
    return u, inv.reshape(3, -1).T

def belah(P, Nn, T, U, idt, pilih, t):
    """Belah tepi terpilih pada parameter t; pulang P, N, T baharu."""
    baru = np.full(len(U), -1); n0 = len(P); baru[pilih] = n0 + np.arange(pilih.sum())
    a, b, s = U[pilih, 0], U[pilih, 1], t[pilih][:, None]
    n = Nn[a] * (1 - s) + Nn[b] * s; n /= np.linalg.norm(n, axis=1)[:, None] + 1e-12
    P2, N2 = np.vstack([P, P[a] * (1 - s) + P[b] * s]), np.vstack([Nn, n])
    m = baru[idt]; k = (m >= 0).sum(1); O = [T[k == 0]]
    for r in range(3):       # putar supaya kes seragam
        A, B, C = T[:, r], T[:, (r + 1) % 3], T[:, (r + 2) % 3]; x, y, z = m[:, r], m[:, (r + 1) % 3], m[:, (r + 2) % 3]
        q = (k == 1) & (x >= 0); O += [np.c_[A, x, C][q], np.c_[x, B, C][q]]
        q = (k == 2) & (x >= 0) & (z >= 0)
        d1, d2 = np.linalg.norm(P2[x] - P2[C], axis=1), np.linalg.norm(P2[z] - P2[B], axis=1)
        O += [np.c_[A, x, z][q], np.c_[x, B, C][q & (d1 <= d2)], np.c_[x, C, z][q & (d1 <= d2)], np.c_[x, B, z][q & (d1 > d2)], np.c_[B, C, z][q & (d1 > d2)]]
    q = k == 3; O += [np.c_[T[:, 0], m[:, 0], m[:, 2]][q], np.c_[m[:, 0], T[:, 1], m[:, 1]][q], np.c_[m[:, 2], m[:, 1], T[:, 2]][q], m[q]]
    return P2, N2, np.vstack(O)

def haluskan(P, Nn, T, jarak, halus=.007, kali=5):
    """Tambah segi tiga berhampiran kontur sahaja."""
    for _ in range(kali):
        d = jarak(P); U, idt = tepi(T); L = np.linalg.norm(P[U[:, 0]] - P[U[:, 1]], axis=1)
        dm = np.minimum(np.abs(d[U]).min(1), 9); pilih = (L > np.maximum(halus, .55 * np.maximum(0, dm - L * .5))) & (dm < L * 1.05)
        if not pilih.any(): break
        P, Nn, T = belah(P, Nn, T, U, idt, pilih, np.full(len(U), .5))
    return P, Nn, T

def kontur(P, Nn, T, f):
    """Belah semua tepi yang merentas f=0."""
    v = f(P); v = np.where(np.abs(v) < 1.0e-3, 0, v); U, idt = tepi(T); a, b = v[U[:, 0]], v[U[:, 1]]
    pilih = (a * b < 0) & (np.abs(a - b) < .5)
    with np.errstate(divide='ignore', invalid='ignore'): t = np.where(pilih, a / (a - b), .5)
    return belah(P, Nn, T, U, idt, pilih, np.nan_to_num(t))
