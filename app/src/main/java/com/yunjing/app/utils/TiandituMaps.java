package com.yunjing.app.utils;

import android.content.Context;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.SharedPreferences;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import java.security.MessageDigest;
import java.util.Locale;

import androidx.preference.PreferenceManager;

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
    public static final String TIANDITU_CONSOLE_URL = "https://cloudcenter.tianditu.gov.cn";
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

    /** 仅使用用户自己在 App 内填写的天地图 Key；安装包不内置公共 Key。 */
    public static String effectiveKey(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String custom = prefs.getString(PREFS_CUSTOM_KEY, "");
        return custom == null ? "" : custom.trim();
    }

    public static boolean hasMapKey(Context context) {
        return !effectiveKey(context).isEmpty();
    }

    /** 读取当前运行包真实的签名证书 SHA1（用于申请 Key 的安全码填写）。 */
    public static String currentSigningSha1(Context context) {
        try {
            android.content.pm.PackageManager pm = context.getPackageManager();
            String pkg = context.getPackageName();
            byte[] certBytes = new byte[0];
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                android.content.pm.PackageInfo pi = pm.getPackageInfo(pkg, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
                if (pi.signingInfo != null) {
                    android.content.pm.Signature[] certs = pi.signingInfo.getApkContentsSigners();
                    if (certs == null || certs.length == 0) certs = pi.signingInfo.getSigningCertificateHistory();
                    if (certs != null && certs.length > 0) certBytes = certs[0].toByteArray();
                }
            }
            if (certBytes.length == 0) {
                android.content.pm.PackageInfo pi = pm.getPackageInfo(pkg, android.content.pm.PackageManager.GET_SIGNATURES);
                if (pi.signatures != null && pi.signatures.length > 0) certBytes = pi.signatures[0].toByteArray();
            }
            if (certBytes.length == 0) return "未知";
            byte[] digest = MessageDigest.getInstance("SHA-1").digest(certBytes);
            return formatSha1(digest);
        } catch (Exception e) {
            return "读取失败";
        }
    }

    public static String formatSha1(byte[] digest) {
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) {
            if (sb.length() > 0) sb.append(':');
            sb.append(String.format(Locale.ROOT, "%02X", b & 0xff));
        }
        return sb.toString();
    }

    /** 弹出自定义天地图 Key 输入对话框（含申请引导与包名/SHA1 一键复制），保存成功后回调 onSaved。 */
    public static void showKeyInputDialog(Context context, Runnable onSaved) {
        String pkg = context.getPackageName();
        String sha1 = currentSigningSha1(context);
        float d = context.getResources().getDisplayMetrics().density;
        int pad = Math.round(20 * d);

        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, Math.round(8 * d));

        TextView guide = new TextView(context);
        guide.setTextSize(14);
        guide.setTextColor(0xFF2B3A35);
        guide.setText("本地图服务不内置公共密钥，需要填写你自己申请的天地图 Key 才能使用。\n\n免费申请步骤：\n1. 点下方按钮复制「网址」到浏览器打开（或直接点「复制网址」）；\n2. 在天地图控制台创建「安卓端」应用，把下面分开的「包名」和「签名 SHA1」分别粘贴到对应的两个框里；\n3. 申请到 Key 后粘贴到下方输入框保存即可。\n（「经纬度单程·无需地图」模式不需要 Key）");
        box.addView(guide);

        TextView codeTv = new TextView(context);
        codeTv.setTextSize(11.5f);
        codeTv.setTextColor(0xFF0A4D40);
        codeTv.setBackgroundResource(com.yunjing.app.R.drawable.ui_soft);
        codeTv.setPadding(Math.round(10 * d), Math.round(8 * d), Math.round(10 * d), Math.round(8 * d));
        LinearLayout.LayoutParams lpCode = new LinearLayout.LayoutParams(-1, -2);
        lpCode.setMargins(0, Math.round(12 * d), 0, Math.round(10 * d));
        codeTv.setText("包名：" + pkg + "\n签名 SHA1：" + sha1);
        box.addView(codeTv, lpCode);

        // 三个独立复制按钮：包名、签名 SHA1、申请网址分开复制，直接对应表单三个输入框
        LinearLayout btnRow = new LinearLayout(context);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);

        android.widget.Button copyPkgBtn = new android.widget.Button(context);
        copyPkgBtn.setText("复制包名");
        copyPkgBtn.setTextSize(12f);
        copyPkgBtn.setOnClickListener(v -> copyText(context, "包名", pkg));
        btnRow.addView(copyPkgBtn, new LinearLayout.LayoutParams(0, -2, 1f));

        android.widget.Button copyShaBtn = new android.widget.Button(context);
        copyShaBtn.setText("复制SHA1");
        copyShaBtn.setTextSize(12f);
        copyShaBtn.setOnClickListener(v -> copyText(context, "签名SHA1", sha1));
        LinearLayout.LayoutParams lpSha = new LinearLayout.LayoutParams(0, -2, 1f);
        lpSha.setMargins(Math.round(6 * d), 0, Math.round(6 * d), 0);
        btnRow.addView(copyShaBtn, lpSha);

        android.widget.Button copyUrlBtn = new android.widget.Button(context);
        copyUrlBtn.setText("复制网址");
        copyUrlBtn.setTextSize(12f);
        copyUrlBtn.setOnClickListener(v -> copyText(context, "天地图申请网址", TIANDITU_CONSOLE_URL));
        btnRow.addView(copyUrlBtn, new LinearLayout.LayoutParams(0, -2, 1f));
        box.addView(btnRow);

        TextView urlTv = new TextView(context);
        urlTv.setTextSize(11f);
        urlTv.setTextColor(0xFF51675F);
        urlTv.setGravity(Gravity.CENTER);
        urlTv.setText("官方申请入口：" + TIANDITU_CONSOLE_URL);
        LinearLayout.LayoutParams lpUrl = new LinearLayout.LayoutParams(-1, -2);
        lpUrl.setMargins(0, Math.round(8 * d), 0, 0);
        box.addView(urlTv, lpUrl);

        EditText input = new EditText(context);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setSingleLine(true);
        input.setHint("在此粘贴你的天地图 Key（tk）");
        String existing = effectiveKey(context);
        if (!existing.isEmpty()) {
            input.setText(existing);
            input.setSelection(existing.length());
        }
        LinearLayout.LayoutParams lpInput = new LinearLayout.LayoutParams(-1, -2);
        lpInput.setMargins(0, Math.round(10 * d), 0, 0);
        box.addView(input, lpInput);

        android.widget.ScrollView scroll = new android.widget.ScrollView(context);
        scroll.addView(box);
        AlertDialog.Builder builder = new AlertDialog.Builder(context)
                .setTitle("填写你的天地图 Key")
                .setView(scroll)
                .setPositiveButton("保存并使用", null)
                .setNegativeButton("取消", null);
        AlertDialog dialog = builder.create();
        if (!existing.isEmpty()) {
            android.widget.Button clear = new android.widget.Button(context);
            clear.setText("清除已保存的 Key");
            clear.setTextColor(0xffa93b31);
            clear.setBackgroundResource(com.yunjing.app.R.drawable.ui_soft);
            box.addView(clear);
            clear.setOnClickListener(v ->
                new AlertDialog.Builder(context).setMessage("清除后地图将暂停加载，直到重新填写 Key。")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("清除", (confirm, action) -> {
                        PreferenceManager.getDefaultSharedPreferences(context).edit().remove(PREFS_CUSTOM_KEY).apply();
                        dialog.dismiss();
                        if (onSaved != null) onSaved.run();
                    }).show());
        }
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String val = input.getText().toString().trim();
                if (val.isEmpty()) {
                    Toast.makeText(context, "Key 不能为空，请先填写或粘贴你的天地图 Key", Toast.LENGTH_SHORT).show();
                    return;
                }
                PreferenceManager.getDefaultSharedPreferences(context).edit()
                        .putString(PREFS_CUSTOM_KEY, val).apply();
                Toast.makeText(context, "天地图 Key 已保存", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                if (onSaved != null) onSaved.run();
        });
    }

    private static void copyText(Context context, String label, String text) {
        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("YunJing", text));
            Toast.makeText(context, "已复制到剪贴板", Toast.LENGTH_SHORT).show();
        }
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
