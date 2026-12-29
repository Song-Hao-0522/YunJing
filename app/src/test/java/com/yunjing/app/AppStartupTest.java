package com.yunjing.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.AlertDialog;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.preference.EditTextPreference;
import androidx.preference.Preference;

import com.yunjing.app.utils.TiandituMaps;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
public class AppStartupTest {

    private void grantConsent(android.content.Context ctx) {
        GoApplication.savePrivacyConsent(ctx, true, true);
    }

    @Test
    public void welcomeActivityLaunchesAndFullLifecycleDoesNotCrash() {
        ActivityController<WelcomeActivity> controller = Robolectric.buildActivity(WelcomeActivity.class).setup();
        WelcomeActivity a = controller.get();
        assertFalse(a.isFinishing());
        assertNotNull(a.findViewById(R.id.startButton));
        assertNotNull(a.findViewById(R.id.coords));
        CheckBox cb = a.findViewById(R.id.check_agreement);
        assertNotNull(cb);

        // 未同意协议时点击「进入应用」不应进入地图页或崩溃
        a.findViewById(R.id.startButton).performClick();
        assertFalse(a.isFinishing());

        controller.pause().stop().destroy();
    }

    @Test
    public void welcomeConsentStateRestoredFromPrefs() {
        android.content.Context app = org.robolectric.RuntimeEnvironment.getApplication();
        grantConsent(app);
        ActivityController<WelcomeActivity> controller = Robolectric.buildActivity(WelcomeActivity.class).setup();
        CheckBox cb = controller.get().findViewById(R.id.check_agreement);
        assertTrue(cb.isChecked());
        controller.destroy();
    }

    @Test
    public void settingsPreferencesAndNewKeyAndLicenseDialogsWork() throws Exception {
        SettingsActivity sa = buildConsentedSettings();
        FragmentSettings f = (FragmentSettings) sa.getSupportFragmentManager().findFragmentById(R.id.settings);
        assertNotNull(f);

        EditTextPreference keyPref = f.findPreference(TiandituMaps.PREFS_CUSTOM_KEY);
        assertNotNull(keyPref);
        assertTrue(keyPref.getSummary().toString().contains("未填写"));

        Preference sec = f.findPreference("tianditu_security_code");
        assertNotNull(sec);
        sec.performClick();
        android.app.Dialog secDialog = ShadowAlertDialog.getLatestDialog();
        assertNotNull(secDialog);
        assertTrue(secDialog.isShowing());
        String secText = collectText(secDialog.getWindow().getDecorView());
        assertTrue("security code text should contain package, got: " + secText, secText.contains("com.yunjing.app"));
        assertTrue(secText.contains("签名 SHA1"));
        Button copyPkgBtn = findButton(secDialog.getWindow().getDecorView(), "复制包名");
        assertNotNull(copyPkgBtn);
        copyPkgBtn.performClick();
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        android.content.ClipboardManager cm = (android.content.ClipboardManager) sa.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        assertEquals("com.yunjing.app", cm.getPrimaryClip().getItemAt(0).getText().toString());
        assertFalse(secDialog.isShowing());

        // 自定义 Key 保存后生效，清空后回落
        assertTrue(keyPref.getOnPreferenceChangeListener().onPreferenceChange(keyPref, "my-test-tk-9999"));
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(sa)
                .edit().putString(TiandituMaps.PREFS_CUSTOM_KEY, "my-test-tk-9999").commit();
        assertTrue(TiandituMaps.effectiveKey(sa).equals("my-test-tk-9999"));
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(sa)
                .edit().remove(TiandituMaps.PREFS_CUSTOM_KEY).commit();
        assertEquals("", TiandituMaps.effectiveKey(sa));

        // GPL 许可弹窗与全文读取
        Preference lic = f.findPreference("license");
        assertNotNull(lic);
        lic.performClick();
        android.app.Dialog licDlg = ShadowAlertDialog.getLatestDialog();
        assertTrue(licDlg.isShowing());
        assertTrue(collectText(licDlg.getWindow().getDecorView()).contains("ZCShou"));
        findButton(licDlg.getWindow().getDecorView(), "GPL v3 全文").performClick();
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        android.app.Dialog gplDlg = ShadowAlertDialog.getLatestDialog();
        String gplText = collectText(gplDlg.getWindow().getDecorView());
        assertTrue(gplText.contains("GNU GENERAL PUBLIC LICENSE"));
        gplDlg.dismiss();

        // 第三方许可弹窗与 LICENSE-THIRD-PARTY.txt 资产读取
        lic.performClick();
        android.app.Dialog licDlg2 = ShadowAlertDialog.getLatestDialog();
        findButton(licDlg2.getWindow().getDecorView(), "第三方组件许可").performClick();
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        android.app.Dialog tpDlg = ShadowAlertDialog.getLatestDialog();
        assertTrue(tpDlg.isShowing());
        findButton(tpDlg.getWindow().getDecorView(), "许可全文").performClick();
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        android.app.Dialog tpTextDlg = ShadowAlertDialog.getLatestDialog();
        String content = collectText(tpTextDlg.getWindow().getDecorView());
        assertTrue(content.contains("Apache License"));
        assertTrue(content.contains("BSD 2-Clause License"));
        tpTextDlg.dismiss();

        sa.finish();
    }

