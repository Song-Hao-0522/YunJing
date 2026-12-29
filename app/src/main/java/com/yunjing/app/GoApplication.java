package com.yunjing.app;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.baidu.location.LocationClient;
import com.baidu.mapapi.CoordType;
import com.baidu.mapapi.SDKInitializer;
import com.elvishew.xlog.LogConfiguration;
import com.elvishew.xlog.LogLevel;
import com.elvishew.xlog.XLog;
import com.elvishew.xlog.printer.ConsolePrinter;

public class GoApplication extends Application {
    public static final String APP_NAME = "YunJing";
    public static final String CONSENT_PREFS = "KEY_ACCEPT_AGREEMENT";
    public static final String KEY_ACCEPT_AGREEMENT = "KEY_ACCEPT_AGREEMENT";
    public static final String KEY_ACCEPT_PRIVACY = "KEY_ACCEPT_PRIVACY";

    private boolean ready;

    @Override
    public void onCreate() {
        super.onCreate();

        boolean logEnabled = !PreferenceManager.getDefaultSharedPreferences(this)
                .getBoolean("setting_log_off", false);
        initXlog(logEnabled);
        // 百度 SDK 在用户完整同意隐私政策并真正进入地图页时才初始化，不在进程启动时提前初始化
    }

    /**
     * 判断用户是否已完整同意用户协议和隐私政策。
     *
     * @param context 应用上下文
     * @return 两项均已同意时返回 true
     */
    public static boolean hasPrivacyConsent(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(CONSENT_PREFS, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_ACCEPT_AGREEMENT, false)
                && prefs.getBoolean(KEY_ACCEPT_PRIVACY, false);
    }

    public static boolean isAgreementAccepted(Context context) {
        return context.getSharedPreferences(CONSENT_PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ACCEPT_AGREEMENT, false);
    }

    public static boolean isPrivacyAccepted(Context context) {
        return context.getSharedPreferences(CONSENT_PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ACCEPT_PRIVACY, false);
    }

    /**
     * 持久化协议与隐私的同意状态，每次状态变化都必须调用。
     *
     * @param context   应用上下文
     * @param agreement 是否同意用户协议
     * @param privacy   是否同意隐私政策
     */
    public static void savePrivacyConsent(Context context, boolean agreement, boolean privacy) {
        context.getSharedPreferences(CONSENT_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ACCEPT_AGREEMENT, agreement)
                .putBoolean(KEY_ACCEPT_PRIVACY, privacy)
                .commit();
    }

    public static boolean hasMapKey() {
        return BuildConfig.MAPS_API_KEY != null && !BuildConfig.MAPS_API_KEY.trim().isEmpty();
    }

    /**
     * 仅在完整同意隐私政策且已注入地图 AK 后初始化百度地图与定位 SDK。
     */
    public void initMap() {
        if (ready) {
            return;
        }
        String key = BuildConfig.MAPS_API_KEY == null ? "" : BuildConfig.MAPS_API_KEY.trim();
        if (key.isEmpty() || !hasPrivacyConsent(this)) {
            return;
        }
        // 百度地图 7.5 开始，要求必须同意隐私政策，默认为 false
        SDKInitializer.setAgreePrivacy(this, true);
        // 百度定位 7.5 开始，要求必须同意隐私政策，默认为 false（定位需要单独设置）
        LocationClient.setAgreePrivacy(true);
        SDKInitializer.setApiKey(key);
        // 在使用 SDK 各组间之前初始化 context 信息，传入 ApplicationContext
        SDKInitializer.initialize(this);

        SDKInitializer.setCoordType(CoordType.BD09LL);
        ready = true;
    }

    /**
     * 根据设置开关控制控制台日志；位置等敏感信息不写入日志。
     *
     * @param enabled 是否输出日志
     */
    public void applyLoggingEnabled(boolean enabled) {
        initXlog(enabled);
    }

    private void initXlog(boolean enabled) {
        LogConfiguration config = new LogConfiguration.Builder()
                .logLevel(enabled ? LogLevel.ALL : LogLevel.NONE)
                .tag(APP_NAME)
                .build();
        // 只输出到控制台，不写入外部日志文件
        XLog.init(config, new ConsolePrinter());
    }
}
