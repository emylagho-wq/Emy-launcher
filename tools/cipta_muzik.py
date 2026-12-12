# Muzik chiptune tenang asal untuk screensaver Emy TV. Gelung lancar.
import numpy as np, wave, sys
SR=44100; BPM=78; beat=60/BPM; bar=4*beat
def mtof(n): return 440*2**((n-69)/12)
# Progresi: Fmaj7 - Em7 - Dm7 - Cmaj7 / Fmaj7 - G6 - Em7 - Am7  (8 bar, ulang 2x)
ch=[[53,57,60,64],[52,55,59,62],[50,53,57,60],[48,52,55,59],
    [53,57,60,64],[55,59,62,64],[52,55,59,62],[45,48,52,55]]
bars=len(ch)*2; N=int(SR*bar*bars); out=np.zeros(N)
def env(n,a=0.01,r=0.2):
    t=np.arange(n)/SR; e=np.minimum(1,t/a)*np.exp(-t/r); return e
def sq(f,n,duty=0.5):
    t=np.arange(n)/SR; return np.where((t*f)%1<duty,1.0,-1.0)
def tri(f,n):
    t=np.arange(n)/SR; return 2*np.abs(2*((t*f)%1)-1)-1
def add(sig,start):
    s=int(start*SR); e=min(N,s+len(sig)); 
    # bungkus ke awal untuk gelung lancar
    out[s:e]+=sig[:e-s]
    if s+len(sig)>N: out[:s+len(sig)-N]+=sig[e-s:]
mel=[ [72,None,76,74,72,None,69,None],[71,None,74,72,71,None,67,None],
      [69,None,72,74,77,None,76,74],[72,None,None,71,72,None,None,None],
      [72,None,76,79,77,None,76,74],[74,None,79,77,76,None,74,None],
      [71,None,74,76,74,None,72,71],[69,None,None,None,None,None,None,None]]
rng=np.random.default_rng(7)
for b in range(bars):
    c=ch[b%8]; t0=b*bar
    # pad lembut (segi tiga, panjang)
    n=int(bar*SR)
    for x in c:
        pad=tri(mtof(x),n)*0.05*np.minimum(1,np.arange(n)/(0.3*SR))*np.minimum(1,(n-np.arange(n))/(0.3*SR))
        add(pad,t0)
    # bass: 2 not per bar
    for k in range(2):
        n=int(2*beat*SR); f=mtof(c[0]-12)
        add(tri(f,n)*0.22*env(n,0.005,0.9),t0+k*2*beat)
    # arpeggio square 1/8 duty 0.25
    pat=[0,1,2,3,2,1,2,3]
    for k in range(8):
        n=int(0.5*beat*SR); f=mtof(c[pat[k]]+12)
        add(sq(f,n,0.25)*0.035*env(n,0.003,0.12),t0+k*0.5*beat)
    # melodi pada pusingan kedua sahaja (lebih tenang di awal)
    if b>=8:
        for k,nn in enumerate(mel[b%8]):
            if nn is None: continue
            n=int(1.2*beat*SR); f=mtof(nn)
            vib=1+0.004*np.sin(2*np.pi*5*np.arange(n)/SR)
            t=np.arange(n)/SR; s=np.where((np.cumsum(f*vib/SR))%1<0.5,1.0,-1.0)
            add(s*0.05*env(n,0.01,0.5),t0+k*0.5*beat)
    # hi-hat noise halus
    for k in range(8):
        n=int(0.05*SR); add(rng.uniform(-1,1,n)*0.012*env(n,0.001,0.015),t0+k*0.5*beat+ (0.5*beat if False else 0))
# low-pass ringkas supaya lembut (purata bergerak)
k=np.ones(6)/6; out=np.convolve(np.concatenate([out[-5:],out]),k,'valid')
# gema ringkas
d=int(0.375*SR); wet=np.roll(out,d)*0.25+np.roll(out,2*d)*0.1; out=out+wet
out/=np.max(np.abs(out))*1.12
pcm=(out*32767).astype('<i2'); st=np.repeat(pcm[:,None],2,1)
with wave.open(sys.argv[1],'wb') as w:
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR); w.writeframes(st.tobytes())
print(N/SR,'saat')
