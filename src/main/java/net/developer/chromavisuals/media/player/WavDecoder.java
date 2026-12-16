package net.developer.chromavisuals.media.player;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** WAV и AIFF через javax.sound. */
final class WavDecoder implements AudioDecoder {

    private final Path file;
    private AudioInputStream stream;
    private int rate;
    private int channels;
    private long duration;
    private byte[] bytes = new byte[0];

    WavDecoder(Path file) throws Exception {
        this.file = file;
        this.open();
    }

    private void open() throws Exception {
        AudioInputStream src = AudioSystem.getAudioInputStream(new BufferedInputStream(Files.newInputStream(this.file)));
        AudioFormat f = src.getFormat();
        AudioFormat pcm = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, f.getSampleRate(), 16,
                f.getChannels(), f.getChannels() * 2, f.getSampleRate(), false);
        this.stream = AudioSystem.getAudioInputStream(pcm, src);
        this.rate = Math.round(f.getSampleRate());
        this.channels = f.getChannels();
        long frames = src.getFrameLength();
        this.duration = frames > 0 ? Math.round(frames * 1000.0 / f.getFrameRate()) : 0;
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
    public int read(short[] buf) throws IOException {
        int want = (buf.length / this.channels) * this.channels * 2;
        if (this.bytes.length < want) {
            this.bytes = new byte[want];
        }
        int n = this.stream.read(this.bytes, 0, want);
        if (n <= 0) {
            return -1;
        }
        int samples = n / 2;
        for (int i = 0; i < samples; i++) {
            buf[i] = (short) ((this.bytes[i * 2] & 0xFF) | (this.bytes[i * 2 + 1] << 8));
        }
        return samples;
    }

    @Override
    public long durationMs() {
        return this.duration;
    }

    @Override
    public boolean seek(long ms) throws Exception {
        this.close();
        this.open();
        long skip = ms * this.rate / 1000L * this.channels * 2L;
        while (skip > 0) {
            long s = this.stream.skip(skip);
            if (s <= 0) {
                break;
            }
            skip -= s;
        }
        return true;
    }

    @Override
    public void close() {
        try {
            this.stream.close();
        } catch (IOException ignored) {
        }
    }
}
