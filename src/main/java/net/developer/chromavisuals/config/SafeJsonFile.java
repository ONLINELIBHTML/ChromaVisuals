package net.developer.chromavisuals.config;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Безопасная запись и чтение файлов конфигурации.
 *
 * <p>Почему это нужно: запись через {@code Files.newBufferedWriter} сначала обрезает файл до нуля,
 * а потом пишет в него. Если игра упала, была закрыта или потеряла питание между этими шагами,
 * файл остаётся пустым или заполненным нулевыми байтами (в редакторе это выглядит как
 * "NUL NUL NUL..."), и следующий запуск падал на разборе такого файла.
 *
 * <p>Что делаем теперь:
 * - пишем во временный файл, сбрасываем его на диск ({@code force}) и только затем атомарно
 *       заменяем им настоящий - настоящий файл всегда либо старый целый, либо новый целый;
 * - перед заменой сохраняем предыдущую исправную версию в {@code *.bak};
 * - при чтении повреждённый файл (пустой, из нулей, с ошибкой разбора) переименовывается в
 *       {@code *.corrupt}, а данные берутся из {@code *.bak}; если и её нет - вернётся null (значения по умолчанию);
 * - одинаковое содержимое повторно не записывается - автосохранение больше не трогает диск без причины.
 *
 * Ни одна из операций не бросает исключений наружу: проблема с конфигом не должна ронять игру.
 */
public final class SafeJsonFile {

    private static final int MAX_BYTES = 16 * 1024 * 1024;

    private SafeJsonFile() {
    }

    private static Path sibling(Path path, String suffix) {
        return path.resolveSibling(path.getFileName() + suffix);
    }

    /** Атомарно записывает текст в файл. Возвращает true, если файл теперь содержит именно этот текст. */
    public static synchronized boolean write(Path path, String content) {
        return write(path, content, ignored -> true);
    }

    /**
     * Optional caller-specific format validation, including the previous file before rotating it
     * into the backup. Syntax alone cannot distinguish a valid profile from wrong-shaped JSON.
     */
    public static synchronized boolean write(Path path, String content, Predicate<String> validFormat) {
        try {
            byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > MAX_BYTES || !validPayload(path, content) || !validFormat.test(content)) return false;

            // A same-length external edit is not proof of equality. Read once; unchanged content is not written.
            String previous = readText(path);
            if (content.equals(previous)) return true;

            Files.createDirectories(path.toAbsolutePath().getParent());

            Path tmp = sibling(path, ".tmp");

            try (FileChannel channel = FileChannel.open(tmp, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buffer = ByteBuffer.wrap(bytes);

                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }

                channel.force(true); // данные должны оказаться на диске до замены файла
            }

            keepBackup(path, previous, validFormat);

            try {
                Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }

            return true;
        } catch (IOException | RuntimeException e) {
            System.err.println("[ChromaVisuals] Could not write " + path.getFileName() + ": " + e);
            return false;
        }
    }

    private static boolean validPayload(Path path, String text) {
        if (text == null || text.isBlank() || text.indexOf('\0') >= 0) return false;
        // LastServerModule also uses this class for a small plain text file.
        if (!path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json")) return true;
        try {
            JsonElement root = JsonParser.parseString(text);
            return root.isJsonObject() || root.isJsonArray();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static void keepBackup(Path path, String previous, Predicate<String> validFormat) {
        try {
            if (!validPayload(path, previous) || !validFormat.test(previous)) return; // Preserve the last usable backup.
            Path bakTmp = sibling(path, ".bak.tmp");
            // Use the bytes that were actually validated, not a second unsynchronized filesystem read.
            Files.writeString(bakTmp, previous, StandardCharsets.UTF_8);
            Files.move(bakTmp, sibling(path, ".bak"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException ignored) {
            // Backup failure does not block the primary atomic write.
        }
    }

    private static String readText(Path path) {
        try {
            if (!Files.isRegularFile(path) || Files.size(path) > MAX_BYTES) return null;
            byte[] bytes;
            try (var in = Files.newInputStream(path)) { bytes = in.readNBytes(MAX_BYTES + 1); }
            if (bytes.length > MAX_BYTES) return null;
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            return text.isBlank() || text.indexOf('\0') >= 0 ? null : text;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static <T> T parse(String text, Function<String, T> parser) {
        if (text == null) {
            return null;
        }

        try {
            return parser.apply(text);
        } catch (RuntimeException e) {
            return null; // синтаксическая ошибка JSON и т. п.
        }
    }

    /**
     * Читает и разбирает файл. Если основной файл повреждён - переименовывает его в .corrupt и
     * пробует резервную копию. Возвращает null, если данных нет (нужны значения по умолчанию).
     */
    public static synchronized <T> T load(Path path, Function<String, T> parser) {
        T result = parse(readText(path), parser);

        if (result != null) {
            return result;
        }

        if (Files.exists(path)) {
            quarantine(path);
        }

        Path backup = sibling(path, ".bak");
        result = parse(readText(backup), parser);

        if (result != null) {
            System.err.println("[ChromaVisuals] " + path.getFileName() + " was damaged - restored from the backup");
        }

        return result;
    }

    private static void quarantine(Path path) {
        try {
            Path target = sibling(path, ".corrupt");
            Files.move(path, target, StandardCopyOption.REPLACE_EXISTING);
            System.err.println("[ChromaVisuals] " + path.getFileName() + " was damaged and moved to " + target.getFileName());
        } catch (IOException | RuntimeException ignored) {
            // Не получилось переименовать - следующая запись всё равно заменит файл целиком.
        }
    }
}
