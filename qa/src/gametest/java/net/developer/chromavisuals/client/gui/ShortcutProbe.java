package net.developer.chromavisuals.client.gui;
import java.util.concurrent.atomic.AtomicInteger;
public final class ShortcutProbe {
    public static final AtomicInteger CALLS=new AtomicInteger();
    public static final class Stop extends RuntimeException {}
}