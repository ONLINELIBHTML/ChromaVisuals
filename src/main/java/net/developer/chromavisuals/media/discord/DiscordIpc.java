package net.developer.chromavisuals.media.discord;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.developer.chromavisuals.media.MediaSession;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Минимальный клиент Discord RPC (локальный IPC, как у официального SDK), без сторонних библиотек.
 * Windows - именованный канал \\.\pipe\discord-ipc-N, Linux/macOS - unix-сокет discord-ipc-N.
 * Каждый запрос ждёт свой ответ в том же потоке: на Windows одновременное чтение и запись
 * в синхронный канал блокируют друг друга.
 */
public final class DiscordIpc implements AutoCloseable {

    private static final int OP_HANDSHAKE = 0;
    private static final int OP_FRAME = 1;
    private static final int OP_CLOSE = 2;
    private static final int OP_PING = 3;
    private static final int OP_PONG = 4;

    private interface Conn extends AutoCloseable {
        void write(ByteBuffer data) throws IOException;

        void readFully(ByteBuffer into) throws IOException;

        @Override
        void close() throws IOException;
    }

    private final Conn conn;
    /** Имя пользователя Discord из ответа READY. */
    public final String user;

    private DiscordIpc(Conn conn, String user) {
        this.conn = conn;
        this.user = user;
    }

    /** Подключение и рукопожатие. Бросает исключение, если Discord не запущен или ID неверный. */
    public static DiscordIpc connect(String clientId) throws IOException {
        IOException last = new IOException("Discord is not running");
        for (int i = 0; i < 10; i++) {
            Conn c;
            try {
                c = open(i);
            } catch (IOException e) {
                last = e;
                continue;
            }
            if (c == null) {
                continue;
            }
            try {
                JsonObject hs = new JsonObject();
                hs.addProperty("v", 1);
                hs.addProperty("client_id", clientId);
                send(c, OP_HANDSHAKE, hs.toString());
                Reply r = receive(c);
                if (r.op == OP_CLOSE) {
                    c.close();
                    throw new IOException(message(r.json, "Discord refused the connection"));
                }
                String user = null;
                try {
                    JsonObject obj = JsonParser.parseString(r.json).getAsJsonObject();
                    if (obj.has("evt") && "ERROR".equals(obj.get("evt").getAsString())) {
                        c.close();
                        throw new IOException(message(r.json, "Discord error"));
                    }
                    JsonObject u = obj.getAsJsonObject("data").getAsJsonObject("user");
                    user = u.has("global_name") && !u.get("global_name").isJsonNull()
                            ? u.get("global_name").getAsString() : u.get("username").getAsString();
                } catch (IOException e) {
                    throw e;
                } catch (Exception ignored) {
                    // нет данных пользователя - не страшно
                }
                return new DiscordIpc(c, user);
            } catch (IOException e) {
                try {
                    c.close();
                } catch (IOException ignored) {
                    // уже закрыто
                }
                last = e;
                if (e.getMessage() != null && !e.getMessage().startsWith("Discord is not")) {
                    throw e;
                }
            }
        }
        throw last;
    }

    private static String message(String json, String fallback) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            if (o.has("message")) {
                return o.get("message").getAsString();
            }
            if (o.has("data") && o.getAsJsonObject("data").has("message")) {
                return o.getAsJsonObject("data").get("message").getAsString();
            }
        } catch (Exception ignored) {
            // не JSON
        }
        return fallback;
    }

    /** Установить статус. activity == null - очистить. */
    public void setActivity(JsonObject activity) throws IOException {
        JsonObject args = new JsonObject();
        args.addProperty("pid", ProcessHandle.current().pid());
        if (activity != null) {
            args.add("activity", activity);
        }
        JsonObject msg = new JsonObject();
        msg.addProperty("cmd", "SET_ACTIVITY");
        msg.add("args", args);
        msg.addProperty("nonce", UUID.randomUUID().toString());
        send(this.conn, OP_FRAME, msg.toString());
        // ответ на наш запрос (по пути отвечаем на ping)
        for (int i = 0; i < 4; i++) {
            Reply r = receive(this.conn);
            if (r.op == OP_PING) {
                send(this.conn, OP_PONG, r.json);
                continue;
            }
            if (r.op == OP_CLOSE) {
                throw new IOException(message(r.json, "Discord closed the connection"));
            }
            if (r.json.contains("\"evt\":\"ERROR\"")) {
                throw new IOException(message(r.json, "Discord error"));
            }
            return;
        }
    }

    @Override
    public void close() {
        try {
            this.conn.close();
        } catch (IOException ignored) {
            // уже закрыто
        }
    }

    private record Reply(int op, String json) {
    }

    private static void send(Conn c, int op, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buf = ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(op).putInt(body.length).put(body).flip();
        c.write(buf);
    }

    private static Reply receive(Conn c) throws IOException {
        ByteBuffer head = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        c.readFully(head);
        head.flip();
        int op = head.getInt();
        int len = head.getInt();
        if (len < 0 || len > 1 << 20) {
            throw new IOException("bad frame");
        }
        ByteBuffer body = ByteBuffer.allocate(len);
        c.readFully(body);
        return new Reply(op, new String(body.array(), StandardCharsets.UTF_8));
    }

    private static Conn open(int i) throws IOException {
        if (MediaSession.WINDOWS) {
            RandomAccessFile raf;
            try {
                raf = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
            } catch (IOException e) {
                return null;
            }
            return new Conn() {
                @Override
                public void write(ByteBuffer data) throws IOException {
                    raf.write(data.array(), data.position(), data.remaining());
                }

                @Override
                public void readFully(ByteBuffer into) throws IOException {
                    raf.readFully(into.array(), into.position(), into.remaining());
                    into.position(into.limit());
                }

                @Override
                public void close() throws IOException {
                    raf.close();
                }
            };
        }
        for (Path dir : unixDirs()) {
            Path sock = dir.resolve("discord-ipc-" + i);
            if (!Files.exists(sock)) {
                continue;
            }
            try {
                SocketChannel ch = SocketChannel.open(UnixDomainSocketAddress.of(sock));
                return new Conn() {
                    @Override
                    public void write(ByteBuffer data) throws IOException {
                        while (data.hasRemaining()) {
                            ch.write(data);
                        }
                    }

                    @Override
                    public void readFully(ByteBuffer into) throws IOException {
                        while (into.hasRemaining()) {
                            if (ch.read(into) < 0) {
                                throw new IOException("Discord closed the connection");
                            }
                        }
                    }

                    @Override
                    public void close() throws IOException {
                        ch.close();
                    }
                };
            } catch (IOException ignored) {
                // старый сокет - пробуем следующий
            }
        }
        return null;
    }

    private static List<Path> unixDirs() {
        List<Path> out = new ArrayList<>();
        for (String env : new String[]{"XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP"}) {
            String v = System.getenv(env);
            if (v != null && !v.isBlank()) {
                Path base = Path.of(v);
                out.add(base);
                out.add(base.resolve("app/com.discordapp.Discord"));
                out.add(base.resolve("snap.discord"));
                out.add(base.resolve(".flatpak/com.discordapp.Discord/xdg-run"));
            }
        }
        out.add(Path.of("/tmp"));
        return out;
    }
}
