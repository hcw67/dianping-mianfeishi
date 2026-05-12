package com.codex.dianpingassist;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.os.Bundle;
import android.os.UserHandle;

import java.lang.reflect.Method;
import java.util.List;

public final class DianpingLauncher {
    public static final String DIANPING_PACKAGE = "com.dianping.v1";

    private DianpingLauncher() {
    }

    public static boolean launch(Context context, TargetProfile targetProfile) {
        if (launchProfile(context, targetProfile.userId)) {
            return true;
        }
        return targetProfile == TargetProfile.OWNER && launchOwner(context);
    }

    private static boolean launchOwner(Context context) {
        Intent intent = context.getPackageManager().getLaunchIntentForPackage(DIANPING_PACKAGE);
        if (intent == null) {
            return false;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        return true;
    }

    private static boolean launchProfile(Context context, int targetUserId) {
        LauncherApps launcherApps = (LauncherApps) context.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        if (launcherApps == null) {
            return false;
        }
        for (UserHandle profile : launcherApps.getProfiles()) {
            if (userId(profile) != targetUserId) {
                continue;
            }
            List<LauncherActivityInfo> activities = launcherApps.getActivityList(DIANPING_PACKAGE, profile);
            if (activities.isEmpty()) {
                return false;
            }
            ComponentName componentName = activities.get(0).getComponentName();
            launcherApps.startMainActivity(componentName, profile, null, Bundle.EMPTY);
            return true;
        }
        return false;
    }

    private static int userId(UserHandle userHandle) {
        try {
            Method method = UserHandle.class.getDeclaredMethod("getIdentifier");
            method.setAccessible(true);
            Object value = method.invoke(userHandle);
            return value instanceof Integer ? (Integer) value : -1;
        } catch (Exception ignored) {
            return -1;
        }
    }
}
