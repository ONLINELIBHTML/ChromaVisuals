package net.developer.chromavisuals.media.record;

import net.developer.chromavisuals.media.MediaSession;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

/**
 * Запись всего звука системы (Windows, WASAPI loopback) в "сырой" файл PCM.
 * Работает через PowerShell + встроенный C#, без сторонних программ и драйверов.
 * Тишина дописывается нулями, чтобы звук не "съезжал" относительно видео.
 */
public final class SystemAudio {

    private Process process;
    private Path stopFlag;
    private volatile String ffmpegFormat;
    private volatile int rate;
    private volatile int channels;
    private volatile long startMillis;
    private volatile String error;
    private int ringFrames;
    private volatile long posFrames = -1;
    private volatile long posMillis;
    private Path file;

    public static boolean supported() {
        return MediaSession.WINDOWS;
    }

    public void start(Path rawFile) {
        this.start(rawFile, 0);
    }

    /** ringSeconds > 0 - писать по кругу последние ringSeconds секунд (для буфера повтора). */
    public void start(Path rawFile, int ringSeconds) {
        this.file = rawFile;
        try {
            this.stopFlag = rawFile.resolveSibling(rawFile.getFileName() + ".stop");
            Files.deleteIfExists(this.stopFlag);
            String script = SCRIPT
                    .replace("__OUT__", rawFile.toAbsolutePath().toString().replace("'", "''"))
                    .replace("__STOP__", this.stopFlag.toAbsolutePath().toString().replace("'", "''"))
                    .replace("__PID__", Long.toString(ProcessHandle.current().pid()))
                    .replace("__RING__", Integer.toString(Math.max(0, ringSeconds)));
            String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
            ProcessBuilder b = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive",
                    "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden", "-EncodedCommand", encoded);
            b.redirectErrorStream(true);
            this.process = b.start();
            Process p = this.process;
            Thread reader = new Thread(() -> this.read(p), "ChromaVisuals-SystemAudio");
            reader.setDaemon(true);
            reader.start();
        } catch (Exception e) {
            this.error = e.getMessage();
        }
    }

    private void read(Process p) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] f = line.trim().split(";");
                if (f.length == 5 && f[0].equals("FMT")) {
                    this.rate = Integer.parseInt(f[1]);
                    this.channels = Integer.parseInt(f[2]);
                    int bits = Integer.parseInt(f[3]);
                    boolean isFloat = f[4].equals("1");
                    this.ffmpegFormat = isFloat ? (bits == 64 ? "f64le" : "f32le")
                            : bits == 16 ? "s16le" : bits == 24 ? "s24le" : bits == 8 ? "u8" : "s32le";
                } else if (f.length == 2 && f[0].equals("START")) {
                    this.startMillis = Long.parseLong(f[1]);
                } else if (f.length == 3 && f[0].equals("RING")) {
                    this.ringFrames = Integer.parseInt(f[1]);
                } else if (f.length == 2 && f[0].equals("POS")) {
                    this.posFrames = Long.parseLong(f[1]);
                    this.posMillis = System.currentTimeMillis();
                } else if (f[0].equals("ERR")) {
                    this.error = line;
                }
            }
        } catch (Exception ignored) {
            // процесс завершился
        }
    }

    /** Останавливает запись и ждёт, пока файл будет дописан. */
    public void stop() {
        Process p = this.process;
        if (p == null) {
            return;
        }
        try {
            if (this.stopFlag != null) {
                Files.writeString(this.stopFlag, "stop");
            }
            if (!p.waitFor(4, TimeUnit.SECONDS)) {
                p.destroyForcibly();
            }
        } catch (Exception e) {
            p.destroyForcibly();
        } finally {
            try {
                if (this.stopFlag != null) {
                    Files.deleteIfExists(this.stopFlag);
                }
            } catch (Exception ignored) {
                // не страшно
            }
        }
    }

    public boolean ready() {
        return this.ffmpegFormat != null && this.startMillis > 0;
    }

    public String ffmpegFormat() {
        return this.ffmpegFormat;
    }

    public int rate() {
        return this.rate;
    }

    public int channels() {
        return this.channels;
    }

    public long startMillis() {
        return this.startMillis;
    }

    /**
     * Звук за промежуток [fromMillis, toMillis] (unix ms) из кольцевого файла. Чего нет
     * (звук начался позже или уже перезаписан) - заполняется тишиной. null - звука нет совсем.
     */
    public byte[] sliceRing(long fromMillis, long toMillis) {
        if (this.ringFrames <= 0 || this.posFrames < 0 || this.rate <= 0 || this.file == null) {
            return null;
        }
        int align = this.channels * bytesPerSample(this.ffmpegFormat);
        long pos = this.posFrames;
        long f1 = pos - Math.round((this.posMillis - toMillis) / 1000.0 * this.rate);
        long f0 = f1 - Math.round((toMillis - fromMillis) / 1000.0 * this.rate);
        f1 = Math.min(f1, pos);
        long total = Math.max(0, f1 - f0);
        byte[] out = new byte[(int) Math.min(Integer.MAX_VALUE - 16, total * align)];
        long oldest = Math.max(0, pos - this.ringFrames + this.rate); // запас 1 с на перезапись
        try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(this.file.toFile(), "r")) {
            long ringBytes = (long) this.ringFrames * align;
            for (long f = Math.max(f0, oldest); f < f1; ) {
                long off = (f % this.ringFrames) * align;
                long n = Math.min(f1 - f, this.ringFrames - (f % this.ringFrames));
                int dst = (int) ((f - f0) * align);
                int len = (int) Math.min(n * align, out.length - dst);
                if (len <= 0 || off + len > ringBytes) {
                    break;
                }
                raf.seek(off);
                raf.readFully(out, dst, len);
                f += n;
            }
        } catch (Exception e) {
            return null;
        }
        return out;
    }

    private static int bytesPerSample(String fmt) {
        return switch (fmt == null ? "" : fmt) {
            case "s16le" -> 2;
            case "s24le" -> 3;
            case "u8" -> 1;
            case "f64le" -> 8;
            default -> 4;
        };
    }

    public String error() {
        return this.error;
    }

    private static final String SCRIPT = String.join("\n",
            "$ErrorActionPreference = 'Stop'",
            "Add-Type -TypeDefinition @'",
            "using System;",
            "using System.Diagnostics;",
            "using System.IO;",
            "using System.Runtime.InteropServices;",
            "using System.Threading;",
            "[ComImport, Guid(\"A95664D2-9614-4F35-A746-DE8DB63617E6\"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]",
            "public interface ICvRecEnum {",
            "  [PreserveSig] int EnumAudioEndpoints(int flow, int mask, out IntPtr devices);",
            "  [PreserveSig] int GetDefaultAudioEndpoint(int flow, int role, out ICvRecDevice device);",
            "}",
            "[ComImport, Guid(\"D666063F-1587-4E43-81F1-B948E807363F\"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]",
            "public interface ICvRecDevice {",
            "  [PreserveSig] int Activate(ref Guid iid, int clsCtx, IntPtr p, [MarshalAs(UnmanagedType.IUnknown)] out object o);",
            "}",
            "[ComImport, Guid(\"1CB9AD4C-DBFA-4c32-B178-C2F568A703B2\"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]",
            "public interface ICvAudioClient {",
            "  [PreserveSig] int Initialize(int shareMode, int streamFlags, long bufferDuration, long periodicity, IntPtr format, IntPtr session);",
            "  [PreserveSig] int GetBufferSize(out uint frames);",
            "  [PreserveSig] int GetStreamLatency(out long latency);",
            "  [PreserveSig] int GetCurrentPadding(out uint padding);",
            "  [PreserveSig] int IsFormatSupported(int mode, IntPtr format, out IntPtr closest);",
            "  [PreserveSig] int GetMixFormat(out IntPtr format);",
            "  [PreserveSig] int GetDevicePeriod(out long def, out long min);",
            "  [PreserveSig] int Start();",
            "  [PreserveSig] int Stop();",
            "  [PreserveSig] int Reset();",
            "  [PreserveSig] int SetEventHandle(IntPtr handle);",
            "  [PreserveSig] int GetService(ref Guid iid, [MarshalAs(UnmanagedType.IUnknown)] out object o);",
            "}",
            "[ComImport, Guid(\"C8ADBD64-E71E-48a0-A4DE-185C395CD317\"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]",
            "public interface ICvCaptureClient {",
            "  [PreserveSig] int GetBuffer(out IntPtr data, out uint frames, out uint flags, out ulong devPos, out ulong qpcPos);",
            "  [PreserveSig] int ReleaseBuffer(uint frames);",
            "  [PreserveSig] int GetNextPacketSize(out uint frames);",
            "}",
            "[ComImport, Guid(\"BCDE0395-E52F-467C-8E3D-C4579291692E\")] public class CvRecEnumCo {}",
            "public static class CvLoopback {",
            "  static void Check(int hr) { if (hr != 0) Marshal.ThrowExceptionForHR(hr); }",
            "  static FileStream fs; static long ringBytes; static long pos;",
            "  static void Put(byte[] b, int count) {",
            "    if (ringBytes <= 0) { fs.Write(b, 0, count); return; }",
            "    int done = 0;",
            "    while (done < count) {",
            "      long at = pos % ringBytes; int n = (int) Math.Min(count - done, ringBytes - at);",
            "      fs.Seek(at, SeekOrigin.Begin); fs.Write(b, done, n); done += n; pos += n;",
            "    }",
            "  }",
            "  public static void Run(string outPath, string stopPath, int parentPid, int ringSeconds) {",
            "    ICvRecEnum en = (ICvRecEnum) new CvRecEnumCo(); ICvRecDevice dev;",
            "    Check(en.GetDefaultAudioEndpoint(0, 0, out dev));",
            "    Guid iid = typeof(ICvAudioClient).GUID; object o;",
            "    Check(dev.Activate(ref iid, 23, IntPtr.Zero, out o));",
            "    ICvAudioClient client = (ICvAudioClient) o;",
            "    IntPtr fmt; Check(client.GetMixFormat(out fmt));",
            "    int tag = Marshal.ReadInt16(fmt, 0) & 0xFFFF; int ch = Marshal.ReadInt16(fmt, 2); int rate = Marshal.ReadInt32(fmt, 4);",
            "    int align = Marshal.ReadInt16(fmt, 12); int bits = Marshal.ReadInt16(fmt, 14);",
            "    bool isFloat = tag == 3 || (tag == 0xFFFE && (Marshal.ReadInt16(fmt, 24) & 0xFFFF) == 3);",
            "    Check(client.Initialize(0, 0x00020000, 2000000, 0, fmt, IntPtr.Zero));",
            "    Guid ciid = typeof(ICvCaptureClient).GUID; object co;",
            "    Check(client.GetService(ref ciid, out co));",
            "    ICvCaptureClient cap = (ICvCaptureClient) co;",
            "    Console.Out.WriteLine(\"FMT;\" + rate + \";\" + ch + \";\" + bits + \";\" + (isFloat ? \"1\" : \"0\")); Console.Out.Flush();",
            "    ringBytes = (long) ringSeconds * rate * align;",
            "    if (ringBytes > 0) { Console.Out.WriteLine(\"RING;\" + ((long) ringSeconds * rate) + \";\" + align); Console.Out.Flush(); }",
            "    using (fs = new FileStream(outPath, FileMode.Create, FileAccess.Write, FileShare.ReadWrite, 1 << 16)) {",
            "      Check(client.Start());",
            "      Stopwatch sw = Stopwatch.StartNew();",
            "      Console.Out.WriteLine(\"START;\" + DateTimeOffset.UtcNow.ToUnixTimeMilliseconds()); Console.Out.Flush();",
            "      long written = 0; byte[] buf = new byte[align * rate / 10]; int loops = 0;",
            "      while (!File.Exists(stopPath)) {",
            "        Thread.Sleep(10);",
            "        if (++loops % 200 == 0) { try { Process.GetProcessById(parentPid); } catch { break; } }",
            "        bool any = false; uint packet; Check(cap.GetNextPacketSize(out packet));",
            "        while (packet > 0) {",
            "          IntPtr data; uint frames, flags; ulong a, b;",
            "          Check(cap.GetBuffer(out data, out frames, out flags, out a, out b));",
            "          int bytes = (int) frames * align;",
            "          if (buf.Length < bytes) buf = new byte[bytes];",
            "          if ((flags & 2) != 0) Array.Clear(buf, 0, bytes); else Marshal.Copy(data, buf, 0, bytes);",
            "          Put(buf, bytes); written += frames;",
            "          cap.ReleaseBuffer(frames); any = true;",
            "          Check(cap.GetNextPacketSize(out packet));",
            "        }",
            "        long expected = (long) (sw.Elapsed.TotalSeconds * rate);",
            "        if (!any && expected - written > rate / 20) {",
            "          long gap = expected - written;",
            "          while (gap > 0) {",
            "            int n = (int) Math.Min(gap, buf.Length / align);",
            "            Array.Clear(buf, 0, n * align); Put(buf, n * align); gap -= n; written += n;",
            "          }",
            "        }",
            "        fs.Flush();",
            "        if (ringBytes > 0 && loops % 10 == 0) { Console.Out.WriteLine(\"POS;\" + written); Console.Out.Flush(); }",
            "      }",
            "      client.Stop();",
            "    }",
            "  }",
            "}",
            "'@",
            "try { [CvLoopback]::Run('__OUT__', '__STOP__', __PID__, __RING__) } catch { [Console]::Out.WriteLine('ERR;' + $_.Exception.Message) }");
}
