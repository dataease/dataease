import io.dataease.commons.utils.EncryptKeyInitializer;
import io.dataease.dao.auto.interceptor.EncryptDecryptConverter;
import io.dataease.rsa.dao.entity.CoreRsa;
import io.dataease.rsa.manage.RsaManage;
import io.dataease.utils.CommonBeanFactory;
import io.dataease.utils.RsaUtils;
import org.springframework.context.support.StaticApplicationContext;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import static java.nio.charset.StandardCharsets.UTF_8;

/** Separate JVMs prevent startup state, cached keys or an open connection from masking upgrade failures. */
public class StorageRegression {
    private static final String LONG_TEXT = "历史多块数据".repeat(40);
    private static final Base64.Encoder BASE64 = Base64.getEncoder();

    // Recreate the previous formats independently of the current encryption helpers.
    private static void seed(Connection db, int bits) throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(bits);
        var pair = generator.generateKeyPair();
        var rsa = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        rsa.init(Cipher.ENCRYPT_MODE, pair.getPublic());
        var blocks = new ByteArrayOutputStream();
        byte[] data = LONG_TEXT.getBytes(UTF_8);
        int capacity = bits / 8 - 11;
        for (int i = 0; i < data.length; i += capacity) {
            blocks.write(rsa.doFinal(data, i, Math.min(capacity, data.length - i)));
        }

        String key = UUID.randomUUID().toString().substring(0, 16);
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(key.getBytes(UTF_8));
        String iv = HexFormat.of().formatHex(hash, 0, 8);
        var aes = Cipher.getInstance("AES/CBC/PKCS5Padding");
        aes.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key.getBytes(UTF_8), "AES"), new IvParameterSpec(iv.getBytes(UTF_8)));
        try (var sql = db.createStatement()) {
            sql.execute("create table fixture (pub varchar, priv varchar, aes_key varchar, legacy_rsa varchar, " +
                    "datasource varchar, engine varchar, sync_source varchar, sync_log varchar)");
        }
        try (var insert = db.prepareStatement("insert into fixture values (?, ?, ?, ?, ?, ?, ?, ?)")) {
            insert.setString(1, BASE64.encodeToString(pair.getPublic().getEncoded()));
            insert.setString(2, BASE64.encodeToString(pair.getPrivate().getEncoded()));
            insert.setString(3, key);
            insert.setString(4, BASE64.encodeToString(blocks.toByteArray()));
            for (int i = 5; i <= 8; i++) {
                insert.setString(i, BASE64.encodeToString(aes.doFinal(("历史配置-" + i).getBytes(UTF_8))));
            }
            insert.executeUpdate();
        }
    }

    private static List<String> read(Connection db) throws Exception {
        try (var sql = db.createStatement(); var row = sql.executeQuery("select * from fixture")) {
            Regression.check(row.next());
            var values = new java.util.ArrayList<String>();
            for (int i = 1; i <= 8; i++) values.add(row.getString(i));
            Regression.check(!row.next());
            return values;
        }
    }

    @SuppressWarnings("deprecation") // Explicit compatibility test for trusted historical ciphertext.
    private static void verify(Connection db) throws Exception {
        var before = read(db);
        var stored = new CoreRsa();
        stored.setPublicKey(before.get(0));
        stored.setPrivateKey(before.get(1));
        stored.setAesKey(before.get(2));
        var manage = new RsaManage() {
            @Override public CoreRsa query() { return stored; }
            @Override public void save() { throw new AssertionError("Unexpected key replacement"); }
        };
        new io.dataease.i18n.Translator().setMessageSource(new org.springframework.context.support.StaticMessageSource());
        try (var context = new StaticApplicationContext()) {
            context.getBeanFactory().registerSingleton("rsaManage", manage);
            new CommonBeanFactory().setApplicationContext(context);
            new RsaUtils().setRsaManage(manage);
            var init = new EncryptKeyInitializer();
            Regression.inject(init, "rsaManage", manage);
            init.run(null);
            var converter = new EncryptDecryptConverter();
            for (int i = 4; i < before.size(); i++) {
                Regression.check(("历史配置-" + (i + 1)).equals(converter.convertToEntityAttribute(before.get(i))));
            }
            Regression.check(LONG_TEXT.equals(RsaUtils.decryptStr(before.get(3), stored.getPrivateKey())));
            Regression.denied(() -> RsaUtils.decryptStr(before.get(3)));
            Regression.check(LONG_TEXT.equals(RsaUtils.decryptStr(RsaUtils.encryptStr(LONG_TEXT))));
            Regression.check(before.subList(0, 3).equals(List.of(stored.getPublicKey(), stored.getPrivateKey(), stored.getAesKey())));
            Regression.check(before.equals(read(db)));
        }
    }

    public static void main(String[] args) throws Exception {
        int bits = Integer.parseInt(args[1]);
        Path file = Path.of(args[0]).resolve("storage-" + bits);
        boolean seed = "seed".equals(args[2]);
        try (var db = DriverManager.getConnection("jdbc:h2:file:" + file + (seed ? "" : ";IFEXISTS=TRUE"))) {
            if (seed) seed(db, bits);
            else verify(db);
        }
        System.out.println("PASS: isolated H2 " + bits + " " + args[2]);
    }
}
