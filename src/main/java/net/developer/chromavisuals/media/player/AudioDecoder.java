package net.developer.chromavisuals.media.player;

import java.io.Closeable;

/** Декодер в 16-битный PCM (сэмплы каналов чередуются). */
interface AudioDecoder extends Closeable {

    int sampleRate();

    int channels();

    /** Следующий кусок сэмплов в buf. Возвращает число сэмплов (всех каналов) или -1 в конце. */
    int read(short[] buf) throws Exception;

    /** Длина в миллисекундах или 0, если неизвестна (радио). */
    long durationMs();

    /** Перемотка; false, если не поддерживается. */
    boolean seek(long ms) throws Exception;

    @Override
    void close();
}
