package com.codex.dianpingassist;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;
import java.util.Random;

public final class DianpingAutomationService extends AccessibilityService {
    private static final String TAG = "DpAssist";
    private static final long NORMAL_WAIT_MS = 650;
    private static final long WAITING_PAGE_POLL_MS = 600;
    private static final long START_DELAY_MS = 5000;
    private static final long EVENT_REACTION_MIN_MS = 180;
    private static final long EVENT_REACTION_MAX_MS = 850;
    private static final long NORMAL_WAIT_JITTER_MS = 350;
    private static final long ACTION_COOLDOWN_JITTER_MS = 350;
    private static final int TOP_SAFE_Y = 600;
    private static final int BOTTOM_SAFE_Y = 2200;
    private static final int BOTTOM_RIGHT_AVOID_X = 940;
    private static final int BOTTOM_RIGHT_AVOID_Y = 1900;
    private static final int TAP_JITTER_PX = 7;
    private static final int SWIPE_JITTER_X_PX = 38;
    private static final int SWIPE_JITTER_Y_PX = 95;
    private static final int SWIPE_MIN_DISTANCE_PX = 450;
    private static final int SWIPE_MAX_DISTANCE_PX = 600;

    private static DianpingAutomationService activeService;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final Runnable tickRunnable = () -> {
        tickScheduled = false;
        scheduledTickAtElapsedMs = 0;
        tick();
    };
    private int processed;
    private int failures;
    private long runAfterElapsedMs;
    private boolean selectingFood;
    private boolean tickScheduled;
    private long scheduledTickAtElapsedMs;
    private long ignoreEventTicksUntilElapsedMs;
    private String lastPageFingerprint = "";
    private long lastPageFingerprintAtElapsedMs;
    private String lastTraceMessage = "";
    private long lastTraceAtElapsedMs;

    public static void startActiveServiceRun() {
        DianpingAutomationService service = activeService;
        if (service != null) {
            service.processed = 0;
            service.failures = 0;
            service.runAfterElapsedMs = SystemClock.elapsedRealtime() + START_DELAY_MS;
            service.selectingFood = false;
            service.ignoreEventTicksUntilElapsedMs = 0;
            service.trace("start_run profile=" + AutomationCommandBus.config().targetProfile.label
                    + " max=" + AutomationCommandBus.config().maxSignups
                    + " max_failures=" + AutomationCommandBus.config().maxConsecutiveFailures);
            service.forceScheduleTick(service.nextReactionDelayMs());
        } else {
            Log.w(TAG, "start_run_requested_but_service_not_connected");
        }
    }

