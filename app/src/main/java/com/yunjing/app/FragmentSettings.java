package com.yunjing.app;

import android.content.Context;
import android.content.Intent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreferenceCompat;

import com.yunjing.app.service.ServiceGo;
import com.yunjing.app.utils.GoUtils;
import com.yunjing.app.utils.TiandituMaps;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;
import java.util.Scanner;

public class FragmentSettings extends PreferenceFragmentCompat {

    // Set a non-empty decimal EditTextPreference
    private void setupDecimalEditTextPreference(EditTextPreference preference) {
        if (preference != null) {
            preference.setSummaryProvider((Preference.SummaryProvider<EditTextPreference>) EditTextPreference::getText);
            preference.setOnBindEditTextListener(editText -> {
                editText.setInputType(InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_CLASS_NUMBER);
                editText.setSelection(editText.length());
            });
            preference.setOnPreferenceChangeListener((pref, newValue) -> {
                if (newValue.toString().trim().isEmpty()) {
                    GoUtils.DisplayToast(this.getContext(), getResources().getString(R.string.app_error_input_null));
                    return false;
                }
                return true;
            });
        }
    }

    private void setupHistoryExpirationPreference(EditTextPreference preference) {
        if (preference == null) {
            return;
        }
        preference.setSummaryProvider((Preference.SummaryProvider<EditTextPreference>) EditTextPreference::getText);
        preference.setOnBindEditTextListener(editText -> {
            editText.setInputType(InputType.TYPE_CLASS_NUMBER);
            editText.setSelection(editText.length());
        });
        preference.setOnPreferenceChangeListener((pref, newValue) -> {
            try {
                int days = Integer.parseInt(newValue.toString().trim());
                if (days < 1 || days > 3650) {
                    GoUtils.DisplayToast(getContext(), "请输入 1 到 3650 的整数天数");
                    return false;
                }
                return true;
            } catch (NumberFormatException e) {
                GoUtils.DisplayToast(getContext(), "请输入 1 到 3650 的整数天数");
                return false;
            }
        });
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        // Load the preferences from an XML resource
        addPreferencesFromResource(R.xml.preferences_main);

        EditTextPreference pfTiandituKey = findPreference(TiandituMaps.PREFS_CUSTOM_KEY);
        if (pfTiandituKey != null) {
            pfTiandituKey.setSummaryProvider(pref -> {
                String v = ((EditTextPreference) pref).getText();
                if (v == null || v.trim().isEmpty()) {
                    return "未填写（地图功能需填写你自己的 Key 后使用）";
                }
                String t = v.trim();
                return "已填写你的 Key：****" + (t.length() > 4 ? t.substring(t.length() - 4) : t);
            });
            pfTiandituKey.setOnPreferenceChangeListener((pref, newValue) -> {
                String v = String.valueOf(newValue).trim();
                if (v.isEmpty()) {
                    Toast.makeText(getContext(), "已清空 Key，地图功能将暂停加载直到重新填写", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(getContext(), "天地图 Key 已保存，返回地图页自动生效", Toast.LENGTH_SHORT).show();
                }
                return true;
            });
        }

        Preference secCode = findPreference("tianditu_security_code");
        if (secCode != null) {
            secCode.setOnPreferenceClickListener(pref -> {
                showTiandituSecurityCodeDialog();
                return true;
            });
        }

        ListPreference pfJoystick = findPreference("setting_joystick_type");
        if (pfJoystick != null) {
            pfJoystick.setSummaryProvider((Preference.SummaryProvider<ListPreference>) preference -> Objects.requireNonNull(preference.getEntry()));
            pfJoystick.setOnPreferenceChangeListener((preference, newValue) -> !newValue.toString().trim().isEmpty());
        }

        EditTextPreference pfWalk = findPreference("setting_walk");
        setupDecimalEditTextPreference(pfWalk);

        EditTextPreference pfRun = findPreference("setting_run");
        setupDecimalEditTextPreference(pfRun);

        EditTextPreference pfBike = findPreference("setting_bike");
        setupDecimalEditTextPreference(pfBike);

        EditTextPreference pfAltitude = findPreference("setting_altitude");
        setupDecimalEditTextPreference(pfAltitude);

        EditTextPreference pfLatOffset = findPreference("setting_lat_max_offset");
        setupDecimalEditTextPreference(pfLatOffset);

        EditTextPreference pfLonOffset = findPreference("setting_lon_max_offset");
        setupDecimalEditTextPreference(pfLonOffset);

        SwitchPreferenceCompat pLog = findPreference("setting_log_off");
        if (pLog != null) {
            pLog.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean disabled = (Boolean) newValue;
                if (requireActivity().getApplication() instanceof GoApplication) {
                    ((GoApplication) requireActivity().getApplication()).applyLoggingEnabled(!disabled);
                }
                return true;
            });
        }

        EditTextPreference pfPosHisValid = findPreference("setting_history_expiration");
        setupHistoryExpirationPreference(pfPosHisValid);

        Preference clearData = findPreference("clear_local_data");
        if (clearData != null) {
            clearData.setOnPreferenceClickListener(pref -> {
                new AlertDialog.Builder(requireContext())
                        .setTitle(R.string.clear_data_title)
                        .setMessage(R.string.clear_data_message)
                        .setNegativeButton(R.string.clear_data_cancel, null)
                        .setPositiveButton(R.string.clear_data_confirm, (dialog, which) -> clearLocalData())
                        .show();
                return true;
            });
        }

