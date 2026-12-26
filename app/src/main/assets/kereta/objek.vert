attribute vec3 aP; attribute vec3 aN; attribute float aB;
uniform mat4 uVP; uniform mat4 uM;
varying vec3 vW; varying vec3 vN; varying vec3 vL; varying vec3 vLN; varying float vB;
void main(){
  vec4 w = uM * vec4(aP, 1.0);
  vW = w.xyz; vN = (uM * vec4(aN, 0.0)).xyz; vL = aP; vLN = aN; vB = aB;
  gl_Position = uVP * w;
}
