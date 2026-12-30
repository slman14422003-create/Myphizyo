package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.security.MessageDigest;
import java.util.Locale;

public final class IntegrityGuard {
    private static final Object LOCK = new Object();
    private static Boolean trusted;
    private static int softReason;
    private static boolean softShown;

    private IntegrityGuard() {
    }

    public static boolean isTrusted(Context c) {
        synchronized (LOCK) {
            if (trusted == null) {
                boolean ok;
                try {
                    ok = !BuildConfig.ENFORCE_INTEGRITY || runHardChecks(c.getApplicationContext());
                } catch (Throwable t) {
                    ok = false;
                }
                trusted = ok;
                if (ok && BuildConfig.ENFORCE_INTEGRITY) {
                    try {
                        softReason = runSoftChecks(c.getApplicationContext());
                    } catch (Throwable ignored) {
                    }
                }
            }
            return trusted;
        }
    }

    public static void install(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity a, Bundle b) {
                if (a instanceof UnofficialCopyActivity || a instanceof DebugBlockActivity) return;
                if (debugActive(a)) {
                    blockDebug(a);
                } else if (!isTrusted(a)) {
                    block(a);
                } else if (softReason != 0 && !softShown && !(a instanceof SplashActivity)) {
                    softShown = true;
                    Toast.makeText(a, softReason == 1 ? R.string.integrity_soft_warning
                            : softReason == 3 ? R.string.integrity_root_warning
                            : R.string.integrity_hook_warning, Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onActivityStarted(Activity a) {
                if (a instanceof UnofficialCopyActivity || a instanceof DebugBlockActivity) return;
                if (a.isFinishing()) return;
                if (debugActive(a)) blockDebug(a);
                else if (!isTrusted(a)) block(a);
            }

            @Override
            public void onActivityResumed(Activity a) {
                if (!(a instanceof DebugBlockActivity) && !a.isFinishing() && debugActive(a)) blockDebug(a);
            }
            @Override public void onActivityPaused(Activity a) { }
            @Override public void onActivityStopped(Activity a) { }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            @Override public void onActivityDestroyed(Activity a) { }
        });
    }

    static boolean debugActive(Context c) {
        if (!BuildConfig.ENFORCE_INTEGRITY) return false;
        if (android.os.Debug.isDebuggerConnected() || android.os.Debug.waitingForDebugger()) return true;
        try {
            android.content.ContentResolver r = c.getContentResolver();
            if (Settings.Global.getInt(r, Settings.Global.ADB_ENABLED, 0) == 1) return true;
            if (Settings.Global.getInt(r, "adb_wifi_enabled", 0) == 1) return true;
        } catch (Throwable ignored) {
        }
        return isTraced();
    }

    private static boolean isTraced() {
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/self/status"))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.startsWith("TracerPid:")) return !"0".equals(line.substring(10).trim());
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void blockDebug(Activity a) {
        a.startActivity(new Intent(a, DebugBlockActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK
                        | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        a.finish();
    }

    private static void block(Activity a) {
        a.startActivity(new Intent(a, UnofficialCopyActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK
                        | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        a.finish();
    }

    private static boolean runHardChecks(Context c) throws Exception {
        if (!IntegrityRules.PACKAGE.equals(BuildConfig.APPLICATION_ID)) return false;
        if (!c.getPackageName().equals(IntegrityRules.PACKAGE)) return false;

        ApplicationInfo ai = c.getApplicationInfo();
        if ((ai.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) return false;

        File files = c.getFilesDir();
        if (!IntegrityRules.isNormalDataDir(files.getAbsolutePath())) return false;
        if (!IntegrityRules.isNormalDataDir(files.getCanonicalPath())) return false;
        if (!IntegrityRules.isNormalCodeDir(ai.sourceDir)) return false;
        String proc = currentProcessName();
        if (proc != null && !IntegrityRules.isNormalProcessName(proc)) return false;

        return signatureMatches(c);
    }

    @SuppressWarnings("deprecation")
    private static boolean signatureMatches(Context c) throws Exception {
        PackageManager pm = c.getPackageManager();
        Signature[] sigs;
        if (Build.VERSION.SDK_INT >= 28) {
            PackageInfo pi = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
            SigningInfo si = pi.signingInfo;
            if (si == null) return false;
            sigs = si.getApkContentsSigners();
        } else {
            PackageInfo pi = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNATURES);
            sigs = pi.signatures;
        }
        if (sigs == null || sigs.length != 1) return false;
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(sigs[0].toByteArray());
        return IntegrityRules.certMatches(hash);
    }

    private static String currentProcessName() {
        try {
            if (Build.VERSION.SDK_INT >= 28) return Application.getProcessName();
        } catch (Throwable ignored) {
        }
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/self/cmdline"))) {
            String line = r.readLine();
            if (line == null) return null;
            int z = line.indexOf('\0');
            return (z >= 0 ? line.substring(0, z) : line).trim();
        } catch (Throwable t) {
            return null;
        }
    }

    private static int runSoftChecks(Context c) {
        if (hasHookingMarkers()) return 2;
        if (hasRootMarkers()) return 3;
        return 0;
    }

    private static boolean hasRootMarkers() {
        String tags = Build.TAGS;
        if (tags != null && tags.contains("test-keys")) return true;
        String[] paths = {"/system/bin/su", "/system/xbin/su", "/sbin/su", "/system/sd/xbin/su",
                "/data/local/xbin/su", "/data/local/bin/su", "/system/app/Superuser.apk",
                "/data/adb/magisk", "/sbin/.magisk"};
        for (String path : paths) {
            try {
                if (new File(path).exists()) return true;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    private static boolean hasHookingMarkers() {
        if (android.os.Debug.isDebuggerConnected()) return true;
        try {
            Class.forName("de.robv.android.xposed.XposedBridge");
            return true;
        } catch (Throwable ignored) {
        }
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/self/maps"))) {
            String line;
            while ((line = r.readLine()) != null) {
                String l = line.toLowerCase(Locale.ROOT);
                if (l.contains("frida") || l.contains("xposed") || l.contains("substrate")) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
