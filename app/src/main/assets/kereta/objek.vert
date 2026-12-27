attribute vec3 aP; attribute vec3 aN; attribute vec4 aW; attribute vec4 aB;
uniform mat4 uVP; uniform mat4 uM; uniform float uRoda;
varying vec3 vW; varying vec3 vN; varying vec4 vC; varying vec4 vB; varying float vZ;
void main(){
  vec4 w = uM * vec4(aP, 1.0);
  // roda: tapak leper di jalan, dan bahagian atas terlindung oleh lengkung badan (tak berputar bersama roda)
  if (uRoda > 0.5) w.y = max(w.y, 0.0);
  float lindung = 1.0 - uRoda * (0.65 * smoothstep(0.36, 0.56, w.y) + 0.35 * smoothstep(0.10, 0.0, w.y));
  vW = w.xyz; vN = (uM * vec4(aN, 0.0)).xyz; vC = vec4(aW.rgb * aW.rgb, aW.a * lindung); vB = aB; vZ = aP.z;
  gl_Position = uVP * w;
}
