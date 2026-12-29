package com.yunjing.app;

import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.Consumer;

/** The map pages share the same native toolbar, card and navigation geometry. */
final class RoutePanels extends FrameLayout {
    private final LinearLayout bar, card, stats;
    private final TextView name, action, secondary, primary, status;
    private final ImageButton back;
    private final TextView[] values = new TextView[4];
    private final LinearLayout liveActions;
    private final TextView[] captions = new TextView[4];
    private final View meter;
    private final View progress;
    private boolean editing, running, empty, paused;

    private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }

    RoutePanels(MainActivity host, Consumer<String> send) {
        super(host);
        inflate(host,R.layout.map_panels,this);
        bar = findViewById(R.id.positionBar);
        card = findViewById(R.id.pointCard);
        findViewById(R.id.RadioGroupMapType).setVisibility(GONE);
        findViewById(R.id.locate_lock).setContentDescription("显示整条路线");
        MapPanels.bind(this,host::openMenu,()->send.accept("fit"),()->send.accept("in"),()->send.accept("out"));
        MapPanels.bindTabs(this,true,()->send.accept("pos"),()->send.accept("list"));

        // Keep the menu and divider, replace the position wordmark and history action.
        for(int i=2;i<bar.getChildCount();i++) bar.getChildAt(i).setVisibility(GONE);
        back = new ImageButton(host);
        back.setImageResource(R.drawable.ui_back);
        back.setContentDescription("返回");
        back.setBackgroundResource(R.drawable.ui_touch);
        back.setOnClickListener(v->send.accept("list"));
        bar.addView(back,dp(32),dp(36));
        FrameLayout slot = new FrameLayout(host);
        bar.addView(slot,new LinearLayout.LayoutParams(0,-1,1));
        name = text(14,true);
        name.setBackgroundResource(R.drawable.ui_touch);
        name.setPadding(dp(10),0,dp(10),0);
        name.setCompoundDrawablePadding(dp(6));
        name.setOnClickListener(v->send.accept(editing?"name":"routes"));
        slot.addView(name,new FrameLayout.LayoutParams(-2,-1,Gravity.START|Gravity.CENTER_VERTICAL));
        status = text(11,true);
        status.setTextColor(0xff08785d);
        status.setPadding(dp(4),0,dp(6),0);
        bar.addView(status);
        action = text(14,true);
        action.setPadding(dp(10),0,dp(10),0);
        action.setOnClickListener(v->send.accept(editing?"save":running?"toggle":"new"));
        bar.addView(action,-2,dp(40));

        findViewById(R.id.copyPoint).setVisibility(GONE);
        ((TextView)findViewById(R.id.placeName)).setText("还没有路线");
        ((TextView)findViewById(R.id.placeCoordinate)).setText("新建路线，在地图上按顺序加点。");
        stats = new LinearLayout(host);
        String[] titles={"节点","总距离","速度","预计用时"};
        for(int i=0;i<titles.length;i++){
            LinearLayout col = new LinearLayout(host);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_VERTICAL);
            TextView title = text(12,false);
            captions[i]=title;
            title.setText(titles[i]);
            title.setTextColor(0xff657770);
            col.addView(title);
            values[i]=text(17,true);
            col.addView(values[i]);
            stats.addView(col,new LinearLayout.LayoutParams(0,-1,1));
        }
        card.addView(stats,1,new LinearLayout.LayoutParams(-1,dp(45)));
        FrameLayout track = new FrameLayout(host);
        track.setBackgroundColor(0xffe6eee8);
        progress = new View(host);
        progress.setBackgroundColor(0xff168358);
        progress.setPivotX(0);
        track.addView(progress,-1,-1);
        meter=track;
        LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(-1,dp(4));
        line.topMargin=dp(7);
        card.addView(track,line);
        liveActions=new LinearLayout(host);
        String[] labels={"走路","跑步","骑车","自定义","停止"};
        String[] events={"walk","run","bike","liveSpeed","end"};
        for(int i=0;i<labels.length;i++){
            TextView button=text(12,true);
            button.setText(labels[i]);
            String event=events[i];
            button.setOnClickListener(v->send.accept(event));
            button.setBackgroundResource(i==4?R.drawable.ui_danger:R.drawable.ui_soft);
            button.setTextColor(i==4?0xffb83e32:0xff073e32);
            LinearLayout.LayoutParams item=new LinearLayout.LayoutParams(0,-1,1);
            if(i>0)item.setMarginStart(dp(4));
            liveActions.addView(button,item);
        }
        LinearLayout.LayoutParams row=new LinearLayout.LayoutParams(-1,dp(41));
        row.topMargin=dp(10);
        card.addView(liveActions,row);
        primary = findViewById(R.id.faBtnStart);
        secondary = findViewById(R.id.fromPoint);
        primary.setOnClickListener(v->send.accept(empty?"new":"start"));
        secondary.setOnClickListener(v->send.accept("speed"));
        addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l==or-ol && b-t==ob-ot)return;
            MapPanels.arrange(this,r-l,b-t);
            resize();
        });
    }

    private TextView text(int size, boolean bold){
        TextView t = new TextView(getContext());
        t.setTextColor(0xff142f28);
        t.setTextSize(size);
        if(bold)t.setTypeface(null,Typeface.BOLD);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    void update(String mode, String title, boolean paused, String[] metrics){
        editing=mode.equals("edit");
        running=mode.equals("live");
        empty=mode.equals("empty");
        this.paused=paused;
        name.setText(title);
        name.setClickable(!running);
        Drawable end=running?null:getContext().getDrawable(editing?R.drawable.ui_edit:R.drawable.ui_down);
        if(end!=null)end.setBounds(0,0,dp(16),dp(16));
        name.setCompoundDrawables(null,null,end,null);
        back.setVisibility(editing?VISIBLE:GONE);
        status.setVisibility(running?VISIBLE:GONE);
        status.setText(paused?"已暂停":"模拟中");
        findViewById(R.id.positionActions).setVisibility(running?GONE:VISIBLE);
        liveActions.setVisibility(running?VISIBLE:GONE);
        meter.setVisibility(running?VISIBLE:GONE);
        String[] headers=running?new String[]{"当前时速","运动时间","已走 / 全程",""}:new String[]{"节点","总距离","速度","预计用时"};
        for(int i=0;i<4;i++)captions[i].setText(headers[i]);
        stats.getChildAt(3).setVisibility(running?GONE:VISIBLE);
        card.getChildAt(0).setVisibility(empty?VISIBLE:GONE);
        stats.setVisibility(empty?GONE:VISIBLE);
        for(int i=0;i<metrics.length;i++) values[i].setText(metrics[i]);
        primary.setVisibility(editing?GONE:VISIBLE);
        secondary.setVisibility(empty?GONE:VISIBLE);
        PositionPanel.label(primary,empty?R.drawable.ui_new:R.drawable.ui_play,empty?"新建路线":"开始模拟");
        PositionPanel.label(secondary,R.drawable.ui_speed,"调整速度");
        resize();
    }

    void tick(String speed,String elapsed,String distance,float fraction,int preset){
        if(!running)return;
        values[0].setText(speed);
        values[1].setText(elapsed);
        values[2].setText(distance);
        progress.setScaleX(fraction);
        if(liveActions.getTag()!=null && liveActions.getTag().equals(preset))return;
        liveActions.setTag(preset);
        for(int i=0;i<3;i++){
            TextView v=(TextView)liveActions.getChildAt(i);
            v.setTextColor(i==preset?0xffd7fa74:0xff073e32);
            v.setBackgroundResource(i==preset?R.drawable.ui_primary:R.drawable.ui_soft);
        }
    }

    private void resize(){
        boolean wide=getWidth()>=getHeight()*1.3;
        boolean compact=wide||getWidth()<dp(366);
        action.setTextSize(wide?12:14);
        action.setBackgroundResource(running?R.drawable.ui_soft:R.drawable.ui_primary);
        action.setTextColor(running?0xff073e32:0xffffffff);
        action.setContentDescription(editing?"保存路线":running?(paused?"继续":"暂停"):"新建路线");
        LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)action.getLayoutParams();
        lp.height=dp(wide?36:40);
        action.setLayoutParams(lp);
        if(!running&&!editing&&compact){
            action.setText("");
            action.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ui_new,0,0,0);
        }else{
            action.setCompoundDrawables(null,null,null,null);
            if(running)action.setText(paused?"▶ 继续":"Ⅱ 暂停");
            else PositionPanel.label(action,editing?R.drawable.ui_check:R.drawable.ui_new,editing?"保存路线":"新建路线");
        }
        for(TextView v:values){
            v.setAutoSizeTextTypeUniformWithConfiguration(10,compact?14:17,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        }
    }
}
