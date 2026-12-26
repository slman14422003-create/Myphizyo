package com.ast2012a.clinicalmaster;

import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

/** Common base: closing a screen plays the leaving spring first, then really finishes. */
public class BaseActivity extends AppCompatActivity {
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        BackPreview.attach(this);
    }

    private void realFinish() {
        super.finish();
    }

    @Override
    public void finish() {
        if (isFinishing()) {
            super.finish();
            return;
        }
        if (!Motion.playExit(this, this::realFinish)) super.finish();
    }
}
