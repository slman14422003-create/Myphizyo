package com.ast2012a.clinicalmaster;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;

/**
 * شاشة سياسة الخصوصية: النص داخل res/layout/activity_privacy_policy.xml،
 * وهنا شريط الرجوع وزر التواصل مع المطوّر عبر واتساب.
 */
public class PrivacyPolicyActivity extends AppCompatActivity {

    private static final String WHATSAPP_NUMBER = "963932934273";

    @Override
    public void finish() {
        super.finish();
        Motion.back(this);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_privacy_policy);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        findViewById(R.id.pp_contact_whatsapp).setOnClickListener(v -> openWhatsApp());
    }

    private void openWhatsApp() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + WHATSAPP_NUMBER)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.ui_pp_contact_whatsapp, Toast.LENGTH_SHORT).show();
        }
    }
}
