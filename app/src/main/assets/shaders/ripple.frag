precision mediump float;
uniform sampler2D uTexture;
uniform float uProgress;
uniform float uIntensity;
varying vec2 vTexCoord;

void main() {
    vec2 p = vTexCoord - vec2(0.5);
    float r = length(p);
    float wave = sin(r * 48.0 - uProgress * 18.0) * exp(-r * 5.0);
    vec2 uv = vTexCoord + normalize(p + vec2(0.0001)) * wave * 0.012 * uIntensity * (1.0-uProgress);
    gl_FragColor = texture2D(uTexture, clamp(uv, 0.0, 1.0));
}
