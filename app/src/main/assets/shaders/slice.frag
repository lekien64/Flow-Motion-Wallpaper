precision mediump float;
uniform sampler2D uTexture;
uniform float uProgress;
uniform float uIntensity;
varying vec2 vTexCoord;

void main() {
    vec2 uv = vTexCoord;
    float sliceId = floor(uv.x * 18.0);
    float phase = mod(sliceId, 2.0) * 0.5;
    float offset = sin(uProgress * 3.14159265 + phase * 6.2831853)
                 * (1.0 - uProgress) * 0.08 * uIntensity;
    uv.y = clamp(uv.y + offset, 0.0, 1.0);
    gl_FragColor = texture2D(uTexture, uv);
}
