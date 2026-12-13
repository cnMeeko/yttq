package com.skyweather;

import android.app.Application;

import com.skyweather.widget.WidgetRefresh;

public class App extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        WidgetRefresh.schedule(this);
    }
}