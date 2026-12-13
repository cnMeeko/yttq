package com.skyweather.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.CheckBox;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.skyweather.R;
import com.skyweather.data.Prefs;
import com.skyweather.widget.WidgetRefresh;

/** 桌面卡片外观设置：背景透明度 + 显示哪些内容 */
public class CardSettingsActivity extends AppCompatActivity {

    private Prefs prefs;
    private TextView tvAlpha;
    private SeekBar sbAlpha;
    private CheckBox cbCity, cbLunar, cbAqi, cbUpdate, cbHours, cbDays, cbTip;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_card_settings);
        prefs = Prefs.get(this);

        tvAlpha = findViewById(R.id.tv_alpha);
        sbAlpha = findViewById(R.id.sb_alpha);
        cbCity = findViewById(R.id.cb_city);
        cbLunar = findViewById(R.id.cb_lunar);
        cbAqi = findViewById(R.id.cb_aqi);
        cbUpdate = findViewById(R.id.cb_update);
        cbHours = findViewById(R.id.cb_hours);
        cbDays = findViewById(R.id.cb_days);
        cbTip = findViewById(R.id.cb_tip);

        cbCity.setChecked(prefs.showCardCity());
        cbLunar.setChecked(prefs.showCardLunar());
        cbAqi.setChecked(prefs.showCardAqi());
        cbUpdate.setChecked(prefs.showCardUpdate());
        cbHours.setChecked(prefs.showCardHours());
        cbDays.setChecked(prefs.showCardDays());
        cbTip.setChecked(prefs.showCardTip());

        int alpha = prefs.cardAlpha();
        sbAlpha.setProgress(alpha - 10);
        tvAlpha.setText(alpha + "%");
        sbAlpha.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                tvAlpha.setText((progress + 10) + "%");
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        findViewById(R.id.btn_apply).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                save();
            }
        });
    }

    private void save() {
        prefs.setCardAlpha(sbAlpha.getProgress() + 10);
        prefs.setCardItem("cardCity", cbCity.isChecked());
        prefs.setCardItem("cardLunar", cbLunar.isChecked());
        prefs.setCardItem("cardAqi", cbAqi.isChecked());
        prefs.setCardItem("cardUpdate", cbUpdate.isChecked());
        prefs.setCardItem("cardHours", cbHours.isChecked());
        prefs.setCardItem("cardDays", cbDays.isChecked());
        prefs.setCardItem("cardTip", cbTip.isChecked());

        WidgetRefresh.repaint(this);
        WidgetRefresh.refreshWidgets(this);
        Toast.makeText(this, "已应用，桌面卡片正在重绘", Toast.LENGTH_SHORT).show();
        finish();
    }
}