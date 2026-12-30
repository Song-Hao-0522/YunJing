package com.yunjing.app;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.EditTextPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreferenceCompat;

import com.yunjing.app.service.ServiceGo;
import com.yunjing.app.utils.GoUtils;

import java.io.IOException;
import java.io.InputStream;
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

        Preference manualUpdate = findPreference("manual_check_update");
        if (manualUpdate != null) {
            manualUpdate.setOnPreferenceClickListener(pref -> {
                com.yunjing.app.utils.UpdateChecker.checkManual(requireActivity());
                return true;
            });
        }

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
        android.view.View content = getLayoutInflater().inflate(R.layout.dialog_license, null);
        android.widget.TextView text = content.findViewById(R.id.licenseBody);
        text.setText(message);
        AlertDialog dialog = new AlertDialog.Builder(requireContext()).setView(content).create();
        content.findViewById(R.id.licenseGpl).setOnClickListener(v -> {
            dialog.dismiss();
            showAssetTextDialog("GNU GPL v3.0", "LICENSE.txt");
        });
        content.findViewById(R.id.licenseThirdParty).setOnClickListener(v -> {
            dialog.dismiss();
            showThirdPartyLicensesDialog();
        });
        content.findViewById(R.id.licenseSource).setOnClickListener(v -> {
            dialog.dismiss();
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.project_url))));
            } catch (android.content.ActivityNotFoundException e) {
                Toast.makeText(requireContext(), "未找到可打开网页的应用", Toast.LENGTH_SHORT).show();
            }
        });
        dialog.show();
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        dialog.getWindow().setLayout(Math.min(dm.widthPixels, Math.round(504*dm.density)),
                Math.round(dm.heightPixels*.88f));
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
