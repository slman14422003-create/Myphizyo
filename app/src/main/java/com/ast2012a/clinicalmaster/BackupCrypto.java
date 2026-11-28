package com.ast2012a.clinicalmaster;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

final class BackupCrypto {
    static final byte[] MAGIC = {'M', 'P', 'Z', 'E', '1'};
    private static final int SALT_LEN = 16;
    private static final int IV_PREFIX_LEN = 8;
    private static final int CHUNK = 64 * 1024;
    private static final int TAG_BITS = 128;
    private static final int ITERATIONS = 150_000;
    private static final int MAX_CHUNK_CIPHER = CHUNK + 16;

    private BackupCrypto() {
    }

    private static SecretKey derive(char[] pw, byte[] salt, boolean sha256) throws GeneralSecurityException {
        String alg = sha256 ? "PBKDF2WithHmacSHA256" : "PBKDF2WithHmacSHA1";
        PBEKeySpec spec = new PBEKeySpec(pw, salt, sha256 ? ITERATIONS : ITERATIONS * 2, 256);
        try {
            byte[] k = SecretKeyFactory.getInstance(alg).generateSecret(spec).getEncoded();
            return new SecretKeySpec(k, "AES");
        } finally {
            spec.clearPassword();
        }
    }

    private static byte[] iv(byte[] prefix, int counter) {
        return ByteBuffer.allocate(12).put(prefix).putInt(counter).array();
    }

    static OutputStream encrypt(OutputStream out, char[] pw) throws IOException {
        try {
            SecureRandom rnd = new SecureRandom();
            byte[] salt = new byte[SALT_LEN];
            byte[] prefix = new byte[IV_PREFIX_LEN];
            rnd.nextBytes(salt);
            rnd.nextBytes(prefix);
            boolean sha256 = android.os.Build.VERSION.SDK_INT >= 26;
            SecretKey key = derive(pw, salt, sha256);
            out.write(MAGIC);
            out.write(sha256 ? 1 : 0);
            out.write(salt);
            out.write(prefix);
            return new EncStream(out, key, prefix);
        } catch (GeneralSecurityException e) {
            throw new IOException("crypto", e);
        }
    }

    static InputStream decrypt(InputStream in, char[] pw) throws IOException {
        byte[] head = new byte[MAGIC.length + 1 + SALT_LEN + IV_PREFIX_LEN];
        readFully(in, head, head.length);
        for (int i = 0; i < MAGIC.length; i++) if (head[i] != MAGIC[i]) throw new IOException("invalid");
        boolean sha256 = head[MAGIC.length] == 1;
        byte[] salt = new byte[SALT_LEN];
        byte[] prefix = new byte[IV_PREFIX_LEN];
        System.arraycopy(head, MAGIC.length + 1, salt, 0, SALT_LEN);
        System.arraycopy(head, MAGIC.length + 1 + SALT_LEN, prefix, 0, IV_PREFIX_LEN);
        try {
            return new DecStream(in, derive(pw, salt, sha256), prefix);
        } catch (GeneralSecurityException e) {
            throw new IOException("crypto", e);
        }
    }

    private static void readFully(InputStream in, byte[] b, int len) throws IOException {
        int off = 0;
        while (off < len) {
            int n = in.read(b, off, len - off);
            if (n < 0) throw new IOException("invalid");
            off += n;
        }
    }

    private static final class EncStream extends OutputStream {
        private final OutputStream out;
        private final SecretKey key;
        private final byte[] prefix;
        private final byte[] buf = new byte[CHUNK];
        private int len;
        private int counter;
        private boolean closed;

        EncStream(OutputStream out, SecretKey key, byte[] prefix) {
            this.out = out;
            this.key = key;
            this.prefix = prefix;
        }

        @Override
        public void write(int b) throws IOException {
            write(new byte[]{(byte) b}, 0, 1);
        }

        @Override
        public void write(byte[] b, int off, int n) throws IOException {
            while (n > 0) {
                if (len == CHUNK) flushChunk(false);
                int c = Math.min(n, CHUNK - len);
                System.arraycopy(b, off, buf, len, c);
                len += c;
                off += c;
                n -= c;
            }
        }

        private void flushChunk(boolean last) throws IOException {
            try {
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv(prefix, counter++)));
                c.updateAAD(new byte[]{(byte) (last ? 1 : 0)});
                byte[] ct = c.doFinal(buf, 0, len);
                out.write(ByteBuffer.allocate(4).putInt(ct.length).array());
                out.write(ct);
                len = 0;
            } catch (GeneralSecurityException e) {
                throw new IOException("crypto", e);
            }
        }

        @Override
        public void flush() throws IOException {
            out.flush();
        }

        @Override
        public void close() throws IOException {
            if (closed) return;
            closed = true;
            try {
                flushChunk(true);
                out.flush();
            } finally {
                out.close();
            }
        }
    }

    private static final class DecStream extends InputStream {
        private final InputStream in;
        private final SecretKey key;
        private final byte[] prefix;
        private byte[] cur = new byte[0];
        private int pos;
        private int counter;
        private boolean done;

        DecStream(InputStream in, SecretKey key, byte[] prefix) {
            this.in = in;
            this.key = key;
            this.prefix = prefix;
        }

        private boolean next() throws IOException {
            if (done) return false;
            byte[] lenBuf = new byte[4];
            readFully(in, lenBuf, 4);
            int n = ByteBuffer.wrap(lenBuf).getInt();
            if (n < 16 || n > MAX_CHUNK_CIPHER) throw new IOException("invalid");
            byte[] ct = new byte[n];
            readFully(in, ct, n);
            int idx = counter++;
            byte[] plain = null;
            boolean last = false;
            for (int pass = 0; pass < 2 && plain == null; pass++) {
                try {
                    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                    c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv(prefix, idx)));
                    c.updateAAD(new byte[]{(byte) pass});
                    plain = c.doFinal(ct);
                    last = pass == 1;
                } catch (GeneralSecurityException ignored) {
                }
            }
            if (plain == null) throw new IOException("badpass");
            cur = plain;
            pos = 0;
            if (last) done = true;
            return true;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            int n = read(one, 0, 1);
            return n < 0 ? -1 : (one[0] & 0xff);
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            while (pos >= cur.length) {
                if (done && pos >= cur.length) return -1;
                if (!next()) return -1;
            }
            int c = Math.min(len, cur.length - pos);
            System.arraycopy(cur, pos, b, off, c);
            pos += c;
            return c;
        }

        @Override
        public void close() throws IOException {
            in.close();
        }
    }

    static boolean hasMagic(byte[] head, int n) {
        if (n < MAGIC.length) return false;
        for (int i = 0; i < MAGIC.length; i++) if (head[i] != MAGIC[i]) return false;
        return true;
    }
}
