package io.dataease.utils;

import org.apache.commons.codec.binary.Base64;
import org.apache.commons.lang3.StringUtils;

import javax.crypto.BadPaddingException;
import javax.crypto.Cipher;
import javax.crypto.IllegalBlockSizeException;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.List;
import java.util.stream.Collectors;

public class EncryptUtils extends CodingUtil {

    private static final String STORAGE_PREFIX = "de:enc:";
    private static final String V2_PREFIX = STORAGE_PREFIX + "v2:";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private static volatile String secretKey;
    private static volatile String iv;
    private static volatile boolean initialized = false;

    public static void initKeys(String aesKey) {
        if (!initialized && StringUtils.isNotBlank(aesKey)) {
            secretKey = aesKey;
            iv = deriveIv(aesKey);
            initialized = true;
        }
    }

    private static String deriveIv(String key) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                hex.append(String.format("%02x", hash[i]));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static Object aesEncrypt(Object o) {
        if (o == null) {
            return null;
        }
        if (!initialized) {
            throw new IllegalStateException("Per-install encryption key is not initialized; refusing to encrypt with the legacy key");
        }
        byte[] nonce = new byte[NONCE_BYTES];
        RANDOM.nextBytes(nonce);
        try {
            Cipher cipher = storageCipher(Cipher.ENCRYPT_MODE, nonce);
            byte[] plaintext = o.toString().getBytes(StandardCharsets.UTF_8);
            byte[] envelope = new byte[NONCE_BYTES + cipher.getOutputSize(plaintext.length)];
            System.arraycopy(nonce, 0, envelope, 0, NONCE_BYTES);
            cipher.doFinal(plaintext, 0, plaintext.length, envelope, NONCE_BYTES);
            return V2_PREFIX + java.util.Base64.getEncoder().encodeToString(envelope);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot encrypt stored configuration", e);
        }
    }

    private static Cipher storageCipher(int mode, byte[] nonce) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        SecretKeySpec key = new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "AES");
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(V2_PREFIX.getBytes(StandardCharsets.US_ASCII));
        return cipher;
    }

    private static boolean isVersionedConfiguration(String value) {
        return value != null && value.startsWith(STORAGE_PREFIX);
    }

    // The reserved namespace must never reach the legacy plaintext fallback.
    private static String decryptVersioned(String value) {
        if (!initialized || !value.startsWith(V2_PREFIX)) {
            throw new IllegalStateException("Unavailable key or unsupported configuration version");
        }
        try {
            byte[] envelope = java.util.Base64.getDecoder().decode(value.substring(V2_PREFIX.length()));
            if (envelope.length < NONCE_BYTES + TAG_BITS / 8) {
                throw new IllegalStateException("Incomplete stored configuration");
            }
            byte[] nonce = new byte[NONCE_BYTES];
            System.arraycopy(envelope, 0, nonce, 0, NONCE_BYTES);
            Cipher cipher = storageCipher(Cipher.DECRYPT_MODE, nonce);
            byte[] plaintext = cipher.doFinal(envelope, NONCE_BYTES, envelope.length - NONCE_BYTES);
            return new String(plaintext, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            throw new IllegalStateException("Cannot decrypt stored configuration", e);
        }
    }

    public static Object aesDecrypt(Object o) {
        if (o == null) {
            return null;
        }
        String str = o.toString();

        if (isVersionedConfiguration(str)) {
            return decryptVersioned(str);
        }
        String result = tryDecryptWithCurrentKey(str);
        if (result != null) {
            return result;
        }

        if (!initialized) {
            LogUtil.warn("Per-install encryption key is not initialized; returning the stored value unchanged");
        } else {
            LogUtil.warn("Configuration decryption failed with the per-install key; the stored value may be legacy, plaintext or corrupted");
        }
        return str;
    }

    public static String tryDecryptWithCurrentKey(String src) {
        if (isVersionedConfiguration(src)) {
            try {
                return decryptVersioned(src);
            } catch (IllegalStateException e) {
                // Preserve the SDK probe's null-on-failure contract.
                return null;
            }
        }
        if (!initialized || StringUtils.isBlank(src)) {
            return null;
        }
        return tryDecryptRaw(src, secretKey, iv);
    }

    private static String tryDecryptRaw(String src, String key, String iv) {
        try {
            byte[] raw = key.getBytes(StandardCharsets.UTF_8);
            SecretKeySpec keySpec = new SecretKeySpec(raw, "AES");
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            IvParameterSpec ivSpec = new IvParameterSpec(iv.getBytes(StandardCharsets.UTF_8));
            cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec);
            byte[] encrypted = Base64.decodeBase64(src);
            byte[] original = cipher.doFinal(encrypted);
            return new String(original, StandardCharsets.UTF_8);
        } catch (BadPaddingException | IllegalBlockSizeException e) {
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    public static <T> Object aesDecrypt(List<T> o, String attrName) {
        if (o == null) {
            return null;
        }
        return o.stream()
                .filter(element -> BeanUtils.getFieldValueByName(attrName, element) != null)
                .peek(element -> BeanUtils.setFieldValueByName(element, attrName, aesDecrypt(BeanUtils.getFieldValueByName(attrName, element).toString()), String.class))
                .collect(Collectors.toList());
    }

    public static Object md5Encrypt(Object o) {
        if (o == null) {
            return null;
        }
        return md5(o.toString());
    }
}
