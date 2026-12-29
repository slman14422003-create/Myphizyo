package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.Button;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

class ScreenDialogBuilder extends MaterialAlertDialogBuilder {
    ScreenDialogBuilder(Context c) {
        super(c);
        setBackground(ContextCompat.getDrawable(getContext(), R.drawable.bg_sheet));
        setBackgroundInsetStart(0);
        setBackgroundInsetEnd(0);
        setBackgroundInsetTop(Ui.dp(c, 24));
        setBackgroundInsetBottom(0);
    }

    @Override
    public AlertDialog create() {
        final AlertDialog d = super.create();
        Motion.sheet(d);
        d.getWindow().getDecorView().addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                v.removeOnAttachStateChangeListener(this);
                Sheets.dock(d);
                View custom = d.findViewById(androidx.appcompat.R.id.customPanel);
                if (custom != null && custom.getVisibility() == View.VISIBLE) d.setCanceledOnTouchOutside(false);
                Button ok = d.getButton(AlertDialog.BUTTON_POSITIVE);
                if (ok instanceof MaterialButton) {
                    boolean danger = ClaudeDialog.looksDestructive(ok.getText());
                    ok.setBackgroundTintList(ColorStateList.valueOf(danger
                            ? getContext().getColor(R.color.accent_red) : Ui.attr(getContext(), R.attr.cmPrimary)));
                    ok.setTextColor(danger ? getContext().getColor(R.color.white)
                            : Ui.attr(getContext(), R.attr.cmOnPrimary));
                }
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
            }
        });
        return d;
    }
}
