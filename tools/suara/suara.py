# Klip arahan navigasi Bahasa Melayu -> app/src/main/assets/suara/*.ogg
# Perlu: apt install mbrola mbrola-ma1 ffmpeg   Guna: python3 tools/suara/suara.py
# Fonem ditulis tangan (SAMPA ma1): V=a @=e pepet @U=o N=ng tS=c dZ=j nY=ny _=senyap
import pathlib, subprocess, sys, tempfile
from concurrent.futures import ThreadPoolExecutor

KATA = {k: v.split() for k, v in {
    'dalam': 'd V l V m', 'meter': 'm I t @ r', 'kilometer': 'k I l @U m I t @ r', 'perpuluhan': 'p @ r p U l U h V n',
    'satu': 's V t U', 'dua': 'd U w @', 'tiga': 't I g @', 'empat': '@ m p V t', 'lima': 'l I m @', 'enam': '@ n V m',
    'tujuh': 't U dZ @U h', 'lapan': 'l V p V n', 'sembilan': 's @ m b I l V n', 'sepuluh': 's @ p U l @U h',
    'puluh': 'p U l @U h', 'ratus': 'r V t @U s', 'seratus': 's @ r V t @U s',
    'belok': 'b e l @U k', 'kiri': 'k I r I', 'kanan': 'k V n V n', 'ikut': 'I k @U t', 'jalan': 'dZ V l V n', 'terus': 't @ r @U s',
    'ambil': 'V m b e l', 'susur': 's U s @U r', 'keluar': 'k @ l U w V r', 'di': 'd I', 'sebelah': 's @ b @ l V h',
    'buat': 'b U w V t', 'pusingan': 'p U s I N V n', 'u': 'j U', 'bulatan': 'b U l V t V n', 'masuk': 'm V s @U k',
    'simpang': 's I m p V N', 'ke': 'k @', 'pertama': 'p @ r t V m @', 'anda': 'V n d @', 'akan': 'V k V n',
    'sudah': 's U d V h', 'sampai': 's V m p aI', 'destinasi': 'd e s t I n V s I', 'navigasi': 'n V w I g V s I',
    'bermula': 'b @ r m U l @', 'mengira': 'm @ N I r @', 'semula': 's @ m U l @', 'laluan': 'l V l U w V n',
    'suara': 's U w V r @', 'arahan': 'V r V h V n', 'sedia': 's @ d I j @',
}.items()}
VOKAL = {'V', '@', 'e', 'I', '@U', 'U', 'aI', 'aU', 'OI'}
TEMPOH = {**dict.fromkeys(['p', 't', 'k'], 78), **dict.fromkeys(['b', 'd', 'g'], 62), **dict.fromkeys(['m', 'n', 'N', 'nY'], 66),
          'l': 56, 'r': 44, 'w': 50, 'j': 52, 'h': 58, 's': 96, 'tS': 96, 'dZ': 74, 'V': 82, '@': 58, 'e': 80, 'I': 74, 'U': 74, '@U': 82, 'aI': 125}
SATU = ['', 'satu', 'dua', 'tiga', 'empat', 'lima', 'enam', 'tujuh', 'lapan', 'sembilan']


def bilang(n):
    r, p = divmod(n, 100)
    a = ['seratus'] if r == 1 else [SATU[r], 'ratus'] if r else []
    if p:
        a += ['lima', 'puluh'] if p == 50 else [SATU[p]]
    return ' '.join(a)