    private static String collectText(android.view.View v) {
        StringBuilder sb = new StringBuilder();
        collectTextInto(v, sb);
        return sb.toString();
    }

    private static void collectTextInto(android.view.View v, StringBuilder sb) {
        if (v instanceof TextView) sb.append(((TextView) v).getText()).append('\n');
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectTextInto(g.getChildAt(i), sb);
        }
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

    @Test
    public void keyInputDialogRejectsEmptyAndSavesUserKey() throws Exception {
        android.content.Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(ctx)
                .edit().remove(TiandituMaps.PREFS_CUSTOM_KEY).commit();
        final boolean[] savedCalled = {false};
        ActivityController<SettingsActivity> c = Robolectric.buildActivity(SettingsActivity.class)
                .create().start().resume();
        android.app.Activity a = c.get();
        // Ensure theme for AppCompat AlertDialog works
        try {
            TiandituMaps.showKeyInputDialog(a, () -> savedCalled[0] = true);
            android.app.Dialog dlg = ShadowAlertDialog.getLatestDialog();
            assertTrue(dlg.isShowing());
            Button pos = findButton(dlg.getWindow().getDecorView(), "保存并使用");
            assertNotNull(pos);
            pos.performClick();
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
            assertTrue(dlg.isShowing()); // empty key must not dismiss
            assertEquals("", TiandituMaps.effectiveKey(a));

            android.widget.EditText edit = findEditText(dlg.getWindow().getDecorView());
            assertNotNull(edit);
            edit.setText("  my-own-key-12345  ");
            pos.performClick();
            org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
            assertEquals("my-own-key-12345", TiandituMaps.effectiveKey(a));
            assertTrue(savedCalled[0]);
            assertFalse(dlg.isShowing());
        } finally {
            c.destroy();
        }
    }

    private static android.widget.EditText findEditText(android.view.View v) {
        if (v instanceof android.widget.EditText) return (android.widget.EditText) v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.EditText e = findEditText(g.getChildAt(i));
                if (e != null) return e;
            }
        }
        return null;
    }

    @Test
    public void keyDialogOffersSeparatePackageSha1AndUrlCopy() throws Exception {
        ActivityController<SettingsActivity> c = Robolectric.buildActivity(SettingsActivity.class).setup();
        android.app.Activity a = c.get();
        android.content.ClipboardManager cm = (android.content.ClipboardManager) a.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        try {
            TiandituMaps.showKeyInputDialog(a, null);
            android.app.Dialog dlg = ShadowAlertDialog.getLatestDialog();
            android.view.View root = dlg.getWindow().getDecorView();

            findButton(root, "复制包名").performClick();
            assertEquals("com.yunjing.app", cm.getPrimaryClip().getItemAt(0).getText().toString());

            findButton(root, "复制SHA1").performClick();
            String sha = cm.getPrimaryClip().getItemAt(0).getText().toString();
            assertTrue("SHA1 alone expected, got: " + sha, sha.matches("([0-9A-F]{2}:){19}[0-9A-F]{2}") || sha.equals("未知"));

            findButton(root, "复制网址").performClick();
            assertEquals("https://cloudcenter.tianditu.gov.cn", cm.getPrimaryClip().getItemAt(0).getText().toString());
            dlg.dismiss();
        } finally {
            c.pause().stop().destroy();
        }
    }

    @Test
    public void sha1FormatterProducesStandardColonHex() {
        byte[] sample = new byte[20];
        for (int i = 0; i < 20; i++) sample[i] = (byte) (i * 13);
        String formatted = FragmentSettings.formatSha1(sample);
        assertEquals(59, formatted.length()); // 20*2 + 19 colons
        assertTrue(formatted.matches("([0-9A-F]{2}:){19}[0-9A-F]{2}"));
        assertTrue(formatted.startsWith("00:0D:1A:"));
    }

    private SettingsActivity buildConsentedSettings() {
        android.content.Context app = org.robolectric.RuntimeEnvironment.getApplication();
        grantConsent(app);
        ActivityController<SettingsActivity> controller = Robolectric.buildActivity(SettingsActivity.class).setup();
        return controller.get();
    }
}
