package com.yunjing.app;

import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.content.res.ColorStateList;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Common geometry and controls for both map screens. */
final class MapPanels {
    private MapPanels() {}

    static void bind(View root, Runnable menu, Runnable locate, Runnable zoomIn, Runnable zoomOut) {
        root.findViewById(R.id.uiMenu).setOnClickListener(v -> menu.run());
        root.findViewById(R.id.locate_lock).setOnClickListener(v -> locate.run());
        root.findViewById(R.id.zoom_in).setOnClickListener(v -> zoomIn.run());
        root.findViewById(R.id.zoom_out).setOnClickListener(v -> zoomOut.run());
    }

    static void bindTabs(View root,boolean routes,Runnable positionAction,Runnable routeAction){
        root.findViewById(R.id.positionTab).setOnClickListener(v->positionAction.run());
        root.findViewById(R.id.routesTab).setOnClickListener(v->routeAction.run());
        selectTab(root,R.id.positionTab,!routes);
        selectTab(root,R.id.routesTab,routes);
    }

    private static void selectTab(View root,int id, boolean active){
        LinearLayout tab=root.findViewById(id);
        ImageView icon=(ImageView)tab.getChildAt(0);
        icon.setBackgroundResource(active?R.drawable.ui_active:0);
        icon.setImageTintList(ColorStateList.valueOf(active?0xffd7fa74:0xff647770));
        ((TextView)tab.getChildAt(1)).setTextColor(active?0xff073e32:0xff647770);
    }

    static FrameLayout.LayoutParams mapBounds(View root) {
        FrameLayout.LayoutParams field=(FrameLayout.LayoutParams)root.findViewById(R.id.mapTools).getLayoutParams();
        int overlap=field.topMargin==0 ? 0 : px(root.getResources().getDisplayMetrics().density,26);
        FrameLayout.LayoutParams bounds=new FrameLayout.LayoutParams(field.width,field.height+field.topMargin+overlap);
        bounds.leftMargin=field.leftMargin;
        return bounds;
    }

    private static void place(View v,int x,int y,int w,int h) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w,h);
        p.leftMargin=x;
        p.topMargin=y;
        v.setLayoutParams(p);
    }

    static int arrange(View root, int w, int h) {
        boolean wide = w >= h * 1.3;
        float density = root.getResources().getDisplayMetrics().density;
        int rail = wide ? Math.min(Math.round(320*density), Math.max(Math.round(235*density), Math.round(w*.34f))) : w;
        int bottom = h - Math.round((wide ? 48 : h < Math.round(690*density) ? 52 : 67)*density);
        int top = wide ? Math.round(74*density) : bottom - Math.round(141*density);
        View bar = root.findViewById(R.id.positionBar);
        View card = root.findViewById(R.id.pointCard);
        View nav = root.findViewById(R.id.positionNav);
        int x = wide ? rail : 0;
        int y = wide ? 0 : px(density,65);
        place(root.findViewById(R.id.mapTools),x,y,w-x,wide?h:top-y);
        int edge = px(density,wide?12:16);
        place(bar,edge,px(density,wide?10:12),rail-2*edge,px(density,wide?44:54));
        for (int id : new int[]{R.id.uiMenu, R.id.uiHistory}) {
            View button = root.findViewById(id);
            android.view.ViewGroup.LayoutParams lp = button.getLayoutParams();
            lp.width = px(density,wide?32:42);
            lp.height = px(density,wide?36:42);
            button.setLayoutParams(lp);
        }
        place(card,0,top,rail,bottom-top);
        place(nav,0,bottom,rail,h-bottom);
        int inset = Math.round(rail * .04f);
        nav.setPadding(inset, 0, inset, wide || h < px(density,690) ? 0 : px(density,6));
        root.findViewById(R.id.mapShadows).invalidate();
        bar.setBackgroundResource(wide?R.drawable.ui_soft:R.drawable.ui_bar);
        for (int id : new int[]{R.id.routesTab,R.id.positionTab}) {
            android.widget.LinearLayout item = root.findViewById(id);
            boolean compactNav=wide || h<px(density,690);
            item.setOrientation(compactNav?0:1);
            android.widget.LinearLayout.LayoutParams lp=(android.widget.LinearLayout.LayoutParams)item.getChildAt(0).getLayoutParams();
            lp.width=px(density,compactNav?36:58);
            lp.setMarginEnd(px(density,compactNav?6:0));
            item.getChildAt(0).setLayoutParams(lp);
        }
        boolean compact = rail < px(density,335);
        ((TextView)root.findViewById(R.id.faBtnStart)).setTextSize(compact?12:15);
        ((TextView)root.findViewById(R.id.fromPoint)).setTextSize(compact?12:14);
        ((TextView)root.findViewById(R.id.placeName)).setTextSize(compact?16:18);
        ((TextView)root.findViewById(R.id.placeCoordinate)).setTextSize(compact?11:12);
        return rail;
    }

    private static int px(float density,int v) {return Math.round(v*density);}

}
