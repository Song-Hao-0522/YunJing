package com.yunjing.app;

import android.Manifest;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.IBinder;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;

import com.google.android.material.snackbar.Snackbar;

import com.yunjing.app.service.ServiceGo;
import com.yunjing.app.utils.TiandituMaps;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;

import com.yunjing.app.database.DataBaseHistoryLocation;
import com.yunjing.app.utils.GoUtils;

import com.elvishew.xlog.XLog;

import java.lang.ref.WeakReference;


public class MainActivity extends BaseActivity implements SensorEventListener {
    /* 对外 */
    public static final String LAT_MSG_ID = "LAT_VALUE";
    public static final String LNG_MSG_ID = "LNG_VALUE";
    public static final String ALT_MSG_ID = "ALT_VALUE";

    public static final String POI_NAME = "POI_NAME";
    public static final String POI_ADDRESS = "POI_ADDRESS";
    public static final String POI_LONGITUDE = "POI_LONGITUDE";
    public static final String POI_LATITUDE = "POI_LATITUDE";

    private SharedPreferences sharedPreferences;

    /*============================== 主界面地图 相关 ==============================*/
    /************** 地图 *****************/
    private static WeakReference<MainActivity> sActiveInstance;
    private MapView mMapView;
    private MapLibreMap mMap;
    private Bundle mMapSavedState;
    private LatLng mMarkLatLngMap = new LatLng(36.547743718042415, 117.07018449827267); // 当前标记的地图点
    private String mMarkName = null;
    private SensorManager mSensorManager;
    private Sensor mSensorAccelerometer;
    private Sensor mSensorMagnetic;
    private float[] mAccValues = new float[3];//加速度传感器数据
    private float[] mMagValues = new float[3];//地磁传感器数据
    private final float[] mR = new float[9];//旋转矩阵，用来保存磁场和加速度的数据
    private final float[] mDirectionValues = new float[3];//模拟方向传感器的数据（原始数据为弧度）
    /************** 定位 *****************/
    private LocationManager mLocManager;
    private boolean mHasRealLocation = false;
    private LatLng mLastRealLocation = null;
    private boolean mLocationFollowLock = false;
    private boolean mStyleReady = false;
    private String mLoadedMapKey = "";
    private boolean mKeyPromptShown = false;
    private final android.os.Handler updateHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable autoUpdateCheckRunnable = () -> com.yunjing.app.utils.UpdateChecker.checkAuto(this);
    private boolean mLocationUpdatesActive = false;
    private final LocationListener mLocationListener = new LocationListener() {
        @Override public void onLocationChanged(@NonNull Location location) {
            handleRealLocation(location);
        }
    };
    private double mCurrentLat = 0.0;       // 当前真实位置的 WGS84 纬度
    private double mCurrentLon = 0.0;       // 当前真实位置的 WGS84 经度
    private float mCurrentDirection = 0.0f;
    private boolean isFirstLoc = true; // 是否首次定位
    private boolean isMockServStart = false;
    private boolean boundToGo;
    private ServiceGo.ServiceGoBinder mServiceBinder;
    private ServiceConnection mConnection;
    private TextView mButtonStart;
    private PositionPanel panel;
    private MotionArrow heading;
    /*============================== 历史记录 相关 ==============================*/
    private SQLiteDatabase mLocationHistoryDB;

    /**
     * 清除数据或撤回同意前，关闭当前地图页并停止模拟服务、解绑服务、关闭数据库。
     */
    public static void closeActiveInstance() {
        MainActivity activity = sActiveInstance == null ? null : sActiveInstance.get();
        if (activity != null) {
            activity.runOnUiThread(activity::cleanupBeforeExit);
        }
    }

    private void cleanupBeforeExit() {
        clearRoute();
        stopGoLocation();
        if (mLocationHistoryDB != null) {
            mLocationHistoryDB.close();
            mLocationHistoryDB = null;
        }
        finish();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!GoApplication.hasPrivacyConsent(this)) {
            finish();
            return;
        }
        ((GoApplication) getApplication()).initMap();
        sActiveInstance = new WeakReference<>(this);
        setContentView(R.layout.activity_main);
        drawer=findViewById(R.id.mainDrawer);
        setupMenu();

