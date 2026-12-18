#version 300 es
precision highp float;

in vec2 vUv;

uniform float uAspect;
uniform float uTime;
uniform float uParallax;

out vec4 fragColor;

vec3 acesToneMap(vec3 x) {
    const float a = 2.51;
    const float b = 0.03;
    const float c = 2.43;
    const float d = 0.59;
    const float e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
}

void main() {
    vec2 uv = vUv;
    float aspect = max(uAspect, 0.2);

    vec3 upper = vec3(0.035, 0.045, 0.072);
    vec3 lower = vec3(0.170, 0.112, 0.074);
    float depthMix = smoothstep(0.0, 1.0, uv.y);
    vec3 color = mix(upper, lower, depthMix);

    float sweep = uv.x + uParallax * sin(uv.y * 9.0 + uTime * 0.08);
    float band = sin((uv.y + 0.018 * sin(sweep * 6.0 + uTime * 0.05)) * 26.0 + uTime * 0.12);
    float stratum = 1.0 - smoothstep(0.42, 0.78, abs(band));
    color += vec3(0.115, 0.076, 0.040) * stratum * (0.35 + 0.35 * (1.0 - uv.y));

    vec2 sunDelta = (uv - vec2(0.73, 0.19)) * vec2(aspect, 1.0);
    float sun = 1.0 - smoothstep(0.0, 0.38, length(sunDelta));
    color += vec3(1.00, 0.58, 0.24) * sun * 0.18;

    vec2 edge = (uv - 0.5) * vec2(aspect, 1.0);
    float vignette = 1.0 - smoothstep(0.28, 0.92, length(edge));
    color *= mix(0.58, 1.0, vignette);

    color = acesToneMap(color * 1.08);
    color = pow(color, vec3(1.0 / 2.2));
    fragColor = vec4(color, 1.0);
}
