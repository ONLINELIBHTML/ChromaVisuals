package net.developer.chromavisuals.media;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Синхронизированный текст песни (формат LRC) с таймингом каждого слова.
 *
 * Строка LRC знает только, когда начинается строка. Слово за словом:
 * - если в файле есть пословные метки ("enhanced LRC": {@code <01:02.30>слово}) - берём их как есть;
 * - иначе время строки делится между словами пропорционально числу слогов (гласных групп):
 *   длинное распетое слово получает больше времени, короткие служебные - меньше. Длительность пения
 *   строки ограничена реальным темпом (≈ слог за 0,18-0,35 с), поэтому перед долгим проигрышем текст не
 *   "размазывается" на весь проигрыш, а заканчивается вместе с голосом.
 *
 * Все времена - от начала трека, в миллисекундах.
 */
public final class Lyrics {

    public record Word(String text, long startMs, long endMs) {
    }

    public record Line(String text, long startMs, long endMs, List<Word> words) {

        /** Доля пропетого в слове [0..1] на момент времени. */
        public static float wordProgress(Word w, long t) {
            if (t <= w.startMs) {
                return 0.0f;
            }
            if (t >= w.endMs) {
                return 1.0f;
            }
            return (float) (t - w.startMs) / (float) Math.max(1L, w.endMs - w.startMs);
        }
    }

    private final List<Line> lines;
    private final boolean synced;
    private final boolean instrumental;

    private Lyrics(List<Line> lines, boolean synced, boolean instrumental) {
        this.lines = lines;
        this.synced = synced;
        this.instrumental = instrumental;
    }

    public static Lyrics instrumental() {
        return new Lyrics(List.of(), true, true);
    }

    public List<Line> lines() {
        return this.lines;
    }

    public boolean synced() {
        return this.synced;
    }

    public boolean isInstrumental() {
        return this.instrumental;
    }

    /** Индекс строки, которая поётся (или последней пропетой) в момент t; -1 - до первой строки. */
    public int indexAt(long t) {
        int lo = 0;
        int hi = this.lines.size() - 1;
        int found = -1;

        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;

            if (this.lines.get(mid).startMs() <= t) {
                found = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }

        return found;
    }

