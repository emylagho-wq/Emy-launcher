attribute vec2 aP; uniform vec4 uK; uniform vec4 uT; varying vec2 vT;
void main(){ vT = uT.xy + aP*uT.zw; gl_Position = vec4((uK.xy + aP*uK.zw)*2.0 - 1.0, 0.0, 1.0); }
