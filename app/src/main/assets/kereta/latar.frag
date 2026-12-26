varying vec2 vP; uniform mat4 uInv; uniform vec3 uAtas; uniform vec3 uBawah;
uniform float uMalam; uniform float uGambar; uniform sampler2D uTeks; uniform vec2 uPotong;
float h1(float n){ return fract(sin(n*127.1)*43758.5453); }
void main(){
  vec4 a = uInv * vec4(vP, 1.0, 1.0); vec3 d = normalize(a.xyz/a.w - uEye);
  vec3 c = langit(vec3(d.x, max(d.y,0.0), d.z));
  float az = atan(d.x, d.z);
  float aw = sin(az*5.0+d.y*30.0)*0.5 + sin(az*11.0-d.y*52.0+1.3)*0.3 + sin(az*23.0+d.y*75.0)*0.2;
  c += uS[4] * smoothstep(0.15,0.9,aw) * smoothstep(0.02,0.10,d.y) * smoothstep(0.42,0.16,d.y) * 0.45;
  float bk = 0.040 + 0.020*sin(az*3.0+1.0) + 0.012*sin(az*9.0) + 0.004*sin(az*31.0);
  c = mix(mix(uS[5], c, 0.25), c, smoothstep(bk-0.002,bk+0.002,d.y));
  // siluet bandar di ufuk
  float i = floor(az*70.0); float t = 0.012 + 0.055*pow(h1(i),3.0)*smoothstep(0.9,0.2,abs(az+0.15));
  float km = smoothstep(0.004,0.0,abs(abs(az+0.16)-0.012)-0.0055*smoothstep(0.135,0.03,d.y)); // menara berkembar
  t = max(t, km*0.125);
  if (uMalam > 0.5) {                       // bintang
    vec2 g = vec2(az*90.0, d.y*110.0); vec2 q = floor(g); float b = h1(q.x*3.7 + q.y*57.3);
    c += vec3(0.55,0.62,0.80) * step(0.965,b) * smoothstep(0.16,0.0,length(fract(g)-0.5)) * smoothstep(0.06,0.20,d.y);
  }
  if (d.y < t) {
    c = mix(uS[6], c, 0.12);
    vec2 g = vec2(az*350.0, d.y*420.0); vec2 q = floor(g); vec2 k = abs(fract(g)-0.5);      // tingkap menyala
    c += vec3(0.95,0.62,0.28) * uMalam * step(0.62,h1(q.x*1.3 + q.y*7.9)) * step(k.x,0.30) * step(k.y,0.28) * 0.55 * step(0.004,d.y);
  }
  vec3 s = mix(uBawah, uAtas, vP.y*0.5+0.5);
  vec3 h = nada(c);
  if (uGambar > 0.5) h = texture2D(uTeks, vec2(0.5) + vec2(vP.x,-vP.y)*0.5*uPotong).rgb;      // gambar sendiri
  gl_FragColor = vec4(mix(s, h, uSenja), 1.0);
}
