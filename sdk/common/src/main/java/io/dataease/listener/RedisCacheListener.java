package io.dataease.listener;

import io.dataease.utils.LogUtil;
import jakarta.annotation.Resource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.stereotype.Component;

import java.io.ObjectStreamConstants;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static io.dataease.constant.CacheConstant.CommonCacheConstant.MFA_BIND_KEY_CACHE;

@ConditionalOnExpression("'${spring.cache.type}'.equals('redis')")
@Component
@Order(100)
public class RedisCacheListener implements ApplicationListener<ApplicationReadyEvent> {

    private static final int DELETE_BATCH_SIZE = 1000;
    // 登录会话、嵌入令牌吊销记录和 MFA 绑定密钥由业务主动失效或按原 TTL 过期。
    private static final List<byte[]> PRESERVED_PREFIXES = List.of(
            "de_v3_user_token_cache", "de_v3_embedded_token_cache", MFA_BIND_KEY_CACHE
    ).stream().map(name -> (name + "::").getBytes(StandardCharsets.UTF_8)).toList();

    @Resource
    private RedisTemplate redisTemplate;

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        try {
            deleteKeysContainingString(redisTemplate, "de_v3_");
        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
        }
    }


    public void deleteKeysContainingString(RedisTemplate<String, String> redisTemplate, String searchString) {
        // 扫描所有的key
        ScanOptions scanOptions = ScanOptions.scanOptions().match("*" + searchString + "*").count(1000).build();
        try (RedisConnection connection = redisTemplate.getConnectionFactory().getConnection();
             Cursor<byte[]> cursor = connection.scan(scanOptions)) {
            List<byte[]> keysToDelete = new ArrayList<>(DELETE_BATCH_SIZE);
            while (cursor.hasNext()) {
                // SCAN 返回原始键，避免经 RedisTemplate 再次序列化。
                byte[] key = cursor.next();
                if (isPreservedKey(key)) {
                    continue;
                }
                keysToDelete.add(key);
                if (keysToDelete.size() == DELETE_BATCH_SIZE) {
                    connection.keyCommands().del(keysToDelete.toArray(new byte[0][]));
                    keysToDelete.clear();
                }
            }
            if (!keysToDelete.isEmpty()) {
                connection.keyCommands().del(keysToDelete.toArray(new byte[0][]));
            }
        }
    }

    private static boolean isPreservedKey(byte[] key) {
        // 普通字符串从首字节匹配。JDK 字符串跳过流头、类型和长度，避免反序列化 Redis 数据。
        int offset = 0;
        if (key.length >= 5 && key[0] == (byte) 0xac) {
            ByteBuffer header = ByteBuffer.wrap(key);
            if (header.getShort() != ObjectStreamConstants.STREAM_MAGIC
                    || header.getShort() != ObjectStreamConstants.STREAM_VERSION) {
                return false;
            }
            int lengthBytes = switch (header.get()) {
                case ObjectStreamConstants.TC_STRING -> Short.BYTES;
                case ObjectStreamConstants.TC_LONGSTRING -> Long.BYTES;
                default -> 0;
            };
            if (lengthBytes == 0) {
                return false;
            }
            offset = header.position() + lengthBytes;
        }
        for (byte[] prefix : PRESERVED_PREFIXES) {
            if (key.length >= offset + prefix.length
                    && Arrays.equals(key, offset, offset + prefix.length, prefix, 0, prefix.length)) {
                return true;
            }
        }
        return false;
    }
}
