package com.diamon.mini.core;

import android.content.Context;
import android.os.SystemClock;

import com.diamon.mini.R;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Demo-only chip/programmer emulation used to record the foreground-service
 * notification video without physical hardware. This class lives exclusively
 * in the "demo" build type; release and debug builds compile the stub instead.
 */
public final class ChipEmulation {
    private static final Object LOCK = new Object();
    private static volatile Thread worker;
    private static volatile boolean aborted;

    private ChipEmulation() {
    }

    public static boolean isEnabled() {
        return true;
    }

    public static boolean execute(Context context, String[] args, File workDir,
                                  Runnable beforeStart, MiniproExecutor.Callback callback) {
        if (context == null || args == null || args.length == 0 || callback == null) {
            return false;
        }
        final Context appContext = context.getApplicationContext();
        final File dir = (workDir != null && workDir.isDirectory())
                ? workDir : appContext.getFilesDir();
        final String[] safeArgs = args.clone();
        aborted = false;
        synchronized (LOCK) {
            if (worker != null && worker.isAlive()) {
                return false;
            }
            Thread t = new Thread(() -> runSimulation(appContext, safeArgs, dir, beforeStart, callback),
                    "ChipEmulation");
            worker = t;
            t.start();
        }
        return true;
    }

    public static void abort() {
        aborted = true;
        Thread t;
        synchronized (LOCK) {
            t = worker;
        }
        if (t != null) {
            t.interrupt();
        }
    }

    private static void runSimulation(Context context, String[] args, File workDir,
                                      Runnable beforeStart, MiniproExecutor.Callback callback) {
        try {
            if (beforeStart != null) {
                beforeStart.run();
            }
            callback.onProcessStarted();
            boolean headless = false;
            for (String a : args) {
                if ("-l".equals(a) || "-L".equals(a) || "-V".equals(a)
                        || "--list".equals(a) || "--search".equals(a) || "--version".equals(a)) {
                    headless = true;
                    break;
                }
            }
            boolean probe = false;
            boolean autodetect = false;
            boolean erase = false;
            boolean read = false;
            boolean write = false;
            boolean verify = false;
            String readFile = null;
            for (int i = 0; i < args.length; i++) {
                String a = args[i];
                if ("-k".equals(a) || "--presence_check".equals(a)) {
                    probe = true;
                } else if ("-a".equals(a) || "--auto_detect".equals(a)) {
                    autodetect = true;
                } else if ("-E".equals(a) || "--erase".equals(a)) {
                    erase = true;
                } else if ("-r".equals(a) || "--read".equals(a)) {
                    read = true;
                    if (i + 1 < args.length) readFile = args[i + 1];
                } else if ("-w".equals(a) || "--write".equals(a)) {
                    write = true;
                } else if ("-m".equals(a) || "--verify".equals(a)) {
                    verify = true;
                }
            }
            if (headless) {
                if (contains(args, "-l") || contains(args, "--list")) {
                    sleepCancelable(450);
                    emit(context, callback, "TL866II+  TL866II+\n");
                    emit(context, callback, "24LC256    I2C EEPROM 32KB\n");
                    emit(context, callback, "W25Q128JV  SPI Flash 16MB\n");
                } else {
                    sleepCancelable(250);
                    emit(context, callback, "minipro version 0.7.4\n");
                }
                callback.onProcessFinished(0, args);
                return;
            }
            if (probe) {
                sleepCancelable(300);
                emit(context, callback, "tl866ii: TL866II+\n");
                callback.onProcessFinished(0, args);
                return;
            }
            if (autodetect) {
                emit(context, callback, "Autodetecting device\n");
                sleepCancelable(1200);
                emit(context, callback, "24LC256@DIP8\n");
                emit(context, callback, "1 device(s) found\n");
                callback.onProcessFinished(0, args);
                return;
            }
            if (read && readFile != null) {
                simulateRead(context, callback, args, workDir, readFile);
                callback.onProcessFinished(0, args);
                return;
            }
            if (write) {
                simulateProgress(context, callback, args, "Writing", 24000, false);
                callback.onProcessFinished(0, args);
                return;
            }
            if (verify) {
                simulateProgress(context, callback, args, "Verifying", 14000, false);
                callback.onProcessFinished(0, args);
                return;
            }
            if (erase) {
                simulateProgress(context, callback, args, "Erasing", 18000, false);
                callback.onProcessFinished(0, args);
                return;
            }
            sleepCancelable(500);
            emit(context, callback, "Found TL866II+ 04.2.143 (0x28f)\n");
            emit(context, callback, "Device code: DEVCODE1\n");
            emit(context, callback, "Serial code: SERIAL12345678901234\n");
            emit(context, callback, "USB speed: 12Mbps (USB 1.1)\n");
            emit(context, callback, "Operation completed successfully.\n");
            callback.onProcessFinished(0, args);
        } catch (InterruptedException e) {
            emit(context, callback, "Operation aborted by user.\n");
            callback.onProcessFinished(-1, args);
        } catch (Exception e) {
            callback.log(context.getString(R.string.str_exception_log, e.getMessage()));
            callback.onProcessFinished(-1, args);
        } finally {
            synchronized (LOCK) {
                worker = null;
            }
        }
    }

