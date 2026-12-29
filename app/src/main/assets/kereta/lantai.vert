attribute vec2 aP; uniform mat4 uVP; varying vec3 vW;
void main(){ vW = vec3(aP.x, 0.0, aP.y); gl_Position = uVP * vec4(vW, 1.0); }
