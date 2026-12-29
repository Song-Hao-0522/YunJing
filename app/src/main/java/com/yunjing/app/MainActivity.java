package com.yunjing.app;

import android.Manifest;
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
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.preference.PreferenceManager;

import com.baidu.location.BDAbstractLocationListener;
import com.baidu.location.BDLocation;
import com.baidu.location.LocationClient;
import com.baidu.location.LocationClientOption;
import com.baidu.mapapi.map.BaiduMap;
import com.baidu.mapapi.map.BitmapDescriptor;
import com.baidu.mapapi.map.BitmapDescriptorFactory;
import com.baidu.mapapi.map.InfoWindow;
import com.baidu.mapapi.map.MapPoi;
import com.baidu.mapapi.map.MapStatus;
import com.baidu.mapapi.map.MapStatusUpdate;
import com.baidu.mapapi.map.MapStatusUpdateFactory;
import com.baidu.mapapi.map.MapView;
import com.baidu.mapapi.map.MarkerOptions;
import com.baidu.mapapi.map.MyLocationConfiguration;
import com.baidu.mapapi.map.MyLocationData;
import com.baidu.mapapi.model.LatLng;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.navigation.NavigationView;
import com.google.android.material.snackbar.Snackbar;

import com.yunjing.app.service.ServiceGo;

