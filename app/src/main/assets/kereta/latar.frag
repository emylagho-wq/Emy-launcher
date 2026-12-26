varying vec2 vP; uniform mat4 uInv; uniform vec3 uAtas; uniform vec3 uBawah;
float h1(float n){ return fract(sin(n*127.1)*43758.5453); }
void main(){
  vec4 a = uInv * vec4(vP, 1.0, 1.0); vec3 d = normalize(a.xyz/a.w - uEye);
  vec3 c = langit(vec3(d.x, max(d.y,0.0), d.z));
  float az = atan(d.x, d.z);
  float aw = sin(az*5.0+d.y*30.0)*0.5 + sin(az*11.0-d.y*52.0+1.3)*0.3 + sin(az*23.0+d.y*75.0)*0.2;
  c += vec3(0.42,0.10,0.05) * smoothstep(0.15,0.9,aw) * smoothstep(0.02,0.10,d.y) * smoothstep(0.42,0.16,d.y) * 0.45;
  float bk = 0.040 + 0.020*sin(az*3.0+1.0) + 0.012*sin(az*9.0) + 0.004*sin(az*31.0);
  c = mix(mix(vec3(0.07,0.018,0.028), c, 0.25), c, smoothstep(bk-0.002,bk+0.002,d.y));
  // siluet bandar di ufuk
  float i = floor(az*70.0); float t = 0.012 + 0.055*pow(h1(i),3.0)*smoothstep(0.9,0.2,abs(az+0.15));
  float km = smoothstep(0.004,0.0,abs(abs(az+0.16)-0.012)-0.0055*smoothstep(0.135,0.03,d.y)); // menara berkembar
  t = max(t, km*0.125);
  if (d.y < t) c = mix(vec3(0.016,0.008,0.014), c, 0.12);
  vec3 s = mix(uBawah, uAtas, vP.y*0.5+0.5);
  gl_FragColor = vec4(mix(s, nada(c), uSenja), 1.0);
}
