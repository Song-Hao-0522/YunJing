package com.yunjing.app;

import android.graphics.PointF;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;

/** Direction of travel, independent of the orientation of the phone. */
final class MotionArrow {
    private final MapView surface;
    private final ImageView arrow;
    private MapLibreMap map;
    private LatLng point;
    private float course;
    private boolean directional;
    private final Runnable clearStale=this::stop;

    MotionArrow(MapView surface) {
        this(surface, surface);
    }

    MotionArrow(MapView surface, View above) {
        this.surface=surface;
        FrameLayout root=(FrameLayout)surface.getParent();
        arrow=new ImageView(surface.getContext());
        arrow.setImageResource(R.drawable.motion_dot);
        arrow.setVisibility(View.INVISIBLE);
        root.addView(arrow,root.indexOfChild(above)+1,new FrameLayout.LayoutParams(-2,-2));
    }

    void bind(MapLibreMap map) {
        this.map=map;
        project();
        map.addOnCameraMoveListener(this::project);
        map.addOnCameraIdleListener(this::project);
        surface.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->project());
    }

    void update(LatLng point, float bearing, boolean moving) {
        if (directional != moving) {
            directional=moving;
            arrow.setImageResource(moving ? R.drawable.motion_arrow : R.drawable.motion_dot);
        }
        arrow.removeCallbacks(clearStale);
        if (moving) arrow.postDelayed(clearStale,2500);
        this.point=point;
        course=bearing;
        project();
    }

    void stop() {
        update(point,0,false);
    }

    private void project() {
        if(point==null || map==null){
            arrow.setVisibility(View.INVISIBLE);
            return;
        }
        PointF p=map.getProjection().toScreenLocation(point);
        if(p.x<0 || p.y<0 || p.x>surface.getWidth() || p.y>surface.getHeight()){
            arrow.setVisibility(View.INVISIBLE);
            return;
        }
        arrow.setX(surface.getLeft()+p.x-arrow.getWidth()/2f);
        arrow.setY(surface.getTop()+p.y-arrow.getHeight()/2f);
        arrow.setRotation(directional ? course-(float)map.getCameraPosition().bearing : 0);
        arrow.setVisibility(View.VISIBLE);
    }
}
