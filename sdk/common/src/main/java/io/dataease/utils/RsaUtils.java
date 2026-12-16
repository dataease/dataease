package io.dataease.utils;


import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.i18n.Translator;
import io.dataease.model.RSAModel;
import io.dataease.rsa.dao.entity.CoreRsa;
import io.dataease.rsa.manage.RsaManage;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.RandomStringUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import javax.crypto.BadPaddingException;
import javax.crypto.Cipher;
import javax.crypto.IllegalBlockSizeException;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.RSAKey;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

@Component
public class RsaUtils {

    static {
        if (ObjectUtils.isNotEmpty(Security.getProvider("BC"))) {
            Security.removeProvider("BC");
        }
        Security.addProvider(new org.bouncycastle.jce.provider.BouncyCastleProvider());
    }


    private static final String PK_SEPARATOR = "-pk_separator-";

    /**
     * 历史 RSA 密文和新版传输封装共用 4 KiB 上限，解码及私钥操作前先限制输入长度。
     */
    public static final int MAX_RSA_CIPHERTEXT_BYTES = 4096;
    public static final int MAX_RSA_CIPHERTEXT_BASE64_CHARS = (MAX_RSA_CIPHERTEXT_BYTES + 2) / 3 * 4;

    private static RsaManage rsaManage;

    private static String staticAesKey;

    public static void initAesKey(String aesKey) {
        RsaUtils.staticAesKey = aesKey;
    }

    @Resource
    public void setRsaManage(RsaManage rsaManage) {
        RsaUtils.rsaManage = rsaManage;
    }

