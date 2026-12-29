package com.yunjing.app;

import android.content.Context;
import android.content.Intent;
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
        String components = "以下开源组件适用 Apache License 2.0：\n"
                + "• Kotlin Standard Library — JetBrains\n"
                + "• XLog — Elvis Hew\n"
                + "• AndroidX (AppCompat / Preference / Lifecycle 等) — Google\n"
                + "• Material Components for Android — Google\n\n"
                + "另：百度地图 SDK 与百度定位 SDK 为专有闭源组件，适用百度地图开放平台服务条款。";
        new AlertDialog.Builder(requireContext())
                .setTitle("第三方组件许可")
                .setMessage(components)
                .setPositiveButton("Apache-2.0 全文", (d, w) -> showAssetTextDialog("Apache License 2.0", "LICENSE-APACHE-2.0.txt"))
                .setNegativeButton("关闭", null)
                .show();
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
