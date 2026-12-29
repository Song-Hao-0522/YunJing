package com.yunjing.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.AppOpsManager;
import android.content.Context;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAppOpsManager;

@RunWith(RobolectricTestRunner.class)
public class CoordinateActivityTest {

    @Before
    public void setUp() {
        GoApplication.savePrivacyConsent(RuntimeEnvironment.getApplication(), true, true);
    }

    private static TextView findTextViewWith(android.view.View root, String needle) {
        if (root instanceof TextView && ((TextView) root).getText().toString().contains(needle)) return (TextView) root;
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView t = findTextViewWith(g.getChildAt(i), needle);
                if (t != null) return t;
            }
        }
        return null;
    }

    @Test
    public void invalidCoordinateFormatShowsFriendlyError() {
        ActivityController<CoordinateActivity> c = Robolectric.buildActivity(CoordinateActivity.class).setup();
        CoordinateActivity a = c.get();
        EditText pts = (EditText) findEditWith(a.getWindow().getDecorView(), "116.390000,39.900000");
        assertNotNull(pts);
        pts.setText("116.39,not-a-number");
        clickButtonWith(a.getWindow().getDecorView(), "开始单程");
        assertNotNull(findTextViewWith(a.getWindow().getDecorView(), "请检查经纬度和速度格式"));
        c.destroy();
    }

    @Test
    public void mockLocationPermissionPromptUsesEnglishAppName() {
        AppOpsManager ops = (AppOpsManager) RuntimeEnvironment.getApplication().getSystemService(Context.APP_OPS_SERVICE);
        ShadowAppOpsManager shadowOps = Shadows.shadowOf(ops);
        shadowOps.setMode("android:mock_location", RuntimeEnvironment.getApplication().getApplicationInfo().uid,
                RuntimeEnvironment.getApplication().getPackageName(), AppOpsManager.MODE_IGNORED);

        ActivityController<CoordinateActivity> c = Robolectric.buildActivity(CoordinateActivity.class).setup();
        CoordinateActivity a = c.get();
        clickButtonWith(a.getWindow().getDecorView(), "开始单程");
        TextView msg = findTextViewWith(a.getWindow().getDecorView(), "YunJing");
        assertNotNull(msg);
        assertTrue(msg.getText().toString().contains("「YunJing」"));
        c.destroy();
    }

    private static EditText findEditWith(android.view.View root, String text) {
        if (root instanceof EditText && ((EditText) root).getText().toString().contains(text)) return (EditText) root;
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                EditText e = findEditWith(g.getChildAt(i), text);
                if (e != null) return e;
            }
        }
        return null;
    }

    private static void clickButtonWith(android.view.View root, String label) {
        if (root instanceof Button && ((Button) root).getText().toString().equals(label)) {
            root.performClick();
            return;
        }
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) clickButtonWith(g.getChildAt(i), label);
        }
    }
}
