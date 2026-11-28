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
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Checks that this install is the official build, once per process, from a lifecycle hook in
 * ClinicalMasterApp (so no screen has to remember to call it).
 *
 * Hard failures (the "Unofficial copy" screen, then exit):
 *   - the signing certificate is not the release certificate, or there is more than one signer
 *   - the app is debuggable
 *   - the app runs inside a clone or virtual container (wrong package, process, data or code path)
 *
 * Soft signal (a single toast, never blocking): hooking/debugger markers. The installer name is not
 * checked because sideloaded APKs come from many different installers.
 *
 * What this CANNOT prevent: someone who patches the smali/dex to delete these checks and re-signs
 * (they then fail the certificate check only if the patched code still runs it, which they removed),
 * hooking frameworks (Frida, Xposed/LSPosed) that make the checks return the expected values,
 * and root. It raises the effort needed to pass off a copy; it is not a lock.
 *
 * Debug builds skip everything (BuildConfig.ENFORCE_INTEGRITY is false there).
 */
public final class IntegrityGuard {

    private static final Object LOCK = new Object();
    private static Boolean trusted;     // hard result, computed once
    private static int softReason;      // 0 none, 1 installer, 2 hooking/debugger markers
    private static boolean softShown;

    private IntegrityGuard() {
    }

    /** true when every hard check passed (or enforcement is off in this build). Cached per process. */
    public static boolean isTrusted(Context c) {
        synchronized (LOCK) {
            if (trusted == null) {
                boolean ok;
                try {
                    ok = !BuildConfig.ENFORCE_INTEGRITY || runHardChecks(c.getApplicationContext());
                } catch (Throwable t) {
                    // fail closed: a check that cannot run is not a pass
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
                if (a instanceof UnofficialCopyActivity) return;
                if (!isTrusted(a)) {
                    block(a);
                } else if (softReason != 0 && !softShown && !(a instanceof SplashActivity)) {
                    softShown = true;
                    Toast.makeText(a, softReason == 1 ? R.string.integrity_soft_warning
                            : R.string.integrity_hook_warning, Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onActivityStarted(Activity a) {
                if (a instanceof UnofficialCopyActivity) return;
                if (!isTrusted(a)) block(a);
            }

            @Override public void onActivityResumed(Activity a) { }
            @Override public void onActivityPaused(Activity a) { }
            @Override public void onActivityStopped(Activity a) { }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            @Override public void onActivityDestroyed(Activity a) { }
        });
    }

    private static void block(Activity a) {
        a.startActivity(new Intent(a, UnofficialCopyActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK
                        | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        a.finish();
    }

    // ------------------------------------------------------------------ hard checks

    private static boolean runHardChecks(Context c) throws Exception {
        if (!IntegrityRules.PACKAGE.equals(BuildConfig.APPLICATION_ID)) return false;
        if (!c.getPackageName().equals(IntegrityRules.PACKAGE)) return false;

        ApplicationInfo ai = c.getApplicationInfo();
        if ((ai.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) return false;

        // clone / virtual container: our data and code must be at the normal system locations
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
        if (sigs == null || sigs.length != 1) return false; // exactly one signer, the release key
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

    // ------------------------------------------------------------------ soft checks

    private static int runSoftChecks(Context c) {
        // The installer is deliberately not checked: APKs are sideloaded from browsers, file managers,
        // chat apps and GitHub, so the installer name says nothing about authenticity (the signing
        // certificate check above is what protects the build) and the warning only confused users.
        if (hasHookingMarkers()) return 2;
        return 0;
    }

    private static String installerOf(Context c) {
        try {
            PackageManager pm = c.getPackageManager();
            if (Build.VERSION.SDK_INT >= 30) {
                return pm.getInstallSourceInfo(c.getPackageName()).getInstallingPackageName();
            }
            return pm.getInstallerPackageName(c.getPackageName());
        } catch (Throwable t) {
            return null;
        }
    }

    /** Best effort and easy to evade: known hooking classes and library names, or an attached debugger. */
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
