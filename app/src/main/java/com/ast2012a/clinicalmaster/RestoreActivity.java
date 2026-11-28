package com.ast2012a.clinicalmaster;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.io.InputStream;

public class RestoreActivity extends AppCompatActivity {
    private LinearLayout column;
    private final ActivityResultLauncher<String[]> picker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) restore(uri);
            });

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 24);
        column.setPadding(p, p * 2, p, p);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(column);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        column.removeAllViews();
        TextView title = new TextView(this);
        title.setText(R.string.rs_title);
        title.setTextSize(22);
        column.addView(title);
        if (!StorageAccess.granted(this)) button(getString(R.string.rs_allow), () -> StorageAccess.request(this));
        for (File f : AutoBackup.list(this)) button(f.getName(), () -> confirm(Uri.fromFile(f)));
        button(getString(R.string.rs_pick), () -> picker.launch(new String[]{"application/zip", "application/octet-stream"}));
        button(getString(R.string.rs_skip), this::finish);
    }

    private void button(String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(v -> action.run());
        column.addView(b);
    }

    private void confirm(Uri uri) {
        new android.app.AlertDialog.Builder(this)
                .setMessage(R.string.rs_confirm)
                .setPositiveButton(android.R.string.ok, (d, w) -> restore(uri))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void restore(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            BackupManager.restore(this, in);
            Intent i = new Intent(this, SplashActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(i);
            finishAffinity();
            Runtime.getRuntime().exit(0);
        } catch (Exception e) {
            Toast.makeText(this, R.string.bk_backup_failed, Toast.LENGTH_LONG).show();
        }
    }
}