    @Override
    protected void onServiceConnected() {
        activeService = this;
        RunLogStore.append(this, "accessibility_connected");
        scheduleTick(500);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (AutomationCommandBus.isRunning()) {
            CharSequence eventPackage = event.getPackageName();
            if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                traceChanged("window_changed package=" + eventPackage
                        + " class=" + event.getClassName());
            }
            long now = SystemClock.elapsedRealtime();
            if (now < ignoreEventTicksUntilElapsedMs) {
                traceChanged("event_tick_ignored_during_action_cooldown");
                return;
            }
            if (DianpingLauncher.DIANPING_PACKAGE.contentEquals(eventPackage)) {
                if (now >= runAfterElapsedMs) {
                    scheduleTick(nextReactionDelayMs());
                } else {
                    forceScheduleTick(nextReactionDelayMs());
                }
                return;
            }
            scheduleTick(200);
        }
    }

    @Override
    public void onInterrupt() {
        AutomationCommandBus.stop("无障碍服务被系统中断");
    }

    @Override
    public boolean onUnbind(Intent intent) {
        activeService = null;
        RunLogStore.append(this, "accessibility_unbound");
        return super.onUnbind(intent);
    }

    private void scheduleTick(long delayMs) {
        long safeDelayMs = Math.max(0, delayMs);
        long targetElapsedMs = SystemClock.elapsedRealtime() + safeDelayMs;
        if (tickScheduled && scheduledTickAtElapsedMs <= targetElapsedMs) {
            return;
        }
        handler.removeCallbacks(tickRunnable);
        tickScheduled = true;
        scheduledTickAtElapsedMs = targetElapsedMs;
        handler.postDelayed(tickRunnable, safeDelayMs);
    }

    private void forceScheduleTick(long delayMs) {
        handler.removeCallbacks(tickRunnable);
        tickScheduled = false;
        scheduledTickAtElapsedMs = 0;
        scheduleTick(delayMs);
    }

    private void tickImmediatelyFromEvent() {
        handler.removeCallbacks(tickRunnable);
        tickScheduled = false;
        scheduledTickAtElapsedMs = 0;
        Log.d(TAG, "tick_immediately_from_dianping_event");
        tick();
    }

    private void tick() {
        try {
            tickOnce();
        } catch (RuntimeException exception) {
            trace("tick_exception " + exception.getClass().getSimpleName() + ": " + exception.getMessage());
            scheduleTick(nextNormalWaitMs());
        }
    }

    private void tickOnce() {
        if (!AutomationCommandBus.isRunning()) {
            return;
        }
        AutomationConfig config = AutomationCommandBus.config();
        long now = SystemClock.elapsedRealtime();
        if (now < runAfterElapsedMs) {
            long remainingSeconds = Math.max(1, (runAfterElapsedMs - now + 999) / 1000);
            traceChanged("waiting_countdown remaining=" + remainingSeconds);
            update("waiting", "请手动进入大众点评免费试页面，" + remainingSeconds + " 秒后开始");
            scheduleTick(Math.min(1000, runAfterElapsedMs - now));
            return;
        }
        if (processed >= config.maxSignups) {
            stopRun("已达到最大报名数 " + config.maxSignups);
            return;
        }
        if (failures >= config.maxConsecutiveFailures) {
            stopRun("连续失败达到 " + config.maxConsecutiveFailures + " 次");
            return;
        }

        AccessibilityNodeInfo root = getRootInActiveWindow();
        String packageName = AccessibilityNodeUtils.packageNameOf(root);
        traceChanged("tick package=" + (packageName.isEmpty() ? "<empty>" : packageName)
                + " processed=" + processed
                + " failures=" + failures);
        if (!isDianping(root)) {
            update("waiting", "等待你切到大众点评免费试页面，当前: "
                    + (packageName.isEmpty() ? "无页面树" : packageName));
            forceScheduleTick(WAITING_PAGE_POLL_MS);
            return;
        }

        if (!isPageStable(root, now)) {
            scheduleTick(randomBetween(280, 650));
            return;
        }

        if (handleSuccess(root)) {
            scheduleTick(nextNormalWaitMs());
            return;
        }
        if (handleConfirm(root)) {
            scheduleTick(nextNormalWaitMs());
            return;
        }
        if (handleIneligible(root)) {
            scheduleTick(nextNormalWaitMs());
            return;
        }
        if (handleSignup(root)) {
            scheduleTick(nextNormalWaitMs());
            return;
        }
        if (handleList(root)) {
            scheduleTick(nextNormalWaitMs());
            return;
        }
        if (handleHome(root)) {
            scheduleTick(nextNormalWaitMs());
            return;
        }
        if (handleDetailWithoutAction(root)) {
            scheduleTick(nextNormalWaitMs());
            return;
        }

        recordFailure("未知页面，尝试返回");
        backWithCooldown();
        scheduleTick(nextNormalWaitMs());
    }

    private boolean handleSuccess(AccessibilityNodeInfo root) {
        AccessibilityNodeInfo viewMore = firstContains(root, "查看更多活动");
        if (contains(root, "报名成功")) {
            if (viewMore == null) {
                recordFailure("成功页缺少查看更多活动");
                return true;
            }
            processed++;
            failures = 0;
            update("success", "报名成功 " + processed + "/" + AutomationCommandBus.config().maxSignups);
            trace("tap_view_more_after_success bounds=" + boundsText(viewMore));
            clickNode(viewMore);
            return true;
        }

        AccessibilityNodeInfo alreadyMore = firstContains(root, "已报名,看看其他活动");
        if (alreadyMore == null) {
            alreadyMore = firstContains(root, "已报名，看看其他活动");
        }
        if (alreadyMore == null) {
            return false;
        }
        processed++;
        failures = 0;
        update("success", "已报名，继续其他活动 " + processed + "/" + AutomationCommandBus.config().maxSignups);
        trace("tap_more_after_already_signed bounds=" + boundsText(alreadyMore));
        clickNode(alreadyMore);
        return true;
    }

    private boolean handleConfirm(AccessibilityNodeInfo root) {
        AccessibilityNodeInfo confirm = firstExact(root, "确认报名");
        if (confirm == null) {
            return false;
        }
        update("confirm", "点击确认报名");
        clickNode(confirm);
        return true;
    }

    private boolean handleSignup(AccessibilityNodeInfo root) {
        AccessibilityNodeInfo signup = firstExact(root, "我要报名");
        if (signup == null) {
            return false;
        }
        update("signup", "点击我要报名");
        clickNode(signup);
        return true;
    }

    private boolean handleIneligible(AccessibilityNodeInfo root) {
        if (!contains(root, "你暂未满足报名要求") && !contains(root, "报名要求")) {
            return false;
        }
        update("skip", "不满足报名要求，跳过当前活动");
        backWithCooldown();
        failures = 0;
        return true;
    }

    private boolean handleList(AccessibilityNodeInfo root) {
        if (selectingFood) {
            AccessibilityNodeInfo food = firstExact(root, "美食");
            if (food != null) {
                selectingFood = false;
                update("filter", "选择美食");
                trace("tap_food_filter bounds=" + boundsText(food));
                clickNode(food);
                return true;
            }
        }

        if (!contains(root, "免费抽")) {
            return false;
        }

        boolean hasFood = contains(root, "美食");
        boolean hasAllCategory = contains(root, "全部分类");
        traceChanged("list_detected has_food=" + hasFood + " has_all_category=" + hasAllCategory);

        AccessibilityNodeInfo draw = nextFreeDraw(root);
        if (draw != null) {
            update("open", "打开免费抽");
            trace("tap_free_draw bounds=" + boundsText(draw));
            clickNode(draw);
            return true;
        }

        if (!hasFood) {
            AccessibilityNodeInfo allCategory = firstExact(root, "全部分类");
            if (allCategory != null) {
                selectingFood = true;
                update("filter", "打开全部分类");
                trace("tap_all_category bounds=" + boundsText(allCategory));
                clickNode(allCategory);
                return true;
            }
        }

        update("scroll", "当前屏没有安全的免费抽，继续下拉");
        traceChanged("swipe_list_no_safe_free_draw");
        swipeList();
        return true;
    }

    private boolean handleHome(AccessibilityNodeInfo root) {
        if (SystemClock.elapsedRealtime() >= 0) {
            update("home", "home_no_free_draw_scroll_only");
            swipeList();
            return true;
        }
        AccessibilityNodeInfo entry = firstContains(root, "免费试");
        if (entry == null) {
            entry = firstContains(root, "霸王餐");
        }
        if (entry == null) {
            entry = firstContains(root, "今日40万个名额");
        }
        if (entry != null) {
            update("home", "进入免费试");
            clickNode(entry);
            return true;
        }
        AccessibilityNodeInfo home = firstExact(root, "首页");
        if (home != null) {
            update("home", "回到首页");
            clickNode(home);
            return true;
        }
        update("home", "尝试固定入口进入免费试");
        tap(900, 1000);
        return true;
    }

    private boolean handleDetailWithoutAction(AccessibilityNodeInfo root) {
        if (!contains(root, "免费试活动详情")) {
            return false;
        }
        recordFailure("详情页缺少可继续按钮");
        backWithCooldown();
        return true;
    }

    private AccessibilityNodeInfo nextFreeDraw(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> nodes = AccessibilityNodeUtils.sortedByTop(
                AccessibilityNodeUtils.findByTextExact(root, "免费抽")
        );
        for (AccessibilityNodeInfo node : nodes) {
            Rect bounds = AccessibilityNodeUtils.bounds(node);
            if (isBottomRightRisk(bounds)) {
                trace("skip_free_draw_bottom_right_risk bounds=" + bounds.toShortString());
                continue;
            }
            int centerY = bounds.centerY();
            if (centerY >= TOP_SAFE_Y && centerY <= BOTTOM_SAFE_Y) {
                return node;
            }
        }
        return null;
    }

    private boolean isBottomRightRisk(Rect bounds) {
        return bounds.centerX() >= BOTTOM_RIGHT_AVOID_X && bounds.centerY() >= BOTTOM_RIGHT_AVOID_Y;
    }

    private boolean isDianping(AccessibilityNodeInfo root) {
        return DianpingLauncher.DIANPING_PACKAGE.equals(AccessibilityNodeUtils.packageNameOf(root));
    }

    private boolean isPageStable(AccessibilityNodeInfo root, long now) {
        String fingerprint = pageFingerprint(root);
        if (!fingerprint.equals(lastPageFingerprint)) {
            lastPageFingerprint = fingerprint;
            lastPageFingerprintAtElapsedMs = now;
            traceChanged("page_changed_wait_stable fingerprint=" + fingerprint);
            return false;
        }
        return now - lastPageFingerprintAtElapsedMs >= 320;
    }

    private String pageFingerprint(AccessibilityNodeInfo root) {
        return AccessibilityNodeUtils.packageNameOf(root)
                + "|draw=" + contains(root, "免费抽")
                + "|signup=" + contains(root, "我要报名")
                + "|confirm=" + contains(root, "确认报名")
                + "|success=" + contains(root, "报名成功")
                + "|home=" + contains(root, "首页");
    }

    private boolean contains(AccessibilityNodeInfo root, String text) {
        return AccessibilityNodeUtils.containsText(root, text);
    }

    private AccessibilityNodeInfo firstExact(AccessibilityNodeInfo root, String text) {
        return AccessibilityNodeUtils.firstByTextExact(root, text);
    }

    private AccessibilityNodeInfo firstContains(AccessibilityNodeInfo root, String text) {
        return AccessibilityNodeUtils.firstByTextContains(root, text);
    }

    private void clickNode(AccessibilityNodeInfo node) {
        Rect nodeBounds = AccessibilityNodeUtils.bounds(node);
        if (!nodeBounds.isEmpty()) {
            trace("click_node gesture_target bounds=" + nodeBounds.toShortString());
            tap(nodeBounds.centerX(), nodeBounds.centerY());
            return;
        }
        AccessibilityNodeInfo clickable = AccessibilityNodeUtils.clickableNode(node);
        if (clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            trace("click_node action_click bounds=" + boundsText(clickable));
            return;
        }
        Rect bounds = AccessibilityNodeUtils.bounds(clickable);
        trace("click_node fallback_tap bounds=" + bounds);
        tap(bounds.centerX(), bounds.centerY());
    }

    private void tap(int x, int y) {
        int targetX = jitter(x, TAP_JITTER_PX);
        int targetY = jitter(y, TAP_JITTER_PX);
        int startX = jitter(targetX, 3);
        int startY = jitter(targetY, 3);
        int durationMs = randomBetween(90, 175);
        long startDelayMs = randomBetween(35, 140);
        trace("gesture_tap x=" + targetX + " y=" + targetY + " duration=" + durationMs);
        markActionCooldown(nextActionCooldownMs());
        Path path = new Path();
        path.moveTo(startX, startY);
        path.lineTo(targetX, targetY);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, startDelayMs, durationMs))
                .build();
        dispatchGesture(gesture, null, null);
    }

    private void swipeList() {
        int x = jitter(600, SWIPE_JITTER_X_PX);
        int startY = jitter(1600, SWIPE_JITTER_Y_PX);
        int distance = randomBetween(SWIPE_MIN_DISTANCE_PX, SWIPE_MAX_DISTANCE_PX);
        int endY = Math.max(TOP_SAFE_Y, startY - distance + randomBetween(-45, 45));
        int controlX = jitter(x, SWIPE_JITTER_X_PX);
        int controlY = (startY + endY) / 2 + randomBetween(-70, 70);
        int durationMs = randomBetween(520, 900);
        long startDelayMs = randomBetween(40, 100);
        trace("gesture_swipe_list from=(" + x + "," + startY + ") to=(" + x + "," + endY
                + ") duration=" + durationMs);
        markActionCooldown(nextActionCooldownMs());
        Path path = new Path();
        path.moveTo(x, startY);
        path.quadTo(controlX, controlY, x, endY);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, startDelayMs, durationMs))
                .build();
        dispatchGesture(gesture, null, null);
    }

    private void backWithCooldown() {
        markActionCooldown(nextActionCooldownMs());
        performGlobalAction(GLOBAL_ACTION_BACK);
    }

    private void markActionCooldown(long millis) {
        ignoreEventTicksUntilElapsedMs = SystemClock.elapsedRealtime() + millis;
    }

    private long nextReactionDelayMs() {
        return randomBetween((int) EVENT_REACTION_MIN_MS, (int) EVENT_REACTION_MAX_MS);
    }

    private long nextNormalWaitMs() {
        return NORMAL_WAIT_MS + randomBetween(0, (int) NORMAL_WAIT_JITTER_MS);
    }

    private long nextActionCooldownMs() {
        return NORMAL_WAIT_MS + randomBetween(0, (int) ACTION_COOLDOWN_JITTER_MS);
    }

    private int jitter(int value, int radius) {
        return value + randomBetween(-radius, radius);
    }

    private int randomBetween(int minInclusive, int maxInclusive) {
        if (maxInclusive <= minInclusive) {
            return minInclusive;
        }
        return minInclusive + random.nextInt(maxInclusive - minInclusive + 1);
    }

    private void recordFailure(String message) {
        failures++;
        update("failure", message + "，连续失败 " + failures);
        RunLogStore.append(this, message);
    }

    private void update(String stage, String message) {
        AutomationCommandBus.update(processed, failures, stage, message);
    }

    private void trace(String message) {
        Log.d(TAG, message);
        RunLogStore.append(this, message);
    }

    private void traceChanged(String message) {
        long now = SystemClock.elapsedRealtime();
        if (!message.equals(lastTraceMessage) || now - lastTraceAtElapsedMs > 5000) {
            lastTraceMessage = message;
            lastTraceAtElapsedMs = now;
            trace(message);
        }
    }

    private String boundsText(AccessibilityNodeInfo node) {
        return AccessibilityNodeUtils.bounds(node).toShortString();
    }

    private void stopRun(String reason) {
        AutomationCommandBus.stop(reason);
        stopService(new Intent(this, ForegroundStatusService.class));
        RunLogStore.append(this, reason);
    }
}
