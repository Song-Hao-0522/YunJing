package com.yunjing.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

/** Draw the same soft ambient shadow wherever each control sits on the map.
 * Android elevation shifts the spot shadow away from the screen centre. */
public final class MapShadows extends View {
    private static final int[] PANELS={R.id.positionBar,R.id.mapNormal,R.id.mapSatellite,
            R.id.locatePanel,R.id.zoomPanel};
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect bounds=new Rect();
    private final RectF spread=new RectF();
    private final Outline outline=new Outline();
    private final float blur=getResources().getDimension(R.dimen.map_shadow_blur);

    public MapShadows(Context context, AttributeSet attrs) {
        super(context,attrs);
    }

    @Override protected void onDraw(Canvas canvas){
        ViewGroup root=(ViewGroup)getParent();
        for(int id:PANELS){
            View panel=root.findViewById(id);
            if(!panel.isShown() || (id==R.id.positionBar && getWidth()>=getHeight()*1.3f)) continue;
            panel.getBackground().setBounds(0,0,panel.getWidth(),panel.getHeight());
            panel.getBackground().getOutline(outline);
            panel.getDrawingRect(bounds);
            root.offsetDescendantRectToMyCoords(panel,bounds);
            // Concentric contours approximate a falloff without a full-screen bitmap.
            for(int i=12;i>0;i--){
                float reach=blur*i/12;
                spread.set(bounds);
                spread.inset(-reach,-reach);
                spread.offset(0,blur/8);
                paint.setAlpha(1+(12-i)/3);
                float radius=outline.getRadius()+reach;
                canvas.drawRoundRect(spread,radius,radius,paint);
            }
        }
    }
}
