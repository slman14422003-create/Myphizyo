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
        return new byte[]{(byte) 0x2A, (byte) 0xC3, (byte) 0x42, (byte) 0x6F, (byte) 0x6E, (byte) 0xAC, (byte) 0xD2, (byte) 0xF3};
    }

    private static byte[] c1() {
        return new byte[]{(byte) 0xB1, (byte) 0xE0, (byte) 0xBF, (byte) 0xE7, (byte) 0xB3, (byte) 0x99, (byte) 0x17, (byte) 0xAC};
    }

    private static byte[] c2() {
        return new byte[]{(byte) 0x06, (byte) 0xB0, (byte) 0x43, (byte) 0x23, (byte) 0xF7, (byte) 0x5D, (byte) 0xE7, (byte) 0x49};
    }

    private static byte[] c3() {
        return new byte[]{(byte) 0x4D, (byte) 0x27, (byte) 0x02, (byte) 0xBB, (byte) 0x02, (byte) 0x93, (byte) 0xF3, (byte) 0x71};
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
