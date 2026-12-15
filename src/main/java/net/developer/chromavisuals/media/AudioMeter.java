package net.developer.chromavisuals.media;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Громкость того, что сейчас звучит в системе (Windows): пиковый уровень устройства вывода
 * по умолчанию через Windows Core Audio (IAudioMeterInformation) - тот же индикатор, что
 * в микшере громкости. Работает с любым плеером, ~30 замеров в секунду, без захвата звука.
 *
 * Один фоновый процесс PowerShell; {@link #acquire()} / {@link #release()} - живёт, пока нужен.
 * На других ОС или если Core Audio недоступен - {@link #available()} = false.
 */
public final class AudioMeter {

    public static final int HISTORY = 128;

    private static final Object LOCK = new Object();
    private static int users;
    private static Thread worker;
    private static volatile Process process;

    private static volatile float peak;
    private static volatile float left;
    private static volatile float right;
    private static volatile long lastNanos;
    private static final float[] HISTORY_BUF = new float[HISTORY];
    private static volatile int head;

    private AudioMeter() {
    }

    public static void acquire() {
        if (!MediaSession.WINDOWS) {
            return;
        }
        synchronized (LOCK) {
            users++;
            if (worker == null) {
                worker = new Thread(AudioMeter::run, "ChromaVisuals-AudioMeter");
                worker.setDaemon(true);
                worker.start();
            }
        }
    }

    public static void release() {
        if (!MediaSession.WINDOWS) {
            return;
        }
        synchronized (LOCK) {
            users = Math.max(0, users - 1);
            if (users == 0) {
                Thread t = worker;
                worker = null;
                Process p = process;
                if (p != null) {
                    p.destroyForcibly();
                }
                if (t != null) {
                    t.interrupt();
                }
            }
        }
    }

    /** Есть ли свежие замеры. */
    public static boolean available() {
        return lastNanos != 0 && System.nanoTime() - lastNanos < 1_000_000_000L;
    }

    /** Текущий пиковый уровень 0..1. */
    public static float peak() {
        return available() ? peak : 0f;
    }

    public static float left() {
        return available() ? left : 0f;
    }

    public static float right() {
        return available() ? right : 0f;
    }

    /** Уровень n замеров назад (0 - последний). */
    public static float history(int n) {
        int i = Math.floorMod(head - 1 - n, HISTORY);
        return HISTORY_BUF[i];
    }

    private static void run() {
        while (worker == Thread.currentThread()) {
            Process p = null;
            try {
                String script = SCRIPT.replace("__PID__", Long.toString(ProcessHandle.current().pid()));
                String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
                ProcessBuilder builder = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive",
                        "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden", "-EncodedCommand", encoded);
                builder.redirectErrorStream(true);
                p = builder.start();
                process = p;
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        String[] f = line.trim().split(";");
                        if (f.length != 3) {
                            continue;
                        }
                        try {
                            peak = clamp(Float.parseFloat(f[0]));
                            left = clamp(Float.parseFloat(f[1]));
                            right = clamp(Float.parseFloat(f[2]));
                            HISTORY_BUF[head] = peak;
                            head = (head + 1) % HISTORY;
                            lastNanos = System.nanoTime();
                        } catch (NumberFormatException ignored) {
                            // мусорная строка
                        }
                    }
                }
            } catch (Exception ignored) {
                // нет PowerShell - просто ждём и пробуем позже
            } finally {
                if (p != null) {
                    p.destroyForcibly();
                }
                process = null;
            }
            try {
                Thread.sleep(5000);
            } catch (InterruptedException e) {
                break;
            }
        }
    }

    private static float clamp(float v) {
        return Float.isNaN(v) ? 0f : Math.max(0f, Math.min(1f, v));
    }

    private static final String SCRIPT = String.join("\n",
            "$ErrorActionPreference = 'SilentlyContinue'",
            "Add-Type -TypeDefinition @'",
            "using System;",
            "using System.Globalization;",
            "using System.Runtime.InteropServices;",
            "[ComImport, Guid(\"C02216F6-8C67-4B5B-9D00-D008E73E0064\"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]",
            "public interface ICvMeter {",
            "  [PreserveSig] int GetPeakValue(out float peak);",
            "  [PreserveSig] int GetMeteringChannelCount(out int count);",
            "  [PreserveSig] int GetChannelsPeakValues(int count, [Out, MarshalAs(UnmanagedType.LPArray, SizeParamIndex = 0)] float[] values);",
            "}",
            "[ComImport, Guid(\"D666063F-1587-4E43-81F1-B948E807363F\"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]",
            "public interface ICvDevice {",
            "  [PreserveSig] int Activate(ref Guid iid, int clsCtx, IntPtr p, [MarshalAs(UnmanagedType.IUnknown)] out object o);",
            "}",
            "[ComImport, Guid(\"A95664D2-9614-4F35-A746-DE8DB63617E6\"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]",
            "public interface ICvEnum {",
            "  [PreserveSig] int EnumAudioEndpoints(int flow, int mask, out IntPtr devices);",
            "  [PreserveSig] int GetDefaultAudioEndpoint(int flow, int role, out ICvDevice device);",
            "}",
            "[ComImport, Guid(\"BCDE0395-E52F-467C-8E3D-C4579291692E\")] public class CvEnumCo {}",
            "public static class CvMeter {",
            "  static ICvMeter meter; static int channels; static int reads;",
            "  static string F(float v) { return v.ToString(\"0.000\", CultureInfo.InvariantCulture); }",
            "  public static string Read() {",
            "    try {",
            "      if (meter == null || ++reads > 300) {",
            "        reads = 0; meter = null;",
            "        ICvEnum e = (ICvEnum) new CvEnumCo(); ICvDevice d;",
            "        if (e.GetDefaultAudioEndpoint(0, 1, out d) != 0 || d == null) return \"0;0;0\";",
            "        Guid g = typeof(ICvMeter).GUID; object o;",
            "        if (d.Activate(ref g, 23, IntPtr.Zero, out o) != 0) return \"0;0;0\";",
            "        meter = (ICvMeter) o; meter.GetMeteringChannelCount(out channels);",
            "      }",
            "      float p; meter.GetPeakValue(out p);",
            "      float l = p, r = p;",
            "      if (channels >= 2) { float[] v = new float[channels]; if (meter.GetChannelsPeakValues(channels, v) == 0) { l = v[0]; r = v[1]; } }",
            "      return F(p) + \";\" + F(l) + \";\" + F(r);",
            "    } catch { meter = null; return \"0;0;0\"; }",
            "  }",
            "}",
            "'@",
            "$parentPid = __PID__",
            "$i = 0",
            "while ($true) {",
            "  if (($i % 150) -eq 0 -and -not (Get-Process -Id $parentPid -ErrorAction SilentlyContinue)) { exit 0 }",
            "  $i++",
            "  [Console]::Out.WriteLine([CvMeter]::Read())",
            "  [Console]::Out.Flush()",
            "  Start-Sleep -Milliseconds 33",
            "}");
}
