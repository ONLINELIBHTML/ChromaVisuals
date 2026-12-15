#version 330

// Shaders Lite / Clouds & Haze: мягкие тени (AO по глубине), лучи солнца и дымка вдали.
// Работает после мира, но до руки и интерфейса, по копии кадра и буферу глубины.
// Важно для видеокарт: никаких dFdx/dFdy внутри условий (на NVIDIA/AMD/Intel это даёт мусор
// и чёрные пиксели), нормаль восстанавливается по соседним пикселям глубины; результат
// проверяется на NaN - при ошибке остаётся исходный цвет.

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform WorldFx {
    mat4 InvProj;     // экран -> пространство камеры
    mat4 InvViewRot;  // пространство камеры -> мир (только поворот, относительно камеры)
    vec4 ScreenInfo;  // ширина, высота, качество (0/1), время
    vec4 AoInfo;      // сила, радиус в блоках, включено, -
    vec4 RaysPos;     // солнце на экране (u, v), сила, включено
    vec4 RaysColor;   // цвет лучей, длина
    vec4 HazeColor;   // цвет дымки, плотность
    vec4 HazeInfo;    // начало, спад с высотой, Y камеры, макс. непрозрачность
    vec4 HazeInfo2;   // свечение горизонта, базовая высота, включено, -
};

in vec2 texCoord;
out vec4 fragColor;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);
const float SKY = 0.99999;

vec3 viewPos(vec2 uv, float depth) {
    vec4 p = InvProj * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return p.xyz / max(abs(p.w), 1e-6) * sign(p.w + 1e-12);
}

// Нормаль по соседям: с каждой стороны берём ближайшего соседа (меньше ошибок на краях блоков)
vec3 normalAt(vec2 uv, vec3 P) {
    vec2 px = 1.0 / ScreenInfo.xy;
    vec3 l = viewPos(uv - vec2(px.x, 0.0), texture(DepthSampler, uv - vec2(px.x, 0.0)).r);
    vec3 r = viewPos(uv + vec2(px.x, 0.0), texture(DepthSampler, uv + vec2(px.x, 0.0)).r);
    vec3 d = viewPos(uv - vec2(0.0, px.y), texture(DepthSampler, uv - vec2(0.0, px.y)).r);
    vec3 u = viewPos(uv + vec2(0.0, px.y), texture(DepthSampler, uv + vec2(0.0, px.y)).r);
    vec3 dx = abs(r.z - P.z) < abs(P.z - l.z) ? r - P : P - l;
    vec3 dy = abs(u.z - P.z) < abs(P.z - d.z) ? u - P : P - d;
    vec3 n = cross(dx, dy);
    float len = length(n);
    return len > 1e-8 ? n / len : vec3(0.0, 0.0, 1.0);
}

float ao(vec2 uv, vec3 P) {
    float dist = -P.z;
    // далеко AO почти не видно - экономим
    float far = 1.0 - smoothstep(48.0, 96.0, dist);
    if (far <= 0.0) {
        return 1.0;
    }
    vec3 N = normalAt(uv, P);
    // радиус в пикселях: блоки -> экран (InvProj[1][1] = 1 / масштаб проекции)
    float radiusPx = AoInfo.y / (InvProj[1][1] * max(dist, 0.1)) * ScreenInfo.y * 0.5;
    radiusPx = clamp(radiusPx, 2.0, 48.0);
    int count = ScreenInfo.z > 0.5 ? 12 : 6;
    // поворот узора по пикселям 2x2 - мелкий дизеринг вместо полос
    ivec2 ip = ivec2(gl_FragCoord.xy) & ivec2(1);
    float rot = float(ip.x + ip.y * 2) * 0.3927;
    vec2 px = 1.0 / ScreenInfo.xy;
    float occ = 0.0;
    for (int i = 0; i < count; i++) {
        float t = (float(i) + 0.5) / float(count);
        float a = t * 16.4493 + rot;
        float r = radiusPx * (0.2 + 0.8 * t);
        vec2 suv = clamp(uv + vec2(cos(a), sin(a)) * r * px, vec2(0.0), vec2(1.0));
        float sd = texture(DepthSampler, suv).r;
        vec3 S = viewPos(suv, min(sd, SKY));
        vec3 v = S - P;
        float len = length(v);
        float range = 1.0 - smoothstep(AoInfo.y * 0.6, AoInfo.y * 1.6, len);
        float valid = sd < SKY ? 1.0 : 0.0;
        occ += max(0.0, dot(N, v / max(len, 1e-4)) - 0.12) * range * valid;
    }
    occ /= float(count);
    return clamp(1.0 - occ * AoInfo.x * 2.2 * far, 0.0, 1.0);
}

vec3 rays(vec2 uv) {
    vec2 aspect = vec2(ScreenInfo.x / ScreenInfo.y, 1.0);
    // пиксели далеко от солнца почти ничего не получают - не считаем их
    if (length((uv - RaysPos.xy) * aspect) > 1.1) {
        return vec3(0.0);
    }
    int count = ScreenInfo.z > 0.5 ? 32 : 16;
    vec2 delta = (RaysPos.xy - uv) * RaysColor.a / float(count);
    vec2 p = uv + delta * fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);
    float decay = 1.0;
    vec3 sum = vec3(0.0);
    for (int i = 0; i < count; i++) {
        p += delta;
        vec2 q = clamp(p, vec2(0.0), vec2(1.0));
        float inside = (q == p) ? 1.0 : 0.0;
        float sky = step(SKY, texture(DepthSampler, q).r) * inside;
        vec3 c = texture(InSampler, q).rgb;
        // светит только само солнце и самое яркое небо возле него
        float near = exp(-length((q - RaysPos.xy) * aspect) * 7.0);
        float bright = smoothstep(0.8, 1.0, dot(c, LUMA)) + near * 0.6;
        sum += c * bright * near * decay * sky;
        decay *= 0.96;
    }
    return sum / float(count) * 4.5;
}

void main() {
    vec2 uv = texCoord;
    vec3 base = texture(InSampler, uv).rgb;
    vec3 color = base;
    float depth = texture(DepthSampler, uv).r;
    bool sky = depth >= SKY;

    vec3 P = viewPos(uv, sky ? 0.9999 : depth);
    vec3 world = (InvViewRot * vec4(P, 0.0)).xyz;

    if (AoInfo.z > 0.5 && !sky) {
        color *= ao(uv, P);
    }

    if (HazeInfo2.z > 0.5) {
        float h;
        if (sky) {
            vec3 dir = normalize(world + vec3(0.0, 1e-6, 0.0));
            h = HazeInfo2.x * pow(1.0 - abs(dir.y), 6.0);
        } else {
            float dist = length(world);
            h = 1.0 - exp(-max(0.0, dist - HazeInfo.x) * HazeColor.a);
            float y = HazeInfo.z + world.y;
            h *= exp(-max(0.0, y - HazeInfo2.y) * HazeInfo.y);
        }
        color = mix(color, HazeColor.rgb, clamp(h, 0.0, HazeInfo.w));
    }

    if (RaysPos.w > 0.5 && RaysPos.z > 0.001) {
        color += rays(uv) * RaysColor.rgb * RaysPos.z;
    }

    // защита: битое значение (NaN/Inf) - оставляем пиксель как был
    if (any(isnan(color)) || any(isinf(color))) {
        color = base;
    }
    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
