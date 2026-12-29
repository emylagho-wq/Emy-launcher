# Klip arahan navigasi English (US) -> app/src/main/assets/suara/*.ogg, dengan suara neural Kokoro-82M (Apache 2.0).
# Model: huggingface.co/onnx-community/Kokoro-82M-v1.0-ONNX (model.onnx, tokenizer.json, voices/<suara>.bin) dalam satu folder.
# Perlu: apt install espeak-ng ffmpeg; pip install onnxruntime numpy
# Guna: python3 tools/suara/suara.py <folder model> [suara=af_heart] [folder keluar]
import json, pathlib, re, subprocess, sys
from concurrent.futures import ThreadPoolExecutor
import numpy as np, onnxruntime as ort

SR = 24000
SATU = 'zero one two three four five six seven eight nine ten'.split()


def bilang(n):
    r, p = divmod(n, 100)
    return ' '.join(([SATU[r], 'hundred'] if r else []) + (['fifty'] if p else []))


AYAT = {f'm{n}': f'In {bilang(n)} meters,' for n in range(50, 1000, 50)}
for d in range(10, 21):
    AYAT[f'k{d}'] = f'In {SATU[d // 10]}' + (f' point {SATU[d % 10]}' if d % 10 else '') + (' kilometer,' if d == 10 else ' kilometers,')
for n, s in enumerate('first second third fourth fifth sixth seventh eighth'.split(), 1):
    AYAT[f'bulatan{n}'] = f'At the roundabout, take the {s} exit.'
AYAT |= {
    'bulatan': 'Enter the roundabout.', 'pusing': 'Make a U-turn.', 'terus': 'Continue straight.', 'tiba': 'You will arrive at your destination.',
    'mula': 'Starting route guidance.', 'semula': 'Recalculating route.', 'sampai': 'You have arrived at your destination.',
}
PULUH = {2: 'twenty', 3: 'thirty', 4: 'forty', 5: 'fifty'}
AYAT |= {'tol': 'toll plaza.', 'rnr': 'rest area.', 'kamera': 'speed camera ahead.'}
AYAT |= {'jem': 'heavy traffic ahead.', 'tutup': 'the road is closed.', 'laju': 'A faster route is available.', 'tukar': 'Switching to the faster route.', 'anggar': 'You should arrive around', 'am': 'A M.', 'pm': 'P M.'}
AYAT |= {f'j{n}': s for n, s in enumerate([*SATU[1:], 'eleven', 'twelve'], 1)}
AYAT |= {f't{n:02}': 'oh five' if n == 5 else 'ten' if n == 10 else 'fifteen' if n == 15 else PULUH[n // 10] + (' five' if n % 10 else '') for n in range(5, 60, 5)}
for k, s in (('kiri', 'left'), ('kanan', 'right')):
    AYAT |= {f'belok_{k}': f'Turn {s}.', f'ikut_{k}': f'Keep {s}.', f'susur_{k}': f'Take the exit on the {s}.'}
    AYAT |= {f'lorong_{k}': f'Keep to the {s} lane.', f'lorong_{k}2': f'Use the {s} two lanes.'}
AYAT |= {'lorong_tengah': 'Use the middle lane.'}

# fonem espeak -> set fonem Kokoro (US)
TUKAR = [('eɪ', 'A'), ('aɪ', 'I'), ('oʊ', 'O'), ('aʊ', 'W'), ('ɔɪ', 'Y'), ('dʒ', 'ʤ'), ('tʃ', 'ʧ'), ('ɜː', 'ɜɹ'), ('ɚ', 'əɹ'), ('əl', 'ᵊl'), ('ɐ', 'ə'), ('r', 'ɹ'), ('e', 'A'), ('o', 'ɔ'), ('ː', '')]


def fonem(ayat):
    out = []
    for b in re.findall(r"[^,.]+|[,.]", ayat):
        if b in ',.': out.append(b); continue
        f = subprocess.run(['espeak-ng', '-q', '-v', 'en-us', '--ipa', b.strip()], capture_output=True, text=True).stdout
        f = ' '.join(f.split()).replace('_', '').replace('\u200d', '')
        for a, c in TUKAR: f = f.replace(a, c)
        out.append((' ' if out else '') + f)
    return ''.join(out)


def main():
    folder = pathlib.Path(sys.argv[1]); suara = sys.argv[2] if len(sys.argv) > 2 else 'af_heart'
    keluar = pathlib.Path(sys.argv[3]) if len(sys.argv) > 3 else pathlib.Path(__file__).parents[2] / 'app/src/main/assets/suara'
    keluar.mkdir(parents=True, exist_ok=True)
    kamus = json.loads((folder / 'tokenizer.json').read_text())['model']['vocab']
    gaya = np.fromfile(folder / f'{suara}.bin', np.float32).reshape(-1, 1, 256)
    o = ort.SessionOptions(); o.intra_op_num_threads = 1
    sesi = ort.InferenceSession(folder / 'model.onnx', o)

    def jana(k):
        nama, ayat = k
        f = fonem(ayat); hilang = [c for c in f if c not in kamus]
        t = [kamus[c] for c in f if c in kamus]
        a = sesi.run(None, {'input_ids': np.int64([[0, *t, 0]]), 'style': gaya[len(t)], 'speed': np.float32([1.0])})[0].ravel()
        # buang senyap di hujung, tinggal jeda pendek
        kuat = np.flatnonzero(np.abs(a) > .012 * np.abs(a).max() + 1e-4)
        a = a[max(0, kuat[0] - int(.03 * SR)):kuat[-1] + int(.09 * SR)]
        n = int(.012 * SR); a[:n] *= np.linspace(0, 1, n); a[-n:] *= np.linspace(1, 0, n)
        a = np.concatenate([a, np.zeros(int((.10 if ayat[-1] == ',' else .04) * SR), np.float32)])
        # aras sama untuk semua klip (RMS bahagian bersuara), had lembut di puncak
        e = a[np.abs(a) > .02 * np.abs(a).max()]; a = np.tanh(a * (.17 / np.sqrt((e ** 2).mean())) * 1.05) / 1.05
        subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'f32le', '-ar', str(SR), '-ac', '1', '-i', '-', '-c:a', 'libvorbis', '-q:a', '5', str(keluar / f'{nama}.ogg')],
                       input=a.astype(np.float32).tobytes(), check=True)
        return nama, ayat, f, hilang, len(a) / SR

    with ThreadPoolExecutor(4) as ex:
        hanya = set(sys.argv[4].split(',')) if len(sys.argv) > 4 else AYAT.keys()        # pilihan: jana klip tertentu sahaja
        for nama, ayat, f, hilang, t in ex.map(jana, [(k, v) for k, v in AYAT.items() if k in hanya]): print(f'{nama:10} {t:.2f}s {ayat} | {f}', '| TIADA:' + ''.join(hilang) if hilang else '')
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'lavfi', '-i',
                    'aevalsrc=0.22*sin(2*PI*880*t)*exp(-9*t)+0.22*gte(t\\,0.12)*sin(2*PI*1318.5*t)*exp(-9*(t-0.12)):s=24000:d=0.42',
                    '-af', 'afade=in:d=0.008,afade=out:st=0.34:d=0.08', '-c:a', 'libvorbis', '-q:a', '5', str(keluar / 'ting.ogg')], check=True)


if __name__ == '__main__': main()
