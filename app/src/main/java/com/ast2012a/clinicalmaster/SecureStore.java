package com.ast2012a.clinicalmaster;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class SecureStore {
    private static final String ALIAS = "myphizyo_data_key_v1";
    private static final byte[] MAGIC = {'M', 'P', 'S', '1'};
    private static final int TAG_BITS = 128;

    private SecureStore() {
    }

    private static synchronized SecretKey key() throws GeneralSecurityException, IOException {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        Key existing = ks.getKey(ALIAS, null);
        if (existing instanceof SecretKey) return (SecretKey) existing;
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return kg.generateKey();
    }

    static boolean isSealed(byte[] d) {
        if (d == null || d.length < MAGIC.length + 1) return false;
        for (int i = 0; i < MAGIC.length; i++) if (d[i] != MAGIC[i]) return false;
        return true;
    }

    static byte[] seal(byte[] plain) throws IOException {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = c.getIV();
            byte[] ct = c.doFinal(plain);
            ByteBuffer b = ByteBuffer.allocate(MAGIC.length + 1 + iv.length + ct.length);
            b.put(MAGIC).put((byte) iv.length).put(iv).put(ct);
            return b.array();
        } catch (GeneralSecurityException e) {
            throw new IOException("seal", e);
        }
    }

    static byte[] open(byte[] d) throws IOException {
        if (!isSealed(d)) throw new IOException("format");
        try {
            int off = MAGIC.length + 1;
            int ivLen = d[MAGIC.length] & 0xff;
            if (ivLen < 12 || off + ivLen >= d.length) throw new IOException("format");
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, d, off, ivLen));
            return c.doFinal(d, off + ivLen, d.length - off - ivLen);
        } catch (GeneralSecurityException e) {
            throw new IOException("open", e);
        }
    }
}
