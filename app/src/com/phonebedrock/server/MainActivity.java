package com.phonebedrock.server;

import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicInteger;

public class MainActivity extends android.app.Activity {
    private static final String CONTROL = "/data/data/com.termux/files/home/minecraft-bedrock-phone/runtime/control.sh";
    private static final String WORKDIR = "/data/data/com.termux/files/home/minecraft-bedrock-phone/runtime";
    private static final AtomicInteger REQUESTS = new AtomicInteger(1200);
    private static WeakReference<MainActivity> current = new WeakReference<>(null);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView stateText, detailText, addressText, playersText, versionText, logText, dot;
    private Button powerButton, setupButton, settingsButton;
    private boolean running, busy, installed, polling, active;
    private JSONObject config;
    private String state = "not_installed";

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (!active) return;
            if (!polling && (!busy || state.equals("installing"))) runCommand("status", new String[]{"status"});
            handler.postDelayed(this, state.equals("installing") ? 1800 : 3500);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        current = new WeakReference<>(this);
        buildUi();
        handler.postDelayed(poll, 250);
    }

    @Override protected void onStart() {
        super.onStart();
        active = true;
        current = new WeakReference<>(this);
        handler.removeCallbacks(poll);
        handler.postDelayed(() -> runCommand("status", new String[]{"status"}), 200);
        handler.postDelayed(poll, 3600);
    }

    @Override protected void onStop() {
        active = false;
        polling = false;
        handler.removeCallbacks(poll);
        super.onStop();
    }

    @Override protected void onDestroy() {
        active = false;
        handler.removeCallbacksAndMessages(null);
        MainActivity activity = current.get();
        if (activity == this) current.clear();
        super.onDestroy();
    }

    public static void deliverResult(String action, String stdout, String stderr, String error, int exitCode) {
        MainActivity activity = current.get();
        if (activity != null) activity.handler.post(() -> activity.onCommandResult(action, stdout, stderr, error, exitCode));
    }

    private void buildUi() {
        int pad = dp(20);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(244, 241, 232));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(18), pad, dp(28));
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("方块服", 28, Color.rgb(24, 59, 37), true);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        settingsButton = button("设置", Color.TRANSPARENT, Color.rgb(24, 59, 37));
        settingsButton.setOnClickListener(v -> showSettings());
        titleRow.addView(settingsButton, new LinearLayout.LayoutParams(dp(76), dp(44)));
        root.addView(titleRow);

        TextView subtitle = text("这台手机就是你的基岩版服务器", 14, Color.rgb(75, 93, 78), false);
        subtitle.setPadding(0, dp(2), 0, dp(18));
        root.addView(subtitle);

        LinearLayout card = verticalCard(Color.WHITE, 22);
        card.setPadding(dp(22), dp(22), dp(22), dp(22));
        LinearLayout stateRow = new LinearLayout(this);
        stateRow.setGravity(Gravity.CENTER_VERTICAL);
        dot = text("●", 20, Color.rgb(130, 139, 131), false);
        stateRow.addView(dot);
        stateText = text("正在检查…", 21, Color.rgb(24, 35, 26), true);
        stateText.setPadding(dp(9), 0, 0, 0);
        stateRow.addView(stateText, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(stateRow);
        detailText = text("正在连接 Termux 运行层", 14, Color.rgb(92, 103, 94), false);
        detailText.setPadding(0, dp(7), 0, dp(20));
        card.addView(detailText);
        powerButton = button("打开服务器", Color.rgb(58, 139, 70), Color.WHITE);
        powerButton.setTextSize(18);
        powerButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        powerButton.setOnClickListener(v -> togglePower());
        card.addView(powerButton, new LinearLayout.LayoutParams(-1, dp(58)));
        setupButton = button("初始化服务端", Color.rgb(24, 59, 37), Color.WHITE);
        setupButton.setTextSize(17);
        setupButton.setVisibility(View.GONE);
        setupButton.setOnClickListener(v -> confirmInstall());
        LinearLayout.LayoutParams setupParams = new LinearLayout.LayoutParams(-1, dp(56));
        setupParams.topMargin = dp(10);
        card.addView(setupButton, setupParams);
        root.addView(card, new LinearLayout.LayoutParams(-1, -2));

        TextView infoTitle = text("连接信息", 16, Color.rgb(52, 70, 55), true);
        infoTitle.setPadding(0, dp(22), 0, dp(9));
        root.addView(infoTitle);
        LinearLayout info = verticalCard(Color.rgb(232, 237, 225), 18);
        info.setPadding(dp(18), dp(15), dp(18), dp(15));
        addressText = addInfoRow(info, "地址", "等待网络");
        playersText = addInfoRow(info, "玩家", "0 / 6");
        versionText = addInfoRow(info, "版本", "—");
        root.addView(info);

        TextView logTitle = text("实时日志", 16, Color.rgb(52, 70, 55), true);
        logTitle.setPadding(0, dp(22), 0, dp(9));
        root.addView(logTitle);
        logText = text("服务器日志会显示在这里。", 12, Color.rgb(211, 225, 212), false);
        logText.setTypeface(Typeface.MONOSPACE);
        logText.setTextIsSelectable(true);
        logText.setPadding(dp(15), dp(14), dp(15), dp(14));
        logText.setGravity(Gravity.BOTTOM);
        logText.setBackground(roundRect(Color.rgb(25, 38, 27), 15));
        root.addView(logText, new LinearLayout.LayoutParams(-1, dp(190)));

        TextView foot = text("同一 Wi‑Fi 或手机热点下，朋友在“服务器”中填写上方地址和端口即可加入。", 12, Color.rgb(98, 106, 98), false);
        foot.setPadding(dp(2), dp(14), dp(2), 0);
        root.addView(foot);
        setContentView(scroll);
    }

    private TextView addInfoRow(LinearLayout parent, String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView left = text(label, 14, Color.rgb(84, 99, 86), false);
        TextView right = text(value, 14, Color.rgb(29, 49, 32), true);
        right.setGravity(Gravity.END);
        row.addView(left, new LinearLayout.LayoutParams(dp(70), dp(34)));
        row.addView(right, new LinearLayout.LayoutParams(0, dp(34), 1));
        parent.addView(row);
        return right;
    }

    private void togglePower() {
        if (!installed) { confirmInstall(); return; }
        busy = true;
        updateControls();
        runCommand(running ? "stop" : "start", new String[]{running ? "stop" : "start"});
    }

    private void confirmInstall() {
        new AlertDialog.Builder(this)
            .setTitle("初始化基岩版服务端")
            .setMessage("将下载 Debian、Box64 和微软官方基岩版服务端，约需 1–2 GB 空间和 5–15 分钟。只需执行一次。\n\n请连接稳定 Wi‑Fi，并保持 Termux 不受省电限制。")
            .setNegativeButton("取消", null)
            .setPositiveButton("开始初始化", (d, w) -> {
                busy = true;
                runCommand("install", new String[]{"install"});
                updateControls();
            }).show();
    }

    private void showSettings() {
        if (config == null) { toast("设置仍在读取，请稍候"); return; }
        if (running) { toast("请先关闭服务器再修改设置"); return; }
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(22), dp(4), dp(22), 0);
        EditText name = field(form, "服务器名称", config.optString("serverName", "手机基岩服务器"), false);
        EditText max = field(form, "最大人数（1–30）", String.valueOf(config.optInt("maxPlayers", 6)), true);
        EditText view = field(form, "视距（4–32）", String.valueOf(config.optInt("viewDistance", 8)), true);
        EditText tick = field(form, "模拟距离（4–12）", String.valueOf(config.optInt("tickDistance", 4)), true);
        EditText port = field(form, "UDP 端口", String.valueOf(config.optInt("port", 19132)), true);
        Spinner mode = spinner(form, "游戏模式", new String[]{"生存", "创造", "冒险"}, new String[]{"survival", "creative", "adventure"}, config.optString("gameMode", "survival"));
        Spinner difficulty = spinner(form, "难度", new String[]{"和平", "简单", "普通", "困难"}, new String[]{"peaceful", "easy", "normal", "hard"}, config.optString("difficulty", "normal"));
        CheckBox cheats = new CheckBox(this);
        cheats.setText("允许作弊");
        cheats.setChecked(config.optBoolean("allowCheats", false));
        form.addView(cheats);
        ScrollView wrap = new ScrollView(this);
        wrap.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("服务器设置").setView(wrap)
            .setNegativeButton("取消", null).setPositiveButton("保存", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String[] modes = {"survival", "creative", "adventure"};
            String[] difficulties = {"peaceful", "easy", "normal", "hard"};
            String[] args = {"configure", name.getText().toString(), max.getText().toString(), view.getText().toString(), tick.getText().toString(), port.getText().toString(), modes[mode.getSelectedItemPosition()], difficulties[difficulty.getSelectedItemPosition()], String.valueOf(cheats.isChecked())};
            busy = true;
            runCommand("configure", args);
            dialog.dismiss();
        }));
        dialog.show();
    }

    private EditText field(LinearLayout parent, String hint, String value, boolean number) {
        TextView label = text(hint, 12, Color.DKGRAY, false);
        label.setPadding(0, dp(8), 0, 0);
        parent.addView(label);
        EditText edit = new EditText(this);
        edit.setText(value);
        edit.setSingleLine(true);
        edit.setSelectAllOnFocus(true);
        if (number) edit.setInputType(InputType.TYPE_CLASS_NUMBER);
        parent.addView(edit, new LinearLayout.LayoutParams(-1, dp(48)));
        return edit;
    }

    private Spinner spinner(LinearLayout parent, String label, String[] labels, String[] values, String selected) {
        TextView title = text(label, 12, Color.DKGRAY, false);
        title.setPadding(0, dp(10), 0, 0);
        parent.addView(title);
        Spinner spinner = new Spinner(this);
        spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
        int index = 0;
        for (int i = 0; i < values.length; i++) if (values[i].equals(selected)) index = i;
        spinner.setSelection(index);
        parent.addView(spinner, new LinearLayout.LayoutParams(-1, dp(48)));
        return spinner;
    }

    private void runCommand(String action, String[] arguments) {
        if ("status".equals(action)) polling = true;
        if (!isTermuxInstalled()) {
            polling = false; busy = false;
            showTermuxMissing();
            return;
        }
        int id = REQUESTS.incrementAndGet();
        Intent resultIntent = new Intent(this, PluginResultsService.class);
        resultIntent.putExtra("bedrock_action", action);
        int flags = PendingIntent.FLAG_ONE_SHOT;
        if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
        PendingIntent pending = PendingIntent.getService(this, id, resultIntent, flags);
        Intent command = new Intent();
        command.setClassName("com.termux", "com.termux.app.RunCommandService");
        command.setAction("com.termux.RUN_COMMAND");
        command.putExtra("com.termux.RUN_COMMAND_PATH", CONTROL);
        command.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arguments);
        command.putExtra("com.termux.RUN_COMMAND_WORKDIR", WORKDIR);
        command.putExtra("com.termux.RUN_COMMAND_BACKGROUND", true);
        command.putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", pending);
        command.putExtra("com.termux.RUN_COMMAND_COMMAND_LABEL", "方块服 · " + action);
        try {
            startService(command);
        } catch (SecurityException error) {
            polling = false; busy = false;
            showPermissionHelp();
        } catch (Exception error) {
            polling = false; busy = false;
            toast("无法调用 Termux：" + error.getMessage());
        }
    }

    private void onCommandResult(String action, String stdout, String stderr, String error, int exitCode) {
        if ("status".equals(action)) polling = false;
        if (!error.isEmpty()) {
            busy = false;
            if (!"status".equals(action)) toast(error);
            return;
        }
        String body = stdout == null ? "" : stdout.trim();
        try {
            JSONObject result = new JSONObject(body);
            if (!result.optBoolean("ok", false)) {
                busy = false;
                toast(result.optString("error", stderr.isEmpty() ? "操作失败" : stderr));
            } else if ("status".equals(action)) {
                applyStatus(result);
            } else {
                toast(result.optString("message", "操作已提交"));
                handler.postDelayed(() -> runCommand("status", new String[]{"status"}), action.equals("stop") ? 500 : 900);
            }
        } catch (Exception parseError) {
            busy = false;
            if (!body.isEmpty() || !stderr.isEmpty()) toast("Termux 返回异常：" + (stderr.isEmpty() ? body : stderr));
        }
    }

    private void applyStatus(JSONObject result) {
        state = result.optString("state", "not_installed");
        running = state.equals("running");
        installed = !state.equals("not_installed") && !state.equals("installing");
        busy = state.equals("installing");
        config = result.optJSONObject("config");
        int players = result.optInt("players", 0);
        int max = result.optInt("maxPlayers", 0);
        playersText.setText(players + " / " + max);
        String version = result.optString("version", "");
        versionText.setText(version.isEmpty() ? "—" : version);
        JSONArray addresses = result.optJSONArray("addresses");
        String address = "无局域网地址";
        if (addresses != null && addresses.length() > 0) address = addresses.optString(addresses.length() - 1) + ":" + result.optInt("port", 19132);
        addressText.setText(address);
        String log = result.optString("log", "").trim();
        logText.setText(log.isEmpty() ? "服务器日志会显示在这里。" : log);
        updateControls();
    }

    private void updateControls() {
        setupButton.setVisibility(state.equals("not_installed") || state.equals("error") ? View.VISIBLE : View.GONE);
        settingsButton.setEnabled(!running && !busy);
        if (state.equals("running")) {
            dot.setTextColor(Color.rgb(61, 160, 75)); stateText.setText("服务器运行中");
            detailText.setText("世界已载入，可从基岩版客户端加入");
            powerButton.setText("关闭并保存"); powerButton.setEnabled(true);
            powerButton.setBackground(roundRect(Color.rgb(174, 61, 50), 16));
        } else if (state.equals("installing")) {
            dot.setTextColor(Color.rgb(225, 151, 40)); stateText.setText("正在初始化");
            detailText.setText("正在下载和配置，进度见下方日志");
            powerButton.setText("请稍候…"); powerButton.setEnabled(false);
        } else if (state.equals("error")) {
            dot.setTextColor(Color.rgb(190, 62, 50)); stateText.setText("需要处理");
            detailText.setText("初始化或运行出错，请查看日志后重试");
            powerButton.setText("打开服务器"); powerButton.setEnabled(false);
            setupButton.setText("重新初始化");
        } else if (state.equals("not_installed")) {
            dot.setTextColor(Color.rgb(126, 134, 127)); stateText.setText("尚未初始化");
            detailText.setText("先准备一次运行环境，之后即可随开随关");
            powerButton.setText("打开服务器"); powerButton.setEnabled(false);
        } else {
            dot.setTextColor(Color.rgb(126, 134, 127)); stateText.setText("服务器已关闭");
            detailText.setText("世界已安全保存，不占用运行资源");
            powerButton.setText("打开服务器"); powerButton.setEnabled(!busy);
            powerButton.setBackground(roundRect(Color.rgb(58, 139, 70), 16));
        }
    }

    private boolean isTermuxInstalled() {
        try { getPackageManager().getPackageInfo("com.termux", 0); return true; }
        catch (PackageManager.NameNotFoundException e) { return false; }
    }

    private void showTermuxMissing() {
        new AlertDialog.Builder(this).setTitle("需要 Termux")
            .setMessage("服务端运行层位于 Termux。请安装 Termux 0.118 或更新版本，然后执行项目里的 setup.sh。")
            .setPositiveButton("知道了", null).show();
    }

    private void showPermissionHelp() {
        new AlertDialog.Builder(this).setTitle("需要运行命令权限")
            .setMessage("请在系统设置 → 应用 → 方块服 → 权限 → 其他权限中，允许“在 Termux 环境中运行命令”。\n\n还需先在 Termux 执行项目中的 setup.sh。")
            .setNegativeButton("取消", null)
            .setPositiveButton("打开应用设置", (d, w) -> {
                try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
                catch (ActivityNotFoundException ignored) {}
            }).show();
    }

    private LinearLayout verticalCard(int color, int radius) {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setBackground(roundRect(color, radius));
        return view;
    }

    private Button button(String label, int background, int foreground) {
        Button button = new Button(this);
        button.setText(label); button.setTextColor(foreground); button.setAllCaps(false);
        button.setBackground(roundRect(background, 14)); button.setStateListAnimator(null);
        return button;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value); text.setTextSize(size); text.setTextColor(color);
        if (bold) text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return text;
    }

    private GradientDrawable roundRect(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color); drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void toast(String text) { Toast.makeText(this, text, Toast.LENGTH_LONG).show(); }
}
