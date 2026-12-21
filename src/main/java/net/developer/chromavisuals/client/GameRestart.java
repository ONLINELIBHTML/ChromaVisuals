package net.developer.chromavisuals.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Быстрый перезапуск игры: запускает новую копию с теми же настройками Java, классами и
 * аргументами, а эту закрывает как обычно (с сохранением). Нужен после установки модов:
 * Fabric подключает моды только при запуске.
 *
 * Лаунчер при этом не участвует: новая игра стартует сразу, со входом в тот же аккаунт.
 */
public final class GameRestart {

    private static final String KNOT = "net.fabricmc.loader.impl.launch.knot.KnotClient";

    private GameRestart() {
    }

    /** Собирает команду запуска этой же игры или null, если не получилось. */
    static List<String> command() {
        String javaExe = ProcessHandle.current().info().command().orElse(null);
        if (javaExe == null || !Files.isRegularFile(Path.of(javaExe))) {
            boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
            javaExe = Path.of(System.getProperty("java.home"), "bin", windows ? "javaw.exe" : "java").toString();
        }
        List<String> cmd = new ArrayList<>();
        cmd.add(javaExe);
        for (String arg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
            // отладчик занял бы тот же порт, а новой игре он не нужен
            if (!arg.startsWith("-agentlib:jdwp") && !arg.startsWith("-Xrunjdwp")) {
                cmd.add(arg);
            }
        }
        String classPath = System.getProperty("java.class.path", "");
        String launch = System.getProperty("sun.java.command", "").strip();
        if (classPath.isEmpty() || launch.isEmpty()) {
            return null;
        }
        String main = launch.split(" ", 2)[0];
        List<String> gameArgs = withoutQuickPlay(Arrays.asList(FabricLoader.getInstance().getLaunchArguments(false)));

        if (main.toLowerCase(Locale.ROOT).endsWith(".jar")) {
            cmd.add("-jar");
            cmd.add(main);
            cmd.addAll(gameArgs);
            return cmd;
        }
        cmd.add("-cp");
        cmd.add(classPath);
        if (main.contains("devlaunchinjector")) {
            // среда разработки: свои аргументы берёт из настроек, передаём как было
            cmd.add(main);
            String rest = launch.length() > main.length() ? launch.substring(main.length()).strip() : "";
            if (!rest.isEmpty()) {
                cmd.addAll(withoutQuickPlay(Arrays.asList(rest.split(" "))));
            }
            return cmd;
        }
        if (!main.contains("fabricmc")) {
            // лаунчеры вроде Prism запускают игру через свою обёртку, которая ждёт данные от лаунчера:
            // запускаем Fabric напрямую с теми же аргументами
            try {
                Class.forName(KNOT, false, ClassLoader.getSystemClassLoader());
            } catch (ClassNotFoundException e) {
                return null;
            }
            main = KNOT;
        }
        cmd.add(main);
        cmd.addAll(gameArgs);
        return cmd;
    }

    /** Перезапускает игру. false - не получилось, игра продолжает работать. */
    public static boolean restart() {
        Minecraft mc = Minecraft.getInstance();
        List<String> cmd = command();
        if (cmd == null) {
            return false;
        }
        ChromaVisualsClient.saveAll();
        mc.options.save();
        try {
            new ProcessBuilder(cmd)
                    .directory(new File(System.getProperty("user.dir")))
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger("chromavisuals").warn("Could not restart the game", e);
            return false;
        }
        mc.stop();
        return true;
    }

    // после перезапуска игра должна открыться в главном меню, а не заходить в мир или на сервер снова
    private static List<String> withoutQuickPlay(List<String> args) {
        List<String> out = new ArrayList<>();
        boolean skipping = false;
        for (String arg : args) {
            if (arg.startsWith("--")) {
                skipping = arg.startsWith("--quickPlay");
            }
            if (!skipping) {
                out.add(arg);
            }
        }
        return out;
    }
}
