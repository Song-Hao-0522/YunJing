package com.yunjing.app.utils;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;

import com.yunjing.app.BuildConfig;
import com.yunjing.app.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * 在线版本更新检查：通过 GitHub 公开 Releases 接口查询最新正式版，
 * 版本号高于当前安装版本时弹出更新公告（公告正文取自 GitHub Release 说明）。
 * 检查失败静默忽略，不影响应用正常使用。
 */
public final class UpdateChecker {
    public static final String LATEST_RELEASE_API = "https://api.github.com/repos/Song-Hao-0522/YunJing/releases/latest";
    public static final String LATEST_RELEASE_PAGE = "https://github.com/Song-Hao-0522/YunJing/releases/latest";

    public static final String PREF_AUTO_CHECK = "setting_auto_check_update";
    private static final String PREF_IGNORED_TAG = "update_ignored_tag";
    private static final String PREF_LAST_CHECK_TIME = "update_last_check_time";
    /** 自动检查最小间隔 6 小时，避免频繁请求触发 GitHub 匿名 API 限流；「稍后提醒」不影响下次检查间隔外的提醒。 */
    private static final long AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L;
    private static final int MAX_BODY_CHARS = 3500;

    public static final class ReleaseInfo {
        public final String tagName;
        public final String title;
        public final String notes;
        public final String htmlUrl;
        public final String apkUrl;

        public ReleaseInfo(String tagName, String title, String notes, String htmlUrl, String apkUrl) {
            this.tagName = tagName == null ? "" : tagName.trim();
            this.title = title == null ? "" : title.trim();
            this.notes = notes == null ? "" : notes.trim();
            this.htmlUrl = TextUtils.isEmpty(htmlUrl) ? LATEST_RELEASE_PAGE : htmlUrl.trim();
            this.apkUrl = apkUrl == null ? "" : apkUrl.trim();
        }

        public String downloadUrl() {
            return apkUrl.isEmpty() ? htmlUrl : apkUrl;
        }

        public String displayTag() {
            return tagName.startsWith("v") || tagName.startsWith("V") ? tagName : "v" + tagName;
        }
    }

    private UpdateChecker() {
    }

