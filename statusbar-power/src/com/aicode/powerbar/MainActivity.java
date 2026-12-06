package com.aicode.powerbar;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Locale;

public class MainActivity extends Activity {

    private static final String ACTION_CONFIG = "com.aicode.powerbar.CONFIG";
    private static final String REPO_URL = "https://github.com/easttimezzz-lab/PowViz";

    private static final int BG = 0xFFF5F6F7;
    private static final int CARD = 0xFFFFFFFF;
    private static final int TEXT = 0xFF1A1A1A;
    private static final int TEXT_GRAY = 0xFF999999;
    private static final int LINE = 0xFFF0F0F0;

    private TextView statusText;
    private Switch enableSwitch;
    private CheckBox chargingOnly;
    private SeekBar intervalBar;
    private TextView intervalValue;
    private boolean syncing;
    private boolean resumed;
    private boolean receiverRegistered;

    private BatteryManager battery;
    private int voltageMv = -1;
    private int batteryStatus = -1;
    private int capacity = -1;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            updateStatus();
            handler.postDelayed(this, Prefs.intervalMs(MainActivity.this));
        }
    };

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
            batteryStatus = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            capacity = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        battery = (BatteryManager) getSystemService(BATTERY_SERVICE);
        buildUi();
        syncUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        register(Intent.ACTION_BATTERY_CHANGED, batteryReceiver);
        receiverRegistered = true;
        resumed = true;
        sendConfig();
        syncUi();
        handler.post(poll);
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        handler.removeCallbacks(poll);
        if (receiverRegistered) {
            unregisterReceiver(batteryReceiver);
            receiverRegistered = false;
        }
    }

    private void register(String action, BroadcastReceiver receiver) {
        IntentFilter filter = new IntentFilter(action);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(receiver, filter);
        }
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, dp(24));
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("PowViz");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTextColor(TEXT);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("状态栏功率");
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setTextColor(TEXT_GRAY);
        subtitle.setPadding(0, dp(4), 0, dp(16));
        root.addView(subtitle);

        statusText = new TextView(this);
        statusText.setText("—");
        statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        statusText.setTypeface(Typeface.MONOSPACE);
        statusText.setTextColor(0xFF222222);
        statusText.setPadding(dp(16), dp(16), dp(16), dp(16));
        statusText.setBackground(cardBackground());
        root.addView(statusText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(sectionLabel("设置"));

        LinearLayout settings = new LinearLayout(this);
        settings.setOrientation(LinearLayout.VERTICAL);
        settings.setBackground(cardBackground());

        LinearLayout enableRow = new LinearLayout(this);
        enableRow.setOrientation(LinearLayout.HORIZONTAL);
        enableRow.setGravity(Gravity.CENTER_VERTICAL);
        enableRow.setPadding(dp(16), dp(8), dp(16), dp(8));
        TextView enableLabel = label("在状态栏显示");
        enableRow.addView(enableLabel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        enableSwitch = new Switch(this);
        enableRow.addView(enableSwitch);
        settings.addView(enableRow);

        settings.addView(divider());

        chargingOnly = new CheckBox(this);
        chargingOnly.setText("仅在充电时显示");
        chargingOnly.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        chargingOnly.setTextColor(TEXT);
        chargingOnly.setPadding(dp(12), dp(8), dp(16), dp(8));
        settings.addView(chargingOnly);

        settings.addView(divider());

        LinearLayout intervalRow = new LinearLayout(this);
        intervalRow.setOrientation(LinearLayout.HORIZONTAL);
        intervalRow.setGravity(Gravity.CENTER_VERTICAL);
        intervalRow.setPadding(dp(16), dp(14), dp(16), dp(0));
        intervalRow.addView(label("刷新间隔"), new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        intervalValue = new TextView(this);
        intervalValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        intervalValue.setTextColor(TEXT_GRAY);
        intervalRow.addView(intervalValue);
        settings.addView(intervalRow);

        intervalBar = new SeekBar(this);
        intervalBar.setMax(9);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barParams.setMargins(dp(8), dp(0), dp(8), dp(12));
        settings.addView(intervalBar, barParams);

        root.addView(settings);

        root.addView(sectionLabel("关于"));

        LinearLayout about = new LinearLayout(this);
        about.setOrientation(LinearLayout.VERTICAL);
        about.setBackground(cardBackground());
        about.addView(appInfoRow());
        about.addView(divider());
        about.addView(githubRow());
        root.addView(about);

        TextView footer = new TextView(this);
        footer.setText("首次使用：在 LSPosed 中启用「PowViz」模块（作用域：系统界面），然后重启状态栏。");
        footer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        footer.setTextColor(TEXT_GRAY);
        footer.setLineSpacing(0, 1.3f);
        footer.setPadding(dp(4), dp(16), dp(4), 0);
        root.addView(footer);

        enableSwitch.setOnCheckedChangeListener((b, checked) -> {
            if (syncing) {
                return;
            }
            Prefs.setEnabled(this, checked);
            sendConfig();
        });

        chargingOnly.setOnCheckedChangeListener((b, checked) -> {
            if (!syncing) {
                Prefs.setChargingOnly(this, checked);
                sendConfig();
            }
        });

        intervalBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) {
                    return;
                }
                Prefs.setIntervalMs(MainActivity.this, (progress + 1) * 1000);
                updateIntervalLabel();
                sendConfig();
                restartPoll();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        setContentView(scroll);
    }

    private View appInfoRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_launcher);
        GradientDrawable iconBg = new GradientDrawable();
        iconBg.setColor(CARD);
        iconBg.setCornerRadius(dp(12));
        iconBg.setStroke(dp(1), 0xFFEDEDED);
        icon.setBackground(iconBg);
        icon.setClipToOutline(true);
        icon.setPadding(dp(6), dp(6), dp(6), dp(6));
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(46), dp(46));
        row.addView(icon, iconParams);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, dp(8), 0);

        TextView name = new TextView(this);
        name.setText("PowViz");
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        name.setTextColor(TEXT);
        name.setTypeface(null, Typeface.BOLD);
        texts.addView(name);

        TextView version = new TextView(this);
        version.setText(versionText());
        version.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        version.setTextColor(TEXT_GRAY);
        version.setPadding(0, dp(3), 0, 0);
        texts.addView(version);

        TextView desc = new TextView(this);
        desc.setText("在状态栏显示实时功率");
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        desc.setTextColor(TEXT_GRAY);
        desc.setPadding(0, dp(3), 0, 0);
        texts.addView(desc);

        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(chevron());

        TypedValue ripple = new TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
                && ripple.resourceId != 0) {
            row.setBackgroundResource(ripple.resourceId);
        }
        row.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Throwable ignored) {
            }
        });
        return row;
    }

    private View githubRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        TypedValue ripple = new TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
                && ripple.resourceId != 0) {
            row.setBackgroundResource(ripple.resourceId);
        }

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_github);
        row.addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, dp(8), 0);

        TextView name = new TextView(this);
        name.setText("GitHub 源码");
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        name.setTextColor(TEXT);
        texts.addView(name);

        TextView desc = new TextView(this);
        desc.setText("查看源码与更新，欢迎点个 Star");
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        desc.setTextColor(TEXT_GRAY);
        desc.setPadding(0, dp(3), 0, 0);
        texts.addView(desc);

        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(chevron());

        row.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL)));
            } catch (Throwable ignored) {
            }
        });
        return row;
    }

    private TextView chevron() {
        TextView view = new TextView(this);
        view.setText("›");
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        view.setTextColor(0xFFC8C8C8);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private String versionText() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            long code = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
            return "版本 " + info.versionName + " · " + code;
        } catch (Throwable t) {
            return "版本 1.0.0 · 1";
        }
    }

    private TextView sectionLabel(String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        label.setTextColor(TEXT_GRAY);
        label.setPadding(dp(4), dp(20), 0, dp(8));
        return label;
    }

    private TextView label(String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        label.setTextColor(TEXT);
        return label;
    }

    private View divider() {
        View divider = new View(this);
        divider.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.setMargins(dp(16), 0, dp(16), 0);
        divider.setLayoutParams(lp);
        return divider;
    }

    private GradientDrawable cardBackground() {
        GradientDrawable background = new GradientDrawable();
        background.setColor(CARD);
        background.setCornerRadius(dp(16));
        return background;
    }

    private void syncUi() {
        syncing = true;
        enableSwitch.setChecked(Prefs.enabled(this));
        chargingOnly.setChecked(Prefs.chargingOnly(this));
        intervalBar.setProgress(Math.max(0, Math.min(9, Prefs.intervalMs(this) / 1000 - 1)));
        syncing = false;
        updateIntervalLabel();
        updateStatus();
    }

    private void updateIntervalLabel() {
        intervalValue.setText("每 " + (Prefs.intervalMs(this) / 1000) + " 秒");
    }

    private void restartPoll() {
        handler.removeCallbacks(poll);
        if (resumed) {
            handler.post(poll);
        }
    }

    private void sendConfig() {
        Intent intent = new Intent(ACTION_CONFIG).setPackage("com.android.systemui");
        intent.putExtra("enabled", Prefs.enabled(this));
        intent.putExtra("charging_only", Prefs.chargingOnly(this));
        intent.putExtra("interval_ms", Prefs.intervalMs(this));
        sendBroadcast(intent);
    }

    private void updateStatus() {
        int current = battery == null ? Integer.MIN_VALUE
                : battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        if (voltageMv <= 0 || current == Integer.MIN_VALUE) {
            statusText.setText("—");
        } else {
            double volts = voltageMv / 1000d;
            double amps = current / 1_000_000d;
            String watts = PowerFormat.fromWatts(Math.abs(volts * amps));
            boolean charging = batteryStatus == BatteryManager.BATTERY_STATUS_CHARGING
                    || batteryStatus == BatteryManager.BATTERY_STATUS_FULL;
            statusText.setText(String.format(Locale.US,
                    "电压  %.2f V\n电流  %.2f A\n功率  %s\n状态  %s%s",
                    volts, amps, watts.isEmpty() ? "—" : watts,
                    charging ? "充电中" : "放电",
                    capacity >= 0 ? " · 电量 " + capacity + "%" : ""));
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
