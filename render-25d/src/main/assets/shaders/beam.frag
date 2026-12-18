#version 300 es
precision highp float;

in vec2 vUv;

uniform float uTime;
uniform float uIntensity;
uniform int uMode;

out vec4 fragColor;

void main() {
    vec3 warm = vec3(1.00, 0.72, 0.32);
    vec3 color;
    if (uMode == 0) {
        float across = abs(vUv.x * 2.0 - 1.0);
        float core = pow(1.0 - clamp(across, 0.0, 1.0), 4.0);
        float halo = 1.0 - smoothstep(0.0, 1.0, across);
        float stream = 0.82 + 0.18 * sin(vUv.y * 14.0 - uTime * 5.0);
        color = warm * (core * 1.65 + halo * 0.36) * uIntensity * stream;
    } else {
        vec2 p = vUv * 2.0 - 1.0;
        float radius = length(p);
        float orb = pow(max(0.0, 1.0 - radius), 3.0);
        color = warm * orb * 1.9 * uIntensity;
    }
    fragColor = vec4(color, 1.0);
}
