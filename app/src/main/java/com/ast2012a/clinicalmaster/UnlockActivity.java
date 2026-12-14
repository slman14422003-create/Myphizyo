package com.ast2012a.clinicalmaster;

import android.app.KeyguardManager;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

public class UnlockActivity extends AppCompatActivity {
    private ActivityResultLauncher<Intent> launcher;
    private boolean asking = false;
    private TextView btn;
    private TextView msg;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Ui.attr(this, R.attr.cmBgDeep));
        int p = Ui.dp(this, 28);
        root.setPadding(p, p, p, p);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_lock);
        icon.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.attr(this, R.attr.cmAccent)));
        root.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64)));

        TextView title = new TextView(this);
        title.setText(R.string.lock_title);
        title.setTextSize(22);
        title.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        title.setTextColor(getColor(R.color.text_primary));
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(this, 18);
        root.addView(title, tlp);

        msg = new TextView(this);
        msg.setText(R.string.lock_no_device_secure);
        msg.setTextSize(14);
        msg.setTextColor(getColor(R.color.text_secondary));
        msg.setGravity(Gravity.CENTER);
        msg.setVisibility(android.view.View.GONE);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = Ui.dp(this, 12);
        root.addView(msg, mlp);

        btn = new TextView(this);
        btn.setText(R.string.lock_unlock);
        btn.setTextSize(15);
        btn.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        btn.setTextColor(Ui.attr(this, R.attr.cmOnPrimary));
        btn.setGravity(Gravity.CENTER);
        btn.setBackgroundResource(R.drawable.bg_button_primary);
        btn.setMinHeight(Ui.dp(this, 54));
        btn.setClickable(true);
        btn.setOnClickListener(v -> ask());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(this, 28);
        root.addView(btn, blp);
        setContentView(root);

        launcher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
            asking = false;
            if (r.getResultCode() == RESULT_OK) {
                AppLock.markUnlocked();
                AutoBackup.runDaily(getApplicationContext());
                finish();
            }
        });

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
        if (!asking) ask();
    }

    private void ask() {
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        Intent i = km == null || !km.isDeviceSecure() ? null
                : km.createConfirmDeviceCredentialIntent(getString(R.string.lock_title), null);
        if (i == null) {
            msg.setVisibility(android.view.View.VISIBLE);
            btn.setText(R.string.lock_open_settings);
            btn.setOnClickListener(v -> startActivity(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)));
            return;
        }
        msg.setVisibility(android.view.View.GONE);
        btn.setText(R.string.lock_unlock);
        btn.setOnClickListener(v -> ask());
        asking = true;
        launcher.launch(i);
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(0, 0);
    }
}
