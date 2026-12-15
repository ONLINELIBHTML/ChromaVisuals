#version 330

// Bloom: гауссово размытие в одну сторону (9 точек через 5 билинейных выборок).

uniform sampler2D InSampler;

layout(std140) uniform BloomBlur {
    vec4 Dir;    // шаг в UV по x/y (уже с учётом размера и разлёта)
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec2 d = Dir.xy;
    vec3 c = texture(InSampler, texCoord).rgb * 0.2270270270;
    c += texture(InSampler, texCoord + d * 1.3846153846).rgb * 0.3162162162;
    c += texture(InSampler, texCoord - d * 1.3846153846).rgb * 0.3162162162;
    c += texture(InSampler, texCoord + d * 3.2307692308).rgb * 0.0702702703;
    c += texture(InSampler, texCoord - d * 3.2307692308).rgb * 0.0702702703;
    fragColor = vec4(c, 1.0);
}
