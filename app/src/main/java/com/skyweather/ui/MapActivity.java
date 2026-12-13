package com.skyweather.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.location.Location;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.skyweather.R;
import com.skyweather.data.City;
import com.skyweather.data.CityRepo;
import com.skyweather.data.Prefs;
import com.skyweather.data.RadarClient;
import com.skyweather.data.RadarMotion;
import com.skyweather.data.Repo;
import com.skyweather.util.T;

import java.io.File;
import java.util.List;

/** 雷达地图：深色底图 + 回波 + 城市标注 + 我的位置，回波帧循环播放看云雨动向 */
public class MapActivity extends AppCompatActivity {

    /** 外推：每 20 分钟一格，6 格 = 未来 2 小时 */
    private static final int STEPS = 6;
    private static final long STEP_MS = 20 * 60 * 1000L;

    private MapView map;
    private TextView tvTime, tvLegend, tvSub, btnLayer, tvFrom, tvTo;
    private SeekBar seekTime;
    private ImageView btnPlay;
    private boolean playing = true;
    private boolean wasPlaying;
    private List<RadarClient.Frame> frames;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!playing || map == null || map.frameCount() == 0) return;
            int next = map.frameIndex() + 1;
            if (next >= map.frameCount()) next = 0;
            map.setFrame(next);
            seekTime.setProgress(map.frameIndex());
            updateTime();
            handler.postDelayed(this, next == 0 ? 1400 : 700);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_map);

        map = findViewById(R.id.map);
        tvTime = findViewById(R.id.tv_time);
        tvLegend = findViewById(R.id.tv_legend);
        tvSub = findViewById(R.id.tv_sub);
        btnLayer = findViewById(R.id.btn_layer);
        btnPlay = findViewById(R.id.btn_play);
        seekTime = findViewById(R.id.seek_time);
        tvFrom = findViewById(R.id.tv_from);
        tvTo = findViewById(R.id.tv_to);

        map.init(new File(getCacheDir(), "tiles"));
        City c = Prefs.get(this).city();
        map.centerOn(c.lat, c.lon, 6.5f);
        tvSub.setText(c.name + " · 雷达回波");
        map.setCities(CityRepo.all(getAssets()));
        tvLegend.setText(legend());
        tvTime.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                handler.removeCallbacks(tick);
                handler.removeCallbacks(checkRadar);
                recreate();
            }
        });

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        btnPlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                playing = !playing;
                btnPlay.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
                if (playing) handler.post(tick);
            }
        });

        btnLayer.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean sat = !map.isSatellite();
                map.setBase(sat);
                btnLayer.setText(sat ? "标准底图" : "卫星底图");
            }
        });

        // 时间轴：拖动时暂停播放、指到哪一帧就画哪一帧，松手恢复原来的播放状态
        seekTime.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser || map == null) return;
                map.setFrame(progress);
                updateTime();
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
                wasPlaying = playing;
                playing = false;
                handler.removeCallbacks(tick);
                btnPlay.setImageResource(R.drawable.ic_play);
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                if (!wasPlaying || frames == null || frames.isEmpty()) return;
                playing = true;
                btnPlay.setImageResource(R.drawable.ic_pause);
                handler.postDelayed(tick, 1200);
            }
        });

        findViewById(R.id.btn_zoom_in).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                map.zoomBy(1);
            }
        });
        findViewById(R.id.btn_zoom_out).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                map.zoomBy(-1);
            }
        });
        findViewById(R.id.btn_locate).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                locate(true);
            }
        });

        locate(false);
        loadFrames();
    }

    private final Runnable checkRadar = new Runnable() {
        @Override
        public void run() {
            if (map == null || map.frameCount() == 0) return;
            if (map.radarTilesDrawn() == 0) {
                tvTime.setText("回波瓦片没取到，可能被网络拦了 · 点这里重试");
            }
        }
    };

    /** 图例：弱 → 强的回波配色 */
    private CharSequence legend() {
        String s = "■ 小雨     ■ 中雨     ■ 大雨";
        SpannableString sp = new SpannableString(s);
        int[] colors = {0xFF3DB56A, 0xFFE7C13C, 0xFFE04B3B};
        int from = 0;
        for (int i = 0; i < colors.length; i++) {
            int at = s.indexOf('■', from);
            if (at < 0) break;
            sp.setSpan(new ForegroundColorSpan(colors[i]), at, at + 1,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            from = at + 1;
        }
        return sp;
    }

    private void loadFrames() {
        Repo.pool().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<RadarClient.Frame> f = RadarClient.frames();
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            frames = f;
                            map.setFrames(f);
                            map.setFrame(f.size() - 1);
                            applyTimeline();
                            handler.removeCallbacks(tick);
                            if (playing) handler.postDelayed(tick, 900);
                            handler.postDelayed(checkRadar, 7000);
                            computeFuture(f);
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            tvTime.setText("回波 --:-- ｜ 数据获取失败，请检查网络");
                        }
                    });
                }
            }
        });
    }

    /**
     * 未来 2 小时：用连续几帧的位移趋势推演，不需要任何 key。
     * 雨带方向不是固定的，所以按最近几段的速度变化（含转向）逐步推，而不是一条直线拉到底。
     */
    private void computeFuture(final List<RadarClient.Frame> f) {
        if (f == null || f.size() < 4) return;
        final City c = Prefs.get(this).city();
        Repo.pool().execute(new Runnable() {
            @Override
            public void run() {
                RadarMotion.Trend t;
                try {
                    t = RadarMotion.forecast(f, c.lat, c.lon, STEPS, STEP_MS);
                } catch (Exception e) {
                    return;
                }
                if (t == null) return;
                final RadarMotion.Trend tr = t;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (map == null) return;
                        if (Math.abs(tr.cumX[0]) + Math.abs(tr.cumY[0]) < 0.6 || tr.speed <= 0.5) {
                            tvSub.setText(c.name + " · 附近回波太弱，未来走势算不出来");
                            return;
                        }
                        map.setExtrapolation(tr.cumX, tr.cumY, STEP_MS);
                        applyTimeline();
                        String d = compass(tr.dir);
                        String turn = "";
                        if (Math.abs(tr.turnDeg) >= 12) {
                            turn = "，往" + (tr.turnDeg > 0 ? "右" : "左") + "偏 "
                                    + Math.round(Math.abs(tr.turnDeg)) + "°";
                        }
                        tvSub.setText(c.name + " · 回波 + 未来 2 小时（往" + d + " "
                                + Math.round(tr.speed) + " km/h" + turn + "，逐段外推）");
                    }
                });
            }
        });
    }

    /** 方位角转成中文方向 */
    private String compass(double deg) {
        String[] names = {"北", "东北", "东", "东南", "南", "西南", "西", "西北"};
        int i = (int) Math.round(((deg % 360) + 360) % 360 / 45.0) % 8;
        return names[i];
    }

    private void applyTimeline() {
        int total = map.frameCount();
        if (total <= 0) return;
        seekTime.setMax(Math.max(1, total - 1));
        seekTime.setProgress(map.frameIndex());
        tvFrom.setText(T.hm(map.timeAt(0)));
        tvTo.setText(T.hm(map.timeAt(total - 1)));
        updateTime();
    }

    private void updateTime() {
        long t = map.frameTime();
        if (t <= 0) return;
        boolean fut = map.isForecast();
        String tag = fut ? (map.isExtrapolated() ? "外推 " : "预报 ") : "回波 ";
        tvTime.setText(tag + T.hm(t) + " · " + (map.frameIndex() + 1) + "/" + map.frameCount());
        tvTime.setTextColor(fut ? 0xFFFFC85C : 0xFFFFFFFF);
    }

    private void locate(boolean moveTo) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 9);
            return;
        }
        Location best = null;
        try {
            LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
            String[] ps = {LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER,
                    LocationManager.PASSIVE_PROVIDER};
            for (String p : ps) {
                Location l = lm.getLastKnownLocation(p);
                if (l == null) continue;
                if (best == null || l.getTime() > best.getTime()) best = l;
            }
        } catch (Exception ignored) {
        }
        if (best == null) {
            if (moveTo) Toast.makeText(this, "还没拿到定位，可在 App 里选城市后再试", Toast.LENGTH_SHORT).show();
            return;
        }
        map.setMyLocation(best.getLatitude(), best.getLongitude(), best.getAccuracy());
        if (moveTo) map.centerOn(best.getLatitude(), best.getLongitude(), 9f);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (code == 9 && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) locate(true);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        handler.removeCallbacks(checkRadar);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (playing && frames != null) handler.postDelayed(tick, 700);
    }
}