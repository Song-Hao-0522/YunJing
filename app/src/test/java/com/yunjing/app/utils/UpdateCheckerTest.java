package com.yunjing.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;

import com.yunjing.app.BuildConfig;
import com.yunjing.app.SettingsActivity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

@RunWith(RobolectricTestRunner.class)
public class UpdateCheckerTest {

    @Test
    public void versionComparisonHandlesPrefixesAndNumericSegments() {
        assertTrue(UpdateChecker.isNewerVersion("1.0.6", "v1.0.7"));
        assertTrue(UpdateChecker.isNewerVersion("1.0.6", "1.0.7"));
        assertTrue(UpdateChecker.isNewerVersion("1.0.9", "v1.0.10")); // numeric, not lexicographic
        assertTrue(UpdateChecker.isNewerVersion("1.0.6", "v1.0.6.1"));
        assertTrue(UpdateChecker.isNewerVersion("1.0.6", "v1.1.0-beta"));

        assertFalse(UpdateChecker.isNewerVersion("1.0.6", "v1.0.6"));
        assertFalse(UpdateChecker.isNewerVersion("1.0.7", "v1.0.6"));
        assertFalse(UpdateChecker.isNewerVersion("1.0.6", ""));
        assertFalse(UpdateChecker.isNewerVersion("1.0.6", null));
    }

    @Test
    public void parseReleaseExtractsApkUrlAndCleansMarkdown() throws Exception {
        String json = "{" +
            "\"tag_name\":\"v1.0.7\"," +
            "\"name\":\"YunJing v1.0.7\"," +
            "\"html_url\":\"https://github.com/Song-Hao-0522/YunJing/releases/tag/v1.0.7\"," +
            "\"body\":\"### 地图与定位\\n- **支持**双指缩放\\n- 详情见[配置说明](https://example.com/doc)\"," +
            "\"assets\":[{\"name\":\"readme.txt\",\"browser_download_url\":\"https://example.com/readme.txt\"}," +
            "{\"name\":\"YunJing_1.0.7_arm64-v8a_release.apk\",\"browser_download_url\":\"https://github.com/example/app.apk\"}]" +
        "}";
        UpdateChecker.ReleaseInfo info = UpdateChecker.parseRelease(json);
        assertEquals("v1.0.7", info.tagName);
        assertEquals("v1.0.7", info.displayTag());
        assertEquals("https://github.com/example/app.apk", info.downloadUrl());
        assertTrue(info.notes.contains("地图与定位"));
        assertTrue(info.notes.contains("• 支持双指缩放"));
        assertTrue(info.notes.contains("详情见配置说明"));
        assertFalse(info.notes.contains("**"));
        assertFalse(info.notes.contains("###"));
    }

    @Test
    public void updateDialogShowsNotesAndHandlesIgnoreAndDownload() throws Exception {
        ActivityController<SettingsActivity> controller = Robolectric.buildActivity(SettingsActivity.class).setup();
        SettingsActivity activity = controller.get();
        Context ctx = RuntimeEnvironment.getApplication();
        PreferenceManager.getDefaultSharedPreferences(ctx).edit().clear().commit();

        UpdateChecker.ReleaseInfo info = new UpdateChecker.ReleaseInfo(
                "v9.9.9", "YunJing v9.9.9", "新增在线版本推送提醒功能",
                "https://github.com/Song-Hao-0522/YunJing/releases/tag/v9.9.9",
                "https://github.com/Song-Hao-0522/YunJing/releases/download/v9.9.9/app.apk");

        assertTrue(UpdateChecker.shouldPromptFor(ctx, info, false));
        UpdateChecker.showUpdateDialog(activity, info);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();

        Dialog dlg = ShadowAlertDialog.getLatestDialog();
        assertTrue(dlg.isShowing());
        TextView title = (TextView) dlg.findViewById(androidx.appcompat.R.id.alertTitle);
        assertNotNull(title);
        assertTrue(title.getText().toString().contains("v9.9.9"));

        String allText = collectText(dlg.getWindow().getDecorView());
        assertTrue(allText.contains("新增在线版本推送提醒功能"));

        // 正文滚动区应为受限固定高度（短窗口 + 内部滑动），不能撑满全屏
        android.widget.ScrollView bodyScroll = findScrollView(dlg.getWindow().getDecorView());
        assertNotNull(bodyScroll);
        int bodyH = bodyScroll.getLayoutParams().height;
        float density = ctx.getResources().getDisplayMetrics().density;
        int expectedCap = Math.min(Math.round(260 * density),
                Math.round(ctx.getResources().getDisplayMetrics().heightPixels * 0.38f));
        assertTrue("scroll height should be exact px cap", bodyH == expectedCap);
        assertTrue(bodyH > 0 && bodyH < ctx.getResources().getDisplayMetrics().heightPixels / 2);
        assertTrue(bodyScroll.isScrollbarFadingEnabled());
        assertTrue(bodyScroll.isVerticalFadingEdgeEnabled());

        // Click ignore -> persists ignored tag and stops auto prompt for this version
        Button ignoreBtn = findButton(dlg.getWindow().getDecorView(), "忽略此版本");
        assertNotNull(ignoreBtn);
        ignoreBtn.performClick();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertFalse(dlg.isShowing());
        assertFalse(UpdateChecker.shouldPromptFor(ctx, info, false));
        assertTrue(UpdateChecker.shouldPromptFor(ctx, info, true)); // manual check still shows

        // Show again and click download -> opens browser Intent to APK URL
        UpdateChecker.showUpdateDialog(activity, info);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        dlg = ShadowAlertDialog.getLatestDialog();
        findButton(dlg.getWindow().getDecorView(), "下载更新").performClick();
        Intent next = Shadows.shadowOf(activity).getNextStartedActivity();
        assertNotNull(next);
        assertEquals(Intent.ACTION_VIEW, next.getAction());
        assertEquals("https://github.com/Song-Hao-0522/YunJing/releases/download/v9.9.9/app.apk",
                next.getData().toString());

        controller.destroy();
    }

    @Test
    public void buildConfigVersionMatchesExpectedBump() {
        assertEquals("1.0.8", BuildConfig.VERSION_NAME);
        assertEquals(9, BuildConfig.VERSION_CODE);
        assertTrue(UpdateChecker.isNewerVersion("1.0.7", "v" + BuildConfig.VERSION_NAME));
    }

    private static android.widget.ScrollView findScrollView(android.view.View v) {
        if (v instanceof android.widget.ScrollView) return (android.widget.ScrollView) v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.ScrollView s = findScrollView(g.getChildAt(i));
                if (s != null) return s;
            }
        }
        return null;
    }

    private static String collectText(android.view.View v) {
        StringBuilder sb = new StringBuilder();
        if (v instanceof TextView) sb.append(((TextView) v).getText()).append('\n');
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) sb.append(collectText(g.getChildAt(i)));
        }
        return sb.toString();
    }

    private static Button findButton(android.view.View v, String label) {
        if (v instanceof Button && ((Button) v).getText().toString().contains(label)) return (Button) v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                Button b = findButton(g.getChildAt(i), label);
                if (b != null) return b;
            }
        }
        return null;
    }
}
