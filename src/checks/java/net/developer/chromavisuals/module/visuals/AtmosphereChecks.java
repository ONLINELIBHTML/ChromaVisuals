package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.client.render.AtmosphereColor;

public final class AtmosphereChecks {
    public static void main(String[] args) {
        int original = 0x70123456, target = 0xebabc123;
        assert AtmosphereColor.tint(original, target, 0) == original;
        assert AtmosphereColor.tint(original, target, 255) == 0x70abc123;
        assert AtmosphereColor.tint(0x7e0000ff, 0xffff0000, 128) == 0x7e80007f;
        assert AtmosphereColor.tintChannel(0.1234567f, 70, 0) == 0.1234567f;
        assert AtmosphereColor.tintChannel(0.1234567f, 70, 255) == 70 / 255f;
        assert Math.abs(AtmosphereColor.tintChannel(0.25f, 255, 128) - (0.25f + 0.75f * 128 / 255)) < 0.000001f;
        assert AtmosphereColor.gradient(0xffff0000, 0xff0000ff, 0.81f) == 0xff3000cf;
        assert AtmosphereColor.gradient(0x00ff0000, 0xff0000ff, 0.81f) == 0xcf0000ff;
        assert AtmosphereColor.gradient(0xffff0000, 0x000000ff, 0.81f) == 0x30ff0000;
        assert AtmosphereColor.gradient(0x00ff0000, 0x000000ff, 0.81f) == 0;
        assert AtmosphereColor.gradient(0x40ff0000, 0xc00000ff, 0.5f) == 0x804000bf;
        for (int a=0; a<256; a++) {
            assert (AtmosphereColor.tint(original, target, a) >>> 24) == 0x70;
            for (int b=0; b<256; b++) {
                int g = AtmosphereColor.gradient((a << 24) | 0xff0000, (b << 24) | 0xff, 0.81f);
                assert (g >>> 24) == Math.round(a + (b - a) * 0.81f);
            }
        }
        System.out.println("CV_ATMOSPHERE_CHECKS: opacity endpoints, vanilla fog precision, 65536 gradient pairs");
    }
}
