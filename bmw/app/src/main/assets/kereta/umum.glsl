#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform vec3 uEye;
// 0 = studio gelap, 1 = jalan. Bila tetap, app guna varian JALAN atau STUDIO supaya GPU tak kira yang tak dipakai
#ifdef JALAN
#define uSenja 1.0
#else
#ifdef STUDIO
#define uSenja 0.0
#else
uniform float uSenja;
#endif
#endif
uniform vec3 uAksen;    // warna ambient light
// Suasana jalan (Suasana.kt): 0 ufuk, 1 tengah, 2 atas, 3 cahaya matahari, 4 awan, 5 bukit, 6 bangunan,
// 7 cahaya utama, 8 cahaya sekitar atas, 9 cahaya sekitar bawah, 10 arah cahaya, 11 jalan, 12 garis jalan
uniform vec3 uS[13];
vec3 langit(vec3 d){
  float y = max(d.y, 0.0);
  float s = max(dot(normalize(d), normalize(vec3(0.42, 0.10, 1.0))), 0.0);
  vec3 c = mix(uS[0], uS[1], smoothstep(0.0,0.16,y));
  c = mix(c, uS[2], smoothstep(0.08,0.50,y));
  c += uS[3] * (pow(s,20.0)*0.42 + pow(s,260.0)*1.4);
  return c;
}
vec3 studio(vec3 d){
  vec3 c = mix(vec3(0.030,0.042,0.070), vec3(0.075,0.095,0.14), smoothstep(-0.1,0.5,d.y));
  c += vec3(0.95,1.0,1.10) * smoothstep(0.62,0.80,d.y) * smoothstep(0.75,0.45,abs(d.x));
  c += vec3(0.75,0.85,1.0) * smoothstep(0.10,0.0,abs(d.y-0.30)) * smoothstep(0.2,0.7,abs(d.x)) * 0.55;
  return c;
}
vec3 sekeliling(vec3 d){
#ifndef JALAN
  vec3 a = mix(vec3(0.012,0.016,0.026) + uAksen*0.05, studio(d), smoothstep(-0.12,0.02,d.y));
#endif
#ifndef STUDIO
  vec3 b = mix(uS[11]*1.4, langit(d), smoothstep(-0.10,0.02,d.y));
#endif
#ifdef JALAN
  return b;
#else
#ifdef STUDIO
  return a;
#else
  return mix(a, b, uSenja);
#endif
#endif
}
vec3 nada(vec3 c){ c = c*(2.51*c+0.03)/(c*(2.43*c+0.59)+0.14); return pow(clamp(c,0.0,1.0), vec3(1.0/2.2)); }
