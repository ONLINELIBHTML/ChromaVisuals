#version 330

// Bloom: уменьшение кадра в 4 раза + выделение ярких мест (мягкий порог).
// 4 билинейные выборки покрывают блок 4x4 пикселя; вес по яркости гасит одиночные "искры".

uniform sampler2D InSampler;

layout(std140) uniform BloomDown {
    vec4 Src;    // 1/ширина, 1/высота исходника, порог, мягкость
};

in vec2 texCoord;
out vec4 fragColor;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

vec3 bright(vec3 c) {
    float l = dot(c, LUMA);
    float knee = Src.w;
    float soft = clamp(l - Src.z + knee, 0.0, 2.0 * knee);
    soft = soft * soft / (4.0 * knee + 1e-4);
    float w = max(soft, l - Src.z) / max(l, 1e-4);
    return c * clamp(w, 0.0, 1.0);
}

void main() {
    vec2 o = Src.xy;
    vec3 a = bright(texture(InSampler, texCoord + vec2(-o.x, -o.y)).rgb);
    vec3 b = bright(texture(InSampler, texCoord + vec2( o.x, -o.y)).rgb);
    vec3 c = bright(texture(InSampler, texCoord + vec2(-o.x,  o.y)).rgb);
    vec3 d = bright(texture(InSampler, texCoord + vec2( o.x,  o.y)).rgb);
    // усреднение с весом 1/(1+яркость) - без мерцающих пикселей
    float wa = 1.0 / (1.0 + dot(a, LUMA));
    float wb = 1.0 / (1.0 + dot(b, LUMA));
    float wc = 1.0 / (1.0 + dot(c, LUMA));
    float wd = 1.0 / (1.0 + dot(d, LUMA));
    vec3 sum = (a * wa + b * wb + c * wc + d * wd) / (wa + wb + wc + wd);
    fragColor = vec4(sum, 1.0);
}
