package net.developer.chromavisuals.media.player;

import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Название, исполнитель, альбом и обложка из тегов ID3v2 (mp3) и Vorbis comment (ogg). */
final class TagReader {

    record Tags(String title, String artist, String album) {
    }

    private TagReader() {
    }

    static Tags read(Path file) {
        String name = file.getFileName().toString();
        String lower = name.toLowerCase(Locale.ROOT);
        String title = null;
        String artist = null;
        String album = null;
        try {
            if (lower.endsWith(".mp3")) {
                String[] t = id3(file, null);
                title = t[0];
                artist = t[1];
                album = t[2];
            } else if (lower.endsWith(".ogg")) {
                String[] t = vorbis(file);
                title = t[0];
                artist = t[1];
                album = t[2];
            }
        } catch (Exception ignored) {
            // без тегов: берём имя файла
        }
        if (title == null || title.isBlank()) {
            String base = name.contains(".") ? name.substring(0, name.lastIndexOf('.')) : name;
            int dash = base.indexOf(" - ");
            if (dash > 0 && (artist == null || artist.isBlank())) {
                artist = base.substring(0, dash).strip();
                title = base.substring(dash + 3).strip();
            } else {
                title = base.replace('_', ' ').strip();
            }
        }
        return new Tags(title, artist == null ? "" : artist.strip(), album == null ? "" : album.strip());
    }

    /** Достаёт обложку (APIC) в файл. Возвращает true, если она есть. */
    static boolean extractCover(Path mp3, Path out) {
        try {
            String[] t = id3(mp3, out);
            return t[3] != null;
        } catch (Exception e) {
            return false;
        }
    }

    private static int syncsafe(byte[] b, int o) {
        return (b[o] & 0x7F) << 21 | (b[o + 1] & 0x7F) << 14 | (b[o + 2] & 0x7F) << 7 | (b[o + 3] & 0x7F);
    }

    private static int be(byte[] b, int o) {
        return (b[o] & 0xFF) << 24 | (b[o + 1] & 0xFF) << 16 | (b[o + 2] & 0xFF) << 8 | (b[o + 3] & 0xFF);
    }

    /** [title, artist, album, coverSaved?] */
    private static String[] id3(Path file, Path coverOut) throws Exception {
        String[] out = new String[4];
        byte[] head = new byte[10];
        try (InputStream in = Files.newInputStream(file)) {
            if (in.readNBytes(head, 0, 10) < 10 || head[0] != 'I' || head[1] != 'D' || head[2] != '3') {
                return out;
            }
            int version = head[3];
            int size = syncsafe(head, 6);
            int limit = coverOut == null ? Math.min(size, 256 * 1024) : Math.min(size, 8 * 1024 * 1024);
            byte[] tag = in.readNBytes(limit);
            int pos = 0;
            if ((head[5] & 0x40) != 0 && version >= 3 && tag.length >= 4) {
                pos += version == 4 ? syncsafe(tag, 0) : be(tag, 0) + 4; // расширенный заголовок
            }
            boolean v22 = version == 2;
            int hdr = v22 ? 6 : 10;
            while (pos + hdr <= tag.length) {
                String id = new String(tag, pos, v22 ? 3 : 4, StandardCharsets.ISO_8859_1);
                if (id.charAt(0) == 0) {
                    break;
                }
                int len = v22 ? (tag[pos + 3] & 0xFF) << 16 | (tag[pos + 4] & 0xFF) << 8 | (tag[pos + 5] & 0xFF)
                        : version == 4 ? syncsafe(tag, pos + 4) : be(tag, pos + 4);
                int start = pos + hdr;
                if (len <= 0 || start + len > tag.length) {
                    break;
                }
                switch (id) {
                    case "TIT2", "TT2" -> out[0] = text(tag, start, len);
                    case "TPE1", "TP1" -> out[1] = text(tag, start, len);
                    case "TALB", "TAL" -> out[2] = text(tag, start, len);
                    case "APIC" -> {
                        if (coverOut != null && out[3] == null) {
                            int enc = tag[start];
                            int p = start + 1;
                            while (p < start + len && tag[p] != 0) {
                                p++; // MIME
                            }
                            p += 2; // 0 и тип картинки
                            p = skipString(tag, p, start + len, enc);
                            if (p < start + len) {
                                Files.createDirectories(coverOut.getParent());
                                Files.write(coverOut, java.util.Arrays.copyOfRange(tag, p, start + len));
                                out[3] = "1";
                            }
                        }
                    }
                    default -> {
                    }
                }
                pos = start + len;
            }
        }
        return out;
    }

    private static int skipString(byte[] b, int p, int end, int enc) {
        if (enc == 1 || enc == 2) {
            while (p + 1 < end && (b[p] != 0 || b[p + 1] != 0)) {
                p += 2;
            }
            return p + 2;
        }
        while (p < end && b[p] != 0) {
            p++;
        }
        return p + 1;
    }

    private static String text(byte[] b, int start, int len) {
        if (len < 2) {
            return "";
        }
        int enc = b[start];
        Charset cs = switch (enc) {
            case 1 -> StandardCharsets.UTF_16;
            case 2 -> StandardCharsets.UTF_16BE;
            case 3 -> StandardCharsets.UTF_8;
            default -> StandardCharsets.ISO_8859_1;
        };
        String s = new String(b, start + 1, len - 1, cs);
        int zero = s.indexOf('\0');
        return (zero >= 0 ? s.substring(0, zero) : s).strip();
    }

    private static String[] vorbis(Path file) throws Exception {
        String[] out = new String[4];
        byte[] data;
        try (InputStream in = Files.newInputStream(file)) {
            data = in.readNBytes(128 * 1024);
        }
        byte[] marker = {3, 'v', 'o', 'r', 'b', 'i', 's'};
        int at = indexOf(data, marker);
        if (at < 0) {
            return out;
        }
        int p = at + marker.length;
        int vendor = le(data, p);
        p += 4 + vendor;
        int count = le(data, p);
        p += 4;
        for (int i = 0; i < count && p + 4 <= data.length; i++) {
            int len = le(data, p);
            p += 4;
            if (len < 0 || p + len > data.length) {
                break;
            }
            String c = new String(data, p, len, StandardCharsets.UTF_8);
            p += len;
            int eq = c.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = c.substring(0, eq).toUpperCase(Locale.ROOT);
            String value = c.substring(eq + 1);
            switch (key) {
                case "TITLE" -> out[0] = value;
                case "ARTIST" -> out[1] = value;
                case "ALBUM" -> out[2] = value;
                default -> {
                }
            }
        }
        return out;
    }

    private static int le(byte[] b, int o) {
        if (o + 4 > b.length) {
            return -1;
        }
        return (b[o] & 0xFF) | (b[o + 1] & 0xFF) << 8 | (b[o + 2] & 0xFF) << 16 | (b[o + 3] & 0xFF) << 24;
    }

    private static int indexOf(byte[] data, byte[] what) {
        outer:
        for (int i = 0; i + what.length <= data.length; i++) {
            for (int j = 0; j < what.length; j++) {
                if (data[i + j] != what[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }
}
