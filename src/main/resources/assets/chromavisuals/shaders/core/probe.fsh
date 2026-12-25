#version 330

// Проверка эффектов: средняя яркость кадра до (InSampler) и после (OutSampler) прохода.
// Пиксель 0 - "до", пиксель 1 - "после". Если после почти чёрное, а до - нет, эффект сломан
// на этой видеокарте и мод его отключит, а не оставит игроку чёрный экран.

uniform sampler2D InSampler;
uniform sampler2D OutSampler;

out vec4 fragColor;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

void main() {
    bool after = gl_FragCoord.x > 1.0;
    float sum = 0.0;
    float bad = 0.0;
    for (int y = 0; y < 8; y++) {
        for (int x = 0; x < 8; x++) {
            vec2 uv = (vec2(x, y) + 0.5) / 8.0;
            vec3 c = after ? texture(OutSampler, uv).rgb : texture(InSampler, uv).rgb;
            if (any(isnan(c)) || any(isinf(c))) {
                bad += 1.0;
                c = vec3(0.0);
            }
            sum += dot(clamp(c, 0.0, 1.0), LUMA);
        }
    }
    fragColor = vec4(sum / 64.0, bad / 64.0, 0.0, 1.0);
}
