package com.yunjing.app;

import android.content.Context;

import androidx.preference.PreferenceManager;

import java.io.File;

/**
 * 清理应用保存在本机的路线、历史、设置、同意记录和旧日志。
 */
final class LocalDataCleaner {
    private static final String[] PREF_FILES = {
            GoApplication.CONSENT_PREFS,
            "saved_run_paths_v1",
            "route_ui",
            "com.yunjing.app.CoordinateActivity",
            "com.zcshou.gogogo.CoordinateActivity"
    };
    private static final String[] DATABASE_FILES = {
            "HistoryLocation.db",
            "HistorySearch.db"
    };

    private LocalDataCleaner() {
    }

    static void clearAll(Context context) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit();
        for (String name : PREF_FILES) {
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit();
        }

        for (String database : DATABASE_FILES) {
            context.deleteDatabase(database);
        }

        File logDir = context.getExternalFilesDir("Logs");
        if (logDir != null) {
            File logFile = new File(logDir, "YunJing.log");
            if (logFile.exists()) {
                logFile.delete();
            }
            String[] remaining = logDir.list();
            if (remaining != null && remaining.length == 0) {
                logDir.delete();
            }
        }
    }
}
