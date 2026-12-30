package com.ast2012a.clinicalmaster;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;

public class DebugBlockActivity extends BaseActivity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Ui.attr(this, R.attr.cmBgDeep));
        int p = Ui.dp(this, 28);
        root.setPadding(p, p, p, p);

        TextView title = text(R.string.debug_block_title, 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title, params(0));
        root.addView(text(R.string.debug_block_body, 15), params(12));

        TextView open = text(R.string.debug_block_settings, 15);
        open.setBackgroundResource(R.drawable.bg_pill_accent);
        open.setTextColor(Ui.attr(this, R.attr.cmOnPrimary));
        open.setMinHeight(Ui.dp(this, 52));
        open.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            } catch (ActivityNotFoundException | SecurityException e) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        });
        root.addView(open, params(28));
        setContentView(root);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finishAffinity();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!IntegrityGuard.debugActive(this)) {
            startActivity(new Intent(this, SplashActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
        }
    }

    private TextView text(int res, float sp) {
        TextView t = new TextView(this);
        t.setText(res);
        t.setTextSize(sp);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(getColor(R.color.text_primary));
        return t;
    }

    private LinearLayout.LayoutParams params(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, top);
        return lp;
    }
}
