package com.yunjing.app.service;

import java.util.Arrays;

/** Short WGS84 routes. Samples use monotonic time, including when ticks are delayed. */
public final class RunPath {
    public static final int LIMIT = 512;
    private final double[] xy, metres;
    private long start;
    private double base;
    public volatile double speed;
    public final double length;
    public double travelled;

    private double distanceAt(long now){
        return base + Math.max(0L,now-start)*0.001*speed;
    }
    public synchronized void setSpeed(double value,long now){
        if(!(value>=0.1 && value<=30))return;
        base=distanceAt(now);
        start=now;
        speed=value;
    }
    public double segment;

    public RunPath(double[] input, double speed, long now) {
        validate(input, speed);
        xy = input.clone();
        this.speed = speed;
        start = now;
        metres = new double[xy.length / 2];
        for (int k = 1; k < metres.length; k++) {
            int i = 2*k;
            double dx = Math.toRadians(xy[i]-xy[i-2])*Math.cos(Math.toRadians((xy[i+1]+xy[i-1])/2));
            double dy = Math.toRadians(xy[i+1]-xy[i-1]);
            double segment = 6371008.8*Math.hypot(dx,dy);
            if (segment < 0.1) throw new IllegalArgumentException("请移开或删除相邻的重复点");
            metres[k] = metres[k-1] + segment;
        }
        length = metres[metres.length-1];
    }

    private static void validate(double[] p, double speed) {
        if (!(speed >= 0.1 && speed <= 30)) throw new IllegalArgumentException("请输入 0.1 到 30 米/秒");
        if (p == null || p.length < 4 || p.length % 2 != 0 || p.length > 2*LIMIT)
            throw new IllegalArgumentException("请在地图上选 2 到 512 个点");
        for (int i=0; i<p.length; i+=2) {
            if (!(Math.abs(p[i])<=180 && Math.abs(p[i+1])<=90)
                    || (i>0 && Math.abs(p[i]-p[i-2])>180))
                throw new IllegalArgumentException("请检查坐标，暂不支持跨日期变更线");
        }
    }

    /** Returns true on arrival. Never wraps or adds a return segment. */
    public synchronized boolean sample(long now, double[] out) {
        double d=distanceAt(now);
        travelled=Math.min(d,length);
        boolean done = d >= length;
        int k = Arrays.binarySearch(metres, d);
        if (k < 0) k = -k-2;
        k = Math.min(k, metres.length-2);
        int i = k*2;
        double f = (d-metres[k])/(metres[k+1]-metres[k]);
        segment=done ? metres.length-1 : k+f;
        double dx = xy[i+2]-xy[i], dy = xy[i+3]-xy[i+1];
        out[0] = done ? xy[i+2] : xy[i]+f*dx;
        out[1] = done ? xy[i+3] : xy[i+1]+f*dy;
        out[2] = (360+Math.toDegrees(Math.atan2(dx*Math.cos(Math.toRadians(out[1])),dy)))%360;
        return done;
    }

    // Persist original map coordinates, not the converted GPS coordinates.
    public static String encode(double[] map, double speed) {
        validate(map,speed);
        StringBuilder value = new StringBuilder("v1;").append(speed);
        for (double n : map) value.append(';').append(n);
        return value.toString();
    }

    public static double[] decode(String value) {
        if (value==null || value.length()>65536) throw new IllegalArgumentException();
        String[] fields=value.split(";",-1);
        if (fields.length<6 || fields.length>2*LIMIT+2 || !"v1".equals(fields[0]))
            throw new IllegalArgumentException();
        double[] data=new double[fields.length-1];
        for (int i=0; i<data.length; i++) data[i]=Double.parseDouble(fields[i+1]);
        validate(Arrays.copyOfRange(data,1,data.length),data[0]);
        return data;
    }
}
