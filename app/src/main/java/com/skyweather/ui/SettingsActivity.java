package com.skyweather.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.skyweather.BuildConfig;
import com.skyweather.R;

/** 设置：Open-Meteo 单一数据源 + 多地 + 桌面卡片外观 + 关于作者 */
public class SettingsActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        TextView ver = findViewById(R.id.tv_version);
        ver.setText("云图天气 " + BuildConfig.VERSION_NAME);

        final String repo = getString(R.string.github_url);
        TextView gh = findViewById(R.id.tv_github);
        gh.setText("GitHub：" + repo.replace("https://", "").replace("http://", ""));
        gh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(repo)));
                } catch (Exception ignored) {
                }
            }
        });

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        findViewById(R.id.btn_manage_city).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, CityActivity.class));
                finish();
            }
        });

        findViewById(R.id.btn_card_settings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, CardSettingsActivity.class));
            }
        });

        findViewById(R.id.btn_check_update).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, UpdateActivity.class));
            }
        });
    }
}