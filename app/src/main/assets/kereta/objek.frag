varying vec3 vW; varying vec3 vN; varying vec4 vC; varying vec4 vB; varying float vZ;
uniform vec3 uCat; uniform float uBrek; uniform float uLampu; uniform float uKanta;
void main(){
  vec3 n = normalize(vN); vec3 v = normalize(uEye - vW);
  if (dot(n,v) < 0.0) n = -n;
  float cat = vB.r, kilat = vB.g, pancar = vB.b, logam = vB.a, ao = vC.a;
  vec3 dasar = mix(vC.rgb, uCat, cat);
  float nv = max(dot(n,v),0.0), fr = 0.04 + 0.96*pow(1.0-nv,5.0);
  vec3 r = reflect(-v,n);
  vec3 pantul = sekeliling(r) * mix(0.25, 1.0, ao);
  if (uKanta > 0.5) {                       // kanta lampu lut sinar
    vec3 c = pantul * (fr * 1.6 + 0.05) + vC.rgb * logam * (0.55 + uBrek * 0.8);
    float a = clamp(mix(0.05, 0.42, logam) + fr * 0.8, 0.0, 1.0);
    gl_FragColor = vec4(nada(c), a); return;
  }
  vec3 l = normalize(mix(vec3(0.45,0.80,0.42), vec3(0.42,0.35,1.0), uSenja));
  vec3 atas = mix(vec3(0.23,0.25,0.30), vec3(0.24,0.17,0.24), uSenja), bawah = mix(vec3(0.020,0.026,0.045), vec3(0.07,0.04,0.045), uSenja);
  vec3 amb = mix(bawah, atas, n.y*0.5+0.5) + mix(vec3(0.030,0.036,0.052), vec3(0.06,0.035,0.04), uSenja) * abs(n.x);
  vec3 lc = mix(vec3(0.39,0.40,0.43), vec3(0.85,0.36,0.17), uSenja);
  vec3 c = dasar * (1.0 - logam*0.75) * (amb * ao + lc * max(dot(n,l),0.0) * mix(0.25,1.0,ao));
  float k2 = kilat*kilat;
  c += pantul * mix(vec3(fr * k2), dasar * (0.25 + 0.75*k2), logam);
  c += pantul * cat * 0.115 * mix(0.4, 1.0, ao);          // lapisan jernih atas cat
  c += lc * pow(max(dot(r,l),0.0), 240.0) * 2.2 * k2 * ao;
  c += uAksen * 0.030 * smoothstep(0.45,0.0,vW.y) * (0.3 + abs(n.x)) * ao;
  float depan = step(0.0, vZ);
  c += vC.rgb * pancar * mix(1.1 + uBrek*4.0 + uLampu, 0.55 + uLampu*5.0, depan);
  gl_FragColor = vec4(nada(c), 1.0);
}
