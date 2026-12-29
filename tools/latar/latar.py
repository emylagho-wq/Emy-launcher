# Satu foto bandar -> empat suasana: app/src/main/assets/kereta/{fajar,siang,senja,malam}.jpg
# Guna: python3 latar.py foto.jpg [folder]     Perlu: numpy opencv-python-headless
import pathlib, sys
import cv2, numpy as np

W, H = 2048, 1152
f = cv2.resize(cv2.imread(sys.argv[1]), (W, H), interpolation=cv2.INTER_AREA)
luar = pathlib.Path(sys.argv[2]) if len(sys.argv) > 2 else pathlib.Path(__file__).parents[2] / 'app/src/main/assets/kereta'
rgb = f[..., ::-1].astype(np.float32) / 255
y = np.linspace(0, 1, H, dtype=np.float32)[:, None]
lic = lambda a, b, v: (lambda t: t * t * (3 - 2 * t))(np.clip((v - a) / (b - a), 0, 1))
blur = lambda m, s: cv2.GaussianBlur(m, (0, 0), s)
lum = lambda a: a @ np.float32([.2126, .7152, .0722])

L = lum(rgb)[..., None]
G = L[..., 0]
# Kecerahan langit di belakang bangunan: tutup benda gelap yang lebih sempit dari 110 piksel, dan
# di bawah garis ufuk teruskan nilai baris ufuk. nisbah = 1 pada langit, makin kecil makin dekat/gelap.
LT = blur(cv2.morphologyEx(blur(G, 1), cv2.MORPH_CLOSE, np.ones((1, 110), np.uint8)), 6)
u = int(.375 * H); LT[u:] = blur(LT[u - 12:u + 1].mean(0)[None].repeat(9, 0), 40)[4]
nisbah = np.clip(G / np.maximum(LT, .05), 0, 1.02)
nisbah = nisbah * lic(.20, .235, y) + (1 - lic(.20, .235, y))
kiri = np.linspace(0, 1, W, dtype=np.float32)[None]
nisbah = np.where((y < .345) & ((kiri < .545) | (kiri > .585)), 1, nisbah)[..., None]
dekat = lic(.44, .60, y)[..., None]                                # 0 = lapisan jauh, 1 = bandar dekat


def warna(a, tepu): g = lum(a)[..., None]; return g + (a - g) * tepu
def lengkung(a, p): return np.clip(a, 0, 1) ** p


def siang():
    b = lengkung(warna(rgb, .50) * np.float32([.94, 1.03, 1.13]), .74) * 1.06
    b = b + (np.float32([.72, .82, .92]) - b) * lic(.72, .46, y)[..., None] * .22
    t = lic(0, .46, y)[..., None]; dasar = np.float32([.17, .41, .76]) * (1 - t) + np.float32([.74, .86, .95]) * t
    awan = np.clip(.14 + (L - blur(G, 90)[..., None]) * 3.0, 0, .85) * lic(.44, .34, y)[..., None]
    s = (dasar + (np.float32([.97, .98, 1]) - dasar) * awan) * nisbah ** np.float32([1.15, .95, .80])
    return s * (1 - dekat) + b * dekat


def fajar(): return lengkung(warna(rgb, .88) * np.float32([.98, .92, 1.06]), 1.12) * .92


def senja():
    a = lengkung(warna(rgb, 1.12) * np.float32([1.02, .86, .74]), 1.38)
    return a * (1 - .15 * lic(.5, 1, y)[..., None])


def malam():
    r = np.random.default_rng(7)
    b = lengkung(L, 1.25) * np.float32([.17, .23, .40]) + np.float32([.012, .017, .036])
    t = lic(0, .47, y)[..., None]
    s = np.float32([.020, .032, .095]) * (1 - t) + np.float32([.20, .165, .22]) * t
    s = s * (1 + (L - blur(G, 70)[..., None]) * 1.4 * lic(.44, .34, y)[..., None]) * nisbah ** 2.2
    a = s * (1 - dekat) + b * dekat
    bintang = np.zeros((H, W), np.float32)
    for _ in range(260): bintang[int(H * .30 * r.random() ** 1.2), r.integers(W)] = r.uniform(.25, 1)
    a = a + (blur(bintang, .8) * 3.2)[..., None] * np.float32([.8, .88, 1])
    # lampu: butiran cerah foto (tingkap, balkoni, bumbung) menyala secara rawak ikut petak
    hal = np.clip((G - blur(G, 2.6)) / (blur(np.abs(G - blur(G, 2.6)), 14) + .012) - .55, 0, 1.6)
    but = lic(.006, .022, blur(np.abs(G - blur(G, 2.6)), 7))
    def petak(sx, sy, ada):
        n = (H // sy + 2, W // sx + 2); m = (r.random(n) < ada) * r.uniform(.35, 1, n)
        return np.kron(m, np.ones((sy, sx)))[:H, :W].astype(np.float32)
    kecil, besar = petak(5, 4, .42), petak(9, 6, .40); skala = lic(.50, .68, y)
    pilih = kecil * (1 - skala) + besar * skala
    warnaP = np.float32([[1, .70, .36], [1, .78, .48], [1, .88, .70], [.80, .90, 1]])[r.choice(4, p=[.42, .30, .18, .10], size=(H // 24 + 2, W // 18 + 2))]
    warnaP = np.repeat(np.repeat(warnaP, 24, 0), 18, 1)[:H, :W]
    kuat = hal * but * pilih * lic(.425, .48, y) * np.clip(1.25 - nisbah[..., 0] * (y < .5), .25, 1)
    nyala = kuat[..., None] * warnaP
    a = a + (nyala * 1.1 + blur(nyala, 4) * .95 + blur(nyala, 26) * 1.35) * np.float32([1.08, 1, .92])
    # cahaya jingga bandar pada kabus di ufuk
    a = a + np.float32([.16, .085, .045]) * (np.exp(-((y - .47) / .055) ** 2))[..., None] * .75
    # menara disuluh dan lampu merah di puncak
    for x0, x1, y0, y1, c in ((.550, .5775, .235, .412, (.80, .58, .92)), (.654, .679, .325, .50, (.86, .90, 1.0))):
        p = np.zeros((H, W), np.float32); p[int(y0 * H):int(y1 * H), int(x0 * W):int(x1 * W)] = 1
        bentuk = p * lic(.985, .90, nisbah[..., 0])
        a = a + (bentuk * (.45 + 1.1 * hal))[..., None] * np.float32(c) * .55 + blur(bentuk, 14)[..., None] * np.float32(c) * .16
    for x, yy, z in ((.5633, .238, 1.6), (.6655, .330, 1.2), (.7135, .380, 1.0)):
        t = np.zeros((H, W), np.float32); cv2.circle(t, (int(x * W), int(yy * H)), 2, 1, -1); a = a + (t + blur(t, 6) * 5 * z)[..., None] * np.float32([1, .12, .08])
    return a


for n, g in (('fajar', fajar), ('siang', siang), ('senja', senja), ('malam', malam)):
    cv2.imwrite(str(luar / f'{n}.jpg'), cv2.resize((np.clip(g(), 0, 1) * 255 + .5).astype(np.uint8)[..., ::-1], (2048, 1024), interpolation=cv2.INTER_AREA),   # kuasa dua: GLES2 perlu untuk mipmap
                [cv2.IMWRITE_JPEG_QUALITY, 84])
