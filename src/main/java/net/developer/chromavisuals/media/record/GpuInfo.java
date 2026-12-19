package net.developer.chromavisuals.media.record;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Какая видеокарта рисует игру: по названию из драйвера отличаем встроенную графику
 * (Intel HD/UHD/Iris/Xe, AMD Vega / Radeon Graphics / 680M...) от дискретной.
 */
public final class GpuInfo {

    public enum Kind {
        INTEL_INTEGRATED("Intel (built-in)"),
        AMD_INTEGRATED("AMD (built-in)"),
        NVIDIA("NVIDIA"),
        AMD("AMD"),
        INTEL_ARC("Intel Arc"),
        SOFTWARE("No video card (software)"),
        UNKNOWN("Unknown");

        public final String label;

        Kind(String label) {
            this.label = label;
        }

        public boolean integrated() {
            return this == INTEL_INTEGRATED || this == AMD_INTEGRATED;
        }
    }

    // Дискретные Intel Arc: A380, A770, B580... (встроенная Arc в Meteor Lake - без номера модели)
    private static final Pattern ARC_DISCRETE = Pattern.compile("arc(\\(tm\\))?\\s+[ab]\\d{3}");
    // Встроенные Radeon: Vega 3-11, 610M/660M/680M/740M/760M/780M/880M/890M, "Radeon Graphics", R5/R7 Graphics
    private static final Pattern AMD_APU = Pattern.compile(
            "vega\\s*\\d{1,2}\\b|radeon(\\(tm\\))?\\s+(graphics|\\d{3}m\\b|r[2-7]\\s+graphics)|radeon(\\(tm\\))?\\s+r[2-7]\\b|renoir|cezanne|rembrandt|phoenix|lucienne|barcelo|raphael|mendocino|vangogh|stoney|picasso|raven");

    private GpuInfo() {
    }

    public static Kind classify(String vendor, String renderer) {
        String r = ((renderer == null ? "" : renderer) + " " + (vendor == null ? "" : vendor)).toLowerCase(Locale.ROOT);
        if (r.contains("llvmpipe") || r.contains("softpipe") || r.contains("swiftshader")
                || r.contains("microsoft basic render") || r.contains("gdi generic")) {
            return Kind.SOFTWARE;
        }
        if (r.contains("nvidia") || r.contains("geforce") || r.contains("quadro") || r.contains("rtx")) {
            return Kind.NVIDIA;
        }
        if (r.contains("intel")) {
            return ARC_DISCRETE.matcher(r).find() ? Kind.INTEL_ARC : Kind.INTEL_INTEGRATED;
        }
        if (r.contains("amd") || r.contains("radeon") || r.contains("ati ")) {
            return AMD_APU.matcher(r).find() ? Kind.AMD_INTEGRATED : Kind.AMD;
        }
        return Kind.UNKNOWN;
    }
}
