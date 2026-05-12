package com.codex.dianpingassist;

import java.util.concurrent.atomic.AtomicReference;

public final class AutomationCommandBus {
    private static final AtomicReference<AutomationSnapshot> SNAPSHOT =
            new AtomicReference<>(AutomationSnapshot.idle());

    private static volatile AutomationConfig config = AutomationConfig.defaults();
    private static volatile boolean running;
    private static volatile boolean stopRequested;

    private AutomationCommandBus() {
    }

    public static synchronized void start(AutomationConfig nextConfig) {
        config = nextConfig;
        running = true;
        stopRequested = false;
        update(0, 0, "starting", "正在打开大众点评，5 秒后开始识别当前页面");
    }

    public static synchronized void stop(String reason) {
        running = false;
        stopRequested = true;
        AutomationSnapshot old = SNAPSHOT.get();
        SNAPSHOT.set(new AutomationSnapshot(false, old.processed, old.failures, "stopped", reason));
    }

    public static boolean isRunning() {
        return running && !stopRequested;
    }

    public static AutomationConfig config() {
        return config;
    }

    public static AutomationSnapshot snapshot() {
        return SNAPSHOT.get();
    }

    public static void update(int processed, int failures, String stage, String message) {
        SNAPSHOT.set(new AutomationSnapshot(isRunning(), processed, failures, stage, message));
    }
}
