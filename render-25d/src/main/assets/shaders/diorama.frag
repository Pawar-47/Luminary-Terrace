#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vNormal;

uniform vec3 uBaseColor;
uniform vec3 uLightDir;
uniform vec3 uCameraPos;
uniform float uRoughness;
uniform float uMetallic;
uniform float uContactAO;
uniform float uGlow;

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
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCameraPos - vWorldPos);
    vec3 L = normalize(uLightDir);
    vec3 H = normalize(L + V);

    float ndl = max(dot(N, L), 0.0);
    float ndh = max(dot(N, H), 0.0);
    float fresnel = pow(clamp(1.0 - max(dot(N, V), 0.0), 0.0, 1.0), 4.0);

    vec3 warmSun = vec3(1.00, 0.91, 0.78);
    vec3 skyFill = vec3(0.42, 0.50, 0.62) * (0.5 + 0.5 * N.y);

    float specPow = mix(128.0, 12.0, uRoughness);
    vec3 specColor = mix(vec3(0.04), uBaseColor, uMetallic);
    vec3 spec = specColor * pow(ndh, specPow) * ndl;

    vec3 diffuse = uBaseColor * (1.0 - uMetallic * 0.85) * (ndl * warmSun + skyFill * 0.55);
    vec3 rim = vec3(0.95, 0.84, 0.66) * fresnel * mix(0.18, 0.45, uMetallic);
    vec3 emissive = vec3(1.0, 0.74, 0.36) * uGlow;

    vec3 color = (diffuse + spec + rim) * uContactAO + emissive;
    color = acesToneMap(color);
    color = pow(color, vec3(1.0 / 2.2));
    fragColor = vec4(color, 1.0);
}
