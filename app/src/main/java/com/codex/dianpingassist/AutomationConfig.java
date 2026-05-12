package com.codex.dianpingassist;

public final class AutomationConfig {
    public static final int DEFAULT_MAX_SIGNUPS = 500;
    public static final int DEFAULT_MAX_FAILURES = 5;

    public final TargetProfile targetProfile;
    public final int maxSignups;
    public final int maxConsecutiveFailures;

    public AutomationConfig(TargetProfile targetProfile, int maxSignups, int maxConsecutiveFailures) {
        this.targetProfile = targetProfile;
        this.maxSignups = Math.max(1, maxSignups);
        this.maxConsecutiveFailures = Math.max(1, maxConsecutiveFailures);
    }

    public static AutomationConfig defaults() {
        return new AutomationConfig(TargetProfile.OWNER, DEFAULT_MAX_SIGNUPS, DEFAULT_MAX_FAILURES);
    }
}
