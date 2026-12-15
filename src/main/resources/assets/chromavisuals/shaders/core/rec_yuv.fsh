#version 330

// Запись видео: кадр игры -> уменьшенный кадр NV12 (BT.709, ограниченный диапазон)
// прямо на видеокарте. Выходная текстура RGBA8 шириной W/4 и высотой H*3/2 побайтно
// совпадает с форматом nv12: сначала плоскость Y, потом чередующиеся U,V (сверху вниз).
// NV12 принимают все аппаратные кодировщики (NVENC, AMF, Quick Sync, Media Foundation, VA-API)
// и x264 - без перевода формата на процессоре.

uniform sampler2D InSampler;

layout(std140) uniform RecInfo {
    vec4 RecSize; // x, y - размер видео, z - во сколько раз уменьшаем
};

out vec4 fragColor;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

vec3 src(vec2 px, vec2 size) {
    // px - точка в пикселях видео (сверху вниз); в текстуре игры строки идут снизу вверх
    return texture(InSampler, vec2(px.x / size.x, 1.0 - px.y / size.y)).rgb;
}

// Среднее по квадрату вокруг точки: сглаживает уменьшение (без "лесенок" и мерцания).
// Если кадр почти не уменьшается - хватает одной выборки (меньше работы для встроек).
vec3 area(vec2 px, vec2 size, float r, float scale) {
    if (scale < 1.3) {
        return src(px, size);
    }
    return 0.25 * (src(px + vec2(-r, -r), size) + src(px + vec2(r, -r), size)
                 + src(px + vec2(-r, r), size) + src(px + vec2(r, r), size));
}

float byteAt(int b, int w, int h, float scale) {
    vec2 size = vec2(w, h);
    int ySize = w * h;
    if (b < ySize) {
        int r = b / w;
        int c = b - r * w;
        vec3 col = area(vec2(float(c) + 0.5, float(r) + 0.5), size, 0.25, scale);
        return (16.0 + 219.0 * dot(col, LUMA)) / 255.0;
    }
    // Плоскость UV: строка шириной w байт = w/2 пар (U, V) для пары строк видео
    int i = b - ySize;
    int r = i / w;
    int col = i - r * w;
    int c = col / 2;
    bool isV = (col - c * 2) == 1;
    // цвет - среднее по блоку 2×2 пикселя видео
    vec3 rgb = area(vec2(float(2 * c) + 1.0, float(2 * r) + 1.0), size, 0.5, 2.0);
    float y = dot(rgb, LUMA);
    float v = isV ? (rgb.r - y) / 1.5748 : (rgb.b - y) / 1.8556;
    return (128.0 + 224.0 * v) / 255.0;
}

void main() {
    int w = int(RecSize.x + 0.5);
    int h = int(RecSize.y + 0.5);
    float scale = RecSize.z;
    ivec2 p = ivec2(gl_FragCoord.xy);
    int base = p.y * w + p.x * 4;
    fragColor = clamp(vec4(byteAt(base, w, h, scale), byteAt(base + 1, w, h, scale),
                           byteAt(base + 2, w, h, scale), byteAt(base + 3, w, h, scale)), 0.0, 1.0);
}