    private static final Pattern TIME_TAG = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]");
    private static final Pattern WORD_TAG = Pattern.compile("<(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?>");
    private static final Pattern OFFSET_TAG = Pattern.compile("\\[offset:\\s*([+-]?\\d+)\\s*]", Pattern.CASE_INSENSITIVE);

    private static long millis(String min, String sec, String frac) {
        long ms = Long.parseLong(min) * 60_000L + Long.parseLong(sec) * 1000L;

        if (frac != null && !frac.isEmpty()) {
            // ".5" = 500 мс, ".50" = 500 мс, ".500" = 500 мс
            String f = (frac + "00").substring(0, 3);
            ms += Long.parseLong(f);
        }

        return ms;
    }

    private record Raw(long start, String body) {
    }

    /** Разбор LRC. durationMs - длина трека (для конца последней строки), 0 - неизвестна. */
    public static Lyrics parseLrc(String lrc, long durationMs) {
        long offset = 0L;
        Matcher om = OFFSET_TAG.matcher(lrc);
        if (om.find()) {
            try {
                offset = Long.parseLong(om.group(1));
            } catch (NumberFormatException ignored) {
            }
        }

        List<Raw> raw = new ArrayList<>();

        for (String line : lrc.split("\\r?\\n")) {
            Matcher m = TIME_TAG.matcher(line);
            List<Long> times = new ArrayList<>();
            int bodyStart = 0;

            // Несколько меток подряд: [00:10.00][01:20.00]Припев
            while (m.find() && m.start() == bodyStart) {
                times.add(millis(m.group(1), m.group(2), m.group(3)));
                bodyStart = m.end();
            }

            if (times.isEmpty()) {
                continue;
            }

            String body = line.substring(bodyStart).trim();
            for (long t : times) {
                // В LRC положительный offset означает "текст раньше"
                raw.add(new Raw(Math.max(0L, t - offset), body));
            }
        }

        raw.sort((a, b) -> Long.compare(a.start, b.start));

        List<Line> lines = new ArrayList<>();

        for (int i = 0; i < raw.size(); i++) {
            Raw r = raw.get(i);
            String plain = WORD_TAG.matcher(r.body).replaceAll("").replaceAll("\\s+", " ").trim();

            if (plain.isEmpty()) {
                continue; // пустая строка LRC = пауза, она лишь задаёт конец предыдущей
            }

            long next = i + 1 < raw.size() ? raw.get(i + 1).start : (durationMs > r.start ? durationMs : r.start + 6000L);
            long gap = Math.max(300L, next - r.start);
            List<Word> words = parseWordTags(r.body, r.start, next);

            if (words == null) {
                words = estimateWords(plain, r.start, gap);
            }

            long end = words.isEmpty() ? r.start + gap : words.get(words.size() - 1).endMs();
            lines.add(new Line(plain, r.start, Math.max(end, r.start + 200L), List.copyOf(words)));
        }

        return new Lyrics(List.copyOf(lines), true, false);
    }

    /** Простой (несинхронизированный) текст: строки без времени. */
    public static Lyrics plain(String text) {
        List<Line> lines = new ArrayList<>();

        for (String line : text.split("\\r?\\n")) {
            String t = line.trim();
            if (!t.isEmpty()) {
                lines.add(new Line(t, 0L, 0L, List.of()));
            }
        }

        return new Lyrics(List.copyOf(lines), false, false);
    }

    private static List<Word> parseWordTags(String body, long lineStart, long lineEnd) {
        Matcher m = WORD_TAG.matcher(body);
        List<long[]> stamps = new ArrayList<>(); // [время, позиция конца метки]
        List<Integer> starts = new ArrayList<>();

        while (m.find()) {
            stamps.add(new long[]{millis(m.group(1), m.group(2), m.group(3)), m.end()});
            starts.add(m.start());
        }

        if (stamps.size() < 2) {
            return null;
        }

        List<Word> words = new ArrayList<>();

        for (int i = 0; i < stamps.size(); i++) {
            int from = (int) stamps.get(i)[1];
            int to = i + 1 < stamps.size() ? starts.get(i + 1) : body.length();
            String text = body.substring(from, to).trim();

            if (text.isEmpty()) {
                continue;
            }

            long start = stamps.get(i)[0];
            long end = i + 1 < stamps.size() ? stamps.get(i + 1)[0] : Math.min(lineEnd, start + 900L);

            // Слово может содержать пробелы внутри метки - делим поровну
            String[] parts = text.split("\\s+");
            long span = Math.max(60L, end - start);
            for (int k = 0; k < parts.length; k++) {
                long s = start + span * k / parts.length;
                long e = start + span * (k + 1) / parts.length;
                words.add(new Word(parts[k], s, e));
            }
        }

        return words.isEmpty() ? null : words;
    }

    /** Время пения строки делится между словами по слогам. */
    static List<Word> estimateWords(String text, long start, long gap) {
        String[] parts = text.split(" ");
        int[] weight = new int[parts.length];
        int totalSyllables = 0;

        for (int i = 0; i < parts.length; i++) {
            int syl = syllables(parts[i]);
            weight[i] = syl;
            totalSyllables += syl;
        }

        // Реальный темп пения: от ~0,18 с (быстрый рэп) до ~0,35 с (медленная баллада) на слог.
        // Голос занимает почти весь промежуток до следующей строки, но не дольше медленного темпа.
        long sung = Math.round(gap * 0.92);
        long slowest = 350L * totalSyllables + 250L;
        long fastest = 140L * totalSyllables;
        sung = Math.max(Math.min(sung, slowest), Math.min(fastest, gap));
        sung = Math.max(sung, 200L);

        List<Word> words = new ArrayList<>(parts.length);
        long t = start;
        int acc = 0;

        for (int i = 0; i < parts.length; i++) {
            acc += weight[i];
            long end = start + sung * acc / Math.max(1, totalSyllables);
            words.add(new Word(parts[i], t, Math.max(end, t + 40L)));
            t = end;
        }

        return words;
    }

    /** Число слогов ≈ число групп гласных (латиница и кириллица), минимум 1. */
    static int syllables(String word) {
        String w = word.toLowerCase(Locale.ROOT);
        int count = 0;
        boolean prevVowel = false;

        for (int i = 0; i < w.length(); i++) {
            boolean vowel = "aeiouyаеёиоуыэюяіїє".indexOf(w.charAt(i)) >= 0;
            if (vowel && !prevVowel) {
                count++;
            }
            prevVowel = vowel;
        }

        // Немое "e" на конце английских слов ("time", "love")
        if (count > 1 && w.endsWith("e") && !w.endsWith("le") && w.chars().allMatch(c -> c < 128)) {
            count--;
        }

        return Math.max(1, count);
    }
}
