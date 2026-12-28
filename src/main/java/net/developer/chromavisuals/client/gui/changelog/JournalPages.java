package net.developer.chromavisuals.client.gui.changelog;

import java.util.*;
import java.util.function.ToIntFunction;

/** Layout is cached by each screen and only rebuilt for a new size, language or archive scope. */
public final class JournalPages {
    public record Line(String text, boolean heading, boolean bullet) {
        public Line(String text, boolean heading) { this(text, heading, false); }
    }
    private JournalPages() {}
    public static List<ReleaseJournal.Release> recent(List<ReleaseJournal.Release> all) {
        var out = new ArrayList<ReleaseJournal.Release>();
        int count = 0;
        for (var release : all) {
            int n = release.entries().size();
            if (!out.isEmpty() && (n > 7 || count + n > 15 || out.size() == 3)) break;
            out.add(release);
            count += n;
            if (n > 7) break;
        }
        return List.copyOf(out);
    }

    /** Wrap complete strings at real glyph widths, split overlong words on Unicode code points.
     * Indentation/bullets are decoration, not text, so the entire row width is measurable. */
    private static List<String> wrap(String source, ToIntFunction<String> width, int max) {
        List<String> lines = new ArrayList<>();
        String rest = source.strip();
        while (!rest.isEmpty()) {
            if (width.applyAsInt(rest) <= max) { lines.add(rest); break; }
            int next = 0, space = -1;
            while (next < rest.length()) {
                int end = rest.offsetByCodePoints(next, 1);
                if (width.applyAsInt(rest.substring(0, end)) > max && next > 0) break;
                if (Character.isWhitespace(rest.codePointAt(next))) space = next;
                next = end;
            }
            int end = space > 0 ? space : next;
            lines.add(rest.substring(0, end).stripTrailing());
            rest = rest.substring(end).stripLeading();
        }
        return lines;
    }
    public static List<List<Line>> paginate(List<ReleaseJournal.Release> all, boolean russian,
            ToIntFunction<String> measure, int textWidth, int maxRows) {
        int rows = Math.max(1, maxRows), w = Math.max(1, textWidth);
        List<List<Line>> pages = new ArrayList<>();
        List<Line> page = new ArrayList<>();
        for (var release : all) {
            // Don't strand the version label as the last line where two rows are available.
            if (rows > 1 && page.size() == rows - 1) { pages.add(List.copyOf(page)); page.clear(); }
            for (String label : wrap(release.label(), measure, w)) {
                if (page.size() == rows) { pages.add(List.copyOf(page)); page.clear(); }
                page.add(new Line(label, true));
            }
            for (var entry : release.entries()) {
                boolean first = true;
                for (String line : wrap(entry.text(russian), measure, w)) {
                    if (page.size() == rows) { pages.add(List.copyOf(page)); page.clear(); }
                    page.add(new Line(line, false, first));
                    first = false;
                }
            }
        }
        if (!page.isEmpty() || pages.isEmpty()) pages.add(List.copyOf(page));
        return List.copyOf(pages);
    }
}
