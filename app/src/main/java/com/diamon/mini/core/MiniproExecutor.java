package com.diamon.mini.core;

import android.content.Context;
import android.os.PowerManager;
import android.util.Log;

import com.diamon.mini.R;

import java.io.File;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MiniproExecutor {
    private static final String TAG = "MiniproExecutor";

    // JNI: duplica el FD USB sin O_CLOEXEC para que sea heredable por procesos hijos
    private static native int dupFdForChild(int fd);
    // JNI: cierra el FD duplicado tras finalizar minipro
    private static native void closeDupedFd(int fd);

    // Native process control to bypass ProcessBuilder FD closure
    private static native int[] startNativeProcess(String executable, String[] args, int usbFd, String ldLibraryPath, String miniproData, String workingDir);
    private static native int waitForNativeProcess(int pid);
    private static native void terminateNativeProcess(int pid);

    static {
        System.loadLibrary("mini");
    }

    public interface Callback {
        void log(String message);
        void onProcessOutput(String chunk);
        void onProcessStarted();
        void onProcessFinished(int exitCode, String[] args);
    }

    private final Context context;
    private final Callback callback;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private volatile int currentPid = -1;

    public MiniproExecutor(Context context, Callback callback) {
        this.context = context;
        this.callback = callback;
    }

    /**
     * Ejecuta minipro con los argumentos dados.
     * @param args argumentos para minipro (ej: "-p", "TL866II+", "-r", "rom.bin")
     * @param usbFd file descriptor del dispositivo USB, o -1 si no hay USB
     */
    public void executeCommand(String[] args, int usbFd) {
        executeCommand(args, usbFd, null, context.getFilesDir());
    }

    public void executeCommand(String[] args, int usbFd, Runnable beforeStart) {
        executeCommand(args, usbFd, beforeStart, context.getFilesDir());
    }

    /**
     * Executes minipro after running an optional pre-flight action on the same
     * background thread, using the given working directory (the interactive
     * terminal can cd into workspace subfolders).
     */
    public void executeCommand(String[] args, int usbFd, Runnable beforeStart, File requestedWorkingDir) {
        final File workDir = (requestedWorkingDir != null && requestedWorkingDir.isDirectory())
                ? requestedWorkingDir : context.getFilesDir();
        executor.execute(() -> {
            if (beforeStart != null) {
                try {
                    beforeStart.run();
                } catch (Exception e) {
                    Log.e(TAG, "Pre-flight action failed", e);
                    callback.log(context.getString(R.string.str_exception_log, e.getMessage()));
                }
            }
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            PowerManager.WakeLock wakeLock = null;
            if (pm != null) {
                try {
                    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MiniproExecutor:FlashingWakeLock");
                    wakeLock.acquire(15 * 60 * 1000L);
                } catch (Exception ignored) {}
            }
            try {
                File nativeLibDir = new File(context.getApplicationInfo().nativeLibraryDir);
                File filesDir = context.getFilesDir();

                // Resolver ruta de minipro
                File miniproBin = new File(nativeLibDir, "libminipro_bin.so");
                if (!miniproBin.exists()) {
                    miniproBin = new File(filesDir, "usr/bin/minipro");
                }
                if (!miniproBin.exists()) {
                    callback.log(context.getString(R.string.str_minipro_binary_not_found));
                    callback.onProcessFinished(-1, args);
                    return;
                }

                File shareDir = new File(filesDir, "usr/share/minipro");

                // Construir comando
                List<String> command = new ArrayList<>();
                command.add(miniproBin.getAbsolutePath());

                // Asegurar paso de base de datos XML de manera dinámica mediante argumentos
                File infoicXml = new File(shareDir, "infoic.xml");
                File logicicXml = new File(shareDir, "logicic.xml");

                boolean hasInfoic = false;
                boolean hasLogicic = false;
                for (String arg : args) {
                    if ("--infoic".equals(arg)) hasInfoic = true;
                    if ("--logicic".equals(arg)) hasLogicic = true;
                }

                if (!hasInfoic && infoicXml.exists()) {
                    command.add("--infoic");
                    command.add(infoicXml.getAbsolutePath());
                }
                if (!hasLogicic && logicicXml.exists()) {
                    command.add("--logicic");
                    command.add(logicicXml.getAbsolutePath());
                }

                command.addAll(Arrays.asList(args));

                // Construct command line arguments (argv array without the executable itself)
                String[] commandArgs = command.subList(1, command.size()).toArray(new String[0]);

                int inheritableFd = -1;
                int childPid = -1;
                int readFd = -1;
                try {
                    String ldPath = nativeLibDir.getAbsolutePath();
                    File usrLib = new File(filesDir, "usr/lib");
                    if (usrLib.exists()) {
                        ldPath = nativeLibDir.getAbsolutePath() + ":" + usrLib.getAbsolutePath();
                    }

                    String miniproDataPath = shareDir.exists() ? shareDir.getAbsolutePath() : "";

                    // Configurar FD USB para libusb parcheada
                    if (usbFd >= 0) {
                        inheritableFd = dupFdForChild(usbFd);
                    }

                    int fdToPass = inheritableFd >= 0 ? inheritableFd : usbFd;

                    callback.onProcessStarted();

                    // Start process natively to prevent ProcessBuilder from closing the file descriptor
                    int[] processInfo = startNativeProcess(miniproBin.getAbsolutePath(), commandArgs, fdToPass, ldPath, miniproDataPath, workDir.getAbsolutePath());
                    if (processInfo == null || processInfo[0] <= 0) {
                        callback.log(context.getString(R.string.str_error_starting_process));
                        callback.onProcessFinished(-1, args);
                        return;
                    }

                    childPid = processInfo[0];
                    readFd = processInfo[1];
                    currentPid = childPid; // Store current pid to allow aborting

                    // Leer la salida del pipe nativo usando ParcelFileDescriptor en tiempo real
                    try (android.os.ParcelFileDescriptor pfd = android.os.ParcelFileDescriptor.adoptFd(readFd);
                         java.io.FileInputStream fis = new java.io.FileInputStream(pfd.getFileDescriptor());
                         InputStreamReader reader = new InputStreamReader(fis, java.nio.charset.StandardCharsets.UTF_8)) {
                        char[] buffer = new char[512];
                        int read;
                        while ((read = reader.read(buffer)) != -1) {
                            String chunk = new String(buffer, 0, read);
                            callback.onProcessOutput(chunk);
                        }
                    }

                    int exitCode = waitForNativeProcess(childPid);
                    currentPid = -1;

                    callback.onProcessFinished(exitCode, args);
                } finally {
                    if (inheritableFd >= 0) {
                        closeDupedFd(inheritableFd);
                        Log.i(TAG, "FD duplicado " + inheritableFd + " cerrado");
                    }
                }

            } catch (Exception e) {
                Log.e(TAG, "Error ejecutando minipro: " + e.getMessage(), e);
                callback.log(context.getString(R.string.str_exception_log, e.getMessage()));
                callback.onProcessFinished(-1, args);
                currentPid = -1;
            } finally {
                if (wakeLock != null && wakeLock.isHeld()) {
                    try {
                        wakeLock.release();
                    } catch (Exception ignored) {}
                }
            }
        });
    }

    /**
     * Aborta el proceso actual de minipro si está en ejecución.
     */
    public void abort() {
        int pid = currentPid;
        if (pid > 0) {
            try {
                terminateNativeProcess(pid);
                callback.log(context.getString(R.string.str_process_aborted_user));
            } catch (Exception e) {
                callback.log(context.getString(R.string.str_error_stopping_process, e.getMessage()));
            }
            currentPid = -1;
        } else {
            callback.log(context.getString(R.string.str_no_active_process));
        }
    }

    public boolean isRunning() {
        return currentPid > 0;
    }
}
