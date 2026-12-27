package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.Button;
import androidx.appcompat.widget.LinearLayoutCompat;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** Same API as MaterialAlertDialogBuilder, shown as a full screen. */
class ScreenDialogBuilder extends MaterialAlertDialogBuilder {
    ScreenDialogBuilder(Context c) {
        super(c);
    }

    @Override
    public AlertDialog create() {
        final AlertDialog d = super.create();
        d.getWindow().getDecorView().addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                v.removeOnAttachStateChangeListener(this);
                LinearLayoutCompat root = d.findViewById(androidx.appcompat.R.id.parentPanel);
                if (root == null) return;
                View body = d.findViewById(androidx.appcompat.R.id.customPanel);
                if (body == null || body.getVisibility() != View.VISIBLE) {
                    body = d.findViewById(androidx.appcompat.R.id.contentPanel);
                }
                if (body != null) {
                    LinearLayoutCompat.LayoutParams lp = (LinearLayoutCompat.LayoutParams) body.getLayoutParams();
                    lp.height = 0;
                    lp.weight = 1;
                    body.setLayoutParams(lp);
                }
                Screens.full(d, root);
                Button ok = d.getButton(AlertDialog.BUTTON_POSITIVE);
                if (ok instanceof MaterialButton) {
                    ok.setBackgroundTintList(ColorStateList.valueOf(Ui.attr(getContext(), R.attr.cmPrimary)));
                    ok.setTextColor(Ui.attr(getContext(), R.attr.cmOnPrimary));
                }
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
            }
        });
        return d;
    }
}
