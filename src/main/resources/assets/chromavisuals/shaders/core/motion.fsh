#version 330

// Motion Blur (ChromaVisuals): настоящее размытие движения камеры.
// По глубине пикселя находим, где он был на прошлом кадре, и размываем вдоль этого пути.
// Ничего не "тянется" шлейфом: когда камера стоит, кадр чёткий; скорость не зависит от FPS.

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform Motion {
    mat4 InvProj;       // экран -> камера (текущий кадр)
    mat4 InvViewRot;    // камера -> мир (поворот, текущий кадр)
    mat4 PrevViewProj;  // мир (относительно прошлой камеры) -> экран прошлого кадра
    vec4 CamDelta;      // смещение камеры с прошлого кадра (xyz), множитель выдержки (w)
    vec4 Info;          // ширина, высота, число выборок, макс. длина (доля экрана)
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec2 uv = texCoord;
    vec3 base = texture(InSampler, uv).rgb;
    float depth = min(texture(DepthSampler, uv).r, 0.9999);

    vec4 v = InvProj * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 P = v.xyz / v.w;
    vec3 world = (InvViewRot * vec4(P, 0.0)).xyz + CamDelta.xyz;
    vec4 prev = PrevViewProj * vec4(world, 1.0);

    vec3 color = base;
    if (prev.w > 0.01) {
        vec2 prevUv = prev.xy / prev.w * 0.5 + 0.5;
        vec2 vel = (uv - prevUv) * CamDelta.w;
        float len = length(vel * Info.xy);
        float maxLen = Info.w * Info.y;
        if (len > maxLen) {
            vel *= maxLen / len;
            len = maxLen;
        }
        // меньше полупикселя - размывать нечего
        if (len > 0.5) {
            int n = int(Info.z);
            float jitter = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);
            vec3 sum = vec3(0.0);
            for (int i = 0; i < n; i++) {
                float t = (float(i) + jitter) / float(n) - 0.5;
                sum += texture(InSampler, clamp(uv + vel * t, vec2(0.0), vec2(1.0))).rgb;
            }
            color = sum / float(n);
        }
    }

    if (any(isnan(color)) || any(isinf(color))) {
        color = base;
    }
    fragColor = vec4(color, 1.0);
}