def pho(ayat):
    """Ayat -> fail .pho. ',' = jeda dengan nada naik, '.' = tamat dengan nada turun."""
    baris = ['_ 60']
    frasa = [f.strip() for f in ayat.replace(',', ',|').replace('.', '.|').split('|') if f.strip()]
    for f in frasa:
        tamat, kata = f[-1] == '.', f.rstrip(',.').split()
        jum = sum(len(KATA[k]) for k in kata)
        i = 0
        for ik, k in enumerate(kata):
            fon = KATA[k]
            if ik and fon[0] == '@' and KATA[kata[ik - 1]][-1] == '@': baris.append('_ 25')  # tiada difon @-@
            vok = [j for j, x in enumerate(fon) if x in VOKAL]
            tekan = vok[-2] if len(vok) > 1 else vok[-1]
            akhir = ik == len(kata) - 1
            for j, x in enumerate(fon):
                t = TEMPOH[x] * 1.05
                if x in VOKAL and j == tekan and k not in ('di', 'ke'): t *= 1.18
                if akhir and j >= vok[-1]: t *= 1.45
                u = i / max(1, jum - 1)
                f0 = 222 - 26 * u + (14 if j == tekan and k not in ('di', 'ke') else 0)
                if akhir and j >= vok[-1]: f0 = 172 if tamat else 238
                baris.append(f'{x} {t:.0f}' + (f' 50 {f0:.0f}' if x in VOKAL else ''))
                i += 1
        baris.append('_ 260' if f is not frasa[-1] else '_ 90')
    return '\n'.join(baris) + '\n'


AYAT = {f'm{n}': f'dalam {bilang(n)} meter,' for n in range(50, 1000, 50)}
AYAT['m50'] = 'dalam lima puluh meter,'
for d in range(10, 21):
    AYAT[f'k{d}'] = f'dalam {SATU[d // 10]}' + (f' perpuluhan {SATU[d % 10]}' if d % 10 else '') + ' kilometer,'
for n, s in enumerate(['pertama', 'ke dua', 'ke tiga', 'ke empat', 'ke lima', 'ke enam', 'ke tujuh', 'ke lapan'], 1):
    AYAT[f'bulatan{n}'] = f'di bulatan, ambil simpang {s}.'
AYAT |= {
    'bulatan': 'masuk bulatan.', 'pusing': 'buat pusingan u.', 'terus': 'jalan terus.', 'tiba': 'anda akan sampai ke destinasi.',
    'mula': 'navigasi bermula.', 'semula': 'mengira semula laluan.', 'sampai': 'anda sudah sampai ke destinasi.',
}
for s in ('kiri', 'kanan'):
    AYAT |= {f'belok_{s}': f'belok {s}.', f'ikut_{s}': f'ikut {s}.', f'susur_{s}': f'ambil susur keluar di sebelah {s}.'}


def jana(kerja):
    nama, ayat, keluar, tmp = kerja
    p, w = tmp / f'{nama}.pho', tmp / f'{nama}.wav'
    p.write_text(pho(ayat))
    r = subprocess.run(['mbrola', '-e', '/usr/share/mbrola/ma1/ma1', p, w], capture_output=True, text=True)
    amaran = (r.stdout + r.stderr).strip()
    # tebalkan sikit, padatkan supaya jelas dalam kereta
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', w, '-af',
                    'highpass=f=110,equalizer=f=220:t=q:w=1:g=2,equalizer=f=2800:t=q:w=1:g=3,acompressor=threshold=-20dB:ratio=3:attack=5:release=80,'
                    'loudnorm=I=-14:TP=-1.5:LRA=7,aresample=22050', '-ac', '1', '-c:a', 'libvorbis', '-q:a', '4', keluar / f'{nama}.ogg'], check=True)
    return nama, amaran


if __name__ == '__main__':
    keluar = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else pathlib.Path(__file__).parents[2] / 'app/src/main/assets/suara'
    keluar.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as t, ThreadPoolExecutor(4) as ex:
        for nama, amaran in ex.map(jana, [(n, a, keluar, pathlib.Path(t)) for n, a in AYAT.items()]):
            if amaran: print(nama, '|', amaran.replace('\n', ' | '))
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'lavfi', '-i',
                    'aevalsrc=0.30*sin(2*PI*880*t)*exp(-9*t)+0.30*gte(t\\,0.12)*sin(2*PI*1318.5*t)*exp(-9*(t-0.12)):s=22050:d=0.42',
                    '-af', 'afade=in:d=0.008,afade=out:st=0.34:d=0.08', '-c:a', 'libvorbis', '-q:a', '4', keluar / 'ting.ogg'], check=True)
    print(len(AYAT) + 1, 'klip')
