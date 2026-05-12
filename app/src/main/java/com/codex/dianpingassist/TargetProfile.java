package com.codex.dianpingassist;

public enum TargetProfile {
    OWNER(0, "user0 主空间"),
    XSPACE(999, "user999 分身");

    public final int userId;
    public final String label;

    TargetProfile(int userId, String label) {
        this.userId = userId;
        this.label = label;
    }

    public static TargetProfile fromUserId(int userId) {
        return userId == 999 ? XSPACE : OWNER;
    }
}
