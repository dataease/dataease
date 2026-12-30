package io.dataease.utils;

import org.apache.commons.codec.binary.Base64;
import org.apache.commons.lang3.StringUtils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;

import static java.nio.charset.StandardCharsets.UTF_8;

public class AesUtils {

    private static final String ASK_PREFIX = "v2:";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    /** ASK v2: Base64(nonce || ciphertext || tag), bound to the access key. */
    public static String aesDecrypt(String src, String secretKey, String accessKey) {
        if (src == null || !src.startsWith(ASK_PREFIX) || StringUtils.isBlank(secretKey)
                || StringUtils.isBlank(accessKey)) {
            throw new IllegalArgumentException("Invalid ASK signature");
        }
        byte[] envelope = java.util.Base64.getDecoder().decode(src.substring(ASK_PREFIX.length()));
        if (envelope.length <= NONCE_BYTES + TAG_BITS / 8) {
            throw new IllegalArgumentException("Invalid ASK signature");
        }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(secretKey.getBytes(UTF_8), "AES"),
                    new GCMParameterSpec(TAG_BITS, envelope, 0, NONCE_BYTES));
            cipher.updateAAD(accessKey.getBytes(UTF_8));
            return new String(cipher.doFinal(envelope, NONCE_BYTES, envelope.length - NONCE_BYTES), UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("Invalid ASK signature", e);
        }
    }

    public static String aesEncryptWithIv(String src, String secretKey) {
        if (StringUtils.isBlank(secretKey)) {
            throw new RuntimeException("secretKey is empty");
        }
        try {
            // 生成随机IV
            byte[] iv = new byte[16];
            new SecureRandom().nextBytes(iv);
            IvParameterSpec ivSpec = new IvParameterSpec(iv);

            byte[] raw = secretKey.getBytes(UTF_8);
            SecretKeySpec secretKeySpec = new SecretKeySpec(raw, "AES");
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.ENCRYPT_MODE, secretKeySpec, ivSpec);
            byte[] encrypted = cipher.doFinal(src.getBytes(UTF_8));

            // 将IV拼接到密文前面
            byte[] ivAndCipher = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, ivAndCipher, 0, iv.length);
            System.arraycopy(encrypted, 0, ivAndCipher, iv.length, encrypted.length);

            return Base64.encodeBase64String(ivAndCipher);
        } catch (Exception e) {
            throw new RuntimeException("AES encrypt error:", e);
        }
    }
}