    private static void simulateRead(Context context, MiniproExecutor.Callback callback,
                                     String[] args, File workDir, String rawFile)
            throws Exception {
        emit(context, callback, "$ minipro " + join(args) + "\n");
        emit(context, callback, "Found TL866II+ 04.2.143 (0x28f)\n");
        sleepCancelable(300);
        emit(context, callback, "Reading code...\n");
        for (int pct = 0; pct <= 100; pct += 5) {
            checkAborted();
            emitProgress(context, callback, "Reading", pct);
            Thread.sleep(300);
        }
        File out = new File(rawFile);
        if (!out.isAbsolute()) {
            out = new File(workDir, rawFile);
        }
        File parent = out.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        byte[] data = new byte[32768];
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) ((i * 31 + 7) & 0xFF);
        }
        try (FileOutputStream fos = new FileOutputStream(out)) {
            fos.write(data);
        }
        emit(context, callback, "\nRead completed: " + out.length() + " bytes written to "
                + out.getName() + "\nStatus: OK\n");
    }

    private static void simulateProgress(Context context, MiniproExecutor.Callback callback,
                                         String[] args, String label, long durationMs,
                                         boolean emitHeader) throws Exception {
        emit(context, callback, "$ minipro " + join(args) + "\n");
        emit(context, callback, "Found TL866II+ 04.2.143 (0x28f)\n");
        emit(context, callback, "Device code: DEVCODE1\n");
        emit(context, callback, "Serial code: SERIAL12345678901234\n");
        emit(context, callback, "USB speed: 12Mbps (USB 1.1)\n\n");
        long start = SystemClock.elapsedRealtime();
        int lastPct = -1;
        while (true) {
            checkAborted();
            long elapsed = SystemClock.elapsedRealtime() - start;
            int pct = (int) Math.min(100, (elapsed * 100L) / durationMs);
            if (pct != lastPct) {
                emitProgress(context, callback, label, pct);
                lastPct = pct;
            }
            if (pct >= 100) break;
            Thread.sleep(220);
        }
        if ("Writing".equals(label)) {
            emit(context, callback, "\nAutomatic verify...\n");
            checkAborted();
            Thread.sleep(1200);
            emitProgress(context, callback, "Verifying", 100);
            emit(context, callback, "\nVerification OK\n");
        } else if ("Erasing".equals(label)) {
            emit(context, callback, "\nErase OK\n");
        } else if ("Verifying".equals(label)) {
            emit(context, callback, "\nVerification OK\n");
        }
        emit(context, callback, "Status: OK\n");
    }

    private static void emitProgress(Context context, MiniproExecutor.Callback callback,
                                     String label, int pct) {
        StringBuilder bar = new StringBuilder();
        int blocks = pct / 5;
        for (int i = 0; i < 20; i++) {
            bar.append(i < blocks ? '#' : '.');
        }
        String line = String.format(Locale.US, "\r%s [%s] %3d%%", label, bar, pct);
        callback.onProcessOutput(line);
    }

    private static void emit(Context context, MiniproExecutor.Callback callback, String text) {
        callback.onProcessOutput(text);
    }

    private static boolean contains(String[] args, String value) {
        for (String a : args) {
            if (value.equals(a)) return true;
        }
        return false;
    }

    private static String join(String[] args) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < args.length; i++) {
            if (i > 0) sb.append(' ');
            String a = args[i];
            if (a.contains(" ")) sb.append('"').append(a).append('"');
            else sb.append(a);
        }
        return sb.toString();
    }

    private static void sleepCancelable(long ms) throws InterruptedException {
        checkAborted();
        Thread.sleep(ms);
        checkAborted();
    }

    private static void checkAborted() throws InterruptedException {
        if (aborted || Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("aborted");
        }
    }
}
