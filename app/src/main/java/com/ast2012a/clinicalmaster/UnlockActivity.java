package com.ast2012a.clinicalmaster;

import android.app.KeyguardManager;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

/** شاشة فتح القفل: تطلب بصمة/رمز/نمط الجهاز فوق أي شاشة من التطبيق. */
public class UnlockActivity extends AppCompatActivity {

    private ActivityResultLauncher<Intent> launcher;
    private boolean asking = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(getColor(R.color.bg_deep_1));
        int p = Ui.dp(this, 28);
        root.setPadding(p, p, p, p);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_lock);
        icon.setImageTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.claude_orange)));
        root.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64)));

        TextView title = new TextView(this);
        title.setText(R.string.lock_title);
        title.setTextSize(22);
        title.setTypeface(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD);
        title.setTextColor(getColor(R.color.text_primary));
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(this, 18);
        root.addView(title, tlp);

        TextView btn = new TextView(this);
        btn.setText(R.string.lock_unlock);
        btn.setTextSize(15);
        btn.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        btn.setTextColor(getColor(R.color.white));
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
        if (km == null || !km.isDeviceSecure()) {
            AppLock.markUnlocked();
            finish();
            return;
        }
        Intent i = km.createConfirmDeviceCredentialIntent(getString(R.string.lock_title), null);
        if (i == null) {
            AppLock.markUnlocked();
            finish();
            return;
        }
        asking = true;
        launcher.launch(i);
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(0, 0);
    }
}
