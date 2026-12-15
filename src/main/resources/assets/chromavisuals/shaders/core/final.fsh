#version 330

// Последний проход перед интерфейсом: свечение Bloom + цветокоррекция Shaders Lite.

uniform sampler2D InSampler;
uniform sampler2D BloomSampler;

layout(std140) uniform Final {
    vec4 BloomInfo; // сила свечения, включено, -, -
    vec4 Tint;      // множитель цвета, сила фильтра (0 - без фильтра)
    vec4 Shadow;    // оттенок теней, его сила
    vec4 Params;    // контраст, насыщенность, яркость, подъём чёрного
};

in vec2 texCoord;
out vec4 fragColor;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

void main() {
    vec3 base = texture(InSampler, texCoord).rgb;
    vec3 c = base;

    if (BloomInfo.y > 0.5) {
        vec3 glow = texture(BloomSampler, texCoord).rgb;
        // "экранное" сложение: светлое не выгорает в белое
        c = 1.0 - (1.0 - c) * (1.0 - clamp(glow * BloomInfo.x, 0.0, 1.0));
    }

    if (Tint.a > 0.0) {
        vec3 g = c * Params.z * Tint.rgb;
        float lum = dot(g, LUMA);
        float shadows = 1.0 - smoothstep(0.0, 0.55, lum);
        g += (Shadow.rgb - 0.5) * Shadow.a * shadows;
        g = (g - 0.5) * Params.x + 0.5;
        lum = dot(g, LUMA);
        g = mix(vec3(lum), g, Params.y);
        g = g * (1.0 - Params.w) + Params.w;
        c = mix(c, clamp(g, 0.0, 1.0), Tint.a);
    }

    if (any(isnan(c)) || any(isinf(c))) {
        c = base;
    }
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
