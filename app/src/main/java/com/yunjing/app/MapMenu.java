package com.yunjing.app;

import android.app.Activity;
import android.view.Gravity;
import android.widget.*;

final class MapMenu extends ScrollView {
    private final LinearLayout column;
    private int dp(int v) { return Math.round(v * getContext().getResources().getDisplayMetrics().density); }
    private final androidx.drawerlayout.widget.DrawerLayout drawer;

    MapMenu(Activity a, androidx.drawerlayout.widget.DrawerLayout drawer) {
        super(a);
        this.drawer=drawer;
        setBackgroundColor(0xffffffff);
        setVerticalScrollBarEnabled(false);
        drawer.setScrimColor(0x52000000);
        int width=Math.min(dp(304),Math.round(getResources().getDisplayMetrics().widthPixels*.82f));
        drawer.addView(this,new androidx.drawerlayout.widget.DrawerLayout.LayoutParams(
                width,LayoutParams.MATCH_PARENT,Gravity.START));
        column=new LinearLayout(a);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(18),dp(14),dp(18),dp(18));
        addView(column);
        LinearLayout head=new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView brand=new ImageView(a);
        brand.setImageResource(R.drawable.ui_brand);
        head.addView(brand,dp(36),dp(36));
        TextView text=new TextView(a);
        text.setPaddingRelative(dp(10),0,0,0);
        text.setText(R.string.brand_wordmark);
        text.setTextColor(0xff142f28);
        text.setTextSize(15);
        text.setLetterSpacing(.075f);
        text.setIncludeFontPadding(false);
        text.setSingleLine();
        text.setTypeface(null,1);text.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(text,new LinearLayout.LayoutParams(0,dp(48),1));
        ImageButton close=new ImageButton(a);
        close.setImageResource(R.drawable.ui_close);close.setContentDescription("关闭");
        close.setBackgroundResource(R.drawable.ui_soft);close.setOnClickListener(v->drawer.closeDrawer(this));
        head.addView(close,dp(40),dp(40));
        column.addView(head);
    }

    void section(String title) {
        android.view.View rule=new android.view.View(getContext());
        rule.setBackgroundColor(0xffe3ebe6);
        LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(-1,dp(1));
        line.setMargins(dp(8),dp(10),dp(8),dp(10));
        column.addView(rule,line);
        TextView label=new TextView(getContext());
        label.setText(title);
        label.setTextSize(13);
        label.setTextColor(0xff527469);
        label.setTypeface(null,1);
        label.setPadding(dp(12),dp(2),0,dp(4));
        androidx.core.view.ViewCompat.setAccessibilityHeading(label,true);
        column.addView(label);
    }

    void option(String name,int icon,Runnable run) {
        TextView b=new TextView(getContext());
        b.setBackgroundResource(R.drawable.ui_touch);b.setPadding(dp(12),0,dp(12),0);
        b.setGravity(Gravity.CENTER_VERTICAL);b.setText(name);b.setTextColor(0xff142f28);
        b.setTextSize(14);b.setTypeface(null,1);b.setCompoundDrawablePadding(dp(12));
        b.setCompoundDrawablesWithIntrinsicBounds(icon,0,icon==R.drawable.ui_external?0:R.drawable.ui_right,0);
        b.setOnClickListener(v->{drawer.closeDrawer(this);run.run();});
        column.addView(b,-1,dp(52));
    }
}
