package com.codex.dianpingassist;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView statusText;
    private TextView logText;
    private RadioGroup profileGroup;
    private EditText maxSignupsInput;
    private EditText maxFailuresInput;
    private Button startButton;
    private Button stopButton;

    private final Runnable refreshRunnable = new Runnable() {
        @Override
        public void run() {
            refreshStatus();
            handler.postDelayed(this, 700);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildLayout();
        startButton.setOnClickListener(view -> startAutomation());
        stopButton.setOnClickListener(view -> stopAutomation("手动停止"));
        handler.post(refreshRunnable);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(refreshRunnable);
        super.onDestroy();
    }

    private void buildLayout() {
        ScrollView scrollView = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(40, 44, 40, 44);
        scrollView.addView(root);

        TextView title = text("点评报名助手", 24, true);
        root.addView(title);

        statusText = text("已停止", 16, false);
        statusText.setPadding(0, 28, 0, 28);
        root.addView(statusText);

        profileGroup = new RadioGroup(this);
        profileGroup.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton owner = new RadioButton(this);
        owner.setText(TargetProfile.OWNER.label);
        owner.setId(TargetProfile.OWNER.userId + 1000);
        owner.setChecked(true);
        RadioButton xspace = new RadioButton(this);
        xspace.setText(TargetProfile.XSPACE.label);
        xspace.setId(TargetProfile.XSPACE.userId + 1000);
        profileGroup.addView(owner);
        profileGroup.addView(xspace);
        root.addView(profileGroup);

        maxSignupsInput = numberInput(String.valueOf(AutomationConfig.DEFAULT_MAX_SIGNUPS));
        root.addView(label("最大报名数"));
        root.addView(maxSignupsInput);

        maxFailuresInput = numberInput(String.valueOf(AutomationConfig.DEFAULT_MAX_FAILURES));
        root.addView(label("连续失败停止阈值"));
        root.addView(maxFailuresInput);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(0, 32, 0, 24);

        startButton = new Button(this);
        startButton.setText("开始");
        stopButton = new Button(this);
        stopButton.setText("停止");
        Button settingsButton = new Button(this);
        settingsButton.setText("无障碍设置");
        settingsButton.setOnClickListener(view -> openAccessibilitySettings());

        actions.addView(startButton, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        actions.addView(stopButton, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        root.addView(actions);
        root.addView(settingsButton);

        logText = text("", 13, false);
        logText.setPadding(0, 28, 0, 0);
        root.addView(logText);

        setContentView(scrollView);
    }

    private TextView text(String value, int sp, boolean bold) {
        TextView textView = new TextView(this);
        textView.setText(value);
        textView.setTextSize(sp);
        if (bold) {
            textView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        }
        return textView;
    }

    private TextView label(String value) {
        TextView textView = text(value, 14, true);
        textView.setPadding(0, 18, 0, 6);
        return textView;
    }

    private EditText numberInput(String value) {
        EditText editText = new EditText(this);
        editText.setInputType(InputType.TYPE_CLASS_NUMBER);
        editText.setText(value);
        editText.setSingleLine(true);
        return editText;
    }

    private void startAutomation() {
        requestNotificationPermissionIfNeeded();
        if (!isAccessibilityEnabled()) {
            statusText.setText("请先开启无障碍服务");
            openAccessibilitySettings();
            return;
        }

        TargetProfile targetProfile = selectedProfile();
        int maxSignups = parseOrDefault(maxSignupsInput, AutomationConfig.DEFAULT_MAX_SIGNUPS);
        int maxFailures = parseOrDefault(maxFailuresInput, AutomationConfig.DEFAULT_MAX_FAILURES);
        RunLogStore.append(this, "start_button profile=" + targetProfile.label
                + " max=" + maxSignups
                + " max_failures=" + maxFailures);
        AutomationCommandBus.start(new AutomationConfig(targetProfile, maxSignups, maxFailures));
        startService(new Intent(this, ForegroundStatusService.class));
        DianpingAutomationService.startActiveServiceRun();
        if (DianpingLauncher.launch(this, targetProfile)) {
            RunLogStore.append(this, "launch_dianping profile=" + targetProfile.label);
            statusText.setText("已开始，正在打开大众点评，5 秒后开始识别当前页面");
        } else {
            RunLogStore.append(this, "launch_dianping_failed profile=" + targetProfile.label);
            statusText.setText("已开始，但自动打开大众点评失败，请手动切到免费试页面");
        }
        refreshStatus();
    }

    private void stopAutomation(String reason) {
        AutomationCommandBus.stop(reason);
        stopService(new Intent(this, ForegroundStatusService.class));
        refreshStatus();
    }

    private TargetProfile selectedProfile() {
        int checkedId = profileGroup.getCheckedRadioButtonId();
        return TargetProfile.fromUserId(checkedId - 1000);
    }

    private int parseOrDefault(EditText input, int fallback) {
        try {
            return Integer.parseInt(input.getText().toString());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private void refreshStatus() {
        AutomationSnapshot snapshot = AutomationCommandBus.snapshot();
        statusText.setText(
                "状态: " + snapshot.message
                        + "\n阶段: " + snapshot.stage
                        + "\n成功: " + snapshot.processed
                        + "\n连续失败: " + snapshot.failures
        );
        String log = RunLogStore.read(this);
        logText.setText(log.isEmpty() ? "暂无日志" : log);
    }

    private boolean isAccessibilityEnabled() {
        ComponentName expected = new ComponentName(this, DianpingAutomationService.class);
        String enabled = Settings.Secure.getString(
                getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        );
        return enabled != null && enabled.toLowerCase().contains(expected.flattenToString().toLowerCase());
    }

    private void openAccessibilitySettings() {
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < 33) {
            return;
        }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2001);
        }
    }

    @SuppressWarnings("unused")
    private void openAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + getPackageName()));
        startActivity(intent);
    }
}
