package net.developer.chromavisuals.module.media;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.regex.Pattern;

/** Device-local permission only. No identities, server names, URLs, or portable settings. */
final class DiscordPermission {
    static final int ALLOW = 1, SERVER = 2, WORLD = 4, HEAD = 8, PLAYERS = 16,
            ELAPSED = 32, RECORDING = 64, IMAGE_URL = 128;
    private static final int ALL = 255;
    static final int LINE_OFF = 3;
    record State(int flags, int line) {
        boolean has(int flag) { return (flags & flag) != 0; }
    }
    private static final State DENIED = new State(0, LINE_OFF);
    private static final Pattern FORMAT = Pattern.compile("CV-DISCORD-PERMISSION-V1\\n([0-9]{1,3})\\n([0-3])\\n");
    private final Path file;
    private volatile State state;

    DiscordPermission(Path file) {
        this.file = file;
        this.state = read(file);
    }

    State state() { return state; }

    private static State read(Path file) {
        try {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return DENIED;
            try (var in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
                byte[] bytes = in.readNBytes(65);
                if (bytes.length > 64) return DENIED;
                var m = FORMAT.matcher(new String(bytes, StandardCharsets.US_ASCII));
                if (!m.matches()) return DENIED;
                int flags = Integer.parseInt(m.group(1));
                return flags <= ALL ? new State(flags, Integer.parseInt(m.group(2))) : DENIED;
            }
        } catch (IOException | RuntimeException e) {
            return DENIED;
        }
    }

    synchronized boolean setFlag(int flag, boolean on) {
        if (Integer.bitCount(flag) != 1 || (flag & ALL) == 0) throw new IllegalArgumentException("unknown flag");
        State old = state;
        return write(new State(on ? old.flags | flag : old.flags & ~flag, old.line));
    }

    synchronized boolean setLine(int line) {
        return write(new State(state.flags, Math.clamp(line, 0, LINE_OFF)));
    }

    private boolean write(State next) {
        if (next.equals(state)) return true;
        Path tmp = null;
        try {
            Files.createDirectories(file.getParent());
            tmp = Files.createTempFile(file.getParent(), ".discord-permission-", ".tmp");
            // Do not use the ordinary JSON backup loader: stale opt-in must never be recovered.
            byte[] bytes = ("CV-DISCORD-PERMISSION-V1\n"+next.flags+"\n"+next.line+"\n").getBytes(StandardCharsets.US_ASCII);
            try (var channel = java.nio.channels.FileChannel.open(tmp, java.nio.file.StandardOpenOption.WRITE,
                    java.nio.file.StandardOpenOption.TRUNCATE_EXISTING)) {
                var buffer = java.nio.ByteBuffer.wrap(bytes);
                while (buffer.hasRemaining()) channel.write(buffer);
                channel.force(true);
            }
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            state = next;
            return true;
        } catch (IOException | RuntimeException e) {
            // A failed change must not leave sharing active in this process.
            state = DENIED;
            try { if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) Files.deleteIfExists(file); }
            catch (IOException | RuntimeException ignored) { /* caller warns that restart may reload old permission */ }
            return false;
        } finally {
            if (tmp != null) try { Files.deleteIfExists(tmp); }
            catch (IOException | RuntimeException ignored) {}
        }
    }
}
