/**
 * Copyright (C) 2004-2011 Jive Software. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.jivesoftware.spark.util;

import org.jivesoftware.Spark;
import org.jivesoftware.spark.util.log.Log;

import javax.crypto.BadPaddingException;
import javax.crypto.Cipher;
import javax.crypto.IllegalBlockSizeException;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.EnumSet;
import java.util.Set;

/**
 * Encrypts and decrypts the short secrets (account, group-chat and proxy passwords) that Spark
 * persists on disk.
 *
 * <p>Historically this used a single {@code DESede} key hard-coded into the source, so every install
 * shared the same key and any stored password was trivially recoverable by anyone who had the binary.
 * This version uses <strong>AES-256-GCM</strong> with a random master key generated once per
 * installation and kept in a user-only file under the Spark home directory
 * ({@code security/local.key}). No key is shared between installations or embedded in the source, so
 * extracting one machine's passwords no longer breaks anyone else's.
 *
 * <p>Encryption is <em>deterministic</em>: the GCM nonce is derived from the plaintext with a separate
 * MAC key (SIV-style), so the same plaintext always yields the same ciphertext. That property is
 * required because callers use {@link #encrypt(String)} to build stable property <em>names</em> (the
 * account JID is encrypted to form the key under which its password is stored) as well as to protect
 * <em>values</em>. Determinism only reveals that two equal secrets are equal on the same machine; it
 * never leaks their content, and deriving the nonce from the plaintext keeps GCM safe from
 * nonce-reuse (different plaintext ⇒ different nonce).
 *
 * <p>Values written by older versions (raw Base64 {@code DESede}, no prefix) are still readable so
 * saved passwords survive the upgrade; {@code LocalPreferences} re-writes them in the new format on
 * the next use.
 *
 * @author Derek DeMoro
 */
public class Encryptor {

    private static final String V2_PREFIX = "v2:";
    private static final String GCM_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;
    private static final int IV_BYTES = 12;
    private static final int KEY_BYTES = 32;
    private static final String KEY_FILE = "security/local.key";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static volatile byte[] masterKey;

    // Legacy DESede key, retained ONLY to decrypt values written by older Spark versions (migration).
    // It is never used to encrypt anything new. See the class Javadoc.
    private static final byte[] legacyKey = new byte[]{-70, 7, -23, 87, 87, 76, 11, -104, -14, 38, -38, -80, 84, 7, -45, -92, 121, 49, -88, -99, 62, 19, 70, -98};

    public static String encrypt(String string) {
        if (string == null) {
            return null;
        }
        try {
            final byte[] key = masterKey();
            final byte[] plain = string.getBytes(StandardCharsets.UTF_8);
            final byte[] iv = syntheticIv(key, plain);
            final Cipher cipher = Cipher.getInstance(GCM_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
            final byte[] ciphertext = cipher.doFinal(plain);
            final byte[] out = new byte[iv.length + ciphertext.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(ciphertext, 0, out, iv.length, ciphertext.length);
            return V2_PREFIX + Base64.getEncoder().encodeToString(out);
        } catch (Exception e) {
            Log.error("Unable to encrypt value", e);
            return null;
        }
    }

    public static String decrypt(String string) {
        try {
            return decryptOrThrow(string);
        } catch (IllegalBlockSizeException | BadPaddingException e) {
            Log.error(e);
            return null;
        }
    }

    public static String decryptOrThrow(String string) throws BadPaddingException, IllegalBlockSizeException {
        if (string == null || string.isEmpty()) {
            return string;
        }
        if (string.startsWith(V2_PREFIX)) {
            try {
                final byte[] blob = Base64.getDecoder().decode(string.substring(V2_PREFIX.length()));
                final byte[] key = masterKey();
                final byte[] iv = Arrays.copyOfRange(blob, 0, IV_BYTES);
                final byte[] ciphertext = Arrays.copyOfRange(blob, IV_BYTES, blob.length);
                final Cipher cipher = Cipher.getInstance(GCM_TRANSFORMATION);
                cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
                return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
            } catch (BadPaddingException | IllegalBlockSizeException e) {
                throw e;
            } catch (Exception e) {
                // Missing/foreign key material or corrupt blob: report as an authentication failure.
                throw new BadPaddingException(String.valueOf(e.getMessage()));
            }
        }
        // Legacy DESede value (written before the upgrade). Read-only, for migration.
        return legacyDecrypt(string);
    }

    private static String legacyDecrypt(String string) throws BadPaddingException, IllegalBlockSizeException {
        try {
            final Cipher cipher = Cipher.getInstance("DESede");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(legacyKey, "DESede"));
            final byte[] decoded = Base64.getDecoder().decode(string);
            return new String(cipher.doFinal(decoded), StandardCharsets.UTF_8);
        } catch (BadPaddingException | IllegalBlockSizeException e) {
            throw e;
        } catch (Exception e) {
            throw new BadPaddingException(String.valueOf(e.getMessage()));
        }
    }

    /** Deterministic 12-byte GCM nonce derived from the plaintext with a dedicated MAC subkey (SIV-style). */
    private static byte[] syntheticIv(byte[] key, byte[] plain) throws Exception {
        final Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(subkey(key, "spark-encryptor-iv"), "HmacSHA256"));
        return Arrays.copyOf(mac.doFinal(plain), IV_BYTES);
    }

    private static byte[] subkey(byte[] key, String label) throws Exception {
        final MessageDigest digest = MessageDigest.getInstance("SHA-256");
        digest.update(label.getBytes(StandardCharsets.UTF_8));
        digest.update(key);
        return digest.digest();
    }

    /** Loads (or creates on first use) the per-installation master key. */
    private static byte[] masterKey() throws IOException {
        byte[] local = masterKey;
        if (local != null) {
            return local;
        }
        synchronized (Encryptor.class) {
            if (masterKey == null) {
                masterKey = loadOrCreateKey();
            }
            return masterKey;
        }
    }

    private static byte[] loadOrCreateKey() throws IOException {
        final File keyFile = new File(Spark.getSparkUserHome(), KEY_FILE);
        final Path keyPath = keyFile.toPath();
        if (keyFile.isFile()) {
            final byte[] raw = Base64.getDecoder().decode(new String(Files.readAllBytes(keyPath), StandardCharsets.US_ASCII).trim());
            if (raw.length == KEY_BYTES) {
                return raw;
            }
            Log.warning("Ignoring malformed Spark key file (regenerating): " + keyFile);
        }
        final byte[] raw = new byte[KEY_BYTES];
        RANDOM.nextBytes(raw);
        final File dir = keyFile.getParentFile();
        if (dir != null && !dir.isDirectory()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        Files.write(keyPath, Base64.getEncoder().encode(raw));
        restrictToOwner(keyPath);
        return raw;
    }

    /** Best-effort: make the key file readable only by the current user. */
    private static void restrictToOwner(Path path) {
        try {
            final Set<PosixFilePermission> perms = EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
            Files.setPosixFilePermissions(path, perms);
        } catch (UnsupportedOperationException | IOException e) {
            // Non-POSIX (Windows): the file already lives inside the per-user profile directory.
            final File file = path.toFile();
            //noinspection ResultOfMethodCallIgnored
            file.setReadable(false, false);
            //noinspection ResultOfMethodCallIgnored
            file.setReadable(true, true);
            //noinspection ResultOfMethodCallIgnored
            file.setWritable(false, false);
            //noinspection ResultOfMethodCallIgnored
            file.setWritable(true, true);
        }
    }
}
