precision mediump float;
uniform sampler2D uTexture;
uniform float uProgress;
uniform float uIntensity;
varying vec2 vTexCoord;

void main() {
    float zoom = 1.0 + (1.0 - uProgress) * 0.18 * uIntensity;
    vec2 uv = (vTexCoord - vec2(0.5)) / zoom + vec2(0.5);
    gl_FragColor = texture2D(uTexture, clamp(uv, 0.0, 1.0));
}
