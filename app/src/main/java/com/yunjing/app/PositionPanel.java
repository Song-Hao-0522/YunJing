package com.yunjing.app;

import android.app.Activity;
import android.graphics.PointF;
import android.graphics.drawable.Drawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/** Reflow the same controls on rotation without recreating the map or the service. */
final class PositionPanel {
    private final Activity host;
    private final View root, map;
    private final ImageView pin, icon;
    private final TextView title, coordinate, go, from;
    private int lastState = -1;
    private boolean wide;
    private int dp(int v) { return Math.round(v * host.getResources().getDisplayMetrics().density); }

    PositionPanel(Activity host) {
        this.host = host;
        root = host.findViewById(R.id.drawer_layout);
        map = host.findViewById(R.id.bdMapView);
        icon = host.findViewById(R.id.placeIcon);
        pin = host.findViewById(R.id.pointPin);
        title = host.findViewById(R.id.placeName);
        coordinate = host.findViewById(R.id.placeCoordinate);
        from = host.findViewById(R.id.fromPoint);
        go = host.findViewById(R.id.faBtnStart);
        label(from, R.drawable.ui_route, "从这里建路线");
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r-l != or-ol || b-t != ob-ot) layout(r-l, b-t);
        });
    }

    private void layout(int w, int h) {
        wide = w >= h * 1.3;
        int rail = MapPanels.arrange(root,w,h);
        map.setLayoutParams(MapPanels.mapBounds(root));
        icon.setVisibility(wide || rail < dp(350) ? View.GONE : View.VISIBLE);
        boolean compact=rail<dp(335);
        label(from,compact?0:R.drawable.ui_route,"从这里建路线");
    }

    void pin(PointF p) {
        pin.setVisibility(p == null || p.x<0 || p.y<0 || p.x>map.getWidth() || p.y>map.getHeight() ? View.GONE : View.VISIBLE);
        if (p != null) {
            pin.setX(map.getLeft()+p.x-dp(25)/2f);
            pin.setY(map.getTop()+p.y-dp(31));
        }
    }

    static void label(TextView v, int image, String text) {
        if (image==0) { v.setText(text); return; }
        Drawable d = v.getContext().getDrawable(image);
        int size = Math.round(18 * v.getResources().getDisplayMetrics().density);
        d.setBounds(0,0,size,size);
        SpannableString str = new SpannableString("  " + text);
        str.setSpan(new ImageSpan(d,ImageSpan.ALIGN_BOTTOM),0,1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        v.setText(str);
    }

    void update(boolean selected, String name, String coords, boolean running, boolean route) {
        String line = coords.isEmpty() ? "正在定位…" : coords;
        if (!line.contentEquals(coordinate.getText())) coordinate.setText(line);
        String caption = selected ? (name==null || name.isEmpty() ? "地图选点" : name)
                : route ? "正在沿路线模拟" : running ? "模拟位置" : "当前位置";
        if (!caption.contentEquals(title.getText())) title.setText(caption);
        int state=(selected?1:0)+(running?2:0)+(route?4:0);
        if (lastState==state) return;
        lastState=state;
        from.setVisibility(selected ? View.VISIBLE : View.GONE);
        icon.setImageResource(selected?R.drawable.ui_pin:R.drawable.ui_loc);
        boolean stop=running && !selected && !route;
        go.setBackgroundResource(stop?R.drawable.ui_danger:R.drawable.ui_primary);
        go.setTextColor(stop?0xffb83e32:0xffffffff);
        label(go,stop?R.drawable.ui_stop:route?R.drawable.ui_play:R.drawable.ui_send,
                route?"查看路线模拟":stop?"停止模拟":running?"传送到这里":"启动模拟");
    }
}
