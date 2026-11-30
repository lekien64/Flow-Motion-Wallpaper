// Reference GLSL ES 1.00 shader for preview tooling. Runtime currently embeds the same effect family in MotionGlRenderer.
precision mediump float;
uniform sampler2D uTexture;
uniform float uTime;
uniform float uIntensity;
uniform int uEffect;
varying vec2 vTexCoord;
void main() {
    vec2 uv=vTexCoord;
    vec2 p=uv-0.5;
    vec4 c;
    if(uEffect==0) {
        vec2 d=uv-(vec2(0.5)+0.12*vec2(sin(uTime*0.4),cos(uTime*0.31)));
        float r=length(d);
        float w=sin(r*90.0-uTime*3.0)*exp(-r*12.0);
        uv+=normalize(d+0.0001)*w*0.018*uIntensity;
        c=texture2D(uTexture,clamp(uv,0.001,0.999));
    } else if(uEffect==1) {
        float bend=dot(p,p);
        vec2 q=p*(1.0+bend*0.1*uIntensity)+0.5;
        float scan=0.88+0.12*sin(q.y*900.0);
        c=texture2D(uTexture,q)*scan;
    } else {
        c=texture2D(uTexture,uv);
    }
    gl_FragColor=vec4(c.rgb,1.0);
}