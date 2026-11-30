precision mediump float;
uniform sampler2D uTexture;
uniform float uProgress;
uniform float uIntensity;
varying vec2 vTexCoord;

void main() {
    vec2 p = vTexCoord - vec2(0.5);
    float r = length(p);
    float a = atan(p.y, p.x);
    float twist = (1.0 - uProgress) * uIntensity * (1.0 - smoothstep(0.0, 0.8, r)) * 3.0;
    a += twist;
    vec2 uv = vec2(cos(a), sin(a)) * r + vec2(0.5);
    gl_FragColor = texture2D(uTexture, clamp(uv, 0.0, 1.0));
}
