import numpy as np
from badan import PELAN

def lengkok(P, belakang=False):
    """Jarak sepanjang pelan badan dari garis tengah (depan atau belakang)."""
    pl = np.array(PELAN[::-1] if belakang else PELAN); pl = pl[:12]
    s = np.r_[0, np.cumsum(np.hypot(*np.diff(pl, axis=0).T))]; Q = P[:, [0, 2]]; d = np.full(len(P), 9.); o = np.zeros(len(P))
    for i in range(len(pl) - 1):
        e = pl[i + 1] - pl[i]; w = Q - pl[i]; t = np.clip(w @ e / (e @ e), 0, 1); q = np.hypot(*(w - t[:, None] * e).T); k = q < d
        d[k], o[k] = q[k], (s[i] + t * (s[i + 1] - s[i]))[k]
    return o
