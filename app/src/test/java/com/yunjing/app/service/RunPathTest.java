package com.yunjing.app.service;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class RunPathTest {
    @Test
    public void speedTransitionCornerPauseAndArrival() {
        double k = Math.toDegrees(1 / 6371008.8);
        RunPath p = new RunPath(new double[]{0, 0, k * 100, 0, k * 100, k * 200}, 3, 0);
        double[] f = new double[3];

        p.sample(5000, f);
        p.setSpeed(10, 5000);
        p.sample(5000, f);
        assertEquals(15, p.travelled, 0.001);

        p.sample(14000, f);
        assertEquals(105, p.travelled, 0.001);
        assertTrue(p.segment >= 1);

        p.setSpeed(1.2, 14000);
        p.setSpeed(3.6, 14000);
        p.sample(24000, f);
        assertEquals(141, p.travelled, 0.001);

        assertTrue(p.sample(69000, f));
        assertEquals(300, p.travelled, 0.001);
        assertTrue(p.sample(70000, f));
        assertEquals(p.length, p.travelled, 0.001);
    }

    @Test
    public void encodeDecodeRoundTripPreservesSpeedAndNodes() {
        double[] map = {116.390000, 39.900000, 116.390180, 39.900180, 116.390500, 39.900500};
        double[] decoded = RunPath.decode(RunPath.encode(map, 3.5));
        assertEquals(map.length + 1, decoded.length);
        assertEquals(3.5, decoded[0], 0.000001);
        for (int i = 0; i < map.length; i++) {
            assertEquals(map[i], decoded[i + 1], 0.000001);
        }
    }
}
