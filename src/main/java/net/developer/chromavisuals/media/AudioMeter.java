package net.developer.chromavisuals.media;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Громкость того, что сейчас звучит в системе (Windows): пиковый уровень устройства вывода
 * и спектр по 32 полосам частот (захват звука WASAPI loopback + БПФ),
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
    private static volatile Thread worker;
    private static volatile Process process;

    private static volatile float peak;
    private static volatile float left;
    private static volatile float right;
    private static volatile long lastNanos;
    private static volatile float[] spectrum = new float[0];
    private static volatile long spectrumNanos;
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
                Process p=process; process=null;
                clearSamples();
                if (p != null) {
                    p.destroyForcibly();
                }
                if (t != null) {
                    t.interrupt();
                }
            }
        }
    }

    public static void shutdown(){
        synchronized(LOCK){
            users=0;Thread t=worker;worker=null;Process p=process;process=null;
            clearSamples();
            if(p!=null)p.destroyForcibly();
            if(t!=null)t.interrupt();
        }
    }
    private static void clearSamples(){
        peak=left=right=0;lastNanos=spectrumNanos=0;spectrum=new float[0];
        java.util.Arrays.fill(HISTORY_BUF,0f);head=0;
    }
    /** Есть ли свежие замеры. */
    public static boolean available() {
        long age=System.nanoTime()-lastNanos;
        return worker!=null&&lastNanos!=0&&age>=0&&age<1_000_000_000L;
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

    /** Есть ли спектр по частотам (захват звука Windows). */
    public static boolean spectrumAvailable() {
        return available()&&spectrumNanos!=0&&System.nanoTime()-spectrumNanos>=0&&System.nanoTime()-spectrumNanos<1_000_000_000L&&spectrum.length>0;
    }

    /**
     * Громкость полосы частот 0..1: x от 0 (басы) до 1 (верхние частоты).
     * Между полосами - плавная интерполяция, чтобы любое число столбиков выглядело ровно.
     */
    public static float band(float x) {
        float[] s = spectrum;
        if (s.length == 0 || !spectrumAvailable()) {
            return 0f;
        }
        float p = Math.max(0f, Math.min(1f, x)) * (s.length - 1);
        int i = (int) p;
        int j = Math.min(s.length - 1, i + 1);
        float t = p - i;
        return s[i] + (s[j] - s[i]) * t;
    }

    /** Уровень n замеров назад (0 - последний). */
    public static float history(int n) {
        if(!available()||n<0||n>=HISTORY)return 0;
        int i=Math.floorMod(head-1-n,HISTORY);
        return HISTORY_BUF[i];
    }

    private static void run() {
        while (worker == Thread.currentThread()) {
            Process p = null;
            java.nio.file.Path file = null;
            try {
                String script = SCRIPT.replace("__PID__", Long.toString(ProcessHandle.current().pid()));
                // Скрипт длинный для командной строки Windows (лимит ~32К символов), поэтому - через файл
                // файл со случайным именем: заранее подложить или подменить его другая программа не сможет
                file = java.nio.file.Files.createTempFile("chromavisuals_audio_", ".ps1");
                java.nio.file.Files.writeString(file, script, StandardCharsets.UTF_8);
                ProcessBuilder builder = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive",
                        "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden", "-File", file.toString());
                builder.redirectErrorStream(true);
                p=builder.start();
                synchronized(LOCK){
                    if(worker!=Thread.currentThread())return;
                    process=p;
                }
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        String[] f = line.trim().split(";");
                        if (f.length != 3 && f.length != 4) {
                            continue;
                        }
                        try {
                            float nextPeak=clamp(Float.parseFloat(f[0])), nextLeft=clamp(Float.parseFloat(f[1])), nextRight=clamp(Float.parseFloat(f[2]));
                            float[] next=null;
                            if(f.length==4) {
                                String[] bands=f[3].split(",");
                                if(bands.length>256)continue;
                                next=new float[bands.length];
                                for(int n=0;n<bands.length;n++)next[n]=clamp(Float.parseFloat(bands[n]));
                            }
                            synchronized(LOCK) {
                                if(worker!=Thread.currentThread())return;
                                peak=nextPeak;left=nextLeft;right=nextRight;
                                HISTORY_BUF[head]=peak;
                                head=(head+1)%HISTORY;
                                lastNanos=System.nanoTime();
                                if(next!=null){spectrum=next;spectrumNanos=lastNanos;}
                            }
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
                synchronized(LOCK){if(process==p){process=null;clearSamples();}}
                if (file != null) {
                    try {
                        java.nio.file.Files.deleteIfExists(file);
                    } catch (Exception ignored) {
                        // файл ещё держит PowerShell - удалится при следующем запуске системы
                    }
                }
            }
            try {
                Thread.sleep(5000);
            } catch (InterruptedException e) {
                break;
            }
        }
    }

    private static float clamp(float v) {
        return !Float.isFinite(v) ? 0f : Math.max(0f, Math.min(1f, v));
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
            "Add-Type -TypeDefinition @'",
            "using System;",
            "using System.Globalization;",
            "using System.Runtime.InteropServices;",
            "using System.Text;",
            "[ComImport, Guid(\"D666063F-1587-4E43-81F1-B948E807363F\"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]",
            "public interface ICvSpDevice {",
            "  [PreserveSig] int Activate(ref Guid iid, int clsCtx, IntPtr p, [MarshalAs(UnmanagedType.IUnknown)] out object o);",
            "}",
            "[ComImport, Guid(\"A95664D2-9614-4F35-A746-DE8DB63617E6\"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]",
            "public interface ICvSpEnum {",
            "  [PreserveSig] int EnumAudioEndpoints(int flow, int mask, out IntPtr devices);",
            "  [PreserveSig] int GetDefaultAudioEndpoint(int flow, int role, out ICvSpDevice device);",
            "}",
            "[ComImport, Guid(\"BCDE0395-E52F-467C-8E3D-C4579291692E\")] public class CvSpEnumCo {}",
            "[ComImport, Guid(\"1CB9AD4C-DBFA-4c32-B178-C2F568A703B2\"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]",
            "public interface ICvSpClient {",
            "  [PreserveSig] int Initialize(int shareMode, int streamFlags, long bufferDuration, long periodicity, IntPtr format, IntPtr sessionGuid);",
            "  [PreserveSig] int GetBufferSize(out uint frames);",
            "  [PreserveSig] int GetStreamLatency(out long latency);",
            "  [PreserveSig] int GetCurrentPadding(out uint padding);",
            "  [PreserveSig] int IsFormatSupported(int shareMode, IntPtr format, out IntPtr closest);",
            "  [PreserveSig] int GetMixFormat(out IntPtr format);",
            "  [PreserveSig] int GetDevicePeriod(out long defPeriod, out long minPeriod);",
            "  [PreserveSig] int Start();",
            "  [PreserveSig] int Stop();",
            "  [PreserveSig] int Reset();",
            "  [PreserveSig] int SetEventHandle(IntPtr handle);",
            "  [PreserveSig] int GetService(ref Guid iid, [MarshalAs(UnmanagedType.IUnknown)] out object service);",
            "}",
            "[ComImport, Guid(\"C8ADBD64-E71E-48a0-A4DE-185C395CD317\"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]",
            "public interface ICvSpCapture {",
            "  [PreserveSig] int GetBuffer(out IntPtr data, out uint frames, out uint flags, out ulong devPos, out ulong qpcPos);",
            "  [PreserveSig] int ReleaseBuffer(uint frames);",
            "  [PreserveSig] int GetNextPacketSize(out uint frames);",
            "}",
            "public static class CvSpectrum {",
            "  const int N = 2048;",
            "  const int BANDS = 32;",
            "  static ICvSpClient client;",
            "  static ICvSpCapture capture;",
            "  static int channels;",
            "  static int rate = 48000;",
            "  static bool isFloat;",
            "  static int cooldown;",
            "  static int idle;",
            "  static float[] ring = new float[N];",
            "  static int pos;",
            "  static float[] re = new float[N];",
            "  static float[] im = new float[N];",
            "  static float[] window = MakeWindow();",
            "",
            "  static float[] MakeWindow() {",
            "    float[] w = new float[N];",
            "    for (int i = 0; i < N; i++) w[i] = (float) (0.5 - 0.5 * Math.Cos(2 * Math.PI * i / (N - 1)));",
            "    return w;",
            "  }",
            "",
            "  static bool Open() {",
            "    try {",
            "      ICvSpEnum e = (ICvSpEnum) new CvSpEnumCo();",
            "      ICvSpDevice d;",
            "      if (e.GetDefaultAudioEndpoint(0, 0, out d) != 0 || d == null) return false;",
            "      Guid g = typeof(ICvSpClient).GUID;",
            "      object o;",
            "      if (d.Activate(ref g, 23, IntPtr.Zero, out o) != 0) return false;",
            "      ICvSpClient c = (ICvSpClient) o;",
            "      IntPtr fmt;",
            "      if (c.GetMixFormat(out fmt) != 0) return false;",
            "      int tag = Marshal.ReadInt16(fmt, 0) & 0xFFFF;",
            "      channels = Marshal.ReadInt16(fmt, 2);",
            "      rate = Marshal.ReadInt32(fmt, 4);",
            "      int bits = Marshal.ReadInt16(fmt, 14);",
            "      isFloat = tag == 3 || (tag == 0xFFFE && Marshal.ReadInt32(fmt, 24) == 3);",
            "      if ((!isFloat && bits != 16) || (isFloat && bits != 32) || channels < 1) { Marshal.FreeCoTaskMem(fmt); return false; }",
            "      int hr = c.Initialize(0, 0x00020000, 2000000, 0, fmt, IntPtr.Zero);",
            "      Marshal.FreeCoTaskMem(fmt);",
            "      if (hr != 0) return false;",
            "      Guid cg = typeof(ICvSpCapture).GUID;",
            "      object co;",
            "      if (c.GetService(ref cg, out co) != 0) return false;",
            "      capture = (ICvSpCapture) co;",
            "      if (c.Start() != 0) return false;",
            "      client = c;",
            "      return true;",
            "    } catch {",
            "      client = null;",
            "      capture = null;",
            "      return false;",
            "    }",
            "  }",
            "",
            "  static void Push(float s) {",
            "    ring[pos] = s;",
            "    pos = (pos + 1) % N;",
            "  }",
            "",
            "  static int Drain() {",
            "    int total = 0;",
            "    uint packet;",
            "    int guard = 0;",
            "    while (true) {",
            "      int hr = capture.GetNextPacketSize(out packet);",
            "      if (hr != 0) throw new InvalidOperationException(\"device lost\");",
            "      if (packet == 0 || guard++ > 200) break;",
            "      IntPtr data;",
            "      uint frames;",
            "      uint flags;",
            "      ulong a;",
            "      ulong b;",
            "      if (capture.GetBuffer(out data, out frames, out flags, out a, out b) != 0) break;",
            "      int n = (int) frames;",
            "      bool silent = (flags & 2) != 0;",
            "      int used = Math.Min(2, channels);",
            "      if (silent) {",
            "        for (int i = 0; i < n; i++) Push(0f);",
            "      } else if (isFloat) {",
            "        float[] buf = new float[n * channels];",
            "        Marshal.Copy(data, buf, 0, buf.Length);",
            "        for (int i = 0; i < n; i++) {",
            "          float s = 0f;",
            "          for (int ch = 0; ch < used; ch++) s += buf[i * channels + ch];",
            "          Push(s / used);",
            "        }",
            "      } else {",
            "        short[] buf = new short[n * channels];",
            "        Marshal.Copy(data, buf, 0, buf.Length);",
            "        for (int i = 0; i < n; i++) {",
            "          float s = 0f;",
            "          for (int ch = 0; ch < used; ch++) s += buf[i * channels + ch] / 32768f;",
            "          Push(s / used);",
            "        }",
            "      }",
            "      capture.ReleaseBuffer(frames);",
            "      total += n;",
            "    }",
            "    return total;",
            "  }",
            "",
            "  public static void Fft(float[] x, float[] y) {",
            "    int n = x.Length;",
            "    int j = 0;",
            "    for (int i = 1; i < n; i++) {",
            "      int bit = n >> 1;",
            "      while ((j & bit) != 0) { j ^= bit; bit >>= 1; }",
            "      j ^= bit;",
            "      if (i < j) {",
            "        float t = x[i]; x[i] = x[j]; x[j] = t;",
            "        t = y[i]; y[i] = y[j]; y[j] = t;",
            "      }",
            "    }",
            "    for (int len = 2; len <= n; len <<= 1) {",
            "      double ang = -2 * Math.PI / len;",
            "      float wr = (float) Math.Cos(ang);",
            "      float wi = (float) Math.Sin(ang);",
            "      int half = len / 2;",
            "      for (int i = 0; i < n; i += len) {",
            "        float cr = 1f;",
            "        float ci = 0f;",
            "        for (int k = 0; k < half; k++) {",
            "          int p = i + k;",
            "          int q = p + half;",
            "          float vr = x[q] * cr - y[q] * ci;",
            "          float vi = x[q] * ci + y[q] * cr;",
            "          x[q] = x[p] - vr; y[q] = y[p] - vi;",
            "          x[p] += vr; y[p] += vi;",
            "          float nr = cr * wr - ci * wi;",
            "          ci = cr * wi + ci * wr;",
            "          cr = nr;",
            "        }",
            "      }",
            "    }",
            "  }",
            "",
            "  public static string Bands(int sampleRate) {",
            "    for (int i = 0; i < N; i++) {",
            "      re[i] = ring[(pos + i) % N] * window[i];",
            "      im[i] = 0f;",
            "    }",
            "    Fft(re, im);",
            "    StringBuilder sb = new StringBuilder();",
            "    double lo = 40.0;",
            "    double hi = Math.Min(16000.0, sampleRate / 2.0);",
            "    for (int b = 0; b < BANDS; b++) {",
            "      double f0 = lo * Math.Pow(hi / lo, (double) b / BANDS);",
            "      double f1 = lo * Math.Pow(hi / lo, (double) (b + 1) / BANDS);",
            "      int k0 = Math.Max(1, (int) (f0 * N / sampleRate));",
            "      int k1 = Math.Max(k0 + 1, (int) (f1 * N / sampleRate));",
            "      double m = 0;",
            "      for (int k = k0; k < k1 && k < N / 2; k++) {",
            "        double mag = Math.Sqrt(re[k] * re[k] + im[k] * im[k]);",
            "        if (mag > m) m = mag;",
            "      }",
            "      double db = 20.0 * Math.Log10(m * 4.0 / N + 1e-9);",
            "      double v = (db + 62.0) / 58.0;",
            "      if (v < 0) v = 0;",
            "      if (v > 1) v = 1;",
            "      if (b > 0) sb.Append(',');",
            "      sb.Append(v.ToString(\"0.00\", CultureInfo.InvariantCulture));",
            "    }",
            "    return sb.ToString();",
            "  }",
            "",
            "  public static string Read() {",
            "    if (client == null) {",
            "      if (cooldown > 0) { cooldown--; return \"\"; }",
            "      if (!Open()) { cooldown = 150; return \"\"; }",
            "    }",
            "    try {",
            "      int got = Drain();",
            "      if (got == 0) {",
            "        idle++;",
            "        if (idle == 4) Array.Clear(ring, 0, N);",
            "      } else {",
            "        idle = 0;",
            "      }",
            "      return Bands(rate);",
            "    } catch {",
            "      client = null;",
            "      capture = null;",
            "      cooldown = 30;",
            "      return \"\";",
            "    }",
            "  }",
            "}",
            "'@",
            "$parentPid = __PID__",
            "$spec = $null -ne ('CvSpectrum' -as [type])",
            "$i = 0",
            "while ($true) {",
            "  if (($i % 150) -eq 0 -and -not (Get-Process -Id $parentPid -ErrorAction SilentlyContinue)) { exit 0 }",
            "  $i++",
            "  $line = [CvMeter]::Read()",
            "  if ($spec) { $bands = [CvSpectrum]::Read(); if ($bands) { $line = $line + ';' + $bands } }",
            "  [Console]::Out.WriteLine($line)",
            "  [Console]::Out.Flush()",
            "  Start-Sleep -Milliseconds 33",
            "}");
}
