package com.yunjing.app;

import android.app.Activity;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

final class RouteFloat {
    private final WindowManager wm;
    private final LinearLayout row;
    private final TextView label,play,stop;
    private final String name;
    private final WindowManager.LayoutParams params;
    private int x,y;
    private float downX,downY;
    private int segment;
    private int dp(int n){return Math.round(n*row.getResources().getDisplayMetrics().density);}
    private TextView button(String text,int color){
        TextView t=new TextView(row.getContext());
        t.setSingleLine();t.setText(text);t.setTextSize(13);t.setTextColor(color);
        t.setGravity(Gravity.CENTER);t.setPadding(dp(7),0,dp(7),0);
        row.addView(t,-2,dp(46));return t;
    }
    RouteFloat(Activity owner,String title,Runnable toggle,Runnable cancel){
        name=title;
        wm=owner.getWindowManager();
        row=new LinearLayout(owner);
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(0xf500756b);bg.setCornerRadius(dp(15));
        row.setBackground(bg);row.setElevation(dp(6));
        label=button("⠿ "+name,-1);
        row.setBaselineAligned(false);
        // Only the progress label yields space to the two actions.
        label.setLayoutParams(new LinearLayout.LayoutParams(0,dp(46),1));
        label.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        play=button("开始",-1);stop=button("取消",0xffffe8df);
        play.setOnClickListener(v->toggle.run());
        stop.setOnClickListener(v->cancel.run());
        int width=Math.min(dp(322),owner.getResources().getDisplayMetrics().widthPixels-dp(24));
        params=new WindowManager.LayoutParams(width,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.TOP|Gravity.START;
        params.x=dp(12);params.y=dp(105);
        label.setOnTouchListener((v,e)->{
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    x=params.x;y=params.y;downX=e.getRawX();downY=e.getRawY();break;
                case MotionEvent.ACTION_MOVE:
                    params.x=Math.max(0,Math.min(row.getResources().getDisplayMetrics().widthPixels-row.getWidth(),x+Math.round(e.getRawX()-downX)));
                    params.y=Math.max(0,Math.min(row.getResources().getDisplayMetrics().heightPixels-row.getHeight(),y+Math.round(e.getRawY()-downY)));
                    wm.updateViewLayout(row,params);break;
            }
            return true;
        });
        wm.addView(row,params);
    }
    void progress(int next,int count){
        if(segment==next)return;
        segment=next;
        label.setText("⠿ "+next+" → "+(next+1)+" / "+count);
    }
    void state(boolean running,boolean paused){
        boolean compact = params.width < dp(304) * row.getResources().getConfiguration().fontScale;
        play.setText(!running?"开始":paused?(compact?"继续":"已暂停 · 继续"):(compact?"暂停":"运行中 · 暂停"));
        android.graphics.drawable.Drawable icon=row.getContext().getDrawable(paused?R.drawable.ic_lock_open:R.drawable.ic_lock_close).mutate();
        icon.setTint(0xffffffff);icon.setBounds(0,0,dp(19),dp(19));
        play.setCompoundDrawablePadding(dp(4));
        play.setCompoundDrawables(running?icon:null,null,null,null);
        stop.setText(running && compact?"停止":running?"■ 停止":"取消");
    }
    void close(){wm.removeViewImmediate(row);}
}
