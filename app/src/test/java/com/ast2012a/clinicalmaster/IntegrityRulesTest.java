package com.ast2012a.clinicalmaster;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class IntegrityRulesTest {

    private static final String RELEASE_SHA256 =
            "F5:46:81:86:DF:15:65:CF:5D:4A:E6:6F:67:DE:40:A8:39:87:50:EA:46:FD:D2:CC:BA:D9:B8:CB:FD:69:B3:EC";
    private static final String P = IntegrityRules.PACKAGE;

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < b.length; i++) {
            if (i > 0) sb.append(':');
            sb.append(String.format("%02X", b[i] & 0xFF));
        }
        return sb.toString();
    }

    @Test
    public void maskedFingerprintRebuildsToTheReleaseKey() {
        assertEquals(RELEASE_SHA256, hex(IntegrityRules.expectedCertSha256()));
    }

    @Test
    public void certMatchOnlyOnExactHash() {
        assertTrue(IntegrityRules.certMatches(IntegrityRules.expectedCertSha256()));
        assertFalse(IntegrityRules.certMatches(new byte[32]));
        assertFalse(IntegrityRules.certMatches(new byte[0]));
        assertFalse(IntegrityRules.certMatches(null));
    }

    @Test
    public void normalAndSecondaryUserDataDirsPass() {
        assertTrue(IntegrityRules.isNormalDataDir("/data/user/0/" + P + "/files"));
        assertTrue(IntegrityRules.isNormalDataDir("/data/data/" + P + "/files"));
        assertTrue(IntegrityRules.isNormalDataDir("/data/user/150/" + P + "/files"));
        assertTrue(IntegrityRules.isNormalDataDir("/mnt/expand/1a2b-3c/user/0/" + P + "/files"));
    }

    @Test
    public void virtualContainerDataDirsFail() {
        assertFalse(IntegrityRules.isNormalDataDir(
                "/data/data/com.lbe.parallel.intl/virtual/data/user/0/" + P + "/files"));
        assertFalse(IntegrityRules.isNormalDataDir("/data/data/other/" + P));
        assertFalse(IntegrityRules.isNormalDataDir("/data/data/" + P + "x/files"));
        assertFalse(IntegrityRules.isNormalDataDir(null));
    }

    @Test
    public void codeDirAndProcessName() {
        assertTrue(IntegrityRules.isNormalCodeDir("/data/app/~~abc==/" + P + "-xyz==/base.apk"));
        assertFalse(IntegrityRules.isNormalCodeDir("/data/data/host/virtual/app/" + P + "/base.apk"));
        assertTrue(IntegrityRules.isNormalProcessName(P));
        assertTrue(IntegrityRules.isNormalProcessName(P + ":svc"));
        assertFalse(IntegrityRules.isNormalProcessName("com.host:p1"));
        assertFalse(IntegrityRules.isNormalProcessName(null));
    }

    @Test
    public void installerIsOnlyASoftSignal() {
        assertTrue(IntegrityRules.isExpectedInstaller(null));
        assertTrue(IntegrityRules.isExpectedInstaller(""));
        assertTrue(IntegrityRules.isExpectedInstaller("com.android.vending"));
        assertFalse(IntegrityRules.isExpectedInstaller("com.evil.store"));
    }
}
