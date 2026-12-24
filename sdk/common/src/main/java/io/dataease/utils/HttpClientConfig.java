package io.dataease.utils;

import org.apache.commons.lang3.math.NumberUtils;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.config.RequestConfig.Builder;
import org.springframework.core.env.Environment;

import java.util.HashMap;
import java.util.Map;

public class HttpClientConfig {
    private static final int DEFAULT_RESPONSE_SIZE_MB = 64;
    private static final int MIB = 1024 * 1024;

    // 字符集
    private String charset = "UTF-8";

    // 请求头
    private Map<String, String> header = new HashMap<>();

    // 设置连接超时时间，单位毫秒
    private int connectTimeout = 30000;
    // 设置从connect Manager获取Connection 超时时间，单位毫秒。这个属性是新加的属性，因为目前版本是可以共享连接池的
    private int connectionRequestTimeout = 30000;
    // 请求获取数据的超时时间，单位毫秒。 如果访问一个接口，多少时间内无法返回数据，就直接放弃此次调用
    private int socketTimeout = 60000;

    private long responseTimeout = RemoteTransfer.TIMEOUT_MS;

    private Long maxResponseBytes;
    private long maxFileBytes = RemoteTransfer.FILE_BYTES;

    public long getMaxResponseBytes() {
        if (maxResponseBytes != null) {
            return maxResponseBytes;
        }
        Environment environment = CommonBeanFactory.getBean(Environment.class);
        String configured = environment == null ? null : environment.getProperty("dataease.http-client.max-response-size-mb");
        int mb = NumberUtils.toInt(configured, DEFAULT_RESPONSE_SIZE_MB);
        // 普通响应需要完整读入内存，不能超过 Java 数组的长度上限。
        if (mb < 1 || mb > Integer.MAX_VALUE / MIB) {
            mb = DEFAULT_RESPONSE_SIZE_MB;
        }
        return (long) mb * MIB;
    }

    public long getMaxFileBytes() { return maxFileBytes; }

    public void setMaxResponseSizeMb(Integer value) {
        maxResponseBytes = value == null ? null : RemoteTransfer.sizeBytes(value, DEFAULT_RESPONSE_SIZE_MB, 64);
    }

    public void setMaxFileSizeMb(Integer value) {
        maxFileBytes = RemoteTransfer.sizeBytes(value, 100, 1024);
    }

    public long getResponseTimeout() { return responseTimeout; }

    public void setResponseTimeout(long timeout) {
        if (timeout <= 0 || timeout > 1_800_000) {
            throw new IllegalArgumentException("Invalid response deadline");
        }
        responseTimeout = timeout;
    }

    public RequestConfig buildRequestConfig() {
        Builder builder = RequestConfig.custom();
        builder.setConnectTimeout(connectTimeout);
        builder.setConnectionRequestTimeout(connectionRequestTimeout);
        builder.setSocketTimeout(socketTimeout);
        return builder.build();
    }

    public String getCharset() {
        return charset;
    }

    public void setCharset(String charset) {
        this.charset = charset;
    }

    public Map<String, String> getHeader() {
        return header;
    }

    public void addHeader(String key, String value) {
        header.put(key, value);
    }

    public int getConnectTimeout() {
        return connectTimeout;
    }

    public void setConnectTimeout(int connectTimeout) {
        this.connectTimeout = connectTimeout;
    }

    public int getConnectionRequestTimeout() {
        return connectionRequestTimeout;
    }

    public void setConnectionRequestTimeout(int connectionRequestTimeout) {
        this.connectionRequestTimeout = connectionRequestTimeout;
    }

    public int getSocketTimeout() {
        return socketTimeout;
    }

    public void setSocketTimeout(int cocketTimeout) {
        this.socketTimeout = cocketTimeout;
    }

}
