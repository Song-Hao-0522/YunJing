package com.yunjing.app;

import android.annotation.SuppressLint;
import android.content.Context;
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
    private static final String LAYER_NODES = "rp-nodes-layer";
    private static final String SRC_RUNNER = "rp-runner-src";
    private static final String LAYER_RUNNER = "rp-runner-layer";
    private static final String SRC_ME = "rp-me-src";
    private static final String LAYER_ME = "rp-me-layer";
    private volatile LatLng userPos;

    private final MainActivity host;
    private volatile LatLng origin;
    private float zoom = 14f;
    private volatile boolean from;
    private volatile boolean loaded;
    private final ArrayList<LatLng> nodes = new ArrayList<>();
    private final HashMap<String, Bitmap> icons = new HashMap<>();
    private final Set<String> addedStyleIcons = new HashSet<>();
    private String lastData = "";
    private int selected = -1;
    private boolean movingPoint;
    private LatLng runnerPos;
    private WebView panel;
    private MapView tiles;
    private MapLibreMap map;
    private boolean disposed;
    private boolean mapStarted;
    private SharedPreferences store;
    private LatLng dragCenter;
    private double lonPerPx, latPerPx;
    private volatile double density;
    private final Handler main = new Handler(Looper.getMainLooper());

    @SuppressLint("SetJavaScriptEnabled")
    RoutePage(MainActivity owner) {
        super(owner);
        host = owner;
        setBackgroundColor(Color.WHITE);
        store = host.getSharedPreferences("saved_run_paths_v1", Context.MODE_PRIVATE);
        density = getResources().getDisplayMetrics().density;

        TiandituMaps.ensureInit(host);
        MapLibreMapOptions options = MapLibreMapOptions.createFromAttributes(host)
                .textureMode(true)
                .translucentTextureSurface(true);
        tiles = new MapView(host, options);
        tiles.onCreate(null);
        addView(tiles, new FrameLayout.LayoutParams(-1, -1));

        panel = new WebView(host);
        panel.setBackgroundColor(Color.TRANSPARENT);
        addView(panel, new FrameLayout.LayoutParams(-1, -1));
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
            mlMap.setMinZoomPreference(3.0);
            mlMap.setMaxZoomPreference(18.0);
            LatLng start = origin == null ? new LatLng(39.9, 116.39) : origin;
            mlMap.setCameraPosition(new CameraPosition.Builder().target(start).zoom(zoom > 0 ? zoom : 14).build());
            mlMap.getUiSettings().setAllGesturesEnabled(false);
            mlMap.getUiSettings().setLogoEnabled(false);
            mlMap.getUiSettings().setAttributionEnabled(false);
            mlMap.setStyle(TiandituMaps.baseStyle(host, false), style -> {
                if (disposed) return;
                setupRouteLayers(style);
                addedStyleIcons.clear();
                icons.clear();
                lastData = "";
                js("syncMap(false)");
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
        TiandituMaps.addLineSourceLayer(style, SRC_LINE, LAYER_LINE, "#008477", 2.6f);
        TiandituMaps.addBitmapIconLayer(style, SRC_NODES, LAYER_NODES);
        TiandituMaps.addCircleSourceLayer(style, SRC_RUNNER, LAYER_RUNNER, "#2269ff", 7f, "#ffffff", 2f);
        TiandituMaps.addCircleSourceLayer(style, SRC_ME, LAYER_ME, "#1E88E5", 7f, "#ffffff", 3f);
        LatLng me = userPos;
        if (me != null) TiandituMaps.updatePoints(style, SRC_ME, Collections.singletonList(me), null);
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
        icons.clear();
    }

    private String iconKey(int index, int color) {
        String key = index + "-" + Integer.toHexString(color);
        if (!icons.containsKey(key)) {
            float density = this.density > 0 ? (float) this.density : 2f;
            int r = (int) Math.ceil(density * (index >= 100 ? 14 : 11));
            Bitmap image = Bitmap.createBitmap(r * 2, r * 2, Bitmap.Config.ARGB_8888);
            image.setDensity(Math.round(density * 160));
            Canvas c = new Canvas(image);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(color == Color.WHITE ? 0xff007e72 : Color.WHITE);
            c.drawCircle(r, r, r - 1, p);
            p.setColor(color);
            c.drawCircle(r, r, r - (float) density * 2, p);
            if (index > 0) {
                p.setFakeBoldText(true);
                p.setTextSize(density * 10);
                p.setTextAlign(Paint.Align.CENTER);
                p.setColor(color == Color.WHITE ? 0xff00695e : Color.WHITE);
                c.drawText(String.valueOf(index), r, r - (p.ascent() + p.descent()) / 2, p);
            }
            icons.put(key, image);
        }
        return key;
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
            return;
        }
        if (drag >= 0 && drag < nodes.size()) {
            LatLng pos = atPixel(new Point((int) (x * density), (int) (y * density)));
            nodes.set(drag, pos);
            movingPoint = true;
        }
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < nodes.size(); i++) {
            int color = i == pick ? 0xff1866d1 : i == 0 ? 0xff00865f : i == nodes.size() - 1 ? 0xffdf6633 : Color.WHITE;
            keys.add(iconKey(i + 1, color));
        }
        map.getStyle(style -> {
            if (disposed) return;
            for (String k : keys) {
                if (addedStyleIcons.contains(k)) continue;
                Bitmap b = icons.get(k);
                if (b != null) {
                    style.addImage(k, b);
                    addedStyleIcons.add(k);
                }
            }
            TiandituMaps.updatePoints(style, SRC_NODES, nodes, keys);
            TiandituMaps.updateLine(style, SRC_LINE, nodes);
        });
    }

    /** 更新路线页上的当前位置蓝点（真实定位或正在模拟的位置，WGS84）。 */
    void setUserLocation(double lon, double lat) {
        LatLng pos = new LatLng(lat, lon);
        userPos = pos;
        if (map != null) {
            map.getStyle(style -> TiandituMaps.updatePoints(style, SRC_ME, Collections.singletonList(pos), null));
        }
    }

    void started(double speed) {
        js("startLive(" + speed + ")");
        moveRunner(0);
    }

    void state(boolean pause, double speed) {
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
        LatLng pos = runnerPos;
        map.getStyle(style -> TiandituMaps.updatePoints(style, SRC_RUNNER, Collections.singletonList(pos), null));
    }

    void progress(Bundle b) {
        moveRunner(b.getDouble("segment"));
        js("liveTick(" + b.getDouble("distance") + "," + b.getLong("elapsed") + "," + b.getDouble("length") + ")");
    }

    void ended(boolean done) {
        runnerPos = null;
        if (map != null) {
            map.getStyle(style -> TiandituMaps.updatePoints(style, SRC_RUNNER, Collections.emptyList(), null));
        }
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
                    int side = (int) (density * margin), vertical = (int) (density * 70);
                    map.moveCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), side, vertical, side, vertical));
                }
                main.postDelayed(refresh, 90);
                main.postDelayed(refresh, 400);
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

        @JavascriptInterface public void pan(double dx, double dy, boolean first) {
            main.post(() -> {
                if (panel == null || map == null) return;
                if (first || dragCenter == null) {
                    int x = tiles.getWidth() / 2, y = tiles.getHeight() / 2;
                    dragCenter = map.getCameraPosition().target;
                    LatLng a = atPixel(new Point(x - 100, y - 100));
                    LatLng b = atPixel(new Point(x + 100, y + 100));
                    lonPerPx = (b.getLongitude() - a.getLongitude()) / 200;
                    latPerPx = (b.getLatitude() - a.getLatitude()) / 200;
                }
                map.moveCamera(CameraUpdateFactory.newLatLng(new LatLng(
                        dragCenter.getLatitude() + dy * density * latPerPx,
                        dragCenter.getLongitude() + dx * density * lonPerPx)));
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