        Preference license = findPreference("license");
        if (license != null) {
            license.setOnPreferenceClickListener(pref -> {
                showLicenseDialog();
                return true;
            });
        }
        // 设置版本号
        String verName = GoUtils.getVersionName(FragmentSettings.this.getContext());
        Preference pfVersion = findPreference("setting_version");
        if (pfVersion != null) {
            pfVersion.setSummary(verName);
        }
    }

    private void showLicenseDialog() {
        String message = getString(R.string.license_legal_notice) + getString(R.string.project_url);
        new AlertDialog.Builder(requireContext())
                .setTitle("开源许可与版权")
                .setMessage(message)
                .setPositiveButton("GPL v3 全文", (d, w) -> showAssetTextDialog("GNU GPL v3.0", "LICENSE.txt"))
                .setNegativeButton("第三方组件许可", (d, w) -> showThirdPartyLicensesDialog())
                .setNeutralButton("获取源码", (d, w) -> {
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.project_url)));
                    try {
                        startActivity(intent);
                    } catch (Exception e) {
                        Toast.makeText(requireContext(), "未找到可打开网页的应用", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void showThirdPartyLicensesDialog() {
        String components = "随软件分发的开源组件（BSD / Apache 2.0）：\n"
                + "• MapLibre GL Native —— BSD 2-Clause（地图渲染）\n"
                + "• OkHttp / Okio（Square）—— Apache License 2.0\n"
                + "• Kotlin Standard Library（JetBrains）—— Apache License 2.0\n"
                + "• XLog（Elvis Hew）—— Apache License 2.0\n"
                + "• AndroidX 与 Material Components（Google）—— Apache License 2.0\n\n"
                + "地图瓦片来自天地图在线服务，适用天地图服务条款。";
        new AlertDialog.Builder(requireContext())
                .setTitle("第三方组件许可")
                .setMessage(components)
                .setPositiveButton("许可全文", (d, w) -> showAssetTextDialog("第三方许可全文", "LICENSE-THIRD-PARTY.txt"))
                .setNegativeButton("关闭", null)
                .show();
    }

    @SuppressWarnings("deprecation")
    private void showTiandituSecurityCodeDialog() {
        Context ctx = requireContext();
        String pkg = ctx.getPackageName();
        String sha1 = "未知";
        try {
            android.content.pm.PackageManager pm = ctx.getPackageManager();
            byte[] certBytes = new byte[0];
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                android.content.pm.PackageInfo pi = pm.getPackageInfo(pkg, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
                if (pi.signingInfo != null) {
                    android.content.pm.Signature[] certs = pi.signingInfo.getApkContentsSigners();
                    if (certs == null || certs.length == 0) certs = pi.signingInfo.getSigningCertificateHistory();
                    if (certs != null && certs.length > 0) certBytes = certs[0].toByteArray();
                }
            }
            if (certBytes.length == 0) {
                android.content.pm.PackageInfo pi = pm.getPackageInfo(pkg, android.content.pm.PackageManager.GET_SIGNATURES);
                if (pi.signatures != null && pi.signatures.length > 0) certBytes = pi.signatures[0].toByteArray();
            }
            if (certBytes.length > 0) {
                sha1 = formatSha1(java.security.MessageDigest.getInstance("SHA-1").digest(certBytes));
            }
        } catch (Exception e) {
            sha1 = "读取失败";
        }

        String url = TiandituMaps.TIANDITU_CONSOLE_URL;
        String msg = "本应用不内置公共地图 Key，可在这里查看你自己申请 Key 时需要填写的信息（官方申请入口：" + url + "）：\n\n"
                + "应用类型选「安卓端」。包名和签名 SHA1 是分开填写的，可点击下方对应按钮分别复制：\n\n"
                + "包名：\n" + pkg + "\n\n"
                + "发布版签名 SHA1：\n" + sha1 + "\n\n"
                + "注意：Release 正式包与 Debug 调试包签名不同，申请到的 Key 要和对应签名的安装包一起使用。";
        final String finalSha1 = sha1;
        new AlertDialog.Builder(ctx)
                .setTitle("天地图申请参数（包名与签名 SHA1）")
                .setMessage(msg)
                .setPositiveButton("复制包名", (d, w) -> copyToClipboard(ctx, pkg))
                .setNegativeButton("复制 SHA1", (d, w) -> copyToClipboard(ctx, finalSha1))
                .setNeutralButton("复制网址", (d, w) -> copyToClipboard(ctx, url))
                .show();
    }

    static String formatSha1(byte[] digest) {
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) {
            if (sb.length() > 0) sb.append(':');
            sb.append(String.format(java.util.Locale.ROOT, "%02X", b & 0xff));
        }
        return sb.toString();
    }

    private void copyToClipboard(Context ctx, String text) {
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("YunJing", text));
            Toast.makeText(ctx, "已复制：" + text, Toast.LENGTH_SHORT).show();
        }
    }

    private void showAssetTextDialog(String title, String assetName) {
        String text;
        try (InputStream in = requireContext().getAssets().open(assetName);
             Scanner scanner = new Scanner(in, "UTF-8")) {
            text = scanner.hasNext() ? scanner.useDelimiter("\\A").next() : "";
        } catch (IOException ex) {
            Toast.makeText(requireContext(), "无法打开许可文件", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(requireContext())
                .setTitle(title).setMessage(text).setPositiveButton("关闭", null).show();
    }

    private void clearLocalData() {
        Context context = requireContext();
        MainActivity.closeActiveInstance();
        context.stopService(new Intent(context, ServiceGo.class));
        LocalDataCleaner.clearAll(context);
        Intent intent = new Intent(context, WelcomeActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
    }
}
