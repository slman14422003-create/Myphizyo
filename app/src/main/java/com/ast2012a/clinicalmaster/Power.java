package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.os.PowerManager;

final class Power {
    private Power() {
    }

    static boolean saving(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isPowerSaveMode();
    }
}