        getWindow().setStatusBarColor(0xfff6faf7);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        panel = new PositionPanel(this);
        heading = new MotionArrow(findViewById(R.id.bdMapView));
        findViewById(R.id.uiHistory).setOnClickListener(v -> openHistory());
        findViewById(R.id.copyPoint).setOnClickListener(v -> {
            String text = coordinates();
            if (text.isEmpty()) return;
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("WGS84", text));
            GoUtils.DisplayToast(this, "坐标已复制");
        });

        XLog.i("MainActivity: onCreate");

        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(this);



        mMapSavedState = savedInstanceState;
        initMap();

        initMapLocation();

        initMapButton();

        initGoBtn();
        MapPanels.bindTabs(findViewById(R.id.drawer_layout),false,this::resetMap,()->openRoutes(false));
        findViewById(R.id.fromPoint).setOnClickListener(v->openRoutes(true));
        mMarkLatLngMap=null;
        refreshPanel();

        mConnection = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder service) {
                mServiceBinder = (ServiceGo.ServiceGoBinder)service;
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {

            }
        };

        initStoreHistory();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (mMapView != null) {
            mMapView.onStart();
        }
    }

    @Override
    protected void onPause() {
        XLog.i("MainActivity: onPause");
        positionHandler.removeCallbacks(followMock);
        if(routePage!=null && routePage.visible())routePage.pausePage();
        if (mMapView != null) {
            mMapView.onPause();
        }
        if (mSensorManager != null) {
            mSensorManager.unregisterListener(this);
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!GoApplication.hasPrivacyConsent(this)) {
            stopGoLocation();
            finish();
            return;
        }
        XLog.i("MainActivity: onResume");
        if (mMapView == null || mSensorManager == null) {
            finish();
            return;
        }
        mMapView.onResume();
        updateHandler.removeCallbacks(autoUpdateCheckRunnable);
        updateHandler.postDelayed(autoUpdateCheckRunnable, 2000);
        startRealLocationUpdates();
        reloadMapKeyIfNeeded();
        acceptHistory(getIntent());
        if(routePage!=null && routePage.visible())routePage.resumePage();
        if(routeGps!=null&&routeFloat==null)showRouteFloat();
        positionHandler.removeCallbacks(followMock);
        if(isMockServStart)positionHandler.post(followMock);
        mSensorManager.registerListener(this, mSensorAccelerometer, SensorManager.SENSOR_DELAY_UI);
        mSensorManager.registerListener(this, mSensorMagnetic, SensorManager.SENSOR_DELAY_UI);
    }

    @Override
    protected void onStop() {
        XLog.i("MainActivity: onStop");
        stopRealLocationUpdates();
        if (mMapView != null) {
            mMapView.onStop();
        }
        //取消注册传感器监听
        if (mSensorManager != null) {
            mSensorManager.unregisterListener(this);
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        XLog.i("MainActivity: onDestroy");
        clearRoute();

        stopGoLocation();


        if (mSensorManager != null) {
            mSensorManager.unregisterListener(this);
        }

        // 退出时销毁定位
        stopRealLocationUpdates();
        if(routePage!=null)routePage.dispose();
        if (mMapView != null) {
            mMapView.onDestroy();
        }

        //close db
        if (mLocationHistoryDB != null) {
            mLocationHistoryDB.close();
            mLocationHistoryDB = null;
        }
        if (sActiveInstance != null && sActiveInstance.get() == this) {
            sActiveInstance = null;
        }

        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (drawer.isDrawerVisible(android.view.Gravity.START)) {
            drawer.closeDrawer(android.view.Gravity.START);
            return;
        }
        if(routePage!=null&&routePage.visible()){routePage.back();return;}
        moveTaskToBack(false);
    }

    @Override
    public void onSensorChanged(SensorEvent sensorEvent) {
        if(sensorEvent.sensor.getType() == Sensor.TYPE_ACCELEROMETER){
            mAccValues = sensorEvent.values;
        }
        else if(sensorEvent.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD){
            mMagValues = sensorEvent.values;
        }

        SensorManager.getRotationMatrix(mR, null, mAccValues, mMagValues);
        SensorManager.getOrientation(mR, mDirectionValues);
        mCurrentDirection = (float) Math.toDegrees(mDirectionValues[0]);    // 弧度转角度
        if (mCurrentDirection < 0) {    // 由 -180 ~ + 180 转为 0 ~ 360
            mCurrentDirection += 360;
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int i) {

    }

    /*============================== NavigationView 相关 ==============================*/
    private void openHistory() {
        startActivity(new Intent(this, HistoryActivity.class));
    }

    private androidx.drawerlayout.widget.DrawerLayout drawer;

    void openMenu() {
        drawer.openDrawer(android.view.Gravity.START);
    }

    private void setupMenu() {
        MapMenu sheet = new MapMenu(this, drawer);
        sheet.section("常用");
        sheet.option("欢迎页", R.drawable.ui_home, () -> startActivity(new Intent(this, WelcomeActivity.class)));
        sheet.option("历史记录", R.drawable.ui_time, this::openHistory);
        sheet.section("应用与定位");
        sheet.option("设置", R.drawable.ui_settings, () ->
                startActivity(new Intent(this, SettingsActivity.class)));
        sheet.option("天地图 Key", R.drawable.ui_key, () ->
                TiandituMaps.showKeyInputDialog(this, this::reloadMapKeyIfNeeded));
        sheet.option("开发人员选项", R.drawable.ui_settings, () -> {
            if (GoUtils.isDeveloperOptionsEnabled(this)) {
                try {
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
                    return;
                } catch (android.content.ActivityNotFoundException ignored) {}
            }
            GoUtils.DisplayToast(this, getString(R.string.app_error_dev));
        });
        sheet.section("项目与支持");
        sheet.option("项目主页", R.drawable.ui_external, () -> openProject(""));
        sheet.option("问题反馈", R.drawable.ui_external, () -> openProject("/issues"));
        sheet.option("检查更新", R.drawable.ic_menu_upgrade, () -> com.yunjing.app.utils.UpdateChecker.checkManual(this));
        sheet.option("版本发布", R.drawable.ui_external, () -> openProject("/releases"));
    }

    private String coordinates() {
        if (mMarkLatLngMap == null && !isMockServStart && !mHasRealLocation) return "";
        return String.format(java.util.Locale.ROOT, "%.6f , %.6f",
                mMarkLatLngMap == null ? mCurrentLon : mMarkLatLngMap.getLongitude(),
                mMarkLatLngMap == null ? mCurrentLat : mMarkLatLngMap.getLatitude());
    }

    private void refreshPanel() {
        if (panel == null) return;
        panel.update(mMarkLatLngMap != null, mMarkName, coordinates(), isMockServStart, routeGps != null);
    }

    private void syncPin() {
        if (mMap != null && panel != null) panel.pin(mMarkLatLngMap == null ? null :
                mMap.getProjection().toScreenLocation(mMarkLatLngMap));
    }

    private static final String SRC_BLUE = "ma-blue-src";
    private static final String LAYER_BLUE = "ma-blue-layer";
    private static final String SRC_RLINE = "ma-rline-src";
    private static final String LAYER_RLINE = "ma-rline-layer";
    private static final String SRC_RDOT = "ma-rdot-src";
    private static final String LAYER_RDOT = "ma-rdot-layer";

    private void initMap() {
        mMapView = findViewById(R.id.bdMapView);
        mMapView.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> v.post(this::syncPin));
        mMapView.onCreate(mMapSavedState);
        mLoadedMapKey = TiandituMaps.effectiveKey(this);
        TiandituMaps.ensureInit(this);
        mMapView.getMapAsync(mlMap -> {
            if (isDestroyed() || isFinishing()) return;
            mMap = mlMap;
            heading.bind(mlMap);
            mlMap.setMinZoomPreference(TiandituMaps.MIN_MAP_ZOOM);
            mlMap.addOnCameraMoveListener(this::syncPin);
            mlMap.addOnCameraIdleListener(this::syncPin);
            mlMap.setMaxZoomPreference(TiandituMaps.MAX_MAP_ZOOM);
            mlMap.setCameraPosition(new CameraPosition.Builder().target(mLastRealLocation != null ? mLastRealLocation : new LatLng(39.9042, 116.4074)).zoom(mLastRealLocation != null ? 15.0 : 5.0).build());
            mlMap.addOnCameraMoveStartedListener(reason -> { if (reason == org.maplibre.android.maps.MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) setLocationFollowLock(false); });
            mlMap.getUiSettings().setLogoEnabled(false);
            mlMap.getUiSettings().setAttributionEnabled(false);
            mlMap.getUiSettings().setCompassEnabled(false);
            mlMap.setStyle(TiandituMaps.baseStyle(this, false), style -> {
                setupMapOverlayLayers(style);
                mStyleReady = true;
                renderSelectedPoint();
                if (mHasRealLocation && mLastRealLocation != null && !isMockServStart) {
                    heading.update(mLastRealLocation,0,false);
                    maybeMoveToFirstLocation(mLastRealLocation);
                }
            });
            mlMap.addOnMapClickListener(point -> {
                if (!canPickPoint()) return true;
                mMarkName = null;
                mMarkLatLngMap = point;
                markMap();
                return true;
            });
            mlMap.addOnMapLongClickListener(point -> {
                if (!canPickPoint()) return true;
                mMarkName = null;
                mMarkLatLngMap = point;
                markMap();
                return true;
            });
        });

        mSensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (mSensorManager != null) {
            mSensorAccelerometer = mSensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (mSensorAccelerometer != null) {
                mSensorManager.registerListener(this, mSensorAccelerometer, SensorManager.SENSOR_DELAY_UI);
            }
            mSensorMagnetic = mSensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
            if (mSensorMagnetic != null) {
                mSensorManager.registerListener(this, mSensorMagnetic, SensorManager.SENSOR_DELAY_UI);
            }
        }
    }

    private void setupMapOverlayLayers(Style style) {
        TiandituMaps.addLineSourceLayer(style, SRC_RLINE, LAYER_RLINE, "#00AC99", 5f);
        TiandituMaps.addCircleSourceLayer(style, SRC_RDOT, LAYER_RDOT, "#008577", 6f, "#ffffff", 2f);
        TiandituMaps.addCircleSourceLayer(style, SRC_BLUE, LAYER_BLUE, "#1E88E5", 7f, "#ffffff", 3f);

    }

    private interface StyleAction {
        void apply(Style style);
    }

    private void withMapStyle(StyleAction action) {
        MapLibreMap map = mMap;
        if (map == null) return;
        map.getStyle(style -> {
            if (!isDestroyed() && mMap == map) action.apply(style);
        });
    }

    private void renderSelectedPoint() {
        syncPin();
        refreshPanel();
    }

    private void updateBlueDotOnMap(LatLng pos) {
        withMapStyle(style -> TiandituMaps.updatePoints(style, SRC_BLUE,
                pos != null ? java.util.Collections.singletonList(pos) : java.util.Collections.emptyList(), null));
    }

    private void renderRouteLineOverlay(java.util.List<LatLng> line) {
        withMapStyle(style -> {
            TiandituMaps.updateLine(style, SRC_RLINE, line);
            TiandituMaps.updatePoints(style, SRC_RDOT, line, null);
        });
    }

    private void clearRouteOverlaysOnMap() {
        withMapStyle(style -> {
            TiandituMaps.updateLine(style, SRC_RLINE, null);
            TiandituMaps.updatePoints(style, SRC_RDOT, null, null);
        });
    }

    //开启地图的定位图层：使用系统 LocationManager 获取真实位置（过滤模拟位置）
    private void initMapLocation() {
        mLocManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        startRealLocationUpdates();
    }

    private void startRealLocationUpdates() {
        if (isMockServStart || mLocationUpdatesActive) return;
        if (mLocManager == null) mLocManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (mLocManager == null) return;
        boolean fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (!fine && !coarse) return;
        try {
            mLocManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, mLocationListener);
        } catch (Exception ignored) {}
        try {
            mLocManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 1500L, 0f, mLocationListener);
        } catch (Exception ignored) {}
        mLocationUpdatesActive = true;
        try {
            Location best = null;
            for (String provider : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER}) {
                Location candidate = mLocManager.getLastKnownLocation(provider);
                if (candidate != null && (best == null || candidate.getTime() > best.getTime())) best = candidate;
            }
            if (best != null) handleRealLocation(best);
        } catch (Exception ignored) {}
    }

    private void stopRealLocationUpdates() {
        if (mLocManager != null && mLocationUpdatesActive) {
            try {
                mLocManager.removeUpdates(mLocationListener);
            } catch (Exception ignored) {}
        }
        mLocationUpdatesActive = false;
    }

    private static boolean isMockLocation(Location loc) {
        if (Build.VERSION.SDK_INT >= 31) return loc.isFromMockProvider();
        return loc.getExtras() != null && loc.getExtras().getBoolean("mockLocation", false);
    }

    private void handleRealLocation(Location loc) {
        if (loc == null || isMockLocation(loc) || mMapView == null) return;
        LatLng previous=mLastRealLocation;
        mHasRealLocation = true;
        mLastRealLocation = new LatLng(loc.getLatitude(), loc.getLongitude());
        if (isMockServStart) return;
        boolean moving = previous!=null && loc.hasBearing() && loc.hasSpeed() && loc.getSpeed()>0.3f
                && previous.distanceTo(mLastRealLocation)>0.5;
        heading.update(mLastRealLocation,loc.getBearing(),moving);
        mCurrentLat = loc.getLatitude();
        mCurrentLon = loc.getLongitude();
        refreshPanel();
        if (routePage != null) routePage.setUserLocation(loc.getLongitude(),loc.getLatitude(),loc.getBearing(),moving);
        if (mLocationFollowLock && mMap != null) {
            mMap.moveCamera(CameraUpdateFactory.newLatLng(mLastRealLocation));
        } else {
            maybeMoveToFirstLocation(mLastRealLocation);
        }
    }

    private void maybeMoveToFirstLocation(LatLng target) {
        if (!isFirstLoc || mMap == null || !mStyleReady || target == null) return;
        if (mMarkLatLngMap != null || routeGps != null) return;
        isFirstLoc = false;
        mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(target, 16.0));
    }

    private void setLocationFollowLock(boolean enabled) {
        mLocationFollowLock = enabled;
    }

    LatLng locationForMap() {
        // A saved route or its moving runner is not a device location.
        if (isMockServStart && routeGps == null) return new LatLng(mCurrentLat, mCurrentLon);
        LatLng target = mLastRealLocation;
        if (target == null) {
            // 还没有拿到定位，触发一次主动刷新并提示
            startRealLocationUpdates();
            GoUtils.DisplayToast(this, isMockServStart ? "暂无真实定位" : "正在获取当前位置，请稍候…");
        }
        return target;
    }

    private void locateAndLockCurrentPosition() {
        LatLng target = locationForMap();
        if (target == null) return;
        setLocationFollowLock(true);
        if (routeGps != null) updateBlueDotOnMap(target);
        if (mMap != null) {
            double z = mMap.getCameraPosition().zoom;
            mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(target, Math.max(z, 16.0)));
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        startRealLocationUpdates();
    }

    /** 检查用户填写的 Key 状态：未填写显示提示卡片；Key 变更后立即重载底图样式（返回地图页自动生效）。 */
    private void reloadMapKeyIfNeeded() {
        String nowKey = TiandituMaps.effectiveKey(this);
        View tip = findViewById(R.id.keyRequiredTip);
        if (nowKey.isEmpty()) {
            if (tip != null) tip.setVisibility(View.VISIBLE);
            return;
        }
        if (tip != null) tip.setVisibility(View.GONE);
        if (mMap == null || nowKey.equals(mLoadedMapKey)) return;
        mLoadedMapKey = nowKey;
        RadioGroup grp = findViewById(R.id.RadioGroupMapType);
        boolean satellite = grp != null && grp.getCheckedRadioButtonId() != R.id.mapNormal;
        mStyleReady = false;
        mMap.setStyle(TiandituMaps.baseStyle(this, satellite), style -> {
            if (isDestroyed() || isFinishing()) return;
            setupMapOverlayLayers(style);
            mStyleReady = true;
            renderSelectedPoint();
            if (routeGps != null && mLocationFollowLock) updateBlueDotOnMap(mLastRealLocation);
        });
    }

    //地图上各按键的监听
    private void initMapButton() {
        RadioGroup mGroupMapType = this.findViewById(R.id.RadioGroupMapType);
        mGroupMapType.check(R.id.mapNormal);
        setLocationFollowLock(false);
        mGroupMapType.setOnCheckedChangeListener((group, checkedId) ->
                withMapStyle(style -> TiandituMaps.applyBaseType(style, checkedId != R.id.mapNormal)));

        MapPanels.bind(findViewById(R.id.drawer_layout), this::openMenu, () -> {
            if (mLocationFollowLock && routeGps == null) setLocationFollowLock(false);
            else locateAndLockCurrentPosition();
        }, () -> zoomMap(1), () -> zoomMap(-1));

        findViewById(R.id.keyRequiredTip).setOnClickListener(v ->
                TiandituMaps.showKeyInputDialog(this, this::reloadMapKeyIfNeeded));
        reloadMapKeyIfNeeded();
        if (mLoadedMapKey.isEmpty() && !mKeyPromptShown) {
            mKeyPromptShown = true;
            findViewById(R.id.keyRequiredTip).postDelayed(() ->
                    TiandituMaps.showKeyInputDialog(this, this::reloadMapKeyIfNeeded), 600);
        }

    }

    private void zoomMap(int delta) {
        if (mMap != null) mMap.animateCamera(CameraUpdateFactory.zoomBy(delta));
    }

    //标定选择的位置
    private boolean canPickPoint(){
        if(routeGps==null||!isMockServStart)return true;
        GoUtils.DisplayToast(this,"请先停止路线模拟再选点");
        return false;
    }

    private void initGoBtn() {
        mButtonStart = findViewById(R.id.faBtnStart);
        mButtonStart.setOnClickListener(v -> {
            if (routeGps != null && isMockServStart) openRoutes(false);
            else doGoLocation(v);
        });
    }

    private void markMap() {
        clearRoute();
        findViewById(R.id.fromPoint).setVisibility(mMarkLatLngMap != null ? View.VISIBLE : View.GONE);
        renderSelectedPoint();
    }

    private void resetMap() {
        if (routeGps != null) {
            if (isMockServStart && mMap != null) mMap.animateCamera(CameraUpdateFactory.newLatLng(new LatLng(mCurrentLat, mCurrentLon)));
            else fitSelectedRoute();
            return;
        }
        findViewById(R.id.fromPoint).setVisibility(View.GONE);
        mMarkLatLngMap = null; renderSelectedPoint();
        if (mMap != null && (mCurrentLat != 0.0 || mCurrentLon != 0.0)) {
            mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(mCurrentLat, mCurrentLon), 16.0));
        }
    }

    private void acceptHistory(Intent intent){
        if(!intent.hasExtra("history_lon"))return;
        double lon=intent.getDoubleExtra("history_lon",0);
        intent.removeExtra("history_lon");
        if(!canPickPoint())return;
        if (routePage != null && routePage.visible()) showPosition();
        mMarkName=intent.getStringExtra("history_name");
        mMarkLatLngMap=new LatLng(intent.getDoubleExtra("history_lat",0),lon);
        markMap();
        if (mMap != null) mMap.animateCamera(CameraUpdateFactory.newLatLng(mMarkLatLngMap));
    }

    private RouteFloat routeFloat;
    private LatLngBounds routeBounds;
    private void fitSelectedRoute(){
        if (mMap == null || routeBounds == null) return;
        mMapView.post(() -> {
            try { mMap.animateCamera(CameraUpdateFactory.newLatLngBounds(routeBounds, 140)); }
            catch (Exception ignored) {}
        });
    }
    private double[] routeGps;
    private String routeName;
    private double routeSpeed;
    private boolean routePaused;
    private int routeGeneration;

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if(intent.hasExtra("history_lon"))setIntent(intent);
    }

    private RoutePage routePage;
    void showPosition(){
        routePage.hidePage();
        findViewById(R.id.drawer_layout).setVisibility(View.VISIBLE);
        refreshPanel();
    }
    void runRoute(String name){
        if(isMockServStart||name==null||name.isEmpty())return;
        clearRoute();
        double[] raw=com.yunjing.app.service.RunPath.decode(getSharedPreferences("saved_run_paths_v1",MODE_PRIVATE).getString(name,""));
        double[] gps=new double[raw.length-1];
        java.util.ArrayList<LatLng> line=new java.util.ArrayList<>();
        LatLngBounds.Builder bounds=new LatLngBounds.Builder();
        for(int i=1;i<raw.length;i+=2){
            LatLng p=new LatLng(raw[i+1],raw[i]);
            line.add(p);bounds.include(p);
            gps[i-1]=p.getLongitude();gps[i]=p.getLatitude();
        }
        try{new com.yunjing.app.service.RunPath(gps,raw[0],0);}
        catch(IllegalArgumentException e){GoUtils.DisplayToast(this,e.getMessage());return;}
        routeName=name;routeGps=gps;routeSpeed=raw[0];
        mMarkLatLngMap=null;
        findViewById(R.id.fromPoint).setVisibility(View.GONE);
        renderSelectedPoint();
        renderRouteLineOverlay(line);
        routeBounds=bounds.build();fitSelectedRoute();
        doGoLocation(mButtonStart);
        if(!isMockServStart)clearRoute();
        else routePage.started(routeSpeed);
    }
    void changeSpeed(double value){
        if(routeGps==null||!isMockServStart||!(value>=0.1&&value<=30))return;
        routeSpeed=value;
        startService(new Intent(this,ServiceGo.class).setAction("route.speed").putExtra("speed",value));
        routePage.state(routePaused,routeSpeed);
    }
    void toggleRoute(){
        if(routeGps==null||!isMockServStart)return;
        routePaused=!routePaused;
        startService(new Intent(this,ServiceGo.class).setAction("route.pause").putExtra("paused",routePaused));
        if(routeFloat!=null)routeFloat.state(true,routePaused);
        routePage.state(routePaused,routeSpeed);
    }
    private void showRouteFloat(){
        if(!Settings.canDrawOverlays(this))return;
        if(routeFloat==null)routeFloat=new RouteFloat(this,routeName,this::toggleRoute,this::clearRoute);
        routeFloat.state(isMockServStart,routePaused);
    }
    void clearRoute(){clearRoute(false);}
    private void clearRoute(boolean done){
        if(routeGps==null)return;
        routeGeneration++;
        if(routePage!=null)routePage.ended(done);
        if(isMockServStart)stopGoLocation();
        if(routeFloat!=null)routeFloat.close();
        routeFloat=null;routeGps=null;routeBounds=null;routePaused=false;
        refreshPanel();
        clearRouteOverlaysOnMap();
        renderSelectedPoint();
    }
    private void startSelectedRoute(){
        final int ticket=++routeGeneration;
        android.os.ResultReceiver callback=new android.os.ResultReceiver(positionHandler){
            @Override protected void onReceiveResult(int code,android.os.Bundle b){
                if(ticket!=routeGeneration)return;
                if(code==3){
                    if(routeFloat!=null)routeFloat.progress(Math.min(routeGps.length/2-1,(int)b.getDouble("segment")+1),routeGps.length/2);
                    routePage.progress(b);
                    return;
                }
                clearRoute(code==1);
                GoUtils.DisplayToast(MainActivity.this,code==1?"已到达路线终点":"模拟位置写入失败");
            }
        };
        Intent job=new Intent(this,ServiceGo.class).putExtra("route_screen",true)
            .putExtra("run_speed",routeSpeed).putExtra("run_points",routeGps).putExtra("run_result",callback)
            .putExtra(LNG_MSG_ID,routeGps[0]).putExtra(LAT_MSG_ID,routeGps[1])
            .putExtra(ALT_MSG_ID,Double.parseDouble(sharedPreferences.getString("setting_altitude","55.0")));
        startForegroundService(job);
        boundToGo=bindService(job,mConnection,BIND_AUTO_CREATE);
        isMockServStart=true;
        refreshPanel();
        positionHandler.post(followMock);
        showRouteFloat();
    }

    private void openRoutes(boolean fromPoint) {
        if(isMockServStart && routeGps==null) {
            new AlertDialog.Builder(this).setMessage("停止当前模拟并进入路线？")
                .setNegativeButton("取消",null)
                .setPositiveButton("停止并进入",(d,w)->{
                    if(routeGps!=null)clearRoute();
                    else if(isMockServStart)stopGoLocation();
                    refreshPanel();
                    openRoutes(fromPoint);
                }).show();
            return;
        }
        LatLng point=fromPoint?mMarkLatLngMap:(mMap!=null?mMap.getCameraPosition().target:null);
        if(point==null) return;
        if(routePage==null){
            routePage=new RoutePage(this);
            if (mLastRealLocation != null && !isMockServStart)
                routePage.setUserLocation(mLastRealLocation.getLongitude(),mLastRealLocation.getLatitude(),0,false);
            this.<android.widget.FrameLayout>findViewById(R.id.mapPages).addView(routePage,-1,-1);
        }
        findViewById(R.id.drawer_layout).setVisibility(View.INVISIBLE);
        routePage.showPage(point,mMap!=null?(float)mMap.getCameraPosition().zoom:14f,fromPoint && !isMockServStart);
    }

    private final android.os.Handler positionHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable followMock=new Runnable(){
        @Override public void run(){
            if(!isMockServStart||isDestroyed())return;
            if(mServiceBinder!=null && mMap!=null){
                double[] xy=mServiceBinder.position();
                boolean moving=xy[3]>0 && !routePaused && (mCurrentLon!=xy[0] || mCurrentLat!=xy[1]);
                mCurrentLon=xy[0];mCurrentLat=xy[1];
                refreshPanel();
                LatLng point=new LatLng(mCurrentLat,mCurrentLon);
                heading.update(point,(float)xy[2],moving);
                if (routePage != null) routePage.setUserLocation(mCurrentLon,mCurrentLat,(float)xy[2],moving);
                if (routeGps == null && mLocationFollowLock) mMap.moveCamera(CameraUpdateFactory.newLatLng(point));
                try {
                    LatLngBounds bounds=mMap.getProjection().getVisibleRegion().latLngBounds;
                    if(!(routeGps!=null && mLocationFollowLock) && mMarkLatLngMap==null && bounds!=null && !bounds.contains(point))
                        mMap.moveCamera(CameraUpdateFactory.newLatLng(point));
                } catch (Exception ignored) {}
            }
            positionHandler.postDelayed(this,150);
        }
    };

    private void startGoLocation() {
        Intent serviceGoIntent = new Intent(MainActivity.this, ServiceGo.class);
        boundToGo=bindService(serviceGoIntent, mConnection, BIND_AUTO_CREATE);    // 绑定服务和活动，之后活动就可以去调服务的方法了
        serviceGoIntent.putExtra(LNG_MSG_ID, mMarkLatLngMap.getLongitude());
        serviceGoIntent.putExtra(LAT_MSG_ID, mMarkLatLngMap.getLatitude());
        double alt = Double.parseDouble(sharedPreferences.getString("setting_altitude", "55.0"));
        serviceGoIntent.putExtra(ALT_MSG_ID, alt);

        startForegroundService(serviceGoIntent);
        XLog.d("startForegroundService: ServiceGo");

        isMockServStart = true;
        if (mMap != null) mMap.animateCamera(CameraUpdateFactory.newLatLng(mMarkLatLngMap));
        positionHandler.post(followMock);
    }

    private void stopGoLocation() {
        if(!isMockServStart)return;
        if(boundToGo){
            unbindService(mConnection);
            boundToGo=false;
        }
        Intent serviceGoIntent = new Intent(MainActivity.this, ServiceGo.class);
        stopService(serviceGoIntent);
        isMockServStart = false;
        if (routeGps != null) {
            setLocationFollowLock(false);
            updateBlueDotOnMap(null);
        }
        if (mLastRealLocation != null) {
            mCurrentLon=mLastRealLocation.getLongitude();
            mCurrentLat=mLastRealLocation.getLatitude();
        }
        heading.update(mLastRealLocation,0,false);
        if(routePage!=null)routePage.setUserLocation(mCurrentLon,mCurrentLat,0,false);
        refreshPanel();
        positionHandler.removeCallbacks(followMock);
        mServiceBinder=null;
    }

    private void doGoLocation(View v) {
        if(routeGps!=null&&isMockServStart){clearRoute();return;}
        if (!GoUtils.isNetworkAvailable(this)) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_network));
            return;
        }

        if (!GoUtils.isGpsOpened(this)) {
            GoUtils.showEnableGpsDialog(this);
            return;
        }

        if (!Settings.canDrawOverlays(getApplicationContext())) {//悬浮窗权限判断
            GoUtils.showEnableFloatWindowDialog(this);
            XLog.e("无悬浮窗权限!");
            return;
        }

        if (isMockServStart) {
            if (mMarkLatLngMap == null) {
                stopGoLocation();
                Snackbar.make(v, "模拟位置已终止", Snackbar.LENGTH_LONG)
                        .setAction("Action", null).show();
                refreshPanel();
            } else {
                double alt = Double.parseDouble(sharedPreferences.getString("setting_altitude", "55.0"));
                if(mServiceBinder==null)return;
                mServiceBinder.setPosition(mMarkLatLngMap.getLongitude(), mMarkLatLngMap.getLatitude(), alt);
                if (mMap != null) mMap.animateCamera(CameraUpdateFactory.newLatLng(mMarkLatLngMap));
                Snackbar.make(v, "已传送到新位置", Snackbar.LENGTH_LONG)
                        .setAction("Action", null).show();

                recordCurrentLocation(mMarkLatLngMap.getLongitude(), mMarkLatLngMap.getLatitude());

                mMarkLatLngMap = null; renderSelectedPoint();

                findViewById(R.id.fromPoint).setVisibility(View.GONE);
            }
        } else {
            if (!GoUtils.isAllowMockLocation(this)) {
                GoUtils.showEnableMockLocationDialog(this);
                XLog.e("无模拟位置权限!");
            } else {
                if(routeGps!=null){startSelectedRoute();return;}
                if (mMarkLatLngMap == null) {
                    Snackbar.make(v, "请先在地图上选择位置", Snackbar.LENGTH_LONG)
                            .setAction("Action", null).show();
                } else {
                    startGoLocation();
                    refreshPanel();
                    Snackbar.make(v, "模拟位置已启动", Snackbar.LENGTH_LONG)
                            .setAction("Action", null).show();

                    recordCurrentLocation(mMarkLatLngMap.getLongitude(), mMarkLatLngMap.getLatitude());
                    mMarkLatLngMap = null; renderSelectedPoint();
                    renderSelectedPoint();

                    findViewById(R.id.fromPoint).setVisibility(View.GONE);
                }
            }
        }
    }

    /*============================== 历史记录 相关 ==============================*/
    private void initStoreHistory() {
        try {
            // 定位历史
            DataBaseHistoryLocation dbLocation = new DataBaseHistoryLocation(getApplicationContext());
            mLocationHistoryDB = dbLocation.getWritableDatabase();
        } catch (Exception e) {
            XLog.e("ERROR: sqlite init error");
        }
    }

    // 直接保存选点时已有的信息，无需再次联网解析地址。
    private void recordCurrentLocation(double lon, double lat) {
        String name = TextUtils.isEmpty(mMarkName)
                ? String.format(java.util.Locale.ROOT, "%.6f, %.6f", lat, lon) : mMarkName;
        ContentValues values = new ContentValues();
        values.put(DataBaseHistoryLocation.DB_COLUMN_LOCATION, name);
        values.put(DataBaseHistoryLocation.DB_COLUMN_LONGITUDE_WGS84, Double.toString(lon));
        values.put(DataBaseHistoryLocation.DB_COLUMN_LATITUDE_WGS84, Double.toString(lat));
        values.put(DataBaseHistoryLocation.DB_COLUMN_TIMESTAMP, System.currentTimeMillis() / 1000);
        values.put(DataBaseHistoryLocation.DB_COLUMN_LONGITUDE_CUSTOM, Double.toString(lon));
        values.put(DataBaseHistoryLocation.DB_COLUMN_LATITUDE_CUSTOM, Double.toString(lat));
        DataBaseHistoryLocation.saveHistoryLocation(mLocationHistoryDB, values);
    }

    private void openProject(String path) {
        String address=getString(R.string.project_url)+path;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(address)));
        } catch(android.content.ActivityNotFoundException unavailable) {
            new AlertDialog.Builder(this).setMessage(address).setPositiveButton("复制链接",(d,w)->
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("YunJing",address)))
                .setNegativeButton("取消",null).show();
        }
    }
}
