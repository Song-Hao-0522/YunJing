package com.yunjing.app;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.PointF;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import com.yunjing.app.service.RunPath;
import com.yunjing.app.utils.TiandituMaps;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapLibreMapOptions;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.layers.PropertyFactory;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/**
 * 路线编辑与预览页：底层 MapLibre（天地图瓦片） + 上层透明 WebView 面板。
 * 地图坐标统一为 WGS84，Native 桥接接口与原契约保持一致。
 */
final class RoutePage extends FrameLayout {
    private static final String SRC_LINE = "rp-line-src";
    private static final String LAYER_LINE = "rp-line-layer";
    private static final String SRC_NODES = "rp-nodes-src";

    private final MainActivity host;
    private volatile LatLng origin;
    private float zoom = 14f;
    private volatile boolean from;
    private volatile boolean loaded;
    private final ArrayList<LatLng> nodes = new ArrayList<>();
    private String lastData = "";
    private int selected = -1;
    private boolean movingPoint;
    private volatile boolean editNodes, dialogVisible;
    private LatLng runnerPos;
    private final FrameLayout nodeLayer;
    private final MotionArrow heading;
    private boolean paused;
    private WebView panel;
    private final RoutePanels controls;
    private MapView tiles;
    private MapLibreMap map;
    private boolean disposed;
    private boolean mapStarted;
    private SharedPreferences store;
    private float touchSlopPx;
    private volatile double density;
    private final Handler main = new Handler(Looper.getMainLooper());

