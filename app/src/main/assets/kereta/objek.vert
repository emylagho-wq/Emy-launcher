attribute vec3 aP; attribute vec3 aN; attribute vec4 aW; attribute vec4 aB;
uniform mat4 uVP; uniform mat4 uM;
varying vec3 vW; varying vec3 vN; varying vec4 vC; varying vec4 vB; varying float vZ;
void main(){
  vec4 w = uM * vec4(aP, 1.0);
  vW = w.xyz; vN = (uM * vec4(aN, 0.0)).xyz; vC = vec4(aW.rgb * aW.rgb, aW.a); vB = aB; vZ = aP.z;
  gl_Position = uVP * w;
}
