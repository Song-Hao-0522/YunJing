package com.yunjing.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.method.MovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.URLSpan;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;

import com.yunjing.app.service.ServiceGo;
import com.yunjing.app.utils.GoUtils;

import java.util.ArrayList;

public class WelcomeActivity extends AppCompatActivity {
    private static final int SDK_PERMISSION_REQUEST = 127;
    private static final String BAIDU_PRIVACY_URL =
            "https://lbs.tianditu.gov.cn/authorization/authorization.html";
    private static final String BAIDU_TERMS_URL =
            "https://www.tianditu.gov.cn/about/service";

    private final ArrayList<String> reqPermissions = new ArrayList<>();
    private CheckBox checkBox;
    private Boolean mAgreement;
    private Boolean mPrivacy;
    private boolean updatingCheckBox;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // A launcher tap can start another welcome page above an existing map or sheet.
        Intent launch = getIntent();
        if (Intent.ACTION_MAIN.equals(launch.getAction()) && launch.hasCategory(Intent.CATEGORY_LAUNCHER)
                && !isTaskRoot()) {
            finish();
            return;
        }

        setContentView(R.layout.activity_welcome);
        getWindow().setStatusBarColor(android.graphics.Color.rgb(0, 42, 24));

        // 生成默认参数的值（一定要尽可能早的调用，因为后续有些界面可能需要使用参数）
        PreferenceManager.setDefaultValues(this, R.xml.preferences_main, false);
        ((GoApplication) getApplication()).applyLoggingEnabled(
                !PreferenceManager.getDefaultSharedPreferences(this)
                        .getBoolean("setting_log_off", false));

        Button startBtn = findViewById(R.id.startButton);
        Button directBtn = findViewById(R.id.coords);
        PositionPanel.label(startBtn, R.drawable.ui_send, startBtn.getText().toString());
        PositionPanel.label(directBtn, R.drawable.ui_route, directBtn.getText().toString());
        startBtn.setOnClickListener(v -> startMainActivity());

