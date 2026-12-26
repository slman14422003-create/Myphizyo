package com.ast2012a.clinicalmaster;

import androidx.appcompat.app.AppCompatActivity;

/** Common base: closing a screen plays the leaving spring first, then really finishes. */
public class BaseActivity extends AppCompatActivity {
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
