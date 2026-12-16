package net.developer.chromavisuals.media.player;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/** Поток интернет-радио: вырезает ICY-метаданные (StreamTitle) из аудиоданных. */
final class IcyStream extends FilterInputStream {

    private final int metaInt;
    private final Consumer<String> onTitle;
    private int untilMeta;

    IcyStream(InputStream in, int metaInt, Consumer<String> onTitle) {
        super(in);
        this.metaInt = metaInt;
        this.untilMeta = metaInt;
        this.onTitle = onTitle;
    }

    @Override
    public int read() throws IOException {
        byte[] one = new byte[1];
        int n = this.read(one, 0, 1);
        return n <= 0 ? -1 : one[0] & 0xFF;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        if (this.metaInt <= 0) {
            return super.read(b, off, len);
        }
        if (this.untilMeta == 0) {
            this.readMeta();
        }
        int n = super.read(b, off, Math.min(len, this.untilMeta));
        if (n > 0) {
            this.untilMeta -= n;
        }
        return n;
    }

    private void readMeta() throws IOException {
        int size = this.in.read();
        if (size < 0) {
            throw new IOException("Stream ended");
        }
        byte[] meta = this.in.readNBytes(size * 16);
        this.untilMeta = this.metaInt;
        if (meta.length == 0) {
            return;
        }
        String text = new String(meta, StandardCharsets.UTF_8);
        int at = text.indexOf("StreamTitle='");
        if (at >= 0) {
            int end = text.indexOf("';", at + 13);
            String title = end > at ? text.substring(at + 13, end) : text.substring(at + 13);
            this.onTitle.accept(title.replace("\0", "").strip());
        }
    }

    @Override
    public long skip(long n) throws IOException {
        byte[] buf = new byte[(int) Math.min(n, 4096)];
        return Math.max(0, this.read(buf, 0, buf.length));
    }
}