        directBtn.setOnClickListener(v -> startCoordinateActivity());
        checkAgreementAndPrivacy();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        if (requestCode == SDK_PERMISSION_REQUEST) {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED) {
                startMainActivity();
            } else {
                GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_permission));
            }
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    private void checkDefaultPermissions() {
        reqPermissions.clear();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            reqPermissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            reqPermissions.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (!reqPermissions.isEmpty()) {
            requestPermissions(reqPermissions.toArray(new String[0]), SDK_PERMISSION_REQUEST);
        }
    }

    private boolean hasFullConsent() {
        return Boolean.TRUE.equals(mAgreement) && Boolean.TRUE.equals(mPrivacy);
    }

    private void startCoordinateActivity() {
        if (!hasFullConsent()) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_agreement));
            return;
        }
        startActivity(new Intent(this, CoordinateActivity.class));
    }

    private void startMainActivity() {
        if (!hasFullConsent()) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_agreement));
            return;
        }
        if (!com.yunjing.app.utils.TiandituMaps.hasMapKey(this)) {
            com.yunjing.app.utils.TiandituMaps.showKeyInputDialog(this, this::startMainActivity);
            return;
        }
        if (!GoUtils.isNetworkAvailable(this)) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_network));
            return;
        }
        if (!GoUtils.isGpsOpened(this)) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_gps));
            return;
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            checkDefaultPermissions();
            return;
        }
        ((GoApplication) getApplication()).initMap();
        startActivity(new Intent(WelcomeActivity.this, MainActivity.class));
        WelcomeActivity.this.finish();
    }

    private void persistConsent() {
        boolean accepted = hasFullConsent();
        GoApplication.savePrivacyConsent(this,
                Boolean.TRUE.equals(mAgreement), Boolean.TRUE.equals(mPrivacy));
        updatingCheckBox = true;
        checkBox.setChecked(accepted);
        updatingCheckBox = false;
        if (!accepted) {
            MainActivity.closeActiveInstance();
            stopService(new Intent(this, ServiceGo.class));
        }
    }

    private void showAgreementDialog() {
        final AlertDialog alertDialog = new AlertDialog.Builder(this).create();
        alertDialog.show();
        alertDialog.setCanceledOnTouchOutside(true);
        alertDialog.setOnCancelListener(dialog -> persistConsent());
        Window window = alertDialog.getWindow();
        if (window != null) {
            window.setContentView(R.layout.user_agreement);
            window.setGravity(Gravity.CENTER);
            window.setWindowAnimations(R.style.DialogAnimFadeInFadeOut);

            TextView tvContent = window.findViewById(R.id.tv_content);
            Button tvCancel = window.findViewById(R.id.tv_cancel);
            Button tvAgree = window.findViewById(R.id.tv_agree);
            SpannableStringBuilder ssb = new SpannableStringBuilder(
                    getResources().getString(R.string.app_agreement_content));
            tvContent.setMovementMethod(LinkMovementMethod.getInstance());
            tvContent.setText(ssb, TextView.BufferType.SPANNABLE);

            tvCancel.setOnClickListener(v -> {
                mAgreement = false;
                persistConsent();
                alertDialog.cancel();
            });

            tvAgree.setOnClickListener(v -> {
                mAgreement = true;
                persistConsent();
                alertDialog.cancel();
            });
        }
    }

    private void showPrivacyDialog() {
        final AlertDialog alertDialog = new AlertDialog.Builder(this).create();
        alertDialog.show();
        alertDialog.setCanceledOnTouchOutside(true);
        alertDialog.setOnCancelListener(dialog -> persistConsent());
        Window window = alertDialog.getWindow();
        if (window != null) {
            window.setContentView(R.layout.user_privacy);
            window.setGravity(Gravity.CENTER);
            window.setWindowAnimations(R.style.DialogAnimFadeInFadeOut);

            TextView tvContent = window.findViewById(R.id.tv_content);
            Button tvCancel = window.findViewById(R.id.tv_cancel);
            Button tvAgree = window.findViewById(R.id.tv_agree);
            SpannableStringBuilder ssb = new SpannableStringBuilder(
                    getResources().getString(R.string.app_privacy_content));
            addUrlSpan(ssb, BAIDU_PRIVACY_URL);
            addUrlSpan(ssb, BAIDU_TERMS_URL);
            tvContent.setMovementMethod(LinkMovementMethod.getInstance());
            tvContent.setText(ssb, TextView.BufferType.SPANNABLE);

            tvCancel.setOnClickListener(v -> {
                mPrivacy = false;
                persistConsent();
                alertDialog.cancel();
            });

            tvAgree.setOnClickListener(v -> {
                mPrivacy = true;
                persistConsent();
                alertDialog.cancel();
            });
        }
    }

    private void addUrlSpan(SpannableStringBuilder ssb, String url) {
        String text = ssb.toString();
        int start = text.indexOf(url);
        while (start >= 0) {
            ssb.setSpan(new URLSpan(url), start, start + url.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            start = text.indexOf(url, start + url.length());
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void checkAgreementAndPrivacy() {
        mPrivacy = GoApplication.isPrivacyAccepted(this);
        mAgreement = GoApplication.isAgreementAccepted(this);

        checkBox = findViewById(R.id.check_agreement);
        // 拦截 CheckBox 的触摸事件，保证文字中的协议链接可以点击
        checkBox.setOnTouchListener((v, event) -> {
            if (v instanceof TextView) {
                TextView text = (TextView) v;
                MovementMethod method = text.getMovementMethod();
                if (method != null && text.getText() instanceof Spannable
                        && event.getAction() == MotionEvent.ACTION_UP) {
                    if (method.onTouchEvent(text, (Spannable) text.getText(), event)) {
                        event.setAction(MotionEvent.ACTION_CANCEL);
                    }
                }
            }
            return false;
        });
        checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updatingCheckBox) {
                return;
            }
            if (isChecked) {
                if (!hasFullConsent()) {
                    GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_read));
                    updatingCheckBox = true;
                    checkBox.setChecked(false);
                    updatingCheckBox = false;
                }
            } else {
                mPrivacy = false;
                mAgreement = false;
                persistConsent();
            }
        });

        String str = getString(R.string.app_agreement_privacy);
        SpannableStringBuilder builder = getSpannableStringBuilder(str);

        checkBox.setText(builder);
        checkBox.setMovementMethod(LinkMovementMethod.getInstance());

        updatingCheckBox = true;
        checkBox.setChecked(hasFullConsent());
        updatingCheckBox = false;
    }

    @NonNull
    private SpannableStringBuilder getSpannableStringBuilder(String str) {
        SpannableStringBuilder builder = new SpannableStringBuilder(str);
        ClickableSpan clickSpanAgreement = new ClickableSpan() {
            @Override
            public void onClick(@NonNull View widget) {
                showAgreementDialog();
            }

            @Override
            public void updateDrawState(@NonNull TextPaint ds) {
                ds.setColor(getResources().getColor(R.color.colorPrimary, WelcomeActivity.this.getTheme()));
                ds.setUnderlineText(false);
            }
        };
        int agreementStart = str.indexOf("《");
        int agreementEnd = str.indexOf("》") + 1;
        if (agreementStart >= 0 && agreementEnd > agreementStart) {
            builder.setSpan(clickSpanAgreement, agreementStart, agreementEnd,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        ClickableSpan clickSpanPrivacy = new ClickableSpan() {
            @Override
            public void onClick(@NonNull View widget) {
                showPrivacyDialog();
            }

            @Override
            public void updateDrawState(@NonNull TextPaint ds) {
                ds.setColor(getResources().getColor(R.color.colorPrimary, WelcomeActivity.this.getTheme()));
                ds.setUnderlineText(false);
            }
        };
        int privacyStart = str.indexOf("《", agreementEnd);
        int privacyEnd = str.indexOf("》", agreementEnd) + 1;
        if (privacyStart >= 0 && privacyEnd > privacyStart) {
            builder.setSpan(clickSpanPrivacy, privacyStart, privacyEnd,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return builder;
    }
}
