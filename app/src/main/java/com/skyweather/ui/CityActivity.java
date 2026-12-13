package com.skyweather.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.skyweather.R;
import com.skyweather.data.City;
import com.skyweather.data.CityRepo;
import com.skyweather.data.Prefs;

import java.util.ArrayList;
import java.util.List;

public class CityActivity extends AppCompatActivity {

    private Prefs prefs;
    private final List<City> shown = new ArrayList<>();
    private Adapter adapter;
    private EditText etSearch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_city);
        prefs = Prefs.get(this);

        etSearch = findViewById(R.id.et_search);
        ListView list = findViewById(R.id.list);
        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            City c = shown.get(position);
            save(c);
        });

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_locate).setOnClickListener(v -> locate());

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                filter(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        filter("");
    }

    private void filter(String q) {
        shown.clear();
        shown.addAll(CityRepo.search(getAssets(), q));
        adapter.notifyDataSetChanged();
    }

    private void save(City c) {
        boolean existed = prefs.hasCity(c);
        prefs.addCity(c);
        Toast.makeText(this, existed ? "已切换到 " + c.name : "已添加 " + c.name, Toast.LENGTH_SHORT).show();
        finish();
    }

    private void locate() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, 100);
            return;
        }
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        Location best = null;
        try {
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (Exception ignored) {
        }
        if (best == null) {
            Toast.makeText(this, "暂时取不到定位，请在列表里选择城市", Toast.LENGTH_SHORT).show();
            return;
        }
        City near = CityRepo.nearest(getAssets(), best.getLatitude(), best.getLongitude());
        City c = new City(near == null ? "当前位置" : near.name,
                near == null ? "" : near.prov,
                best.getLatitude(), best.getLongitude());
        c.current = true;
        save(c);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == 100) {
            if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) {
                locate();
            } else {
                Toast.makeText(this, "未授权定位，请在列表中选择城市", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private class Adapter extends BaseAdapter {
        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public Object getItem(int i) {
            return shown.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public View getView(int i, View v, ViewGroup parent) {
            if (v == null) v = getLayoutInflater().inflate(R.layout.item_city, parent, false);
            City c = shown.get(i);
            TextView name = v.findViewById(R.id.c_name);
            TextView prov = v.findViewById(R.id.c_prov);
            name.setText(c.name);
            boolean added = prefs.hasCity(c);
            prov.setText(added ? (c.prov == null || c.prov.isEmpty() ? "已添加" : c.prov + " · 已添加") : c.prov);
            return v;
        }
    }
}