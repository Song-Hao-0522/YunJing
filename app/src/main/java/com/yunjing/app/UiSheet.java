package com.yunjing.app;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.*;

final class UiSheet extends Dialog {
    private final LinearLayout column;
    private int dp(int v) { return Math.round(v * getContext().getResources().getDisplayMetrics().density); }
    UiSheet(Activity a,String title) {
        super(a);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setCanceledOnTouchOutside(true);
        Window w=getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setDimAmount(.32f);
        boolean land=a.getResources().getConfiguration().orientation==2;
        w.setGravity(land?Gravity.CENTER:Gravity.BOTTOM);
        ScrollView sc=new ScrollView(a);
        sc.setBackgroundResource(land?R.drawable.ui_bar:R.drawable.ui_sheet);
        column=new LinearLayout(a);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(18),dp(14),dp(18),dp(18));
        sc.addView(column);
        LinearLayout head=new LinearLayout(a);
        TextView text=new TextView(a);
        text.setText(title);text.setTextColor(0xff142f28);text.setTextSize(21);
        text.setTypeface(null,1);text.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(text,new LinearLayout.LayoutParams(0,dp(48),1));
        ImageButton close=new ImageButton(a);
        close.setImageResource(R.drawable.ui_close);close.setContentDescription("关闭");
        close.setBackgroundResource(R.drawable.ui_soft);close.setOnClickListener(v->dismiss());
        head.addView(close,dp(40),dp(40));
        column.addView(head);
        setContentView(sc);
        w.setLayout(land?Math.min(dp(440),a.getResources().getDisplayMetrics().widthPixels-dp(26)):-1,-2);
    }
    /** Keep the existing activity and its lifecycle, present it with the same sheet chrome. */
    static void page(Activity a, String title, int layout, Runnable clear) {
        int width=a.getResources().getDisplayMetrics().widthPixels;
        int height=a.getResources().getDisplayMetrics().heightPixels;
        boolean land=width>height;
        float d=a.getResources().getDisplayMetrics().density;
        LinearLayout content=new LinearLayout(a);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackgroundResource(land?R.drawable.ui_bar:R.drawable.ui_sheet);
        int pad=Math.round(16*d);
        content.setPadding(pad,pad,pad,pad);
        LinearLayout header=new LinearLayout(a);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView text=new TextView(a);
        text.setText(title);text.setTextColor(0xff142f28);text.setTextSize(21);text.setTypeface(null,1);
        header.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        if(clear!=null) {
            TextView reset=new TextView(a);
            reset.setText("清空");reset.setTextColor(0xffb83e32);
            reset.setPadding(pad,0,pad,0);reset.setGravity(Gravity.CENTER);
            reset.setBackgroundResource(R.drawable.ui_touch);reset.setOnClickListener(v->clear.run());
            header.addView(reset,-2,Math.round(42*d));
        }
        ImageButton close=new ImageButton(a);
        close.setImageResource(R.drawable.ui_close);close.setContentDescription("关闭");
        close.setBackgroundResource(R.drawable.ui_soft);close.setOnClickListener(v->a.finish());
        header.addView(close,Math.round(40*d),Math.round(40*d));
        content.addView(header,-1,Math.round(48*d));
        View body=a.getLayoutInflater().inflate(layout,content,false);
        content.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        a.setContentView(content);
        Window w=a.getWindow();
        w.setGravity(land?Gravity.CENTER:Gravity.BOTTOM);
        w.setLayout(land?Math.min(Math.round(440*d),width-pad*2):-1,Math.round(height*(land?.86f:.78f)));
        a.setFinishOnTouchOutside(true);
    }

    void option(String name,int icon,Runnable run) {
        TextView b=new TextView(getContext());
        b.setBackgroundResource(R.drawable.ui_touch);b.setPadding(dp(12),0,dp(12),0);
        b.setGravity(Gravity.CENTER_VERTICAL);b.setText(name);b.setTextColor(0xff142f28);
        b.setTextSize(14);b.setTypeface(null,1);b.setCompoundDrawablePadding(dp(12));
        b.setCompoundDrawablesWithIntrinsicBounds(icon,0,R.drawable.ui_right,0);
        b.setOnClickListener(v->{dismiss();run.run();});
        column.addView(b,-1,dp(52));
    }
}