    private static KeyPair getKeyPair() {
        KeyPairGenerator generator = null;
        try {
            generator = KeyPairGenerator.getInstance("RSA");
        } catch (NoSuchAlgorithmException e) {
            LogUtil.error(e.getMessage(), e);
            DEException.throwException(e);
        }
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static PrivateKey getPrivateKey(String privateKey) {
        KeyFactory keyFactory = null;
        try {
            keyFactory = KeyFactory.getInstance("RSA");
            byte[] decodedKey = Base64.getDecoder().decode(privateKey.getBytes());
            PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(decodedKey);
            return keyFactory.generatePrivate(keySpec);
        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
            throw new RuntimeException(e);
        }
    }

    private static PublicKey getPublicKey(String publicKey) {
        KeyFactory keyFactory = null;
        try {
            keyFactory = KeyFactory.getInstance("RSA");
            byte[] decodedKey = Base64.getDecoder().decode(publicKey.getBytes());
            X509EncodedKeySpec keySpec = new X509EncodedKeySpec(decodedKey);
            return keyFactory.generatePublic(keySpec);
        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
            throw new RuntimeException(e);
        }
    }

    private static int modulusBytes(Key key) {
        return (((RSAKey) key).getModulus().bitLength() + 7) / 8;
    }

    private static String encrypt(String data, PublicKey publicKey) throws Exception {
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.ENCRYPT_MODE, publicKey);
        byte[] bytes = data.getBytes(StandardCharsets.UTF_8);
        int blockSize = modulusBytes(publicKey) - 11;
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int offset = 0; offset < bytes.length; offset += blockSize) {
                out.write(cipher.doFinal(bytes, offset, Math.min(blockSize, bytes.length - offset)));
            }
            return Base64.getEncoder().encodeToString(out.toByteArray());
        }
    }

    private static String decrypt(String data, PrivateKey privateKey) throws Exception {
        if (data == null || data.length() > MAX_RSA_CIPHERTEXT_BASE64_CHARS) {
            throw new IllegalArgumentException("RSA ciphertext too long");
        }
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.DECRYPT_MODE, privateKey);
        byte[] bytes = Base64.getDecoder().decode(data);
        int blockSize = modulusBytes(privateKey);
        if (bytes.length == 0 || bytes.length > MAX_RSA_CIPHERTEXT_BYTES || bytes.length % blockSize != 0) {
            throw new IllegalArgumentException("Invalid RSA ciphertext length");
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int offset = 0; offset < bytes.length; offset += blockSize) {
                out.write(cipher.doFinal(bytes, offset, blockSize));
            }
            return out.toString(StandardCharsets.UTF_8);
        }
    }

    /** Checks persisted keys without replacing RSA or storage AES material. */
    public static void checkKeyPair() {
        try {
            CoreRsa stored = rsaManage.query();
            PublicKey publicKey = getPublicKey(stored.getPublicKey());
            PrivateKey privateKey = getPrivateKey(stored.getPrivateKey());
            String probe = "dataease:rsa:startup-check";
            if (!probe.equals(decrypt(encrypt(probe, publicKey), privateKey))) {
                throw new GeneralSecurityException("RSA key pair mismatch");
            }
            int bits = ((RSAKey) publicKey).getModulus().bitLength();
            if (bits < 2048) {
                LogUtil.warn("Historical RSA key detected (" + bits + " bits); compatibility mode enabled, keys preserved");
            }
        } catch (Exception e) {
            // Diagnose existing data without silently rotating keys or blocking historical upgrades.
            LogUtil.error("Persisted RSA key pair check failed; restore matching keys before encrypted operations");
        }
    }

    public static RSAModel generate() {
        KeyPair keyPair = getKeyPair();
        String privateKey = new String(Base64.getEncoder().encode(keyPair.getPrivate().getEncoded()));
        String publicKey = new String(Base64.getEncoder().encode(keyPair.getPublic().getEncoded()));
        RSAModel rsaModel = new RSAModel();
        rsaModel.setPrivateKey(privateKey);
        rsaModel.setPublicKey(publicKey);
        rsaModel.setAesKey(generateAesKey());
        return rsaModel;
    }

    public static void checkCiphertextLength(String data) {
        if (data == null || data.length() > MAX_RSA_CIPHERTEXT_BASE64_CHARS) {
            throw new InvalidTransportException();
        }
    }

    /**
     * @deprecated Only for trusted historical PKCS#1 v1.5 records. Never pass request data
     * or use as a fallback for {@link #decryptStr(String)}.
     */
    @Deprecated(forRemoval = false)
    public static String decryptStr(String data, String privateKey) {
        try {
            return decrypt(data, getPrivateKey(privateKey));
        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
            throw new RuntimeException(e);
        }
    }

    // Keep the single-argument ABI used by login, proxy headers and report rendering.
    // v2.Base64(OAEP-wrapped AES-256 key || 12-byte IV || ciphertext || 16-byte GCM tag).
    private static final String TRANSPORT_PREFIX = "v2.";
    private static final OAEPParameterSpec TRANSPORT_OAEP = new OAEPParameterSpec(
            "SHA-256", "MGF1", MGF1ParameterSpec.SHA256,
            new PSource.PSpecified("dataease:transport:v2".getBytes(StandardCharsets.US_ASCII)));

    public static final class InvalidTransportException extends DEException {
        private static final long serialVersionUID = 1L;
        private static final String KEY = "i18n_error_invalid_parameter";

        private InvalidTransportException() {
            super(ErrorCategory.VALIDATION.code(), Translator.get(KEY));
            setCategory(ErrorCategory.VALIDATION);
            setMessageKey(KEY);
            setArgs(new Object[0]);
        }
    }

    public static String decryptStr(String data) {
        checkCiphertextLength(data);
        if (!data.startsWith(TRANSPORT_PREFIX)) throw new InvalidTransportException();
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(data.substring(TRANSPORT_PREFIX.length()));
        } catch (IllegalArgumentException e) {
            throw new InvalidTransportException();
        }
        PrivateKey key = getPrivateKey(privateKey());
        int wrapped = modulusBytes(key);
        if (bytes.length < wrapped + 12 + 16 || bytes.length > MAX_RSA_CIPHERTEXT_BYTES) {
            throw new InvalidTransportException();
        }
        try {
            Cipher rsa = Cipher.getInstance("RSA/ECB/OAEPPadding");
            rsa.init(Cipher.DECRYPT_MODE, key, TRANSPORT_OAEP);
            byte[] secret = rsa.doFinal(bytes, 0, wrapped);
            if (secret.length != 32) throw new InvalidTransportException();
            Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
            aes.init(Cipher.DECRYPT_MODE, new SecretKeySpec(secret, "AES"),
                    new GCMParameterSpec(128, bytes, wrapped, 12));
            return new String(aes.doFinal(bytes, wrapped + 12, bytes.length - wrapped - 12), StandardCharsets.UTF_8);
        } catch (BadPaddingException | IllegalBlockSizeException e) {
            throw new InvalidTransportException();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot initialize transport cipher", e);
        }
    }

    public static String encryptStr(String data) {
        try {
            byte[] secret = new byte[32];
            byte[] iv = new byte[12];
            SecureRandom random = new SecureRandom();
            random.nextBytes(secret);
            random.nextBytes(iv);
            Cipher rsa = Cipher.getInstance("RSA/ECB/OAEPPadding");
            rsa.init(Cipher.ENCRYPT_MODE, getPublicKey(publicKey()), TRANSPORT_OAEP);
            byte[] wrapped = rsa.doFinal(secret);
            Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
            aes.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(secret, "AES"), new GCMParameterSpec(128, iv));
            byte[] encrypted = aes.doFinal(data.getBytes(StandardCharsets.UTF_8));
            byte[] bytes = ByteBuffer.allocate(wrapped.length + iv.length + encrypted.length)
                    .put(wrapped).put(iv).put(encrypted).array();
            String result = TRANSPORT_PREFIX + Base64.getEncoder().encodeToString(bytes);
            checkCiphertextLength(result);
            return result;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot encrypt transport data", e);
        }
    }

    public static String privateKey() {
        CoreRsa coreRsa = rsaManage.query();
        return coreRsa.getPrivateKey();
    }

    /** Derives a task-signing key from the persisted deployment secret, never from public data alone. */
    public static String taskTokenSecret(Long time) {
        if (time == null) {
            throw new IllegalArgumentException("Task token time is required");
        }
        return deriveTaskTokenSecret("dataease:report-task:v1:" + time);
    }

    public static String spreadsheetQueryTokenSecret() {
        return deriveTaskTokenSecret("dataease:spreadsheet-export-query:v1");
    }

    private static String deriveTaskTokenSecret(String purpose) {
        String deploymentSecret = privateKey();
        if (StringUtils.isBlank(deploymentSecret)) {
            throw new IllegalStateException("Deployment signing key is unavailable");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(deploymentSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] context = purpose.getBytes(StandardCharsets.UTF_8);
            return Base64.getEncoder().encodeToString(mac.doFinal(context));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot derive task signing key", e);
        }
    }

    public static String publicKey() {
        return rsaManage.query().getPublicKey();
    }

    private static String generateAesKey() {
        return RandomStringUtils.randomAlphanumeric(16);
    }

    private static byte[] deriveIv(String key) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(key.getBytes(StandardCharsets.UTF_8));
            byte[] iv = new byte[16];
            System.arraycopy(hash, 0, iv, 0, 16);
            return iv;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static String ascEncrypt(String message, String key) {
        try {
            byte[] baseKey = key.getBytes(StandardCharsets.UTF_8);
            byte[] messageBytes = message.getBytes(StandardCharsets.UTF_8);

            byte[] ivBytes = deriveIv(key);
            IvParameterSpec ivps = new IvParameterSpec(ivBytes);

            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS7Padding");
            SecretKey keySpec = new SecretKeySpec(baseKey, "AES");
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivps);
            byte[] data = cipher.doFinal(messageBytes);

            return Base64.getEncoder().encodeToString(data);
        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
            throw new RuntimeException(e);
        }

    }


    private static final String ALGORITHM = "AES";

    public static String symmetricEncrypt(String data) {
        try {
            byte[] iv = new byte[16];
            new SecureRandom().nextBytes(iv);
            IvParameterSpec ivParameterSpec = new IvParameterSpec(iv);
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            SecretKeySpec secretKeySpec = new SecretKeySpec(staticAesKey.getBytes(StandardCharsets.UTF_8), ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, secretKeySpec, ivParameterSpec);
            byte[] ciphertext = cipher.doFinal(data.getBytes("UTF-8"));

            byte[] ivAndCipher = new byte[iv.length + ciphertext.length];
            System.arraycopy(iv, 0, ivAndCipher, 0, iv.length);
            System.arraycopy(ciphertext, 0, ivAndCipher, iv.length, ciphertext.length);

            return Base64.getEncoder().encodeToString(ivAndCipher);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static String symmetricDecrypt(String data) {
        try {
            byte[] decoded = Base64.getDecoder().decode(data);

            byte[] ivBytes = new byte[16];
            System.arraycopy(decoded, 0, ivBytes, 0, 16);
            IvParameterSpec ivParameterSpec = new IvParameterSpec(ivBytes);

            byte[] ciphertext = new byte[decoded.length - 16];
            System.arraycopy(decoded, 16, ciphertext, 0, ciphertext.length);

            SecretKeySpec secretKeySpec = new SecretKeySpec(staticAesKey.getBytes(StandardCharsets.UTF_8), ALGORITHM);
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE, secretKeySpec, ivParameterSpec);
            byte[] decryptedText = cipher.doFinal(ciphertext);
            return new String(decryptedText, "UTF-8");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
