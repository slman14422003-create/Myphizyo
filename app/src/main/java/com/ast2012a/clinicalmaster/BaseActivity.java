package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.res.Configuration;

import androidx.appcompat.app.AppCompatActivity;

public class BaseActivity extends AppCompatActivity {
    @Override
    protected void attachBaseContext(Context base) {
        float scale = ThemePalette.fontFactor(base);
        if (scale != 1f) {
            Configuration o = new Configuration();
            o.fontScale = base.getResources().getConfiguration().fontScale * scale;
            base = base.createConfigurationContext(o);
        }
        super.attachBaseContext(base);
    }

    @Override
    public void finish() {
        super.finish();
        Motion.back(this);
    }
}
