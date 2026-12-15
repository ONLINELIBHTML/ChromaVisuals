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
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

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

    private static final Map<Path, String> LAST_WRITTEN = new HashMap<>();

    private SafeJsonFile() {
    }

    private static Path sibling(Path path, String suffix) {
        return path.resolveSibling(path.getFileName() + suffix);
    }

    /** Атомарно записывает текст в файл. Возвращает true, если файл теперь содержит именно этот текст. */
    public static synchronized boolean write(Path path, String content) {
        try {
            byte[] bytes = content.getBytes(StandardCharsets.UTF_8);

            // Ничего не изменилось и файл на месте с тем же размером - диск не трогаем
            if (content.equals(LAST_WRITTEN.get(path)) && Files.isRegularFile(path) && Files.size(path) == bytes.length) {
                return true;
            }

            Files.createDirectories(path.getParent());

            Path tmp = sibling(path, ".tmp");

            try (FileChannel channel = FileChannel.open(tmp, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buffer = ByteBuffer.wrap(bytes);

                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }

                channel.force(true); // данные должны оказаться на диске до замены файла
            }

            keepBackup(path);

            try {
                Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }

            LAST_WRITTEN.put(path, content);
            return true;
        } catch (IOException | RuntimeException e) {
            System.err.println("[ChromaVisuals] Could not write " + path.getFileName() + ": " + e);
            return false;
        }
    }

    private static void keepBackup(Path path) {
        try {
            if (readText(path) == null) {
                return;
            }

            Path bakTmp = sibling(path, ".bak.tmp");
            Files.copy(path, bakTmp, StandardCopyOption.REPLACE_EXISTING);
            Files.move(bakTmp, sibling(path, ".bak"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException ignored) {
            // Резервная копия - приятное дополнение; её отсутствие не повод отказываться от записи.
        }
    }

    private static String readText(Path path) {
        try {
            if (!Files.isRegularFile(path)) {
                return null;
            }

            byte[] bytes = Files.readAllBytes(path);

            for (byte b : bytes) {
                if (b != 0 && !Character.isWhitespace(b)) {
                    return new String(bytes, StandardCharsets.UTF_8);
                }
            }

            return null; // пустой файл или одни нули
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
            System.err.println("[ChromaVisuals] " + path.getFileName() + " was damaged — restored from the backup");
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
