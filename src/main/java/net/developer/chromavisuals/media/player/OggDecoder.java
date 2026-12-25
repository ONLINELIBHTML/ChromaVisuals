package net.developer.chromavisuals.media.player;

import org.lwjgl.stb.STBVorbis;
import org.lwjgl.stb.STBVorbisInfo;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

/** OGG Vorbis через stb_vorbis из LWJGL (он уже есть в игре). */
final class OggDecoder implements AudioDecoder {

    private final ByteBuffer data;
    private final long handle;
    private final int rate;
    private final int channels;
    private final long duration;
    private boolean closed;
    private static final int LIMIT=64*1024*1024;

    OggDecoder(Path file) throws Exception {
        if(Files.size(file)>LIMIT)throw new IOException("OGG exceeds the 64 MiB decoder limit");
        byte[] bytes;
        try(var in=Files.newInputStream(file)){bytes=in.readNBytes(LIMIT+1);}
        if(bytes.length>LIMIT)throw new IOException("OGG exceeds the 64 MiB decoder limit");
        this.data = MemoryUtil.memAlloc(bytes.length);
        this.data.put(bytes).flip();
        int[] error = new int[1];
        this.handle = STBVorbis.stb_vorbis_open_memory(this.data, error, null);
        if (this.handle == 0L) {
            MemoryUtil.memFree(this.data);
            throw new IOException("Not an OGG Vorbis file (error " + error[0] + ")");
        }
        try {
            try(STBVorbisInfo info=STBVorbisInfo.malloc()){
                STBVorbis.stb_vorbis_get_info(handle,info);rate=info.sample_rate();channels=info.channels();
            }
            duration=Math.round(STBVorbis.stb_vorbis_stream_length_in_seconds(handle)*1000.0);
        }catch(RuntimeException|LinkageError ex){STBVorbis.stb_vorbis_close(handle);MemoryUtil.memFree(data);throw ex;}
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
    public int read(short[] buf) {
        int frames = STBVorbis.stb_vorbis_get_samples_short_interleaved(this.handle, this.channels, buf);
        return frames <= 0 ? -1 : frames * this.channels;
    }

    @Override
    public long durationMs() {
        return this.duration;
    }

    @Override
    public boolean seek(long ms) {
        return STBVorbis.stb_vorbis_seek(this.handle, (int) Math.min(Integer.MAX_VALUE, ms * this.rate / 1000L));
    }

    @Override
    public void close() {
        if(!closed){closed=true;STBVorbis.stb_vorbis_close(handle);MemoryUtil.memFree(data);}
    }
}
