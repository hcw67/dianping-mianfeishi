package com.codex.dianpingassist;

public final class AutomationSnapshot {
    public final boolean running;
    public final int processed;
    public final int failures;
    public final String stage;
    public final String message;

    public AutomationSnapshot(boolean running, int processed, int failures, String stage, String message) {
        this.running = running;
        this.processed = processed;
        this.failures = failures;
        this.stage = stage;
        this.message = message;
    }

    public static AutomationSnapshot idle() {
        return new AutomationSnapshot(false, 0, 0, "idle", "已停止");
    }
}
