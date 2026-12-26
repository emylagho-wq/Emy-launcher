varying vec3 vW; varying vec3 vN; varying vec3 vL; varying vec3 vLN; varying float vB;
uniform sampler2D uWarna; uniform sampler2D uBahan;
uniform vec3 uCat; uniform float uPusing; uniform float uBrek; uniform float uLampu; uniform float uCermin;
void main(){
  vec3 n = normalize(vN); vec3 v = normalize(uEye - vW);
  if (dot(n,v) < 0.0) n = -n;
  vec3 ln = normalize(vLN); vec3 alb; vec3 b;
  vec3 dasar = vec3(0.02);
  float cat = 0.0, kilat = 0.1, pancar = 0.0;
  if (vB < 0.5) {
    if (vL.x > 0.50 && min(length(vL.zy - vec2(1.265,0.305)), length(vL.zy - vec2(-1.265,0.305))) < 0.345) discard;
    float ax = abs(ln.x); float x = vL.x * uCermin;
    float zp = (2.1 - vL.z) / 4.2;
    // baca keempat-empat unjuran dulu supaya mipmap tak pecah di sambungan
    vec2 uD = vec2((x+1.0)*0.25, (1668.0 - vL.y*512.0)/2048.0), uB = vec2(0.5 + (1.0-x)*0.25, uD.y);
    vec2 uS = vec2(zp, (768.0 - vL.y*768.0/1.575)/2048.0), uA = vec2(zp*887.0/2048.0, (1668.0 + (x+0.9)*380.0/1.8)/2048.0);
    vec3 wD = texture2D(uWarna,uD).rgb, wB = texture2D(uWarna,uB).rgb, wS = texture2D(uWarna,uS).rgb, wA = texture2D(uWarna,uA).rgb;
    vec3 bD = texture2D(uBahan,uD).rgb, bB = texture2D(uBahan,uB).rgb, bS = texture2D(uBahan,uS).rgb, bA = texture2D(uBahan,uA).rgb;
    if (vL.z > 1.45 && ln.z > ax*0.95 && ln.z > ln.y*0.62) { alb = wD; b = bD; }
    else if (vL.z < -1.45 && -ln.z > ax*0.95 && -ln.z > ln.y) { alb = wB; b = bB; }
    else if (ax > ln.y*0.80 || (vL.x > 0.50 && vL.y < 1.12 - vL.z*0.072 && vL.z < 0.60) || (vL.y < 0.795 && vL.z > 1.3 && vL.x > 0.40)) { alb = wS; b = bS; }
    else { alb = wA; b = bA; }
    dasar = pow(alb, vec3(2.2)); cat = b.r; kilat = b.g; pancar = b.b;
  } else if (vB < 1.5) { dasar = vec3(0.006); kilat = 0.02; }
  else if (vB < 2.5) { cat = 1.0; kilat = 0.5; }
  else if (vB > 3.5) { dasar = vec3(0.007,0.007,0.008); kilat = 0.50; }
  else {
    float r = length(vL.yz); float a = atan(vL.z, vL.y) + uPusing;
    if (r > 0.234) { dasar = vec3(0.012); kilat = 0.04; }
    else {
      // 8 jejari dua warna: muka perak nipis, sisi hitam, bercabang di hujung
      float s = abs(fract(a/6.28318*8.0) - 0.5) * 0.7854 * r;
      float cabang = max(0.0, r - 0.150) * 0.26;
      float jejari = smoothstep(0.0105, 0.0080, abs(s - cabang));
      jejari *= smoothstep(0.050,0.056,r);
      jejari = max(jejari, smoothstep(0.220,0.223,r));
      jejari = max(jejari, smoothstep(0.034,0.032,r) * 0.35);
      if (vL.x < 0.0) jejari = 0.0;
      dasar = mix(vec3(0.006), vec3(0.42,0.43,0.45), jejari); kilat = mix(0.03, 0.80, jejari);
      if (r < 0.022) { dasar = vec3(0.02); }
    }
  }
  dasar = mix(dasar, uCat, cat);
  float nv = max(dot(n,v),0.0), fr = 0.04 + 0.96*pow(1.0-nv,5.0);
  vec3 r = reflect(-v,n);
  vec3 l = normalize(mix(vec3(0.35,0.95,0.25), vec3(0.42,0.35,1.0), uSenja));
  float ao = mix(0.35,1.0,smoothstep(0.0,0.75,vW.y));
  vec3 atas = mix(vec3(0.30,0.34,0.44), vec3(0.24,0.17,0.24), uSenja), bawah = mix(vec3(0.030,0.036,0.055), vec3(0.07,0.04,0.045), uSenja);
  vec3 amb = mix(bawah, atas, n.y*0.5+0.5) + mix(vec3(0.10,0.12,0.17), vec3(0.10,0.06,0.07), uSenja) * abs(n.x);
  vec3 lc = mix(vec3(0.70,0.74,0.82), vec3(0.85,0.36,0.17), uSenja);
  vec3 c = dasar * (amb + lc*max(dot(n,l),0.0)) * ao;
  float pf = mix(0.8*kilat*kilat*kilat*kilat, 0.05, cat);
  c += sekeliling(r) * mix(pf, 1.0, fr*mix(kilat,0.9,cat)) * mix(0.5,1.0,ao);
  c += lc * pow(max(dot(r,l),0.0), 260.0) * 2.5 * kilat;
  c += uAksen * 0.035 * smoothstep(0.45,0.0,vW.y) * (0.3 + abs(n.x));
  float depan = step(0.0, vL.z);
  if (vB < 0.5) c += dasar * pancar * mix(1.3 + uBrek*5.0 + uLampu, 0.25 + uLampu*5.0, depan);
  gl_FragColor = vec4(nada(c), 1.0);
}
