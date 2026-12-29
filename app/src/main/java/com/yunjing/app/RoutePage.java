package com.yunjing.app;

import android.annotation.SuppressLint;
import android.content.*;
import android.graphics.Color;
import android.graphics.Point;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.FrameLayout;
import android.widget.Toast;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import com.baidu.mapapi.map.*;
import com.baidu.mapapi.model.LatLng;
import com.baidu.mapapi.model.LatLngBounds;
import com.yunjing.app.service.RunPath;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

final class RoutePage extends FrameLayout {
    private final MainActivity host;
    private volatile LatLng origin;
    private float zoom;
    private volatile boolean from;
    private volatile boolean loaded;
    private final ArrayList<LatLng> nodes=new ArrayList<>();
    private final ArrayList<Marker> marks=new ArrayList<>();
    private final HashMap<String,BitmapDescriptor> icons=new HashMap<>();
    private Polyline line;
    private Marker runner;
    private String lastData="";
    private int selected=-1;
    private boolean movingPoint;
    private WebView panel;
    private TextureMapView tiles;
    private BaiduMap map;
    private SharedPreferences store;
    private LatLng dragCenter;
    private double lonPerPx,latPerPx;
    private volatile double density;
    private final Handler main = new Handler(Looper.getMainLooper());

    @SuppressLint("SetJavaScriptEnabled")
    RoutePage(MainActivity owner){
        super(owner);
        host=owner;
        setBackgroundColor(Color.WHITE);
        store=host.getSharedPreferences("saved_run_paths_v1",Context.MODE_PRIVATE);
        density=getResources().getDisplayMetrics().density;
        tiles=new TextureMapView(host);
        tiles.showZoomControls(false);
        map=tiles.getMap();
        map.setMapType(BaiduMap.MAP_TYPE_NORMAL);
        map.getUiSettings().setAllGesturesEnabled(false);
        addView(tiles,new FrameLayout.LayoutParams(-1,-1));
        panel=new WebView(host);
        panel.setBackgroundColor(Color.TRANSPARENT);
        addView(panel,new FrameLayout.LayoutParams(-1,-1));
        WebSettings settings=panel.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBlockNetworkLoads(true);
        panel.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){return true;}
        });
        panel.addJavascriptInterface(new Bridge(),"Native");
        map.setOnMapLoadedCallback(()->js("syncMap(false)"));
        try (BufferedReader reader=new BufferedReader(new InputStreamReader(host.getAssets().open("route.html"),"UTF-8"))) {
            StringBuilder page=new StringBuilder(); String line;
            while((line=reader.readLine())!=null)page.append(line).append('\n');
            panel.loadDataWithBaseURL("https://routes.invalid/",page.toString(),"text/html","UTF-8",null);
        } catch(IOException e){throw new IllegalStateException(e);}
    }

    private void js(String code){
        if(panel!=null&&!host.isFinishing())panel.evaluateJavascript("if(window.routeReady){"+code+"}",null);
    }
    private final Runnable refresh=()->js("draw()");
    private void redraw(){main.removeCallbacks(refresh);main.postDelayed(refresh,32);}
    void resumePage(){tiles.onResume();panel.onResume();redraw();}
    void pausePage(){panel.onPause();tiles.onPause();}
    boolean visible(){return getVisibility()==VISIBLE;}
    void showPage(LatLng center,float level,boolean edit){
        origin=center;zoom=level;from=edit;
        setVisibility(VISIBLE);
        resumePage();
        if(loaded)js("reopen("+edit+",["+center.longitude+","+center.latitude+"])");
    }
    void hidePage(){pausePage();setVisibility(GONE);}
    void back(){js("androidBack()");}
    void dispose(){
        main.removeCallbacksAndMessages(null);
        panel.removeJavascriptInterface("Native");
        panel.destroy();panel=null;
        tiles.onDestroy();
        for(BitmapDescriptor icon:icons.values())icon.recycle();
    }

    private BitmapDescriptor icon(int index,int color){
        String key=index+"-"+color;
        BitmapDescriptor old=icons.get(key);
        if(old!=null)return old;
        int r=(int)Math.ceil(density*(index>=100?14:11));
        Bitmap image=Bitmap.createBitmap(r*2,r*2,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(image);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color==Color.WHITE?0xff007e72:Color.WHITE);
        c.drawCircle(r,r,r-1,p);
        p.setColor(color);
        c.drawCircle(r,r,r-(float)density*2,p);
        if(index>0){
            p.setFakeBoldText(true);p.setTextSize((float)density*10);
            p.setTextAlign(Paint.Align.CENTER);p.setColor(color==Color.WHITE?0xff00695e:Color.WHITE);
            c.drawText(String.valueOf(index),r,r-(p.ascent()+p.descent())/2,p);
        }
        BitmapDescriptor desc=BitmapDescriptorFactory.fromBitmap(image);
        icons.put(key,desc);return desc;
    }
    private void renderNodes(String data,int pick,int drag,double x,double y){
        if(panel==null)return;
        if(!lastData.equals(data)||selected!=pick||(movingPoint&&drag<0)){
            try{
                JSONArray a=new JSONArray(data);
                nodes.clear();
                for(int i=0;i<a.length();i++)nodes.add(point(a.getJSONArray(i)));
                while(marks.size()>nodes.size())marks.remove(marks.size()-1).remove();
                for(int i=0;i<nodes.size();i++){
                    int color=i==pick?0xff1866d1:i==0?0xff00865f:i==nodes.size()-1?0xffdf6633:Color.WHITE;
                    BitmapDescriptor img=icon(i+1,color);
                    if(i>=marks.size())marks.add((Marker)map.addOverlay(new MarkerOptions().position(nodes.get(i)).icon(img).anchor(.5f,.5f).zIndex(8)));
                    else {marks.get(i).setPosition(nodes.get(i));marks.get(i).setIcon(img);}
                }
                lastData=data;selected=pick;movingPoint=false;
            }catch(JSONException ex){return;}
        }else if(drag<0 && !movingPoint)return;
        if(drag>=0&&drag<nodes.size()){
            LatLng pos=atPixel(new Point((int)(x*density),(int)(y*density)));
            nodes.set(drag,pos);marks.get(drag).setPosition(pos);movingPoint=true;
        }
        if(nodes.size()<2){if(line!=null)line.remove();line=null;}
        else if(line==null)line=(Polyline)map.addOverlay(new PolylineOptions().points(new ArrayList<>(nodes)).width((int)Math.ceil(2.6*density)).color(0xff008477).zIndex(4));
        else line.setPoints(new ArrayList<>(nodes));
    }
    void started(double speed){
        js("startLive("+speed+")");
        moveRunner(0);
    }
    void state(boolean pause,double speed){js("liveState("+pause+","+speed+")");}
    private void moveRunner(double seg){
        if(nodes.size()<2)return;
        int i=Math.min((int)seg,nodes.size()-2);
        double f=seg-i;
        LatLng a=nodes.get(i),b=nodes.get(i+1);
        LatLng p=new LatLng(a.latitude+(b.latitude-a.latitude)*f,a.longitude+(b.longitude-a.longitude)*f);
        if(runner==null)runner=(Marker)map.addOverlay(new MarkerOptions().icon(icon(0,0xff2269ff)).anchor(.5f,.5f).position(p).zIndex(20));
        else runner.setPosition(p);
    }
    void progress(Bundle b){
        moveRunner(b.getDouble("segment"));
        js("liveTick("+b.getDouble("distance")+","+b.getLong("elapsed")+","+b.getDouble("length")+")");
    }
    void ended(boolean done){
        if(runner!=null)runner.remove();runner=null;
        js("endLive("+done+")");
    }
    private LatLng point(JSONArray pair)throws JSONException{return new LatLng(pair.getDouble(1),pair.getDouble(0));}
    private double[] pairs(JSONArray a)throws JSONException{
        double[] values=new double[2*a.length()];
        for(int i=0;i<a.length();i++){
            LatLng p=point(a.getJSONArray(i));
            double[] coord={p.longitude,p.latitude};
            values[i*2]=coord[0];values[i*2+1]=coord[1];
        }
        return values;
    }
    private LatLng seed(){return origin==null?new LatLng(39.9,116.39):origin;}
    private double preset(String key,int fallback){
        String value=host.getString(fallback);
        try{return Double.parseDouble(androidx.preference.PreferenceManager.getDefaultSharedPreferences(host).getString(key,value));}
        catch(NumberFormatException e){return Double.parseDouble(value);}
    }
    // Until normal tiles finish loading there may be no SDK Projection.
    // The view is north-up without tilt, so its visible bounds also support short edits.
    private LatLng atPixel(Point pt){
        Projection proj=map.getProjection();
        if(proj!=null)return proj.fromScreenLocation(pt);
        LatLngBounds box=map.getMapStatus().bound;
        return new LatLng(box.northeast.latitude+(box.southwest.latitude-box.northeast.latitude)*pt.y/tiles.getHeight(),
          box.southwest.longitude+(box.northeast.longitude-box.southwest.longitude)*pt.x/tiles.getWidth());
    }
    private Point pixel(LatLng p){
        Projection proj=map.getProjection();
        if(proj!=null)return proj.toScreenLocation(p);
        LatLngBounds box=map.getMapStatus().bound;
        return new Point((int)Math.round(tiles.getWidth()*(p.longitude-box.southwest.longitude)/(box.northeast.longitude-box.southwest.longitude)),
             (int)Math.round(tiles.getHeight()*(p.latitude-box.northeast.latitude)/(box.southwest.latitude-box.northeast.latitude)));
    }
    private void frame(int x,int y,int w,int h,String data,int margin,boolean recenter) {
        if(panel==null||w<=0||h<=0)return;
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)tiles.getLayoutParams();
        if(lp.width!=w||lp.height!=h||lp.leftMargin!=x||lp.topMargin!=y){
            lp.width=w;lp.height=h;lp.leftMargin=x;lp.topMargin=y;tiles.setLayoutParams(lp);
        }
        if(!recenter){redraw();return;}
        tiles.post(()->{
            if(panel==null)return;
            try{
                JSONArray pts=new JSONArray(data);
                if(pts.length()<2) {
                    map.setMapStatus(MapStatusUpdateFactory.newLatLngZoom(pts.length()==0?seed():point(pts.getJSONArray(0)),zoom));
                } else {
                    LatLngBounds.Builder bounds=new LatLngBounds.Builder();
                    for(int i=0;i<pts.length();i++)bounds.include(point(pts.getJSONArray(i)));
                    int side=(int)(density*margin),vertical=(int)(density*70);
                    LatLngBounds box=bounds.build();
                    LatLng mid=box.getCenter();
                    double dx=(box.northeast.longitude-box.southwest.longitude)*111320;
                    double dy=(box.northeast.latitude-box.southwest.latitude)*111320/Math.cos(Math.toRadians(mid.latitude));
                    double units=Math.max(dx/Math.max(60,w-2*side),dy/Math.max(60,h-2*vertical));
                    float level=(float)(18-Math.log(units*1.04)/Math.log(2));
                    map.setMapStatus(MapStatusUpdateFactory.newLatLngZoom(mid,Math.min(map.getMaxZoomLevel(),Math.max(4f,level))));
                }
                main.postDelayed(refresh,90);main.postDelayed(refresh,400);
            } catch(Exception ex){redraw();}
        });
    }
    // Only the packaged interface may call this bridge. Map calls stay on the Android UI thread.
    private String onMap(Callable<String> call){
        FutureTask<String> task=new FutureTask<>(call);
        main.post(task);
        try{return task.get(750,TimeUnit.MILLISECONDS);}catch(Exception ex){return "[]";}
    }
    public final class Bridge {
        @JavascriptInterface public String initial(){
            JSONArray routes=new JSONArray();
            ArrayList<String> keys=new ArrayList<>(store.getAll().keySet());Collections.sort(keys);
            for(String name:keys){
                try{
                    double[] raw=RunPath.decode(store.getString(name,""));
                    JSONArray pts=new JSONArray();
                    for(int i=1;i<raw.length;i+=2)pts.put(new JSONArray().put(raw[i]).put(raw[i+1]));
                    routes.put(new JSONObject().put("name",name).put("id",routes.length()+1).put("points",pts).put("speed",raw[0]));
                }catch(Exception ex){continue;}
            }
            try{
                return new JSONObject().put("routes",routes).put("from",from).put("presets",new JSONArray().put(preset("setting_walk",R.string.setting_walk_default)).put(preset("setting_run",R.string.setting_run_default)).put(preset("setting_bike",R.string.setting_bike_default)))
                    .put("point",new JSONArray().put(seed().longitude).put(seed().latitude))
                    .put("selected",host.getSharedPreferences("route_ui",Context.MODE_PRIVATE).getString("selected","")).toString();
            }catch(JSONException e){return "{}";}
        }
        @JavascriptInterface public boolean save(String rows,String previous,String selected){
            try{
                JSONArray list=new JSONArray(rows),old=new JSONArray(previous);
                SharedPreferences.Editor editor=store.edit();
                for(int i=0;i<old.length();i++)editor.remove(old.getString(i));
                for(int i=0;i<list.length();i++){
                    JSONObject r=list.getJSONObject(i);
                    editor.putString(r.getString("name"),RunPath.encode(pairs(r.getJSONArray("points")),r.getDouble("speed")));
                }
                // SharedPreferences changes memory even if writing the file fails.
                Map<String,?> before=store.getAll();
                if(!editor.commit()){
                    SharedPreferences.Editor rollback=store.edit();
                    for(int i=0;i<list.length();i++)rollback.remove(list.getJSONObject(i).getString("name"));
                    for(Map.Entry<String,?> item:before.entrySet())
                        if(item.getValue() instanceof String)rollback.putString(item.getKey(),(String)item.getValue());
                    rollback.commit();
                    return false;
                }
                select(selected);return true;
            }catch(Exception e){return false;}
        }
        @JavascriptInterface public void select(String name){host.getSharedPreferences("route_ui",Context.MODE_PRIVATE).edit().putString("selected",name).apply();}
        @JavascriptInterface public void ready(){main.post(()->loaded=true);}
        @JavascriptInterface public void useRoute(String name,boolean start){
            select(name);
            main.post(()->{if(start)host.runRoute(name);else host.showPosition();});
        }
        @JavascriptInterface public void speed(double v){main.post(()->host.changeSpeed(v));}
        @JavascriptInterface public void pause(){main.post(host::toggleRoute);}
        @JavascriptInterface public void stop(){main.post(host::clearRoute);}
        @JavascriptInterface public void path(String data,int pick,int drag,double x,double y){
            main.post(()->renderNodes(data,pick,drag,x,y));
        }
        @JavascriptInterface public void viewport(double ratio,double x,double y,double w,double h,String points,int margin,boolean fit){
            density=ratio;
            main.post(()->frame((int)Math.round(x*ratio),(int)Math.round(y*ratio),(int)Math.round(w*ratio),(int)Math.round(h*ratio),points,margin,fit));
        }
        @JavascriptInterface public String project(String source){
            return onMap(()->{
                JSONArray pts=new JSONArray(source),out=new JSONArray();

                for(int i=0;i<pts.length();i++){
                    Point p=pixel(point(pts.getJSONArray(i)));
                    out.put(new JSONArray().put(p.x/density).put(p.y/density));
                }
                return out.toString();
            });
        }
        @JavascriptInterface public String world(double x,double y){
            return onMap(()->{
                LatLng p=atPixel(new Point((int)Math.round(x*density),(int)Math.round(y*density)));
                return new JSONArray().put(p.longitude).put(p.latitude).toString();
            });
        }
        @JavascriptInterface public void pan(double dx,double dy,boolean first){
            main.post(()->{
                if(panel==null)return;
                // Use the initial viewport for the entire gesture. At high zoom, applying
                // rounded scrollBy deltas to the previous frame causes cumulative drift.
                if(first || dragCenter==null){
                    int x=tiles.getWidth()/2,y=tiles.getHeight()/2;

                    dragCenter=map.getMapStatus().target;
                    LatLng a=atPixel(new Point(x-100,y-100));
                    LatLng b=atPixel(new Point(x+100,y+100));
                    lonPerPx=(b.longitude-a.longitude)/200;
                    latPerPx=(b.latitude-a.latitude)/200;
                }
                map.setMapStatus(MapStatusUpdateFactory.newLatLng(new LatLng(
                    dragCenter.latitude+dy*density*latPerPx,dragCenter.longitude+dx*density*lonPerPx)));
            });
        }
        @JavascriptInterface public void scale(double delta,double x,double y){
            main.post(()->{if(panel!=null){map.setMapStatus(MapStatusUpdateFactory.zoomBy((float)delta,new Point((int)(x*density),(int)(y*density))));redraw();}});
        }
    }
}