    /** 解析 GitHub Releases/latest 返回的 JSON（纯函数，便于单元测试）。 */
    public static ReleaseInfo parseRelease(String json) throws Exception {
        JSONObject obj = new JSONObject(json);
        String tag = obj.optString("tag_name", "");
        String name = obj.optString("name", "");
        String body = obj.optString("body", "");
        String html = obj.optString("html_url", LATEST_RELEASE_PAGE);
        String apk = "";
        JSONArray assets = obj.optJSONArray("assets");
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.optJSONObject(i);
                if (a == null) continue;
                String n = a.optString("name", "");
                if (n.toLowerCase(java.util.Locale.ROOT).endsWith(".apk")) {
                    apk = a.optString("browser_download_url", "");
                    if (!apk.isEmpty()) break;
                }
            }
        }
        return new ReleaseInfo(tag, name, cleanMarkdown(body), html, apk);
    }

    /** 将 Release 中的 Markdown 说明清洗为手机弹窗易读的文本。 */
    public static String cleanMarkdown(String md) {
        if (md == null) return "";
        String text = md.replace("\r\n", "\n").replace('\r', '\n');
        // [文字](链接) -> 文字（保留可读文字，链接通过底部按钮统一访问）
        text = text.replaceAll("\\[([^\\]]+)\\]\\([^)]+\\)", "$1");
        // 去掉粗体/斜体/行内代码标记
        text = text.replace("**", "").replace("__", "").replace("`", "");
        StringBuilder sb = new StringBuilder();
        boolean lastBlank = false;
        for (String rawLine : text.split("\n", -1)) {
            String line = rawLine.trim();
            // 去掉行首 Markdown 标题 # 标记
            line = line.replaceFirst("^#{1,6}\\s*", "");
            if (line.startsWith("- ") || line.startsWith("* ")) {
                line = "• " + line.substring(2).trim();
            }
            if (line.isEmpty()) {
                if (!lastBlank && sb.length() > 0) sb.append('\n');
                lastBlank = true;
            } else {
                sb.append(line).append('\n');
                lastBlank = false;
            }
        }
        String out = sb.toString().trim();
        if (out.length() > MAX_BODY_CHARS) {
            out = out.substring(0, MAX_BODY_CHARS) + "\n…（更多说明请查看发布页）";
        }
        return out;
    }

    /** 比较版本号：remoteTag 严格高于 currentVersionName 时返回 true（支持 v 前缀与三段/四段版本号）。 */
    public static boolean isNewerVersion(String currentVersionName, String remoteTag) {
        int[] cur = parseVersionParts(currentVersionName);
        int[] rem = parseVersionParts(remoteTag);
        if (cur == null || rem == null) return false;
        int len = Math.max(cur.length, rem.length);
        for (int i = 0; i < len; i++) {
            int c = i < cur.length ? cur[i] : 0;
            int r = i < rem.length ? rem[i] : 0;
            if (r != c) return r > c;
        }
        return false;
    }

    private static int[] parseVersionParts(String v) {
        if (v == null) return null;
        String s = v.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1).trim();
        // 去掉 -beta 等后缀描述
        int dash = s.indexOf('-');
        if (dash >= 0) s = s.substring(0, dash);
        if (s.isEmpty()) return null;
        String[] parts = s.split("\\.");
        int[] nums = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                String digits = parts[i].replaceAll("[^0-9]", "");
                nums[i] = digits.isEmpty() ? 0 : Integer.parseInt(digits);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return nums;
    }

    /** 自动检查是否该触发（开关开启且距上次检查超过间隔）。 */
    public static boolean shouldAutoCheck(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        if (!prefs.getBoolean(PREF_AUTO_CHECK, true)) return false;
        long last = prefs.getLong(PREF_LAST_CHECK_TIME, 0L);
        return System.currentTimeMillis() - last >= AUTO_CHECK_INTERVAL_MS;
    }

    /** 判断该版本是否应该向用户弹出（自动检查尊重「忽略此版本」；手动检查总是弹出）。 */
    public static boolean shouldPromptFor(Context context, ReleaseInfo info, boolean manual) {
        if (!isNewerVersion(BuildConfig.VERSION_NAME, info.tagName)) return false;
        if (manual) return true;
        String ignored = PreferenceManager.getDefaultSharedPreferences(context).getString(PREF_IGNORED_TAG, "");
        return !info.tagName.equals(ignored);
    }

    /** 供界面调用的自动检查入口（尊重开关与 6 小时间隔）。 */
    public static void checkAuto(Activity activity) {
        if (!shouldAutoCheck(activity)) return;
        doCheck(activity, false);
    }

    /** 供界面调用的手动检查入口（立即检查并反馈结果）。 */
    public static void checkManual(Activity activity) {
        doCheck(activity, true);
    }

    private static void doCheck(Activity activity, boolean manual) {
        if (manual) {
            Toast.makeText(activity, "正在检查新版本…", Toast.LENGTH_SHORT).show();
        }
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
                .putLong(PREF_LAST_CHECK_TIME, System.currentTimeMillis()).apply();

        new Thread(() -> {
            ReleaseInfo info = null;
            Exception error = null;
            try {
                info = fetchLatestRelease();
            } catch (Exception e) {
                error = e;
            }
            final ReleaseInfo finalInfo = info;
            final Exception finalError = error;
            new Handler(Looper.getMainLooper()).post(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (finalError != null || finalInfo == null || finalInfo.tagName.isEmpty()) {
                    if (manual) {
                        showManualFailedDialog(activity);
                    }
                    return;
                }
                if (shouldPromptFor(activity, finalInfo, manual)) {
                    showUpdateDialog(activity, finalInfo);
                } else if (manual) {
                    showUpToDateDialog(activity, finalInfo);
                }
            });
        }, "YunJing-UpdateCheck").start();
    }

    private static ReleaseInfo fetchLatestRelease() throws IOException, Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(LATEST_RELEASE_API);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "YunJing-Android-App");
            int code = conn.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            String json = readAll(conn.getInputStream());
            return parseRelease(json);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readAll(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            char[] buf = new char[2048];
            int n;
            while ((n = br.read(buf)) != -1) {
                sb.append(buf, 0, n);
            }
        }
        return sb.toString();
    }

    /** 弹出「发现新版本」窗口：公告正文来自 GitHub Release 说明。 */
    public static void showUpdateDialog(Activity activity, ReleaseInfo info) {
        Context ctx = activity;
        float d = ctx.getResources().getDisplayMetrics().density;
        int pad = Math.round(18 * d);

        ScrollView scroll = new ScrollView(ctx);
        TextView tv = new TextView(ctx);
        tv.setTextSize(14);
        tv.setTextColor(0xFF263330);
        tv.setLineSpacing(1.15f, 1.0f);
        tv.setTextIsSelectable(true);
        tv.setPadding(pad, Math.round(8 * d), pad, Math.round(8 * d));

        StringBuilder msg = new StringBuilder();
        if (!info.title.isEmpty() && !info.title.equalsIgnoreCase(info.tagName) && !info.title.equalsIgnoreCase(info.displayTag())) {
            msg.append(info.title).append("\n\n");
        }
        msg.append(info.notes.isEmpty() ? "有新版本发布，可前往下载页查看详情。" : info.notes);
        tv.setText(msg.toString());
        // 滚动条仅在滑动时显示、停止滑动后自动淡出隐藏（原生默认行为）
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setScrollbarFadingEnabled(true);
        // 原生上下边缘渐变淡出：仅在对应方向还有未读内容时显示渐隐
        scroll.setVerticalFadingEdgeEnabled(true);
        scroll.setFadingEdgeLength(Math.round(24 * d));
        scroll.addView(tv, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 限制公告滚动区的最大高度：约 260dp 与屏幕高度 38% 取较小值，超出部分在框内上下滑动。
        int screenH = ctx.getResources().getDisplayMetrics().heightPixels;
        int maxBodyH = Math.min(Math.round(260 * d), Math.round(screenH * 0.38f));
        LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, maxBodyH));

        AlertDialog dialog = new AlertDialog.Builder(ctx)
                .setTitle("发现新版本 " + info.displayTag())
                .setView(wrap)
                .setPositiveButton("下载更新", null)
                .setNeutralButton("忽略此版本", null)
                .setNegativeButton("稍后提醒", null)
                .create();
        dialog.setOnShowListener(dlg -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                openUrl(ctx, info.downloadUrl());
            });
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                PreferenceManager.getDefaultSharedPreferences(ctx).edit()
                        .putString(PREF_IGNORED_TAG, info.tagName).apply();
                Toast.makeText(ctx, "已忽略版本 " + info.displayTag() + "，下次发新版再提醒", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
            });
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v -> dialog.dismiss());
        });
        dialog.show();
    }

    private static void showUpToDateDialog(Activity activity, ReleaseInfo latest) {
        new AlertDialog.Builder(activity)
                .setTitle("当前已是最新版本")
                .setMessage("当前版本：v" + BuildConfig.VERSION_NAME + "\nGitHub 最新发布：" + latest.displayTag() + "\n\n无需更新。")
                .setPositiveButton("好的", null)
                .setNeutralButton("查看发布页", (d, w) -> openUrl(activity, LATEST_RELEASE_PAGE))
                .show();
    }

    private static void showManualFailedDialog(Activity activity) {
        new AlertDialog.Builder(activity)
                .setTitle("检查更新未完成")
                .setMessage("暂时无法连接到 GitHub 更新服务（可能是网络超时或访问受限）。你可以稍后重试，或直接打开发布页面查看最新版本。")
                .setPositiveButton("打开发布页", (d, w) -> openUrl(activity, LATEST_RELEASE_PAGE))
                .setNegativeButton("关闭", null)
                .show();
    }

    private static void openUrl(Context ctx, String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            ctx.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(ctx, "未找到浏览器，请手动访问：" + url, Toast.LENGTH_LONG).show();
        }
    }
}