import com.yunjing.app.database.DataBaseHistoryLocation;
import com.yunjing.app.utils.ShareUtils;
import com.yunjing.app.utils.GoUtils;
import com.yunjing.app.utils.MapUtils;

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
    private static BitmapDescriptor sMapIndicator;
    private static WeakReference<MainActivity> sActiveInstance;
    private MapView mMapView;
    private static BaiduMap mBaiduMap = null;
    private LatLng mMarkLatLngMap = new LatLng(36.547743718042415, 117.07018449827267); // 当前标记的地图点
    private String mMarkName = null;
    private View mPoiView;
    private TextView mPoiAddress;
    private TextView mPoiLongitude;
    private TextView mPoiLatitude;
    private SensorManager mSensorManager;
    private Sensor mSensorAccelerometer;
    private Sensor mSensorMagnetic;
    private float[] mAccValues = new float[3];//加速度传感器数据
    private float[] mMagValues = new float[3];//地磁传感器数据
    private final float[] mR = new float[9];//旋转矩阵，用来保存磁场和加速度的数据
    private final float[] mDirectionValues = new float[3];//模拟方向传感器的数据（原始数据为弧度）
    /************** 定位 *****************/
    private LocationClient mLocClient = null;
    private double mCurrentLat = 0.0;       // 当前位置的百度纬度
    private double mCurrentLon = 0.0;       // 当前位置的百度经度
    private float mCurrentDirection = 0.0f;
    private boolean isFirstLoc = true; // 是否首次定位
    private boolean isMockServStart = false;
    private boolean boundToGo;
    private ServiceGo.ServiceGoBinder mServiceBinder;
    private ServiceConnection mConnection;
    private FloatingActionButton mButtonStart;
    /*============================== 历史记录 相关 ==============================*/
    private SQLiteDatabase mLocationHistoryDB;

    /**
     * 延迟获取地图标记图标，避免在百度 SDK 初始化前触发类静态初始化。
     */
    public static synchronized BitmapDescriptor getMapIndicator() {
        if (sMapIndicator == null) {
            sMapIndicator = BitmapDescriptorFactory.fromResource(R.drawable.icon_gcoding);
        }
        return sMapIndicator;
    }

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
        if (!GoApplication.hasPrivacyConsent(this) || !GoApplication.hasMapKey()) {
            finish();
            return;
        }
        ((GoApplication) getApplication()).initMap();
        sActiveInstance = new WeakReference<>(this);
        setContentView(R.layout.activity_main);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        DrawerLayout drawer = findViewById(R.id.drawer_layout);
        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(
                this, drawer, toolbar, R.string.nav_drawer_open, R.string.nav_drawer_close);
        drawer.addDrawerListener(toggle);
        toggle.syncState();

        XLog.i("MainActivity: onCreate");

        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(this);

        initNavigationView();

        initMap();

        initMapLocation();

        initMapButton();

        initGoBtn();
        findViewById(R.id.routesTab).setOnClickListener(v->openRoutes(false));
        findViewById(R.id.fromPoint).setOnClickListener(v->openRoutes(true));
        findViewById(R.id.positionTab).setOnClickListener(v->resetMap());
        mMarkLatLngMap=null;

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
        if (mLocClient != null
                && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            // 仅在前台页面可见且仍有定位权限时请求真实定位，不申请后台定位权限
            mLocClient.start();
        }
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
        if (mLocClient != null) {
            mLocClient.stop();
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
        if (mLocClient != null) {
            mLocClient.stop();
        }
        // 关闭定位图层
        if (mBaiduMap != null) {
            mBaiduMap.setMyLocationEnabled(false);
        }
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
        mBaiduMap = null;

        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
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
    private void initNavigationView() {
        /*============================== NavigationView 相关 ==============================*/
        NavigationView mNavigationView = findViewById(R.id.nav_view);
        mNavigationView.setNavigationItemSelectedListener(item -> {
            int id = item.getItemId();

            if (id == R.id.nav_history) {
                Intent intent = new Intent(MainActivity.this, HistoryActivity.class);

                startActivity(intent);
            } else if (id == R.id.nav_settings) {
                Intent intent = new Intent(MainActivity.this, SettingsActivity.class);
                startActivity(intent);
            } else if (id == R.id.nav_dev) {
                if (!GoUtils.isDeveloperOptionsEnabled(this)) {
                    GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_dev));
                } else {
                    try {
                        Intent intent = new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
                        startActivity(intent);
                    } catch (Exception e) {
                        GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_dev));
                    }
                }
            } else if (id == R.id.nav_update) {
                openProject("/releases");
            } else if (id == R.id.nav_feedback) {
                openProject("/issues");
            } else if (id == R.id.nav_contact) {
                openProject("");
            }

            DrawerLayout drawer = findViewById(R.id.drawer_layout);
            drawer.closeDrawer(GravityCompat.START);

            return true;
        });

        // 直接获取第 0 个头部视图
        View headerView = mNavigationView.getHeaderView(0);
        TextView app_version = headerView.findViewById(R.id.app_version);
        app_version.setText(GoUtils.getVersionName(this));
    }

    /*============================== 主界面地图 相关 ==============================*/
    private void initMap() {
        // 地图初始化
        mMapView = findViewById(R.id.bdMapView);
        mMapView.showZoomControls(false);
        mBaiduMap = mMapView.getMap();
        mBaiduMap.setMapType(BaiduMap.MAP_TYPE_SATELLITE);
        mBaiduMap.setMyLocationEnabled(true);
        mBaiduMap.setOnMapTouchListener(event -> {

        });
        mBaiduMap.setOnMapClickListener(new BaiduMap.OnMapClickListener() {
            /**
             * 单击地图
             */
            @Override
            public void onMapClick(LatLng point) {
                if (!canPickPoint()) {
                    return;
                }
                mMarkName = null;
                mMarkLatLngMap = point;
                markMap();
                showPoiInfo(point);
            }
            /**
             * 单击地图中的POI点
             */
            @Override
            public void onMapPoiClick(MapPoi poi) {
                if (!canPickPoint()) {
                    return;
                }
                mMarkName = poi.getName();
                mMarkLatLngMap = poi.getPosition();
                markMap();
                showPoiInfo(mMarkLatLngMap);
            }
        });
        mBaiduMap.setOnMapLongClickListener(new BaiduMap.OnMapLongClickListener() {
            /**
             * 长按地图：直接选点，不再请求逆地理编码
             */
            @Override
            public void onMapLongClick(LatLng point) {
                if (!canPickPoint()) {
                    return;
                }
                mMarkName = null;
                mMarkLatLngMap = point;
                markMap();
                showPoiInfo(point);
            }
        });
        mBaiduMap.setOnMapDoubleClickListener(new BaiduMap.OnMapDoubleClickListener() {
            /**
             * 双击地图
             */
            @Override
            public void onMapDoubleClick(LatLng point) {
                mBaiduMap.animateMapStatus(MapStatusUpdateFactory.zoomIn());
            }
        });

        mPoiView = View.inflate(MainActivity.this, R.layout.location_poi_info, null);
        mPoiAddress = mPoiView.findViewById(R.id.poi_address);
        mPoiLongitude = mPoiView.findViewById(R.id.poi_longitude);
        mPoiLatitude = mPoiView.findViewById(R.id.poi_latitude);
        ImageButton ibSave = mPoiView.findViewById(R.id.poi_save);
        ibSave.setOnClickListener(v -> {
            if (mMarkLatLngMap == null) {
                return;
            }
            recordCurrentLocation(mMarkLatLngMap.longitude, mMarkLatLngMap.latitude);
            GoUtils.DisplayToast(this, getResources().getString(R.string.app_location_save));
        });
        ImageButton ibCopy = mPoiView.findViewById(R.id.poi_copy);
        ibCopy.setOnClickListener(v -> {
            if (mMarkLatLngMap == null) {
                return;
            }
            //获取剪贴板管理器：
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            // 创建普通字符型ClipData
            ClipData mClipData = ClipData.newPlainText("Label", mMarkLatLngMap.toString());
            // 将 ClipData内容放到系统剪贴板里。
            cm.setPrimaryClip(mClipData);

            GoUtils.DisplayToast(this, getResources().getString(R.string.app_location_copy));
        });
        ImageButton ibShare = mPoiView.findViewById(R.id.poi_share);
        ibShare.setOnClickListener(v -> ShareUtils.shareText(MainActivity.this, "分享位置",
                mPoiLongitude.getText() + "," + mPoiLatitude.getText()));
        ImageButton ibFly = mPoiView.findViewById(R.id.poi_fly);
        ibFly.setOnClickListener(this::doGoLocation);

        mSensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);// 获取传感器管理服务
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

    private void showPoiInfo(LatLng point) {
        if (mPoiView == null || mBaiduMap == null || point == null) {
            return;
        }
        String title = TextUtils.isEmpty(mMarkName)
                ? getResources().getString(R.string.map_selected_point) : mMarkName;
        mPoiLongitude.setText(String.valueOf(point.longitude));
        mPoiLatitude.setText(String.valueOf(point.latitude));
        mPoiAddress.setText(title);
        mBaiduMap.showInfoWindow(new InfoWindow(mPoiView, point, -100));
    }

    //开启地图的定位图层
    private void initMapLocation() {
        try {
            // 定位初始化
            mLocClient = new LocationClient(this);
            mLocClient.registerLocationListener(new BDAbstractLocationListener() {
                @Override
                public void onReceiveLocation(BDLocation bdLocation) {
                    if (isMockServStart || bdLocation == null || mMapView == null) {// mapview 销毁后不在处理新接收的位置
                        return;
                    }

                    mCurrentLat = bdLocation.getLatitude();
                    mCurrentLon = bdLocation.getLongitude();
                    MyLocationData locData = new MyLocationData.Builder()
                            .accuracy(bdLocation.getRadius())
                            .direction(mCurrentDirection)// 此处设置开发者获取到的方向信息，顺时针0-360
                            .latitude(bdLocation.getLatitude())
                            .longitude(bdLocation.getLongitude()).build();
                    mBaiduMap.setMyLocationData(locData);
                    MyLocationConfiguration configuration = new MyLocationConfiguration(MyLocationConfiguration.LocationMode.NORMAL, true, null);
                    mBaiduMap.setMyLocationConfiguration(configuration);

                    /* 如果出现错误，则需要重新请求位置 */
                    int err = bdLocation.getLocType();
                    if (err == BDLocation.TypeCriteriaException || err == BDLocation.TypeNetWorkException) {
                        mLocClient.requestLocation();   /* 请求位置 */
                    } else {
                        if (isFirstLoc) {
                            isFirstLoc = false;
                            // 这里记录百度地图返回的位置
                            if(mMarkLatLngMap!=null||routeGps!=null)return;
                            LatLng firstPoint = new LatLng(bdLocation.getLatitude(), bdLocation.getLongitude());
                            MapStatus.Builder builder = new MapStatus.Builder();
                            builder.target(firstPoint).zoom(18.0f);
                            mBaiduMap.animateMapStatus(MapStatusUpdateFactory.newMapStatus(builder.build()));

                            
                        }
                    }
                }
                /**
                 * 错误的状态码
                 * <a><a href="http://lbsyun.baidu.com/index.php?title=android-locsdk/guide/addition-func/error-code">...</a></a>
                 * <p>
                 * 回调定位诊断信息，开发者可以根据相关信息解决定位遇到的一些问题
                 *
                 * @param locType      当前定位类型
                 * @param diagnosticType  诊断类型（1~9）
                 * @param diagnosticMessage 具体的诊断信息释义
                 */
                @Override
                public void onLocDiagnosticMessage(int locType, int diagnosticType, String diagnosticMessage) {
                    // 不记录可能包含位置信息的诊断原文
                    XLog.i("Baidu ERROR: " + locType + "-" + diagnosticType);
                }
            });
            LocationClientOption locationOption = getLocationClientOption();
            //需将配置好的LocationClientOption对象，通过setLocOption方法传递给LocationClient对象使用
            mLocClient.setLocOption(locationOption);
        } catch (Exception e) {
            XLog.e("ERROR: initMapLocation");
        }
    }

    @NonNull
    private static LocationClientOption getLocationClientOption() {
        LocationClientOption locationOption = new LocationClientOption();
        //可选，默认高精度，设置定位模式，高精度，低功耗，仅设备
        locationOption.setLocationMode(LocationClientOption.LocationMode.Hight_Accuracy);
        //可选，默认gcj02，设置返回的定位结果坐标系，如果配合百度地图使用，建议设置为bd09ll;
        locationOption.setCoorType("bd09ll");
        //可选，默认0，即仅定位一次，设置发起连续定位请求的间隔需要大于等于1000ms才是有效的
        locationOption.setScanSpan(1000);
        //可选，设置是否需要地址信息，默认不需要
        locationOption.setIsNeedAddress(false);
        //可选，设置是否需要设备方向结果
        locationOption.setNeedDeviceDirect(false);
        //可选，默认false，设置是否当gps有效时按照1S1次频率输出GPS结果
        locationOption.setLocationNotify(true);
        //可选，默认true，定位SDK内部是一个SERVICE，并放到了独立进程，设置是否在stop的时候杀死这个进程，默认不杀死
        locationOption.setIgnoreKillProcess(true);
        //可选，默认false，设置是否需要位置语义化结果，可以在BDLocation.getLocationDescribe里得到，结果类似于“在北京天安门附近”
        locationOption.setIsNeedLocationDescribe(false);
        //可选，默认false，设置是否需要POI结果，可以在BDLocation.getPoiList里得到
        locationOption.setIsNeedLocationPoiList(false);
        //可选，默认false，设置是否收集CRASH信息，默认收集

        //可选，默认false，设置是否开启Gps定位
        //locationOption.setOpenGps(true);
        locationOption.setOpenGnss(true);
        //可选，默认false，设置定位时是否需要海拔信息，默认不需要，除基础定位版本都可用
        locationOption.setIsNeedAltitude(false);
        return locationOption;
    }

    //地图上各按键的监听
    private void initMapButton() {
        RadioGroup mGroupMapType = this.findViewById(R.id.RadioGroupMapType);
        mGroupMapType.check(R.id.mapSatellite);
        mGroupMapType.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.mapNormal) {
                mBaiduMap.setMapType(BaiduMap.MAP_TYPE_NORMAL);
            }

            if (checkedId == R.id.mapSatellite) {
                mBaiduMap.setMapType(BaiduMap.MAP_TYPE_SATELLITE);
            }
        });

        ImageButton curPosBtn = this.findViewById(R.id.cur_position);
        curPosBtn.setOnClickListener(v->resetMap());

        ImageButton zoomInBtn = this.findViewById(R.id.zoom_in);
        zoomInBtn.setOnClickListener(v -> mBaiduMap.animateMapStatus(MapStatusUpdateFactory.zoomIn()));

        ImageButton zoomOutBtn = this.findViewById(R.id.zoom_out);
        zoomOutBtn.setOnClickListener(v -> mBaiduMap.animateMapStatus(MapStatusUpdateFactory.zoomOut()));

        ImageButton inputPosBtn = this.findViewById(R.id.input_pos);
        inputPosBtn.setOnClickListener(v -> {
            AlertDialog dialog;
            AlertDialog.Builder builder = new AlertDialog.Builder(MainActivity.this);
            builder.setTitle("请输入经度和纬度");
            View view = LayoutInflater.from(MainActivity.this).inflate(R.layout.location_input, null);
            builder.setView(view);
            dialog = builder.show();

            EditText dialog_lng = view.findViewById(R.id.joystick_longitude);
            EditText dialog_lat = view.findViewById(R.id.joystick_latitude);
            RadioButton rbBD = view.findViewById(R.id.pos_type_bd);

            Button btnGo = view.findViewById(R.id.input_position_ok);
            btnGo.setOnClickListener(v2 -> {
                String dialog_lng_str = dialog_lng.getText().toString();
                String dialog_lat_str = dialog_lat.getText().toString();

                if (TextUtils.isEmpty(dialog_lng_str) || TextUtils.isEmpty(dialog_lat_str)) {
                    GoUtils.DisplayToast(MainActivity.this,getResources().getString(R.string.app_error_input));
                } else {
                    double dialog_lng_double = Double.parseDouble(dialog_lng_str);
                    double dialog_lat_double = Double.parseDouble(dialog_lat_str);

                    if (dialog_lng_double > 180.0 || dialog_lng_double < -180.0) {
                        GoUtils.DisplayToast(MainActivity.this,  getResources().getString(R.string.app_error_longitude));
                    } else {
                        if (dialog_lat_double > 90.0 || dialog_lat_double < -90.0) {
                            GoUtils.DisplayToast(MainActivity.this,  getResources().getString(R.string.app_error_latitude));
                        } else {
                            if(!canPickPoint())return;
                            if (rbBD.isChecked()) {
                                mMarkLatLngMap = new LatLng(dialog_lat_double, dialog_lng_double);
                            } else {
                                double[] bdLonLat = MapUtils.wgs2bd09(dialog_lng_double, dialog_lat_double);
                                mMarkLatLngMap = new LatLng(bdLonLat[1], bdLonLat[0]);
                            }
                            mMarkName = "手动输入的坐标";

                            markMap();

                            MapStatusUpdate mapstatusupdate = MapStatusUpdateFactory.newLatLng(mMarkLatLngMap);
                            mBaiduMap.setMapStatus(mapstatusupdate);

                            dialog.dismiss();
                        }
                    }
                }
            });

            Button btnCancel = view.findViewById(R.id.input_position_cancel);
            btnCancel.setOnClickListener(v1 -> dialog.dismiss());
        });
    }

    //标定选择的位置
    private boolean canPickPoint(){
        if(routeGps==null||!isMockServStart)return true;
        GoUtils.DisplayToast(this,"请先停止路线模拟再选点");
        return false;
    }

    private void markMap() {
        clearRoute();
        findViewById(R.id.fromPoint).setVisibility(View.VISIBLE);
        if (mMarkLatLngMap != null) {
            MarkerOptions ooA = new MarkerOptions().position(mMarkLatLngMap).icon(getMapIndicator());
            mBaiduMap.hideInfoWindow();
            mBaiduMap.clear();
            mBaiduMap.addOverlay(ooA);
        }
    }

    private void resetMap() {
        if(routeGps!=null){
            if(isMockServStart)mBaiduMap.setMapStatus(MapStatusUpdateFactory.newLatLng(new LatLng(mCurrentLat,mCurrentLon)));
            else fitSelectedRoute();
            return;
        }
        findViewById(R.id.fromPoint).setVisibility(View.GONE);
        mBaiduMap.hideInfoWindow();
        mBaiduMap.clear();
        mMarkLatLngMap = null;

        MyLocationData locData = new MyLocationData.Builder()
                .latitude(mCurrentLat)
                .longitude(mCurrentLon)
                .direction(mCurrentDirection)
                .build();
        mBaiduMap.setMyLocationData(locData);

        MapStatus.Builder builder = new MapStatus.Builder();
        builder.target(new LatLng(mCurrentLat, mCurrentLon)).zoom(18.0f);
        mBaiduMap.animateMapStatus(MapStatusUpdateFactory.newMapStatus(builder.build()));
    }

    private void acceptHistory(Intent intent){
        if(!intent.hasExtra("history_lon"))return;
        double lon=intent.getDoubleExtra("history_lon",0);
        intent.removeExtra("history_lon");
        if(!canPickPoint())return;
        mMarkName=intent.getStringExtra("history_name");
        mMarkLatLngMap=new LatLng(intent.getDoubleExtra("history_lat",0),lon);
        markMap();
        mBaiduMap.setMapStatus(MapStatusUpdateFactory.newLatLng(mMarkLatLngMap));
    }

    private void initGoBtn() {
        mButtonStart = findViewById(R.id.faBtnStart);
        mButtonStart.setOnClickListener(this::doGoLocation);
    }


    private RouteFloat routeFloat;
    private com.baidu.mapapi.model.LatLngBounds routeBounds;
    private void fitSelectedRoute(){
        mBaiduMap.setMapStatus(MapStatusUpdateFactory.newLatLngBounds(routeBounds,
            Math.max(80,mMapView.getWidth()-240),Math.max(80,mMapView.getHeight()-240)));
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
    }
    void runRoute(String name){
        if(isMockServStart||name==null||name.isEmpty())return;
        clearRoute();
        double[] raw=com.yunjing.app.service.RunPath.decode(getSharedPreferences("saved_run_paths_v1",MODE_PRIVATE).getString(name,""));
        double[] gps=new double[raw.length-1];
        java.util.ArrayList<LatLng> line=new java.util.ArrayList<>();
        com.baidu.mapapi.model.LatLngBounds.Builder bounds=new com.baidu.mapapi.model.LatLngBounds.Builder();
        for(int i=1;i<raw.length;i+=2){
            LatLng p=new LatLng(raw[i+1],raw[i]);
            line.add(p);bounds.include(p);
            double[] xy=MapUtils.bd2wgs(p.longitude,p.latitude);
            gps[i-1]=xy[0];gps[i]=xy[1];
        }
        try{new com.yunjing.app.service.RunPath(gps,raw[0],0);}
        catch(IllegalArgumentException e){GoUtils.DisplayToast(this,e.getMessage());return;}
        routeName=name;routeGps=gps;routeSpeed=raw[0];
        mMarkLatLngMap=null;
        findViewById(R.id.fromPoint).setVisibility(View.GONE);
        mBaiduMap.hideInfoWindow();
        mBaiduMap.clear();
        mBaiduMap.addOverlay(new com.baidu.mapapi.map.PolylineOptions().points(line).width(5).color(0xff00ac99));
        for(int k:new int[]{0,line.size()-1})mBaiduMap.addOverlay(new com.baidu.mapapi.map.DotOptions()
            .center(line.get(k)).radius(9).color(k==0?0xff008577:0xffed7139));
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
        mButtonStart.setImageResource(R.drawable.ic_position);
        mBaiduMap.clear();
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
        mButtonStart.setImageResource(R.drawable.ic_fly);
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
                    mButtonStart.setImageResource(R.drawable.ic_position);
                    openRoutes(fromPoint);
                }).show();
            return;
        }
        LatLng point=fromPoint?mMarkLatLngMap:mBaiduMap.getMapStatus().target;
        if(point==null) return;
        if(routePage==null){
            routePage=new RoutePage(this);
            addContentView(routePage,new android.view.ViewGroup.LayoutParams(-1,-1));
        }
        findViewById(R.id.drawer_layout).setVisibility(View.INVISIBLE);
        routePage.showPage(point,mBaiduMap.getMapStatus().zoom,fromPoint && !isMockServStart);
    }

    private final android.os.Handler positionHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable followMock=new Runnable(){
        @Override public void run(){
            if(!isMockServStart||isDestroyed())return;
            if(mServiceBinder!=null){
                double[] xy=mServiceBinder.position();
                double[] bd=MapUtils.wgs2bd09(xy[0],xy[1]);
                mCurrentLon=bd[0];mCurrentLat=bd[1];
                LatLng point=new LatLng(mCurrentLat,mCurrentLon);
                mBaiduMap.setMyLocationData(new MyLocationData.Builder().latitude(mCurrentLat)
                    .longitude(mCurrentLon).direction((float)xy[2]).build());
                com.baidu.mapapi.model.LatLngBounds bounds=mBaiduMap.getMapStatus().bound;
                if(mMarkLatLngMap==null && bounds!=null && !bounds.contains(point))
                    mBaiduMap.setMapStatus(MapStatusUpdateFactory.newLatLng(point));
            }
            positionHandler.postDelayed(this,150);
        }
    };

    private void startGoLocation() {
        Intent serviceGoIntent = new Intent(MainActivity.this, ServiceGo.class);
        boundToGo=bindService(serviceGoIntent, mConnection, BIND_AUTO_CREATE);    // 绑定服务和活动，之后活动就可以去调服务的方法了
        double[] latLng = MapUtils.bd2wgs(mMarkLatLngMap.longitude, mMarkLatLngMap.latitude);
        serviceGoIntent.putExtra(LNG_MSG_ID, latLng[0]);
        serviceGoIntent.putExtra(LAT_MSG_ID, latLng[1]);
        double alt = Double.parseDouble(sharedPreferences.getString("setting_altitude", "55.0"));
        serviceGoIntent.putExtra(ALT_MSG_ID, alt);

        startForegroundService(serviceGoIntent);
        XLog.d("startForegroundService: ServiceGo");

        isMockServStart = true;
        mBaiduMap.setMapStatus(MapStatusUpdateFactory.newLatLng(mMarkLatLngMap));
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
                mButtonStart.setImageResource(R.drawable.ic_position);
            } else {
                double[] latLng = MapUtils.bd2wgs(mMarkLatLngMap.longitude, mMarkLatLngMap.latitude);
                double alt = Double.parseDouble(sharedPreferences.getString("setting_altitude", "55.0"));
                if(mServiceBinder==null)return;
                mServiceBinder.setPosition(latLng[0], latLng[1], alt);
                mBaiduMap.setMapStatus(MapStatusUpdateFactory.newLatLng(mMarkLatLngMap));
                Snackbar.make(v, "已传送到新位置", Snackbar.LENGTH_LONG)
                        .setAction("Action", null).show();

                recordCurrentLocation(mMarkLatLngMap.longitude, mMarkLatLngMap.latitude);

                mBaiduMap.hideInfoWindow();
                mBaiduMap.clear();
                mMarkLatLngMap = null;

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
                    mButtonStart.setImageResource(R.drawable.ic_fly);
                    Snackbar.make(v, "模拟位置已启动", Snackbar.LENGTH_LONG)
                            .setAction("Action", null).show();

                    recordCurrentLocation(mMarkLatLngMap.longitude, mMarkLatLngMap.latitude);
                    mBaiduMap.hideInfoWindow();
                    mBaiduMap.clear();
                    mMarkLatLngMap = null;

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
    private void recordCurrentLocation(double lng, double lat) {
        double[] wgs = MapUtils.bd2wgs(lng, lat);
        String name = TextUtils.isEmpty(mMarkName)
                ? String.format(java.util.Locale.ROOT, "%.6f, %.6f", lat, lng) : mMarkName;
        ContentValues values = new ContentValues();
        values.put(DataBaseHistoryLocation.DB_COLUMN_LOCATION, name);
        values.put(DataBaseHistoryLocation.DB_COLUMN_LONGITUDE_WGS84, Double.toString(wgs[0]));
        values.put(DataBaseHistoryLocation.DB_COLUMN_LATITUDE_WGS84, Double.toString(wgs[1]));
        values.put(DataBaseHistoryLocation.DB_COLUMN_TIMESTAMP, System.currentTimeMillis() / 1000);
        values.put(DataBaseHistoryLocation.DB_COLUMN_LONGITUDE_CUSTOM, Double.toString(lng));
        values.put(DataBaseHistoryLocation.DB_COLUMN_LATITUDE_CUSTOM, Double.toString(lat));
        DataBaseHistoryLocation.saveHistoryLocation(mLocationHistoryDB, values);
    }

    private void openProject(String path) {
        String address=getString(R.string.project_url)+path;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(address)));
        } catch(android.content.ActivityNotFoundException unavailable) {
            new AlertDialog.Builder(this).setMessage(address).setPositiveButton("复制链接",(d,w)->
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("云径",address)))
                .setNegativeButton("取消",null).show();
        }
    }
}
