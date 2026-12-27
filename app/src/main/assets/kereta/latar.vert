attribute vec2 aP; varying vec2 vP; varying vec3 vD; uniform mat4 uInv; uniform vec3 uMata;
void main(){ vP = aP; vec4 a = uInv * vec4(aP, 1.0, 1.0); vD = a.xyz/a.w - uMata; gl_Position = vec4(aP, 0.9999, 1.0); }