    @SuppressLint("SetJavaScriptEnabled")
    RoutePage(MainActivity owner) {
        super(owner);
        host = owner;
        setBackgroundColor(Color.WHITE);
        store = host.getSharedPreferences("saved_run_paths_v1", Context.MODE_PRIVATE);
        density = getResources().getDisplayMetrics().density;
        touchSlopPx = ViewConfiguration.get(host).getScaledTouchSlop();

        TiandituMaps.ensureInit(host);
        MapLibreMapOptions options = MapLibreMapOptions.createFromAttributes(host)
                .textureMode(true)
                .translucentTextureSurface(true);
        tiles = new MapView(host, options);
        tiles.onCreate(null);
        addView(tiles, new FrameLayout.LayoutParams(-1, -1));

        // Keep all numbered nodes below the moving marker, even when adding nodes later.
        nodeLayer = new FrameLayout(host);
        addView(nodeLayer, new FrameLayout.LayoutParams(-1,-1));
        heading = new MotionArrow(tiles, nodeLayer);
        panel = new RouteGestureWebView(host);
        panel.setBackgroundColor(Color.TRANSPARENT);
        addView(panel, new FrameLayout.LayoutParams(-1, -1));
        controls = new RoutePanels(host, action -> {
            if ("locate".equals(action)) locateUser();
            else js("routeAction('" + action + "')");
        });
        controls.setVisibility(INVISIBLE);
        addView(controls, new FrameLayout.LayoutParams(-1, -1));
        WebSettings settings = panel.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBlockNetworkLoads(true);
        panel.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) { return true; }
        });
        panel.addJavascriptInterface(new Bridge(), "Native");

        tiles.getMapAsync(mlMap -> {
            if (disposed) return;
            map = mlMap;
            heading.bind(mlMap);
            mlMap.setMinZoomPreference(TiandituMaps.MIN_MAP_ZOOM);
            mlMap.setMaxZoomPreference(TiandituMaps.MAX_MAP_ZOOM);
            LatLng start = origin == null ? new LatLng(39.9, 116.39) : origin;
            mlMap.setCameraPosition(new CameraPosition.Builder().target(start).zoom(zoom > 0 ? zoom : 14).build());
            mlMap.getUiSettings().setAllGesturesEnabled(true);
            mlMap.addOnCameraMoveListener(this::positionNodeViews);
            mlMap.addOnCameraIdleListener(this::positionNodeViews);
            tiles.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
                if (l != oldL || t != oldT || r != oldR || b != oldB) {
                    tiles.postOnAnimation(this::positionNodeViews);
                }
            });
            mlMap.getUiSettings().setLogoEnabled(false);
            mlMap.getUiSettings().setAttributionEnabled(false);
            mlMap.setStyle(TiandituMaps.baseStyle(host, false), style -> {
                if (disposed) return;
                setupRouteLayers(style);
                lastData = "";
                js("syncMap(!live && page==='list' && !!current())");
                redraw();
            });
        });

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(host.getAssets().open("route.html"), "UTF-8"))) {
            StringBuilder page = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) page.append(line).append('\n');
            panel.loadDataWithBaseURL("https://routes.invalid/", page.toString(), "text/html", "UTF-8", null);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private void setupRouteLayers(Style style) {
        TiandituMaps.addLineSourceLayer(style, SRC_LINE, LAYER_LINE, "#08785D", 3.5f);
        TiandituMaps.addCircleSourceLayer(style, "rp-device", "rp-device-layer", "#1E88E5", 7f, "#ffffff", 3f);
    }

    private void js(String code) {
        if (panel != null && !host.isFinishing()) panel.evaluateJavascript("if(window.routeReady){" + code + "}", null);
    }

    private final Runnable refresh = () -> js("draw()");

    private void redraw() {
        main.removeCallbacks(refresh);
        main.postDelayed(refresh, 32);
    }

    void resumePage() {
        if (!mapStarted) {
            tiles.onStart();
            mapStarted = true;
        }
        tiles.onResume();
        panel.onResume();
        redraw();
    }

    void pausePage() {
        panel.onPause();
        tiles.onPause();
    }

    boolean visible() {
        return getVisibility() == VISIBLE;
    }

    void showPage(LatLng center, float level, boolean edit) {
        origin = center;
        if (level > 0) zoom = level;
        from = edit;
        setVisibility(VISIBLE);
        resumePage();
        if (map != null && center != null) {
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(center, zoom > 0 ? zoom : 14));
        }
        if (loaded && center != null) js("reopen(" + edit + ",[" + center.getLongitude() + "," + center.getLatitude() + "])");
    }

    void hidePage() {
        pausePage();
        setVisibility(GONE);
    }

    void back() {
        js("androidBack()");
    }

    void dispose() {
        if (disposed) return;
        disposed = true;
        main.removeCallbacksAndMessages(null);
        if (panel != null) {
            panel.removeJavascriptInterface("Native");
            panel.destroy();
            panel = null;
        }
        if (tiles != null) {
            if (mapStarted) {
                tiles.onPause();
                tiles.onStop();
                mapStarted = false;
            }
            tiles.onDestroy();
        }
    }

    private final java.util.List<android.widget.TextView> nodeViews = new java.util.ArrayList<>();

    private android.widget.TextView obtainNodeView(int position) {
        while (nodeViews.size() <= position) {
            android.widget.TextView tv = new android.widget.TextView(host);
            tv.setGravity(android.view.Gravity.CENTER);
            tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 10);
            tv.setTypeface(null, android.graphics.Typeface.BOLD);
            nodeLayer.addView(tv, new LayoutParams(Math.round(22 * getResources().getDisplayMetrics().density),
                    Math.round(22 * getResources().getDisplayMetrics().density)));
            nodeViews.add(tv);
        }
        return nodeViews.get(position);
    }

    /** 将编号圆点覆盖层精确贴合到地图投影位置（在透明 WebView 下方、MapView 上方）。 */
    private void positionNodeViews() {
        if (map == null || disposed) return;
        float d = density > 0 ? (float) density : 2f;
        int sz = Math.round(22 * d);
        for (int i = 0; i < nodeViews.size(); i++) {
            android.widget.TextView tv = nodeViews.get(i);
            if (i >= nodes.size() || tv.getVisibility() != VISIBLE) continue;
            Point p = pixel(nodes.get(i));
            int left = tiles.getLeft() + Math.round(p.x - sz / 2f);
            int top = tiles.getTop() + Math.round(p.y - sz / 2f);
            tv.setTranslationX(left);
            tv.setTranslationY(top);
        }
    }

    private void updateNodeViews(int pick) {
        for (int i = 0; i < nodes.size(); i++) {
            android.widget.TextView tv = obtainNodeView(i);
            tv.setVisibility(VISIBLE);
            int color = i == pick || i == 0 ? 0xff073e32 : Color.WHITE;
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            bg.setColor(color);
            bg.setStroke(Math.max(2, (int) Math.round(1.8f * density)), color == 0xff073e32 ? Color.WHITE : 0xff096c56);
            tv.setBackground(bg);
            tv.setTextColor(i == pick ? 0xffd7fa74 : color == 0xff073e32 ? Color.WHITE : 0xff064a39);
            tv.setText(String.valueOf(i + 1));
        }
        for (int i = nodes.size(); i < nodeViews.size(); i++) {
            nodeViews.get(i).setVisibility(GONE);
        }
        positionNodeViews();
        // Node views are inserted below the transparent WebView and native controls.
    }

    private void renderNodes(String data, int pick, int drag, double x, double y) {
        if (panel == null || map == null) return;
        boolean structureChanged = !lastData.equals(data) || selected != pick || (movingPoint && drag < 0);
        if (structureChanged) {
            try {
                JSONArray a = new JSONArray(data);
                nodes.clear();
                for (int i = 0; i < a.length(); i++) nodes.add(point(a.getJSONArray(i)));
                lastData = data;
                selected = pick;
                movingPoint = false;
            } catch (JSONException ex) {
                return;
            }
        } else if (drag < 0) {
            // The route can be unchanged while the camera or viewport has moved.
            positionNodeViews();
            return;
        }
        if (drag >= 0 && drag < nodes.size()) {
            LatLng pos = atPixel(new Point((int) (x * density), (int) (y * density)));
            nodes.set(drag, pos);
            movingPoint = true;
        }
        final List<LatLng> snapshot = new ArrayList<>(nodes);
        map.getStyle(style -> {
            if (disposed) return;
            TiandituMaps.updateLine(style, SRC_LINE, snapshot);
        });
        updateNodeViews(pick);
    }

    /** 更新路线页上的当前位置蓝点（真实定位或正在模拟的位置，WGS84）。 */
    void setUserLocation(double lon, double lat, float bearing, boolean moving) {
        if (lat == 0.0 && lon == 0.0) return;
        LatLng pos = new LatLng(lat, lon);
        if (runnerPos!=null) return;
        heading.update(pos,bearing,moving);
    }

    private void locateUser() {
        LatLng target = host.locationForMap();
        if (map == null || target == null) return;
        if (runnerPos == null) heading.update(target,0,false);
        else showDevicePoint(target);
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(target, Math.max(16, map.getCameraPosition().zoom)));
    }

    private void showDevicePoint(LatLng target) {
        if (map != null) map.getStyle(style -> TiandituMaps.updatePoints(style, "rp-device",
                target == null ? Collections.emptyList() : Collections.singletonList(target), null));
    }

    void started(double speed) {
        paused=false;
        js("startLive(" + speed + ")");
        moveRunner(0);
        heading.update(runnerPos,0,false);
    }

    void state(boolean pause, double speed) {
        paused=pause;
        if(pause)heading.stop();
        js("liveState(" + pause + "," + speed + ")");
    }

    private void moveRunner(double seg) {
        if (nodes.size() < 2 || map == null) return;
        int i = Math.min((int) seg, nodes.size() - 2);
        if (i < 0) i = 0;
        double f = seg - i;
        LatLng a = nodes.get(i), b = nodes.get(i + 1);
        runnerPos = new LatLng(a.getLatitude() + (b.getLatitude() - a.getLatitude()) * f,
                a.getLongitude() + (b.getLongitude() - a.getLongitude()) * f);
    }

    void progress(Bundle b) {
        moveRunner(b.getDouble("segment"));
        heading.update(runnerPos,b.getFloat("bearing"),!paused && b.getBoolean("moving"));
        js("liveTick(" + b.getDouble("distance") + "," + b.getLong("elapsed") + "," + b.getDouble("length") + ")");
    }

    void ended(boolean done) {
        runnerPos = null;
        heading.stop();
        showDevicePoint(null);
        js("endLive(" + done + ")");
    }

    private LatLng point(JSONArray pair) throws JSONException {
        return new LatLng(pair.getDouble(1), pair.getDouble(0));
    }

    private double[] pairs(JSONArray a) throws JSONException {
        double[] values = new double[2 * a.length()];
        for (int i = 0; i < a.length(); i++) {
            LatLng p = point(a.getJSONArray(i));
            values[i * 2] = p.getLongitude();
            values[i * 2 + 1] = p.getLatitude();
        }
        return values;
    }

    private LatLng seed() {
        return origin == null ? new LatLng(39.9, 116.39) : origin;
    }

    private double preset(String key, int fallback) {
        String value = host.getString(fallback);
        try {
            return Double.parseDouble(androidx.preference.PreferenceManager.getDefaultSharedPreferences(host).getString(key, value));
        } catch (NumberFormatException e) {
            return Double.parseDouble(value);
        }
    }

    private LatLng atPixel(Point pt) {
        if (map == null) return seed();
        try {
            return map.getProjection().fromScreenLocation(new PointF(pt.x, pt.y));
        } catch (Exception e) {
            return map.getCameraPosition().target;
        }
    }

    private Point pixel(LatLng p) {
        if (map == null) return new Point(0, 0);
        try {
            PointF pf = map.getProjection().toScreenLocation(p);
            return new Point(Math.round(pf.x), Math.round(pf.y));
        } catch (Exception e) {
            return new Point(0, 0);
        }
    }

    private void frame(int x, int y, int w, int h, String data, int margin, boolean recenter) {
        if (panel == null || w <= 0 || h <= 0) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) tiles.getLayoutParams();
        if (lp.width != w || lp.height != h || lp.leftMargin != x || lp.topMargin != y) {
            lp.width = w;
            lp.height = h;
            lp.leftMargin = x;
            lp.topMargin = y;
            tiles.setLayoutParams(lp);
        }
        if (!recenter) {
            redraw();
            return;
        }
        tiles.post(() -> {
            if (panel == null || map == null) return;
            try {
                JSONArray pts = new JSONArray(data);
                if (pts.length() < 2) {
                    LatLng target = pts.length() == 0 ? seed() : point(pts.getJSONArray(0));
                    map.moveCamera(CameraUpdateFactory.newLatLngZoom(target, zoom > 0 ? zoom : 14));
                } else {
                    LatLngBounds.Builder builder = new LatLngBounds.Builder();
                    for (int i = 0; i < pts.length(); i++) builder.include(point(pts.getJSONArray(i)));
                    int side = Math.min(w/3, (int) (density * Math.max(74, margin))), vertical = Math.min(h/3, (int) (density * 70));
                    // In portrait the map extends behind the header and rounded sheet.
                    boolean overlay = x == 0 && y == 0;
                    int top = overlay ? Math.min(h / 3, (int) (density * 134)) : vertical;
                    int bottom = overlay ? Math.min(h / 3, (int) (density * 62)) : vertical;
                    map.moveCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), side, top, side, bottom));
                }
                positionNodeViews();
            } catch (Exception ex) {
                redraw();
            }
        });
    }

    private String onMap(Callable<String> call) {
        FutureTask<String> task = new FutureTask<>(call);
        main.post(task);
        try {
            return task.get(750, TimeUnit.MILLISECONDS);
        } catch (Exception ex) {
            return "[]";
        }
    }

    /**
     * 路线页手势面板：单指点击与拖节点交给 WebView JS；单指平移、双指缩放/旋转交给底层 MapLibre 原生手势。
     * 避免 JS 自行模拟平移缩放造成的增量累加漂移、锚点偏移与松手回弹，使手势手感与位置页完全一致。
     */
    private final class RouteGestureWebView extends WebView {
        private boolean forwardToMap;
        private MotionEvent initialDown;
        private float startRawX, startRawY;

        RouteGestureWebView(Context context) {
            super(context);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent ev) {
            if (map == null || tiles == null || dialogVisible) return super.dispatchTouchEvent(ev);
            int action = ev.getActionMasked();

            if (action == MotionEvent.ACTION_DOWN) {
                forwardToMap = false;
                recycleDown();
                initialDown = MotionEvent.obtain(ev);
                startRawX = ev.getRawX();
                startRawY = ev.getRawY();
            } else if (forwardToMap) {
                sendToMap(ev);
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    forwardToMap = false;
                    recycleDown();
                }
                return true;
            } else if (action == MotionEvent.ACTION_POINTER_DOWN && ev.getPointerCount() >= 2 && !movingPoint) {
                enterMapForward(ev);
                return true;
            } else if (action == MotionEvent.ACTION_MOVE && !movingPoint && ev.getPointerCount() == 1) {
                float dx = ev.getRawX() - startRawX, dy = ev.getRawY() - startRawY;
                if (dx * dx + dy * dy > touchSlopPx * touchSlopPx * 2f && !isNodeDown() && beganOnMap()) {
                    enterMapForward(ev);
                    return true;
                }
            }

            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                recycleDown();
            }
            return super.dispatchTouchEvent(ev);
        }

        private boolean beganOnMap() {
            if (initialDown == null) return false;
            float x=initialDown.getX(), y=initialDown.getY();
            return x>=tiles.getLeft() && x<tiles.getRight() && y>=tiles.getTop() && y<tiles.getBottom();
        }
        private boolean isNodeDown() {
            if (!editNodes || initialDown == null || nodes.isEmpty()) return false;
            float xPx=initialDown.getX()-tiles.getLeft(), yPx=initialDown.getY()-tiles.getTop();
            double maxR = 22 * density;
            for (LatLng n : nodes) {
                Point p = pixel(n);
                if (Math.hypot(p.x - xPx, p.y - yPx) <= maxR) return true;
            }
            return false;
        }

        private void enterMapForward(MotionEvent current) {
            // 1. Cancel WebView/JS gesture cleanly so JS pointercancel resets gesture state (no jump on finger-up)
            long now = SystemClock.uptimeMillis();
            MotionEvent cancel = MotionEvent.obtain(current.getDownTime(), now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();

            // 2. Feed complete DOWN sequence to MapView so native gesture detector recognizes full pinch/rotate/scroll
            if (initialDown != null) {
                MotionEvent d = MotionEvent.obtain(initialDown);
                offsetToTiles(d);
                tiles.dispatchTouchEvent(d);
                d.recycle();
            }
            sendToMap(current);
            forwardToMap = true;
        }

        private void offsetToTiles(MotionEvent m) {
            // #map origin and tiles origin coincide; offset by panel vs tiles position defensively
            m.offsetLocation(panel.getLeft() - tiles.getLeft(), panel.getTop() - tiles.getTop());
        }

        private void sendToMap(MotionEvent ev) {
            MotionEvent copy = MotionEvent.obtain(ev);
            offsetToTiles(copy);
            tiles.dispatchTouchEvent(copy);
            copy.recycle();
        }

        private void recycleDown() {
            if (initialDown != null) {
                initialDown.recycle();
                initialDown = null;
            }
        }
    }

    public final class Bridge {
        @JavascriptInterface public String initial() {
            JSONArray routes = new JSONArray();
            ArrayList<String> keys = new ArrayList<>(store.getAll().keySet());
            Collections.sort(keys);
            for (String name : keys) {
                try {
                    double[] raw = RunPath.decode(store.getString(name, ""));
                    JSONArray pts = new JSONArray();
                    for (int i = 1; i < raw.length; i += 2) pts.put(new JSONArray().put(raw[i]).put(raw[i + 1]));
                    routes.put(new JSONObject().put("name", name).put("id", routes.length() + 1).put("points", pts).put("speed", raw[0]));
                } catch (Exception ex) { continue; }
            }
            try {
                return new JSONObject().put("routes", routes).put("from", from)
                        .put("presets", new JSONArray().put(preset("setting_walk", R.string.setting_walk_default))
                                .put(preset("setting_run", R.string.setting_run_default))
                                .put(preset("setting_bike", R.string.setting_bike_default)))
                        .put("point", new JSONArray().put(seed().getLongitude()).put(seed().getLatitude()))
                        .put("selected", host.getSharedPreferences("route_ui", Context.MODE_PRIVATE).getString("selected", "")).toString();
            } catch (JSONException e) { return "{}"; }
        }

        @JavascriptInterface public boolean save(String rows, String previous, String selected) {
            try {
                JSONArray list = new JSONArray(rows), old = new JSONArray(previous);
                SharedPreferences.Editor editor = store.edit();
                for (int i = 0; i < old.length(); i++) editor.remove(old.getString(i));
                for (int i = 0; i < list.length(); i++) {
                    JSONObject r = list.getJSONObject(i);
                    editor.putString(r.getString("name"), RunPath.encode(pairs(r.getJSONArray("points")), r.getDouble("speed")));
                }
                java.util.Map<String, ?> before = store.getAll();
                if (!editor.commit()) {
                    SharedPreferences.Editor rollback = store.edit();
                    for (int i = 0; i < list.length(); i++) rollback.remove(list.getJSONObject(i).getString("name"));
                    for (java.util.Map.Entry<String, ?> item : before.entrySet())
                        if (item.getValue() instanceof String) rollback.putString(item.getKey(), (String) item.getValue());
                    rollback.commit();
                    return false;
                }
                select(selected);
                return true;
            } catch (Exception e) { return false; }
        }

        @JavascriptInterface public void select(String name) {
            host.getSharedPreferences("route_ui", Context.MODE_PRIVATE).edit().putString("selected", name).apply();
        }

        @JavascriptInterface public void ready() {
            main.post(() -> loaded = true);
        }

        @JavascriptInterface public void openMenu() {
            main.post(() -> { if (!disposed && visible()) host.openMenu(); });
        }

        @JavascriptInterface public void tick(String speed,String elapsed,String distance,double fraction,int preset){
            main.post(() -> {
                if (!disposed) controls.tick(speed,elapsed,distance,(float)fraction,preset);
            });
        }

        @JavascriptInterface public void panels(String mode, String title, boolean paused, String metrics) {
            main.post(() -> {
                if (disposed) return;
                controls.update(mode, title, paused, metrics.isEmpty()?new String[0]:metrics.split("[|]",4));
                controls.setVisibility(VISIBLE);
            });
        }

        @JavascriptInterface public void gestureMode(boolean nodes, boolean modal) {
            editNodes=nodes;
            if (dialogVisible != modal) {
                dialogVisible=modal;
                main.post(() -> {
                    if (panel != null) panel.setTranslationZ(modal ? 1f : 0f);
                });
            }
        }

        @JavascriptInterface public void useRoute(String name, boolean start) {
            select(name);
            main.post(() -> { if (start) host.runRoute(name); else host.showPosition(); });
        }

        @JavascriptInterface public void speed(double v) {
            main.post(() -> host.changeSpeed(v));
        }

        @JavascriptInterface public void pause() {
            main.post(host::toggleRoute);
        }

        @JavascriptInterface public void stop() {
            main.post(host::clearRoute);
        }

        @JavascriptInterface public void path(String data, int pick, int drag, double x, double y) {
            main.post(() -> renderNodes(data, pick, drag, x, y));
        }

        @JavascriptInterface public String mapFrame() {
            return onMap(() -> {
                FrameLayout.LayoutParams field=(FrameLayout.LayoutParams)controls.findViewById(R.id.mapTools).getLayoutParams();
                FrameLayout.LayoutParams mapBounds=MapPanels.mapBounds(controls);
                if (field.width<=0 || field.height<=0) return "[]";
                return new JSONArray().put(field.leftMargin).put(field.topMargin)
                        .put(field.width).put(field.height).put(mapBounds.height).toString();
            });
        }

        @JavascriptInterface public void viewport(double ratio, double x, double y, double w, double h, String points, int margin, boolean fit) {
            density = ratio;
            main.post(() -> frame((int) Math.round(x * ratio), (int) Math.round(y * ratio),
                    (int) Math.round(w * ratio), (int) Math.round(h * ratio), points, margin, fit));
        }

        @JavascriptInterface public String project(String source) {
            return onMap(() -> {
                JSONArray pts = new JSONArray(source), out = new JSONArray();
                for (int i = 0; i < pts.length(); i++) {
                    Point p = pixel(point(pts.getJSONArray(i)));
                    out.put(new JSONArray().put(p.x / density).put(p.y / density));
                }
                return out.toString();
            });
        }

        @JavascriptInterface public String world(double x, double y) {
            return onMap(() -> {
                LatLng p = atPixel(new Point((int) Math.round(x * density), (int) Math.round(y * density)));
                return new JSONArray().put(p.getLongitude()).put(p.getLatitude()).toString();
            });
        }

        @JavascriptInterface public void scale(double delta, double x, double y) {
            main.post(() -> {
                if (panel != null && map != null) {
                    map.moveCamera(CameraUpdateFactory.zoomBy(delta, new Point((int) (x * density), (int) (y * density))));
                    redraw();
                }
            });
        }
    }
}
