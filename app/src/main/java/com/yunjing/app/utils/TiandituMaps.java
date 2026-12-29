package com.yunjing.app.utils;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.yunjing.app.BuildConfig;
import org.maplibre.android.MapLibre;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.expressions.Expression;
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.android.style.layers.Layer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.PropertyFactory;
import org.maplibre.android.style.layers.RasterLayer;
import org.maplibre.android.style.layers.SymbolLayer;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.android.style.sources.RasterSource;
import org.maplibre.android.style.sources.TileSet;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.LineString;
import org.maplibre.geojson.Point;

import java.util.ArrayList;
import java.util.List;

/**
 * MapLibre + 天地图在线瓦片的统一配置与图层工具。
 * 坐标统一使用 WGS84（天地图 _w 瓦片无火星坐标偏移）。
 */
public final class TiandituMaps {
    public static final String PREFS_CUSTOM_KEY = "setting_tianditu_key";
    /** 天地图在线瓦片最高有效级别为 18（19 级及以上服务器返回 1x1 空白图）。 */
    public static final int MAX_TILE_ZOOM = 18;
    public static final double MIN_MAP_ZOOM = 3.0;
    public static final double MAX_MAP_ZOOM = 18.0;

    private static final String SRC_VEC = "tdt-vec-src";
    private static final String LAYER_VEC = "tdt-vec-layer";
    private static final String SRC_IMG = "tdt-img-src";
    private static final String LAYER_IMG = "tdt-img-layer";
    private static final String SRC_CIA = "tdt-cia-src";
    private static final String LAYER_CIA = "tdt-cia-layer";
    private static final String SRC_CVA = "tdt-cva-src";
    private static final String LAYER_CVA = "tdt-cva-layer";
    private static final String BASE_STYLE_JSON = "{\"version\":8,\"glyphs\":\"https://demotiles.maplibre.org/font/{fontstack}/{range}.pbf\",\"sources\":{},\"layers\":[{\"id\":\"tdt-bg\",\"type\":\"background\",\"paint\":{\"background-color\":\"#E8EFEA\"}}]}";

    private TiandituMaps() {
    }

    public static void ensureInit(Context context) {
        MapLibre.getInstance(context.getApplicationContext());
    }

    /** 优先使用用户在设置中自行填写的 Key；未填写时使用构建注入的默认 Key。 */
    public static String effectiveKey(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String custom = prefs.getString(PREFS_CUSTOM_KEY, "");
        return selectKey(custom, BuildConfig.TIANDITU_KEY);
    }

    public static boolean hasMapKey(Context context) {
        return !effectiveKey(context).isEmpty();
    }

    public static boolean hasCustomKey(Context context) {
        String custom = PreferenceManager.getDefaultSharedPreferences(context).getString(PREFS_CUSTOM_KEY, "");
        return custom != null && !custom.trim().isEmpty();
    }

    static TileSet tileSet(String t, String tk) {
        String[] urls = new String[4];
        for (int i = 0; i < 4; i++) {
            urls[i] = tileUrl(t, tk, i);
        }
        TileSet ts = new TileSet("tianditu-" + t, urls);
        // 限制瓦片请求级别不超过 18，超出部分由引擎对 18 级瓦片平滑放大，避免请求到 1x1 空白瓦片导致白屏
        ts.setMinZoom(3f);
        ts.setMaxZoom(MAX_TILE_ZOOM);
        return ts;
    }

    /** 生成单个天地图瓦片服务器的 XYZ 请求 URL（纯函数，便于单元测试）。 */
    public static String tileUrl(String layerType, String tk, int serverIndex) {
        int idx = Math.floorMod(serverIndex, 4);
        return "https://t" + idx + ".tianditu.gov.cn/DataServer?T=" + layerType
                + "&x={x}&y={y}&l={z}&tk=" + tk;
    }

    /** 自定义 Key 非空时优先使用，否则回落到内置默认 Key（纯函数）。 */
    public static String selectKey(String customKey, String builtinKey) {
        if (customKey != null && !customKey.trim().isEmpty()) {
            return customKey.trim();
        }
        return builtinKey == null ? "" : builtinKey.trim();
    }

