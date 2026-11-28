package com.ast2012a.clinicalmaster;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

/** Shown by IntegrityGuard when this is not the official build. Offers contact and exit only. */
public class UnofficialCopyActivity extends AppCompatActivity {

    private static final String WHATSAPP_NUMBER = "963932934273";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_unofficial_copy);

        findViewById(R.id.unofficial_contact).setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + WHATSAPP_NUMBER)));
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, R.string.ui_pp_contact_whatsapp, Toast.LENGTH_SHORT).show();
            }
        });
        findViewById(R.id.unofficial_exit).setOnClickListener(v -> exit());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                exit();
            }
        });
    }

    private void exit() {
        finishAffinity();
        // drop the process so nothing of the untrusted run stays in memory
        new Handler(Looper.getMainLooper()).postDelayed(
                () -> android.os.Process.killProcess(android.os.Process.myPid()), 250);
    }
}
