import io.dataease.utils.RsaUtils;

import javax.crypto.Cipher;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Arrays;
import java.util.Base64;

/** Exercises production RSA decoding with synthetic keys and bounded ciphertexts. */
public class Regression {
    private static int passed;

    public static void main(String[] args) throws Exception {
        for (int bits : new int[]{1024, 2048}) {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(bits);
            KeyPair pair = generator.generateKeyPair();
            String privateKey = Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded());
            int blockSize = bits / 8;
            String text = "登录-password";
            byte[] block = encrypt(text, pair);
            expectPlaintext(block, privateKey, text);
            expectPlaintext(repeat(block, 2), privateKey, text.repeat(2));
            int maxBlocks = RsaUtils.MAX_RSA_CIPHERTEXT_BYTES / blockSize;
            expectPlaintext(repeat(block, maxBlocks), privateKey, text.repeat(maxBlocks));

            expectRejected(Base64.getEncoder().encodeToString(Arrays.copyOf(block, blockSize - 1)),
                    privateKey, "Invalid RSA ciphertext length");
            expectRejected(Base64.getEncoder().encodeToString(new byte[4097]),
                    privateKey, "Invalid RSA ciphertext length");
            expectRejected(Base64.getEncoder().encodeToString(repeat(block, maxBlocks + 1)),
                    privateKey, "RSA ciphertext too long");
            expectRejected("", privateKey, "Invalid RSA ciphertext length");
            expectRejected(null, privateKey, "RSA ciphertext too long");
            expectRejected("!invalid-base64", privateKey, null);

            KeyPair wrongPair = generator.generateKeyPair();
            expectRejected(Base64.getEncoder().encodeToString(encrypt(text, wrongPair)), privateKey, null);
        }
        System.out.println("RSA compatibility and input limits: " + passed + " checks passed");
    }

    private static byte[] encrypt(String text, KeyPair pair) throws Exception {
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.ENCRYPT_MODE, pair.getPublic());
        return cipher.doFinal(text.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] repeat(byte[] block, int count) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < count; i++) {
            out.write(block, 0, block.length);
        }
        return out.toByteArray();
    }

    private static void expectPlaintext(byte[] ciphertext, String privateKey, String expected) {
        String actual = RsaUtils.decryptStr(Base64.getEncoder().encodeToString(ciphertext), privateKey);
        if (!expected.equals(actual)) throw new AssertionError("Plaintext mismatch");
        passed++;
    }

    private static void expectRejected(String ciphertext, String privateKey, String expectedMessage) {
        try {
            RsaUtils.decryptStr(ciphertext, privateKey);
            throw new AssertionError("Invalid ciphertext accepted");
        } catch (RuntimeException e) {
            Throwable cause = e;
            while (cause.getCause() != null) cause = cause.getCause();
            if (expectedMessage != null && !expectedMessage.equals(cause.getMessage())) {
                throw new AssertionError("Unexpected rejection: " + cause.getMessage(), e);
            }
            passed++;
        }
    }
}
