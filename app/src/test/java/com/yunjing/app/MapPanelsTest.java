package com.yunjing.app;

import static org.junit.Assert.*;

import android.graphics.Rect;
import android.view.View;
import android.view.MotionEvent;
import com.yunjing.app.joystick.RockerView;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayList;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
public class MapPanelsTest {
    private void layout(View v,int w,int h) {
        int width=View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY);
        int height=View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY);
        v.forceLayout();
        v.measure(width,height);
        v.layout(0,0,w,h);
    }

    private Rect bounds(View root,int id) {
        View v=root.findViewById(id);
        Rect rect=new Rect(0,0,v.getWidth(),v.getHeight());
        ((FrameLayout)root).offsetDescendantRectToMyCoords(v,rect);
        return rect;
    }

    @Test @Config(qualifiers="w361dp-h794dp-560dpi")
    public void emptyRouteMatchesPositionAndOpensEditor() {
        MainActivity host=Robolectric.buildActivity(MainActivity.class).get();
        host.setTheme(R.style.AppTheme);
        FrameLayout position=new FrameLayout(host);
        View.inflate(host,R.layout.map_panels,position);
        ArrayList<String> events=new ArrayList<>();
        RoutePanels route=new RoutePanels(host,events::add);
        route.update("empty","全部路线",false,new String[0]);
        for(int w:new int[]{1264,2640}){
            int h=w==1264?2640:1264;
            MapPanels.arrange(position,w,h);
            layout(position,w,h);
            layout(route,w,h);
            layout(route,w,h);
            for(int id:new int[]{R.id.positionBar,R.id.uiMenu,R.id.pointCard,R.id.faBtnStart,
                                 R.id.mapTools,R.id.locate_lock,R.id.zoom_in,R.id.zoom_out,R.id.positionNav,R.id.routesTab,R.id.positionTab}){
                assertEquals(host.getResources().getResourceEntryName(id),bounds(position,id),bounds(route,id));
                assertTrue(bounds(route,id).height()>0);
            }
            assertEquals(position.findViewById(R.id.positionBar).getElevation(),
                    route.findViewById(R.id.positionBar).getElevation(),0f);
            assertEquals("还没有路线",((TextView)route.findViewById(R.id.placeName)).getText().toString());
            assertEquals(((TextView)position.findViewById(R.id.placeName)).getTypeface(),
                    ((TextView)route.findViewById(R.id.placeName)).getTypeface());
        }
        route.findViewById(R.id.faBtnStart).performClick();
        assertEquals("new",events.get(0));
        route.findViewById(R.id.locate_lock).performClick();
        assertEquals("locate",events.get(1));
    }

    @Test public void tappingMovingKnobWithJitterUnlocksAndStops() {
        MainActivity host=Robolectric.buildActivity(MainActivity.class).get();
        RockerView rocker=new RockerView(host);
        layout(rocker,200,200);
        ArrayList<Double> radii=new ArrayList<>();
        rocker.setListener((auto,angle,r)->radii.add(r));
        touch(rocker,MotionEvent.ACTION_DOWN,100);
        touch(rocker,MotionEvent.ACTION_MOVE,160);
        touch(rocker,MotionEvent.ACTION_UP,160);
        assertEquals(1.0,radii.get(radii.size()-1),0.001);
        touch(rocker,MotionEvent.ACTION_DOWN,160);
        touch(rocker,MotionEvent.ACTION_MOVE,159);
        touch(rocker,MotionEvent.ACTION_UP,159);
        assertEquals(0.0,radii.get(radii.size()-1),0.001);
        touch(rocker,MotionEvent.ACTION_DOWN,100);
        touch(rocker,MotionEvent.ACTION_MOVE,40);
        touch(rocker,MotionEvent.ACTION_UP,40);
        assertEquals(0.0,radii.get(radii.size()-1),0.001);
    }

    private void touch(View v,int action,int x) {
        MotionEvent e=MotionEvent.obtain(0,0,action,x,100,0);
        v.onTouchEvent(e);
        e.recycle();
    }
}