    public static Style.Builder baseStyle(Context context, boolean satellite) {
        ensureInit(context);
        String tk = effectiveKey(context);
        RasterSource vecSrc = new RasterSource(SRC_VEC, tileSet("vec_w", tk), 256);
        RasterSource imgSrc = new RasterSource(SRC_IMG, tileSet("img_w", tk), 256);
        RasterSource ciaSrc = new RasterSource(SRC_CIA, tileSet("cia_w", tk), 256);
        RasterSource cvaSrc = new RasterSource(SRC_CVA, tileSet("cva_w", tk), 256);

        RasterLayer vecLayer = new RasterLayer(LAYER_VEC, SRC_VEC);
        vecLayer.setProperties(PropertyFactory.visibility(satellite ? "none" : "visible"));
        RasterLayer imgLayer = new RasterLayer(LAYER_IMG, SRC_IMG);
        imgLayer.setProperties(PropertyFactory.visibility(satellite ? "visible" : "none"));
        RasterLayer ciaLayer = new RasterLayer(LAYER_CIA, SRC_CIA);
        ciaLayer.setProperties(PropertyFactory.visibility(satellite ? "visible" : "none"));
        RasterLayer cvaLayer = new RasterLayer(LAYER_CVA, SRC_CVA);
        cvaLayer.setProperties(PropertyFactory.visibility(satellite ? "none" : "visible"));

        return new Style.Builder()
                .fromJson(BASE_STYLE_JSON)
                .withSource(vecSrc).withSource(imgSrc).withSource(ciaSrc).withSource(cvaSrc)
                .withLayer(vecLayer)
                .withLayer(cvaLayer)
                .withLayer(imgLayer)
                .withLayer(ciaLayer);
    }

    public static void applyBaseType(Style style, boolean satellite) {
        if (style == null) return;
        Layer vec = style.getLayer(LAYER_VEC);
        Layer img = style.getLayer(LAYER_IMG);
        Layer cia = style.getLayer(LAYER_CIA);
        Layer cva = style.getLayer(LAYER_CVA);
        if (vec != null) vec.setProperties(PropertyFactory.visibility(satellite ? "none" : "visible"));
        if (cva != null) cva.setProperties(PropertyFactory.visibility(satellite ? "none" : "visible"));
        if (img != null) img.setProperties(PropertyFactory.visibility(satellite ? "visible" : "none"));
        if (cia != null) cia.setProperties(PropertyFactory.visibility(satellite ? "visible" : "none"));
    }

    public static void addCircleSourceLayer(Style style, String sourceId, String layerId,
                                            String color, float radiusDp,
                                            String strokeColor, float strokeWidthDp) {
        if (style.getSource(sourceId) == null) {
            style.addSource(new GeoJsonSource(sourceId));
        }
        if (style.getLayer(layerId) != null) return;
        CircleLayer layer = new CircleLayer(layerId, sourceId);
        layer.setProperties(
                PropertyFactory.circleColor(color),
                PropertyFactory.circleRadius(radiusDp),
                PropertyFactory.circleStrokeColor(strokeColor),
                PropertyFactory.circleStrokeWidth(strokeWidthDp)
        );
        style.addLayer(layer);
    }

    public static void addLineSourceLayer(Style style, String sourceId, String layerId,
                                          String color, float widthDp) {
        if (style.getSource(sourceId) == null) {
            style.addSource(new GeoJsonSource(sourceId));
        }
        if (style.getLayer(layerId) != null) return;
        LineLayer layer = new LineLayer(layerId, sourceId);
        layer.setProperties(
                PropertyFactory.lineColor(color),
                PropertyFactory.lineWidth(widthDp),
                PropertyFactory.lineCap("round")
        );
        style.addLayer(layer);
    }

    /** 位图图标图层（每个 Feature 需带字符串属性 icon 对应已 addImage 的 key），不依赖字体 glyphs 服务。 */
    public static void addBitmapIconLayer(Style style, String sourceId, String layerId) {
        if (style.getSource(sourceId) == null) {
            style.addSource(new GeoJsonSource(sourceId));
        }
        if (style.getLayer(layerId) != null) return;
        SymbolLayer layer = new SymbolLayer(layerId, sourceId);
        layer.setProperties(
                PropertyFactory.iconImage("{icon}"),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconSize(1f)
        );
        style.addLayer(layer);
    }

    public static void updatePoints(Style style, String sourceId, List<LatLng> points, List<String> iconKeys) {
        GeoJsonSource source = style.getSourceAs(sourceId);
        if (source == null) return;
        List<Feature> features = new ArrayList<>();
        if (points != null) {
            for (int i = 0; i < points.size(); i++) {
                LatLng p = points.get(i);
                Feature f = Feature.fromGeometry(Point.fromLngLat(p.getLongitude(), p.getLatitude()));
                if (iconKeys != null && i < iconKeys.size()) {
                    f.addStringProperty("icon", iconKeys.get(i));
                }
                features.add(f);
            }
        }
        source.setGeoJson(FeatureCollection.fromFeatures(features.toArray(new Feature[0])));
    }

    public static void updateLine(Style style, String sourceId, List<LatLng> points) {
        GeoJsonSource source = style.getSourceAs(sourceId);
        if (source == null) return;
        if (points == null || points.size() < 2) {
            source.setGeoJson(FeatureCollection.fromFeatures(new Feature[0]));
            return;
        }
        List<Point> coords = new ArrayList<>();
        for (LatLng p : points) {
            coords.add(Point.fromLngLat(p.getLongitude(), p.getLatitude()));
        }
        source.setGeoJson(FeatureCollection.fromFeatures(new Feature[]{Feature.fromGeometry(LineString.fromLngLats(coords))}));
    }
}
