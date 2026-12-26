#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform vec3 uEye;
uniform float uSenja;   // 0 = studio gelap, 1 = jalan waktu senja
uniform vec3 uAksen;    // warna ambient light
vec3 langit(vec3 d){
  float y = max(d.y, 0.0);
  float s = max(dot(normalize(d), normalize(vec3(0.42, 0.10, 1.0))), 0.0);
  vec3 c = mix(vec3(0.52,0.13,0.055), vec3(0.17,0.035,0.06), smoothstep(0.0,0.16,y));
  c = mix(c, vec3(0.018,0.014,0.045), smoothstep(0.08,0.50,y));
  c += vec3(1.0,0.42,0.13) * (pow(s,20.0)*0.42 + pow(s,260.0)*1.4);
  return c;
}
vec3 studio(vec3 d){
  vec3 c = mix(vec3(0.030,0.042,0.070), vec3(0.075,0.095,0.14), smoothstep(-0.1,0.5,d.y));
  c += vec3(0.95,1.0,1.10) * smoothstep(0.62,0.80,d.y) * smoothstep(0.75,0.45,abs(d.x));
  c += vec3(0.75,0.85,1.0) * smoothstep(0.10,0.0,abs(d.y-0.30)) * smoothstep(0.2,0.7,abs(d.x)) * 0.55;
  return c;
}
vec3 sekeliling(vec3 d){
  vec3 a = studio(d), b = langit(d);
  if (d.y < 0.02) { a = mix(vec3(0.012,0.016,0.026) + uAksen*0.05, a, smoothstep(-0.12,0.02,d.y)); b = mix(vec3(0.03,0.022,0.028), b, smoothstep(-0.10,0.02,d.y)); }
  return mix(a, b, uSenja);
}
vec3 nada(vec3 c){ c = c*(2.51*c+0.03)/(c*(2.43*c+0.59)+0.14); return pow(clamp(c,0.0,1.0), vec3(1.0/2.2)); }
