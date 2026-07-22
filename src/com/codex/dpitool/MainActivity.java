package com.codex.dpitool;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    private static final String PREFS = "dpi_presets";
    private static final String KEY_PRESETS = "presets";
    private static final int SHIZUKU_REQUEST_CODE = 9026;

    private final List<Preset> presets = new ArrayList<>();
    private LinearLayout presetList;
    private TextView currentText;
    private TextView statusText;
    private EditText nameInput;
    private EditText dpiInput;
    private SharedPreferences prefs;
    private boolean shizukuPermissionRequested;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        loadPresets();
        buildUi();
        Shizuku.addBinderReceivedListenerSticky(new Shizuku.OnBinderReceivedListener() {
            @Override public void onBinderReceived() {
                statusText.setText("Shizuku 已连接");
            }
        });
        Shizuku.addRequestPermissionResultListener(new Shizuku.OnRequestPermissionResultListener() {
            @Override public void onRequestPermissionResult(int requestCode, int grantResult) {
                if (requestCode == SHIZUKU_REQUEST_CODE) {
                    statusText.setText(grantResult == android.content.pm.PackageManager.PERMISSION_GRANTED
                            ? "Shizuku 已授权"
                            : "Shizuku 未授权");
                    refreshDensity();
                }
            }
        });
        statusText.setText("正在自动检测 root / Shizuku...");
        refreshDensity();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(24));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("DPI 一键切换");
        title.setTextSize(26);
        title.setTextColor(Color.rgb(20, 26, 31));
        title.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(title, matchWrap());

        currentText = label("正在读取当前 DPI...", 18, Color.rgb(42, 55, 62));
        currentText.setPadding(0, dp(14), 0, dp(8));
        root.addView(currentText, matchWrap());

        LinearLayout topActions = row();
        topActions.addView(button("刷新", new View.OnClickListener() {
            @Override public void onClick(View v) { refreshDensity(); }
        }), weightWrap());
        topActions.addView(button("恢复默认", new View.OnClickListener() {
            @Override public void onClick(View v) { resetDensity(); }
        }), weightWrap());
        root.addView(topActions, matchWrap());

        TextView section = label("预设", 19, Color.rgb(20, 26, 31));
        section.setPadding(0, dp(18), 0, dp(8));
        root.addView(section, matchWrap());

        presetList = new LinearLayout(this);
        presetList.setOrientation(LinearLayout.VERTICAL);
        root.addView(presetList, matchWrap());

        TextView addTitle = label("添加预设", 19, Color.rgb(20, 26, 31));
        addTitle.setPadding(0, dp(18), 0, dp(8));
        root.addView(addTitle, matchWrap());

        LinearLayout inputs = row();
        nameInput = input("名称");
        dpiInput = input("DPI");
        dpiInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        inputs.addView(nameInput, weightWrap());
        inputs.addView(dpiInput, weightWrap());
        root.addView(inputs, matchWrap());

        root.addView(button("保存预设", new View.OnClickListener() {
            @Override public void onClick(View v) { addPreset(); }
        }), matchWrap());

        TextView authTitle = label("权限状态", 19, Color.rgb(20, 26, 31));
        authTitle.setPadding(0, dp(18), 0, dp(8));
        root.addView(authTitle, matchWrap());

        TextView auth = label("启动后自动优先尝试 root；没有 root 或拒绝授权时，再使用 Shizuku。", 14, Color.rgb(77, 91, 99));
        root.addView(auth, matchWrap());
        root.addView(button("请求 Shizuku 授权", new View.OnClickListener() {
            @Override public void onClick(View v) { requestShizukuPermission(); }
        }), matchWrap());

        statusText = label("", 14, Color.rgb(0, 105, 92));
        statusText.setPadding(0, dp(14), 0, 0);
        root.addView(statusText, matchWrap());

        setContentView(scroll);
        renderPresets();
    }

    private void renderPresets() {
        presetList.removeAllViews();
        for (int i = 0; i < presets.size(); i++) {
            final int index = i;
            final Preset preset = presets.get(i);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(12), dp(12), dp(12));
            card.setBackgroundColor(Color.rgb(239, 245, 244));

            TextView name = label(preset.name + "  " + preset.dpi, 18, Color.rgb(20, 26, 31));
            card.addView(name, matchWrap());

            LinearLayout actions = row();
            actions.addView(button("切换", new View.OnClickListener() {
                @Override public void onClick(View v) { applyDensity(preset.dpi); }
            }), weightWrap());
            actions.addView(button("删除", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    presets.remove(index);
                    savePresets();
                    renderPresets();
                }
            }), weightWrap());
            card.addView(actions, matchWrap());

            LinearLayout.LayoutParams lp = matchWrap();
            lp.setMargins(0, 0, 0, dp(10));
            presetList.addView(card, lp);
        }
    }

    private void addPreset() {
        String dpiText = dpiInput.getText().toString().trim();
        if (dpiText.length() == 0) {
            toast("先填 DPI 数值");
            return;
        }
        int dpi;
        try {
            dpi = Integer.parseInt(dpiText);
        } catch (NumberFormatException e) {
            toast("DPI 必须是数字");
            return;
        }
        if (dpi < 120 || dpi > 900) {
            toast("DPI 范围建议 120-900");
            return;
        }
        String name = nameInput.getText().toString().trim();
        if (name.length() == 0) {
            name = dpi + " DPI";
        }
        presets.add(new Preset(name, dpi));
        savePresets();
        nameInput.setText("");
        dpiInput.setText("");
        renderPresets();
        toast("已保存");
    }

    private void applyDensity(int dpi) {
        CommandResult result = runCommand("wm density " + dpi);
        statusText.setText(result.output);
        refreshDensity();
        if (result.exitCode == 0) {
            toast("已切换到 " + dpi);
        } else {
            toast("切换失败，请先授权");
        }
    }

    private void resetDensity() {
        CommandResult result = runCommand("wm density reset");
        statusText.setText(result.output);
        refreshDensity();
        toast(result.exitCode == 0 ? "已恢复默认" : "恢复失败，请先授权");
    }

    private void refreshDensity() {
        CommandResult result = runCommand("wm density");
        String text = result.output.trim();
        if (text.length() == 0) {
            text = "读取失败，可能还没授权";
        }
        currentText.setText(text);
    }

    private CommandResult runCommand(String command) {
        CommandResult rootResult = runRootCommand(command);
        if (rootResult.exitCode == 0) {
            statusText.setText("当前执行方式: root");
            return rootResult;
        }

        maybeRequestShizukuPermission();
        CommandResult shizukuResult = runShizukuCommand(command);
        if (shizukuResult != null && shizukuResult.exitCode == 0) {
            statusText.setText("当前执行方式: Shizuku");
            return shizukuResult;
        }

        CommandResult localResult = runLocalCommand(command);
        if (localResult.exitCode == 0) {
            statusText.setText("当前执行方式: 普通 shell");
            return localResult;
        }

        StringBuilder out = new StringBuilder();
        out.append("root 不可用: ").append(rootResult.output.trim()).append('\n');
        if (shizukuResult == null) {
            out.append("Shizuku 未运行。");
        } else {
            out.append(shizukuResult.output.trim());
        }
        return new CommandResult(-1, out.toString());
    }

    private CommandResult runRootCommand(String command) {
        try {
            Process process = Runtime.getRuntime().exec(new String[]{"su", "-c", command});
            return readProcess(process);
        } catch (Exception e) {
            return new CommandResult(-1, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private CommandResult runShizukuCommand(String command) {
        try {
            if (!Shizuku.pingBinder()) {
                return null;
            }
            if (Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                return new CommandResult(-1, "Shizuku 未授权，点“请求 Shizuku 授权”。");
            }
            Method method = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            method.setAccessible(true);
            Process process = (Process) method.invoke(null, new String[]{"sh", "-c", command}, null, null);
            return readProcess(process);
        } catch (Throwable e) {
            return new CommandResult(-1, "Shizuku 执行失败: " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private CommandResult runLocalCommand(String command) {
        try {
            Process process = Runtime.getRuntime().exec(new String[]{"sh", "-c", command});
            return readProcess(process);
        } catch (Exception e) {
            return new CommandResult(-1, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private CommandResult readProcess(Process process) {
        StringBuilder out = new StringBuilder();
        int code = -1;
        try {
            BufferedReader input = new BufferedReader(new InputStreamReader(process.getInputStream()));
            BufferedReader error = new BufferedReader(new InputStreamReader(process.getErrorStream()));
            String line;
            while ((line = input.readLine()) != null) out.append(line).append('\n');
            while ((line = error.readLine()) != null) out.append(line).append('\n');
            code = process.waitFor();
        } catch (Exception e) {
            out.append(e.getClass().getSimpleName()).append(": ").append(e.getMessage());
        }
        return new CommandResult(code, out.toString());
    }

    private void requestShizukuPermission() {
        if (!Shizuku.pingBinder()) {
            String command = "adb shell sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh";
            statusText.setText("Shizuku 未运行。可在 Shizuku App 内启动，或尝试电脑执行:\n" + command);
            copyText(command);
            toast("Shizuku 启动命令已复制");
            return;
        }
        if (Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            statusText.setText("Shizuku 已授权");
            toast("已经授权");
            return;
        }
        shizukuPermissionRequested = true;
        Shizuku.requestPermission(SHIZUKU_REQUEST_CODE);
    }

    private void maybeRequestShizukuPermission() {
        try {
            if (!shizukuPermissionRequested
                    && Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                shizukuPermissionRequested = true;
                statusText.setText("root 不可用，正在请求 Shizuku 授权...");
                Shizuku.requestPermission(SHIZUKU_REQUEST_CODE);
            }
        } catch (Throwable ignored) {
        }
    }

    private void copyText(String command) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("DPI grant command", command));
    }

    private void loadPresets() {
        presets.clear();
        String raw = prefs.getString(KEY_PRESETS, "");
        if (raw.length() > 0) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject item = arr.getJSONObject(i);
                    presets.add(new Preset(item.getString("name"), item.getInt("dpi")));
                }
            } catch (Exception ignored) {
                presets.clear();
            }
        }
        if (presets.isEmpty()) {
            presets.add(new Preset("小字多内容", 440));
            presets.add(new Preset("均衡", 360));
            presets.add(new Preset("大字舒适", 320));
        }
    }

    private void savePresets() {
        JSONArray arr = new JSONArray();
        try {
            for (Preset preset : presets) {
                JSONObject item = new JSONObject();
                item.put("name", preset.name);
                item.put("dpi", preset.dpi);
                arr.put(item);
            }
        } catch (Exception ignored) {
        }
        prefs.edit().putString(KEY_PRESETS, arr.toString()).apply();
    }

    private Button button(String text, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setOnClickListener(listener);
        return button;
    }

    private EditText input(String hint) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setSingleLine(true);
        return input;
    }

    private TextView label(String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));
        return row;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
    }

    private LinearLayout.LayoutParams weightWrap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
        );
        lp.setMargins(dp(3), dp(3), dp(3), dp(3));
        return lp;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private static class Preset {
        final String name;
        final int dpi;

        Preset(String name, int dpi) {
            this.name = name;
            this.dpi = dpi;
        }
    }

    private static class CommandResult {
        final int exitCode;
        final String output;

        CommandResult(int exitCode, String output) {
            this.exitCode = exitCode;
            this.output = output;
        }
    }
}
