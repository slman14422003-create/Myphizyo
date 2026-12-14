package com.ast2012a.clinicalmaster;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;

public class RestoreActivity extends AppCompatActivity {
    private LinearLayout column;
    private final ActivityResultLauncher<String[]> picker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) RestoreKit.confirm(this, uri);
            });

    @Override
    public void finish() {
        super.finish();
        Motion.back(this);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_restore);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        column = findViewById(R.id.restore_column);
    }

    @Override
    protected void onResume() {
        super.onResume();
        column.removeAllViews();
        TextView sub = new TextView(this);
        sub.setText(R.string.rs_sub);
        sub.setTextSize(14);
        sub.setLineSpacing(Ui.dp(this, 3), 1f);
        sub.setTextColor(getColor(R.color.text_secondary));
        sub.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        column.addView(sub, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        for (View row : RestoreKit.rows(this, picker)) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 12);
            column.addView(row, lp);
        }
    }
}
