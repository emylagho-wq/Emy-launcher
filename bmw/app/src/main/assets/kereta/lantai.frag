varying vec3 vW;
uniform float uParkir; uniform float uJalur; uniform float uOff; uniform float uLampu;
uniform vec3 uAtas; uniform vec3 uBawah; uniform vec2 uSkrin; uniform float uGambar; uniform float uFoto;
float garis(float d, float w, float aa){ return smoothstep(w+aa, w, abs(d)); }
void main(){
  float x = vW.x, z = vW.z; float d = length(vW - uEye); float aa = 0.004 + d*0.0022;
#ifndef JALAN
  vec3 latar = mix(uBawah, uAtas, gl_FragCoord.y/uSkrin.y); latar = pow(latar, vec3(2.2));
  // studio: petak parkir
  vec3 a = latar;
  float g = garis(abs(x)-1.45, 0.045, aa);
  g = max(g, step(abs(x),1.45) * garis(mod(z+2.7,5.4), 0.045, aa));
  a = mix(a, vec3(0.42,0.45,0.54), g*uParkir*smoothstep(16.0,5.0,length(vW.xz)));
  // studio: jalur cahaya memandu
  float s = smoothstep(2.6,0.2,abs(x)) * smoothstep(-9.0,3.0,z) * smoothstep(16.0,4.0,z);
  a += uAksen * s * 0.26 * uJalur;
  a += (uAksen*0.9+vec3(0.25)) * garis(abs(x)-1.75, 0.014, aa) * uJalur * smoothstep(14.0,2.0,abs(z));
  a += uAksen * 0.10 * smoothstep(2.6,0.7,length(vW.xz*vec2(1.0,0.55)));
#endif
#ifndef STUDIO
  // jalan senja
  float zz = z + uOff;
  vec3 b = uS[11];
  float jl = max(garis(abs(x)-5.4,0.07,aa*1.5), garis(abs(x)-1.75,0.06,aa*1.5)*step(fract(zz/12.0),0.38));
  b = mix(b, uS[12], jl);
  if (abs(x) > 6.0) b = uS[11]*0.85;
  vec3 r = reflect(normalize(vW-uEye), vec3(0.0,1.0,0.0));
  b += langit(r) * (0.03 + 0.30*pow(1.0-max(r.y,0.0),6.0));
  
#ifdef FOTO
  b = mix(b, uS[0], smoothstep(30.0,200.0,d));
#else
  b = mix(b, mix(langit(normalize(vec3(vW.x-uEye.x,0.0,vW.z-uEye.z))), uS[0], uFoto), smoothstep(30.0,200.0,d));
#endif
#endif
#ifdef JALAN
  vec3 c = b;
#else
#ifdef STUDIO
  vec3 c = a;
#else
  vec3 c = mix(a, b, uSenja);
#endif
#endif
  // cahaya lampu depan dan bayang
  c += vec3(0.9,0.95,1.0) * uLampu * mix(0.22,0.05,uSenja) * smoothstep(2.0,3.2,z) * smoothstep(11.0,3.0,z) * smoothstep(1.0+z*0.18,0.3,abs(x));
  vec2 q = max(abs(vec2(x,z+0.03)) - vec2(0.55,1.95), 0.0); float sd = length(q);
  float by = mix(0.05, 1.0, smoothstep(0.0,0.78,sd));
  c *= by;
  // tapak tayar: gelap betul-betul di bawah setiap roda supaya kereta nampak memijak jalan
  vec2 tp = vec2(abs(x)-0.785, abs(z)-1.406);
  c *= 1.0 - 0.80*smoothstep(0.34, 0.06, length(tp*vec2(1.25,0.80)));
#ifdef FOTO
  gl_FragColor = vec4(nada(c), 1.0);
#else
#ifdef STUDIO
  gl_FragColor = vec4(pow(c,vec3(1.0/2.2)), 1.0);
#else
  // atas gambar sendiri: jalan hilang, tinggal bayang kereta
  float lut = uGambar * uSenja;
  vec3 h = mix(pow(c,vec3(1.0/2.2)), nada(c), uSenja);
  float a2 = (1.0 - mix(0.18, 1.0, smoothstep(0.0,0.95,sd))) + 0.22*smoothstep(4.5,0.0,length(vW.xz*vec2(1.0,0.6)));
  float luarJalan = uFoto * uSenja * step(6.2, abs(x));       // luar tembok: nampak bandar
  gl_FragColor = vec4(mix(h, vec3(0.0), lut), mix(1.0, clamp(a2,0.0,0.88), lut) * (1.0 - luarJalan));
#endif
#endif
}
