precision mediump float;
varying vec2 vT; uniform sampler2D uTeks; uniform float uA;
void main(){ gl_FragColor = texture2D(uTeks, vT) * uA; }
