package com.diamon.mini.core;

import android.content.Context;

import java.io.File;

/** Production stub: chip emulation is never compiled into release builds. */
public final class ChipEmulation {
    private ChipEmulation() {
    }

    public static boolean isEnabled() {
        return false;
    }

    public static boolean execute(Context context, String[] args, File workDir,
                                  Runnable beforeStart, MiniproExecutor.Callback callback) {
        return false;
    }

    public static void abort() {
    }
}
