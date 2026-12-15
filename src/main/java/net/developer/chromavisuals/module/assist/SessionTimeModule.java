package net.developer.chromavisuals.module.assist;

public class SessionTimeModule extends AssistModule {

    private static long startNanos = System.nanoTime();

    /** Начинает отсчёт заново (вызывается при входе в мир/на сервер). */
    public static void reset() {
        startNanos = System.nanoTime();
    }

    public SessionTimeModule() {
        super("Session Time", "How long the world has been open since you joined", false);
    }

    @Override
    public String line() {
        long seconds = (System.nanoTime() - startNanos) / 1_000_000_000L;
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        long s = seconds % 60;

        return String.format("Session: %02d:%02d:%02d", h, m, s);
    }
}
