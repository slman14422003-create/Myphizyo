package com.ast2012a.clinicalmaster;

import java.security.MessageDigest;
import java.util.regex.Pattern;

/**
 * Pure decision rules of IntegrityGuard (no Android classes, so they are unit tested on the JVM).
 *
 * The expected signing-certificate SHA-256 is not stored as a readable string: it is kept as four
 * XOR-masked chunks and rebuilt at runtime. This only stops a casual search for the fingerprint in the
 * APK; anyone who patches the code can still change it (see IntegrityGuard for what this cannot stop).
 */
final class IntegrityRules {

    static final String PACKAGE = "com.salman.myphizyo";

    private IntegrityRules() {
    }

    // ---- obfuscated expected certificate hash (release key) ----

    private static byte[] key() {
        return new byte[]{(byte) 0x4D, (byte) 0x79, (byte) 0x50, (byte) 0x68, (byte) 0x7A, (byte) 0x31, (byte) 0xA7, (byte) 0x3C, (byte) 0x91, (byte) 0x0E, (byte) 0xD2, (byte) 0x55, (byte) 0x68, (byte) 0xB4, (byte) 0x1F, (byte) 0x83};
    }

    private static byte[] c0() {
        return new byte[]{(byte) 0xB3, (byte) 0x0F, (byte) 0x84, (byte) 0x94, (byte) 0x3A, (byte) 0xE0, (byte) 0x2B, (byte) 0xFD};
    }

    private static byte[] c1() {
        return new byte[]{(byte) 0xFF, (byte) 0x1C, (byte) 0x49, (byte) 0x98, (byte) 0xC8, (byte) 0x86, (byte) 0x4E, (byte) 0x1D};
    }

    private static byte[] c2() {
        return new byte[]{(byte) 0x2F, (byte) 0x7E, (byte) 0xA5, (byte) 0x48, (byte) 0xD3, (byte) 0xD8, (byte) 0x4C, (byte) 0xAE};
    }

    private static byte[] c3() {
        return new byte[]{(byte) 0xA8, (byte) 0x7F, (byte) 0xA7, (byte) 0x6C, (byte) 0x82, (byte) 0xE1, (byte) 0xCD, (byte) 0xE9};
    }

    static byte[] expectedCertSha256() {
        byte[] k = key();
        byte[][] parts = {c0(), c1(), c2(), c3()};
        byte[] out = new byte[32];
        int n = 0;
        for (byte[] p : parts) {
            for (byte b : p) {
                out[n] = (byte) (b ^ k[n % k.length] ^ (n * 37 + 11));
                n++;
            }
        }
        return out;
    }

    static boolean certMatches(byte[] actualSha256) {
        return actualSha256 != null && MessageDigest.isEqual(actualSha256, expectedCertSha256());
    }

    // ---- location of the app data / code: a virtual container or clone puts them somewhere else ----

    private static final Pattern DATA_DIR = Pattern.compile(
            "^(/data/data/|/data/user/[0-9]+/|/mnt/expand/[0-9a-fA-F-]+/user/[0-9]+/)"
                    + Pattern.quote(PACKAGE) + "(/.*)?$");

    private static final Pattern CODE_DIR = Pattern.compile(
            "^(/data/app/|/mnt/expand/[0-9a-fA-F-]+/app/).+");

    static boolean isNormalDataDir(String path) {
        return path != null && DATA_DIR.matcher(path).matches();
    }

    static boolean isNormalCodeDir(String path) {
        return path != null && CODE_DIR.matcher(path).matches();
    }

    /** The process of a normal install is named exactly like the package (or package:service). */
    static boolean isNormalProcessName(String name) {
        if (name == null) return false;
        return name.equals(PACKAGE) || name.startsWith(PACKAGE + ":");
    }

    // ---- installer (soft signal only: APKs from GitHub Actions are installed from files) ----

    private static final String[] KNOWN_INSTALLERS = {
            "com.android.vending",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.samsung.android.packageinstaller",
            "com.miui.packageinstaller",
            "com.google.android.apps.nbu.files",
            "com.google.android.documentsui",
            "com.android.documentsui",
            "com.android.chrome",
            "com.android.shell",
            "com.sec.android.app.samsungapps",
            "com.huawei.appmarket",
            "com.xiaomi.mipicks",
            "com.heytap.market",
            "com.oppo.market",
            "com.vivo.appstore",
            "com.amazon.venezia",
    };

    /** null/empty means adb or an unknown local install, which is normal for a sideloaded APK. */
    static boolean isExpectedInstaller(String installer) {
        if (installer == null || installer.isEmpty()) return true;
        for (String k : KNOWN_INSTALLERS) if (k.equals(installer)) return true;
        return false;
    }
}
