package net.developer.chromavisuals.media.player;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** MP3 через JLayer. Для файлов есть перемотка (по заголовкам кадров), для потоков нет. */
final class Mp3Decoder implements AudioDecoder {

    private final Path file;
    /** Онлайн-трек: открывает поток с нужного байта. */
    interface RangeOpener {
        InputStream open(long fromByte, long[] length) throws Exception;
    }

    private final RangeOpener remote;
    private long remoteLength = -1;
    private InputStream in;
    private Bitstream bits;
    private Decoder decoder;
    private short[] first;
    private int firstLen;
    private int rate;
    private int channels;
    private long duration;

    Mp3Decoder(Path file) throws Exception {
        this.file = file;
        this.remote = null;
        try{
            open(new BufferedInputStream(Files.newInputStream(file),64*1024));
            long size=Files.size(file);Header h=peek();
            duration=h==null?0:Math.round(h.total_ms((int)Math.min(Integer.MAX_VALUE,size)));
            decodeFirst(h);
        }catch(Exception ex){close();throw ex;}
    }

    Mp3Decoder(InputStream stream) throws Exception {
        this.file = null;
        this.remote = null;
        try{open(new BufferedInputStream(stream,32*1024));decodeFirst(peek());}
        catch(Exception ex){close();throw ex;}
    }

    Mp3Decoder(RangeOpener remote, long durationMs) throws Exception {
        this.file = null;
        this.remote = remote;
        try{
            long[] len={-1};
            open(new BufferedInputStream(remote.open(0,len),64*1024));
            remoteLength=len[0];Header h=peek();
            duration=durationMs>0?durationMs:h!=null&&len[0]>0?Math.round(h.total_ms((int)Math.min(Integer.MAX_VALUE,len[0]))):0;
            decodeFirst(h);
        }catch(Exception ex){close();throw ex;}
    }

    private void open(InputStream stream) {
        this.in = stream;
        this.bits = new Bitstream(stream);
        this.decoder = new Decoder();
    }

    private Header peek() throws Exception {
        return this.bits.readFrame();
    }

    private void decodeFirst(Header h) throws Exception {
        if (h == null) {
            throw new IOException("Not an MP3 file");
        }
        SampleBuffer out = (SampleBuffer) this.decoder.decodeFrame(h, this.bits);
        this.bits.closeFrame();
        this.rate = out.getSampleFrequency();
        this.channels = out.getChannelCount();
        this.firstLen = out.getBufferLength();
        this.first = java.util.Arrays.copyOf(out.getBuffer(), this.firstLen);
    }

    @Override
    public int sampleRate() {
        return this.rate;
    }

    @Override
    public int channels() {
        return this.channels;
    }

    @Override
    public int read(short[] buf) throws Exception {
        if (this.first != null) {
            int n = Math.min(this.firstLen, buf.length);
            System.arraycopy(this.first, 0, buf, 0, n);
            this.first = null;
            return n;
        }
        // битые кадры пропускаем, а не обрываем трек
        for (int attempt = 0; attempt < 8; attempt++) {
            Header h = this.bits.readFrame();
            if (h == null) {
                return -1;
            }
            try {
                SampleBuffer out = (SampleBuffer) this.decoder.decodeFrame(h, this.bits);
                int n = Math.min(out.getBufferLength(), buf.length);
                System.arraycopy(out.getBuffer(), 0, buf, 0, n);
                return n;
            } catch (Exception e) {
                // следующий кадр
            } finally {
                this.bits.closeFrame();
            }
        }
        return -1;
    }

    @Override
    public long durationMs() {
        return this.duration;
    }

    @Override
    public boolean seek(long ms) throws Exception {
        if (this.remote != null) {
            if (this.remoteLength <= 0 || this.duration <= 0) {
                return false;
            }
            long at = Math.min(this.remoteLength - 1, Math.round(this.remoteLength * (double) ms / this.duration));
            InputStream next = this.remote.open(Math.max(0, at), null);
            this.close();
            this.open(new BufferedInputStream(next, 64 * 1024));
            this.first = null;
            return true;
        }
        if (this.file == null) {
            return false;
        }
        this.close();
        this.open(new BufferedInputStream(Files.newInputStream(this.file), 64 * 1024));
        this.first = null;
        float t = 0f;
        while (t < ms) {
            Header h = this.bits.readFrame();
            if (h == null) {
                break;
            }
            t += h.ms_per_frame();
            this.bits.closeFrame();
        }
        return true;
    }

    @Override
    public void close() {
        try {
            if(bits!=null){bits.close();bits=null;}
        } catch (Exception ignored) {
        }
        try {
            if(in!=null){in.close();in=null;}
        } catch (IOException ignored) {
        }
    }
}
