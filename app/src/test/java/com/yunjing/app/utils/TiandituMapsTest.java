package com.yunjing.app.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class TiandituMapsTest {
    @Test
    public void tileUrlUsesHttpsAndXyzTokens() {
        String url = TiandituMaps.tileUrl("img_w", "test-key-123", 0);
        assertTrue(url.startsWith("https://t0.tianditu.gov.cn/DataServer?T=img_w"));
        assertTrue(url.contains("&x={x}&y={y}&l={z}"));
        assertTrue(url.endsWith("&tk=test-key-123"));

        String labelUrl = TiandituMaps.tileUrl("cia_w", "abc", 5);
        assertTrue(labelUrl.startsWith("https://t1.tianditu.gov.cn/")); // 5 mod 4 = 1
        assertEquals(TiandituMaps.tileUrl("vec_w", "k", 1), TiandituMaps.tileUrl("vec_w", "k", 5));
    }

    @Test
    public void selectKeyPrefersCustomOverBuiltin() {
        assertEquals("custom-key", TiandituMaps.selectKey("  custom-key  ", "builtin-key"));
        assertEquals("builtin-key", TiandituMaps.selectKey("", "  builtin-key "));
        assertEquals("builtin-key", TiandituMaps.selectKey(null, "builtin-key"));
        assertEquals("", TiandituMaps.selectKey("", null));
    }
    @Test
    public void tileSetCapsZoomAt18ToAvoidBlankTiles() {
        org.maplibre.android.style.sources.TileSet ts = TiandituMaps.tileSet("vec_w", "k");
        assertEquals(18f, ts.getMaxZoom(), 0.001f);
        assertEquals(TiandituMaps.MAX_MAP_ZOOM, ts.getMaxZoom(), 0.001);
    }
}
