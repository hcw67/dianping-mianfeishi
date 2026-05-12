package com.codex.dianpingassist;

import android.content.Context;
import android.content.SharedPreferences;

public final class RunLogStore {
    private static final String PREFS = "run_log";
    private static final String KEY_LAST_LOG = "last_log";

    private RunLogStore() {
    }

    public static void append(Context context, String message) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String old = prefs.getString(KEY_LAST_LOG, "");
        String line = System.currentTimeMillis() + " " + message;
        String next = old.isEmpty() ? line : old + "\n" + line;
        if (next.length() > 12000) {
            next = next.substring(next.length() - 12000);
        }
        prefs.edit().putString(KEY_LAST_LOG, next).apply();
    }

    public static String read(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LAST_LOG, "");
    }
}
