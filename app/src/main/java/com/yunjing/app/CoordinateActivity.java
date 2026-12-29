package com.yunjing.app;

import android.app.Activity;
import android.app.AppOpsManager;
import android.content.Intent;
import android.os.*;
import android.widget.*;
import android.view.View;
import com.yunjing.app.service.RunPath;
import com.yunjing.app.service.ServiceGo;
import java.util.Locale;

public class CoordinateActivity extends Activity {
    private EditText points, speed;
    private TextView message;
    private Button control;
    private boolean active;
    private int session;
    private int dp(int v) { return Math.round(v*getResources().getDisplayMetrics().density); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (!GoApplication.hasPrivacyConsent(this)) {
            startActivity(new Intent(this, WelcomeActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
            return;
        }
        ScrollView page=new ScrollView(this);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22),dp(28),dp(22),dp(24));
        page.addView(box);
        TextView title=new TextView(this);
        title.setText("单程路线"); title.setTextSize(26); box.addView(title);
        TextView help=new TextView(this);
        help.setText("无需地图密钥 · WGS84 坐标\n每行输入 经度,纬度，至少两个点。示例约 30 米，开始后会更改本机模拟位置。");
        help.setPadding(0,dp(12),0,dp(12)); box.addView(help);
        points=new EditText(this);
        points.setMinLines(3);
        points.setText(getPreferences(0).getString("points","116.390000,39.900000\n116.390180,39.900000\n116.390180,39.900135"));
        box.addView(points);
        TextView label=new TextView(this);label.setText("速度（米/秒）"); box.addView(label);
        speed=new EditText(this);
        speed.setInputType(8194);speed.setText(getPreferences(0).getString("speed","3.0"));box.addView(speed);
        control=new Button(this); control.setText("开始单程"); box.addView(control);
        message=new TextView(this); message.setTextSize(16); message.setPadding(0,dp(16),0,dp(12)); box.addView(message);
        Button back=new Button(this);back.setText("返回首页");back.setOnClickListener(v->finish());box.addView(back);
        control.setOnClickListener(v->{ if(active) stop("已手动停止"); else start(); });
        title.setTextColor(0xff073e32);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        control.setBackgroundResource(R.drawable.ui_primary);
        control.setTextColor(0xffffffff);
        back.setBackgroundResource(R.drawable.ui_soft);
        back.setTextColor(0xff073e32);
        page.setBackgroundResource(R.drawable.ui_bar);
        setContentView(page);
        getWindow().setLayout(Math.min(dp(440),getResources().getDisplayMetrics().widthPixels), -2);
        setFinishOnTouchOutside(true);
    }

    private void start(){
        String raw=points.getText().toString().trim();
        String[] lines=raw.split("\\r?\\n");
        if(lines.length>RunPath.LIMIT){message.setText("最多 512 个点");return;}
        double[] xy=new double[lines.length*2];
        try {
            int i=0;
            for(String row:lines){
                String[] pair=row.trim().split("[,，]",-1);
                if(pair.length!=2)throw new NumberFormatException();
                xy[i++]=Double.parseDouble(pair[0]);xy[i++]=Double.parseDouble(pair[1]);
            }
            double v=Double.parseDouble(speed.getText().toString().replace(',','.'));
            RunPath path=new RunPath(xy,v,0);
            AppOpsManager ops=getSystemService(AppOpsManager.class);
            if(ops.checkOpNoThrow("android:mock_location",android.os.Process.myUid(),getPackageName())!=AppOpsManager.MODE_ALLOWED) {
                message.setText("请先在开发者选项中将「YunJing」选为模拟位置信息应用");return;
            }
            final int token=++session;
            ResultReceiver receiver=new ResultReceiver(new Handler(Looper.getMainLooper())){
                @Override protected void onReceiveResult(int code,Bundle data){
                    if(token==session && active && !isDestroyed())stop(code==1?"已到终点，模拟已停止":"位置写入失败，已停止");
                }
            };
            Intent job=new Intent(this,ServiceGo.class).putExtra("run_points",xy).putExtra("run_speed",v)
                .putExtra("run_result",receiver).putExtra("coordinates",true)
                .putExtra(MainActivity.LNG_MSG_ID,xy[0]).putExtra(MainActivity.LAT_MSG_ID,xy[1]);
            startForegroundService(job);
            active=true;points.setEnabled(false);speed.setEnabled(false);control.setText("停止路线");
            getPreferences(0).edit().putString("points",raw).putString("speed",Double.toString(v)).apply();
            message.setText(String.format(Locale.CHINA,"运行中 · %.1f 米 · 预计 %.1f 秒",path.length,path.length/v));
        } catch(NumberFormatException e) { message.setText("请检查经纬度和速度格式"); }
        catch(IllegalArgumentException e){message.setText(e.getMessage());}
        catch(SecurityException | IllegalStateException e){message.setText("未能启动，请检查模拟位置权限");}
    }
    private void stop(String status) {
        active=false;session++;
        stopService(new Intent(this,ServiceGo.class));
        points.setEnabled(true);speed.setEnabled(true);control.setText("开始单程"); message.setText(status);
    }
    @Override protected void onResume(){
        super.onResume();
        if (!GoApplication.hasPrivacyConsent(this)) {
            if (active) stop("已停止");
            startActivity(new Intent(this, WelcomeActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
        }
    }
    @Override protected void onDestroy(){if(active)stop("已停止");super.onDestroy();}
}
